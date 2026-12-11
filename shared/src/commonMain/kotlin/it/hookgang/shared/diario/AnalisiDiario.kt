package it.hookgang.shared.diario

import it.hookgang.shared.meteo.MeteoCattura
import kotlinx.serialization.json.Json

/**
 * Conti del diario come nella web app: uscite (giorni di pesca), record personali e
 * pesci per uscita con le varie condizioni. Giorno e ora arrivano da fuori (fuso del telefono).
 */
object AnalisiDiario {
    private val json = Json { ignoreUnknownKeys = true }

    fun meteo(c: Cattura): MeteoCattura? =
        c.meteoJson?.let { runCatching { json.decodeFromString<MeteoCattura>(it) }.getOrNull() }

    /** Chiave della specie: id del catalogo o nome scritto a mano. */
    fun chiaveSpecie(c: Cattura): String = c.specieId ?: (c.specieLibera ?: "?").trim().lowercase()

    data class Giorno(val giorno: Long, val catture: List<Cattura>, val pesci: Int, val meteo: MeteoCattura?)

    /** Un'uscita per giorno di pesca (anche quelle a vuoto), dal più recente. */
    fun giorni(catture: List<Cattura>, giornoDi: (Long) -> Long): List<Giorno> =
        catture.groupBy { giornoDi(it.dataOra) }.map { (g, l) ->
            Giorno(g, l, l.sumOf { it.numero }, l.firstNotNullOfOrNull { meteo(it) })
        }.sortedByDescending { it.giorno }

    data class Record(val pesoKg: Double?, val lunghezzaCm: Double?)

    /** Peso solo dei pesci registrati da soli (con più pesci il peso è il totale); lunghezza da tutte. */
    fun record(catture: List<Cattura>, chiave: String, esclusa: Long? = null): Record {
        val voci = catture.filter { it.id != esclusa && !it.senzaCatture && chiaveSpecie(it) == chiave }
        return Record(
            pesoKg = voci.filter { it.numero == 1 }.mapNotNull { it.pesoKg }.maxOrNull(),
            lunghezzaCm = voci.mapNotNull { it.lunghezzaCm }.maxOrNull(),
        )
    }

    data class Voce(val etichetta: String, val uscite: Int, val pesci: Int, val valore: Double)
    /** [quota] true: frazione dei pesci (ora del giorno); false: pesci per uscita. */
    data class Sezione(val titolo: String, val quota: Boolean, val voci: List<Voce>)
    data class Condizioni(val uscite: Int, val aVuoto: Int, val conMeteo: Int, val pesci: Int, val sezioni: List<Sezione>)

    private val fasce: List<Triple<String, List<String>, (MeteoCattura) -> String?>> = listOf(
        Triple("Mare", listOf("Calmo", "Poco mosso", "Mosso", "Agitato")) { m ->
            m.onde?.let { o -> if (o < 0.3) "Calmo" else if (o < 0.8) "Poco mosso" else if (o < 1.5) "Mosso" else "Agitato" }
        },
        Triple("Vento", listOf("Debole", "Moderato", "Forte")) { m ->
            m.ventoKn?.let { v -> if (v < 6) "Debole" else if (v < 14) "Moderato" else "Forte" }
        },
        Triple("Pressione", listOf("In calo", "Stabile", "In salita")) { m ->
            m.tendenzaPressione?.let { p -> if (p <= -1) "In calo" else if (p >= 1) "In salita" else "Stabile" }
        },
        Triple("Marea", listOf("Crescente", "Calante")) { m -> m.mareaCrescente?.let { if (it) "Crescente" else "Calante" } },
        Triple("Luna", listOf("Nuova", "Crescente", "Piena", "Calante")) { m ->
            m.faseLunare?.let { f -> if (f < 0.07 || f > 0.93) "Nuova" else if (f < 0.43) "Crescente" else if (f <= 0.57) "Piena" else "Calante" }
        },
        Triple("Temperatura dell'acqua", listOf("Sotto i 14°", "14–18°", "18–22°", "Sopra i 22°")) { m ->
            m.tempAcqua?.let { t -> if (t < 14) "Sotto i 14°" else if (t < 18) "14–18°" else if (t < 22) "18–22°" else "Sopra i 22°" }
        },
    )

    private val ore: List<Pair<String, (Int) -> Boolean>> = listOf(
        "Alba (5–8)" to { h -> h in 5..7 }, "Mattina (8–12)" to { h -> h in 8..11 }, "Pomeriggio (12–17)" to { h -> h in 12..16 },
        "Sera (17–21)" to { h -> h in 17..20 }, "Notte (21–5)" to { h -> h >= 21 || h < 5 },
    )

    fun condizioni(catture: List<Cattura>, giornoDi: (Long) -> Long, oraDi: (Long) -> Int): Condizioni {
        val giorni = giorni(catture, giornoDi)
        val conMeteo = giorni.filter { it.meteo != null }
        val sezioni = fasce.map { (titolo, ordine, fascia) ->
            val voci = ordine.mapNotNull { etichetta ->
                val qui = conMeteo.filter { fascia(it.meteo!!) == etichetta }
                if (qui.isEmpty()) null
                else qui.sumOf { it.pesci }.let { p -> Voce(etichetta, qui.size, p, p.toDouble() / qui.size) }
            }
            Sezione(titolo, quota = false, voci = voci)
        }.filter { it.voci.size > 1 }.toMutableList()
        // Ora del giorno: quota dei pesci presi in ogni fascia (le uscite durano più fasce).
        val totale = catture.sumOf { it.numero }
        val perOra = ore.mapNotNull { (etichetta, dentro) ->
            val p = catture.filter { it.numero > 0 && dentro(oraDi(it.dataOra)) }.sumOf { it.numero }
            if (p == 0) null else Voce(etichetta, 0, p, p.toDouble() / totale)
        }
        if (perOra.size > 1) sezioni += Sezione("Ora del giorno", quota = true, voci = perOra)
        return Condizioni(giorni.size, giorni.count { it.pesci == 0 }, conMeteo.size, totale, sezioni)
    }
}
