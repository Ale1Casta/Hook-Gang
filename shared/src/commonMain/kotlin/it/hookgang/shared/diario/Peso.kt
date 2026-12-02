package it.hookgang.shared.diario

import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.gruppo.CatturaGruppo
import kotlin.math.pow

/** Peso stimato in kg di un pesce lungo [lunghezzaCm], con la relazione lunghezza-peso della specie. */
fun Specie.pesoStimatoKg(lunghezzaCm: Double): Double? {
    val r = pesoLunghezza ?: return null
    if (lunghezzaCm <= 0) return null
    return r.a * lunghezzaCm.pow(r.b) / 1000
}

/** Peso tipico [min, max] in kg, ricavato dalla taglia comune. */
val Specie.pesoTipicoKg: Pair<Double, Double>?
    get() {
        if (tagliaComuneCm.isEmpty()) return null
        val min = pesoStimatoKg(tagliaComuneCm.first().toDouble()) ?: return null
        val max = pesoStimatoKg(tagliaComuneCm.last().toDouble()) ?: return null
        return min to max
    }

/** "circa 0,2–0,6 kg (max ~4,5 kg)": per la scheda della specie. */
val Specie.pesoTipicoTesto: String?
    get() {
        val (min, max) = pesoTipicoKg ?: return null
        val massimo = tagliaMaxCm?.let { pesoStimatoKg(it.toDouble()) }
        return "circa ${Peso.testo(min, conUnita = false)}–${Peso.testo(max)}" +
            (massimo?.let { " (max ~${Peso.testo(it)})" } ?: "")
    }

object Peso {
    /** Limite giornaliero per la pesca sportiva in mare (DPR 1639/1968, art. 142). */
    const val LIMITE_KG = 5.0

    /** Un'uscita: le registrazioni dello stesso giorno entro 5 ore dalla prima. */
    const val SESSIONE_MS = 5 * 60 * 60 * 1000L

    /** Peso leggibile e arrotondato: "80 g", "0,35 kg", "1,2 kg", "12 kg". */
    fun testo(kg: Double, conUnita: Boolean = true): String {
        val (valore, unita) = when {
            kg < 0.1 -> EsportaCsv.numero((kg * 1000 / 5).let { kotlin.math.round(it) * 5 }, 0) to "g"
            kg < 1 -> EsportaCsv.numero(kg, 2) to "kg"
            kg < 10 -> EsportaCsv.numero(kg, 1) to "kg"
            else -> EsportaCsv.numero(kg, 0) to "kg"
        }
        return if (conUnita || unita == "g") "$valore $unita" else valore
    }

    /**
     * Peso stimato dalla misura, per chi non l'ha pesato: "circa 0,14 kg (stima dalla misura)", oppure con più pesci
     * "almeno 1,2 kg in tutto (stima dalla misura)" (la misura è del più piccolo). null se non si può stimare.
     */
    fun stimaTesto(specie: Specie?, lunghezzaCm: Double?, numero: Int): String? {
        val kg = lunghezzaCm?.let { specie?.pesoStimatoKg(it) } ?: return null
        return if (numero > 1) "almeno ${testo(kg * numero)} in tutto (stima dalla misura)"
        else "circa ${testo(kg)} (stima dalla misura)"
    }

    /** Una registrazione vista dal punto di vista del peso. [corrente] = quella che si sta scrivendo. */
    data class Voce(
        val dataOra: Long,
        val numero: Int,
        val rilasciati: Boolean,
        val pesoKg: Double?,
        val lunghezzaCm: Double?,
        val specie: Specie?,
        val corrente: Boolean = false,
    )

    /**
     * Pesce tenuto in kg: 0 se liberato. Il peso vero se c'è; se no la stima dalla misura
     * (la misura è del pesce più piccolo, quindi per più pesci è una stima per difetto);
     * se no il peso medio della taglia comune. null se non si può sapere (specie non in catalogo).
     */
    fun tenutoKg(v: Voce): Double? {
        if (v.rilasciati || v.numero <= 0) return 0.0
        v.pesoKg?.let { return it }
        val s = v.specie ?: return null
        v.lunghezzaCm?.let { l -> s.pesoStimatoKg(l)?.let { return it * v.numero } }
        val (min, max) = s.pesoTipicoKg ?: return null
        return (min + max) / 2 * v.numero
    }

    /**
     * Divide le registrazioni in uscite: un'uscita parte dalla prima registrazione e comprende quelle
     * dello stesso giorno entro [SESSIONE_MS]; dopo, o il giorno dopo, ne comincia un'altra.
     * @param giorno il giorno di calendario (nel fuso del telefono) di un istante
     */
    fun uscite(voci: List<Voce>, giorno: (Long) -> Long): List<List<Voce>> {
        val risultato = mutableListOf<MutableList<Voce>>()
        var inizio = 0L
        for (v in voci.sortedBy { it.dataOra }) {
            val ultima = risultato.lastOrNull()
            if (ultima == null || giorno(v.dataOra) != giorno(inizio) || v.dataOra - inizio >= SESSIONE_MS) {
                risultato += mutableListOf(v)
                inizio = v.dataOra
            } else {
                ultima += v
            }
        }
        return risultato
    }

    /**
     * Avviso se, con la registrazione [Voce.corrente], il pesce tenuto nell'uscita supera i 5 kg.
     * Niente avviso se si è tenuto un solo pesce: la legge lo permette anche se pesa di più.
     */
    fun avvisoLimite(voci: List<Voce>, giorno: (Long) -> Long): String? {
        val uscita = uscite(voci, giorno).firstOrNull { u -> u.any { it.corrente } } ?: return null
        val tenute = uscita.filter { !it.rilasciati && it.numero > 0 }
        if (tenute.sumOf { it.numero } <= 1) return null
        val pesi = tenute.map { tenutoKg(it) }
        val totale = pesi.filterNotNull().sum()
        if (totale <= LIMITE_KG) return null
        val stimato = tenute.any { it.pesoKg == null }
        return "In questa uscita hai tenuto ${if (stimato) "circa " else ""}${testo(totale)} di pesce" +
            (if (stimato) " (stima dalle misure)" else "") +
            ". Per la pesca sportiva il limite è ${testo(LIMITE_KG)} al giorno a persona, salvo un singolo pesce più pesante."
    }

    /** Il pesce più grande (più pesante) fra le catture del gruppo. */
    data class Record(val cattura: CatturaGruppo, val kg: Double, val stimato: Boolean)

    /**
     * Il record del periodo: solo le catture di un pesce solo (con più pesci non si sa quanto pesa il più grande),
     * con il peso vero o, se manca, stimato dalla misura. A parità vince chi l'ha preso prima.
     * @param da inizio del periodo in millisecondi (null = sempre)
     */
    fun piuGrande(catture: List<CatturaGruppo>, specie: (String) -> Specie?, da: Long?): Record? =
        catture.asSequence()
            .filter { it.numero == 1 && (da == null || it.dataOra >= da) }
            .mapNotNull { c ->
                c.pesoKg?.let { Record(c, it, stimato = false) }
                    ?: c.lunghezzaCm?.let { l -> c.specieId?.let(specie)?.pesoStimatoKg(l) }?.let { Record(c, it, stimato = true) }
            }
            .sortedWith(compareByDescending<Record> { it.kg }.thenBy { it.cattura.dataOra })
            .firstOrNull()
}
