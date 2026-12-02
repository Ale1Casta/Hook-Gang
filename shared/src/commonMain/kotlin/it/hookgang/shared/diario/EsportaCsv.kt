package it.hookgang.shared.diario

import it.hookgang.shared.astro.Astro
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.meteo.MeteoRepository
import it.hookgang.shared.meteo.TipoMarea
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Diario in CSV per Excel e Fogli Google in italiano: separatore ";", virgola decimale,
 * una riga per cattura dalla più vecchia alla più recente, con il meteo allegato in colonne.
 * Il file va scritto in UTF-8 con BOM ([BOM]) perché Excel legga bene gli accenti.
 */
object EsportaCsv {
    const val BOM = "﻿"

    val COLONNE = listOf(
        "Data", "Ora", "Specie", "Nome scientifico", "Da schedare", "Numero", "Rilasciati", "Lunghezza (cm)", "Peso (kg)",
        "Luogo", "Latitudine", "Longitudine", "Tecnica", "Esca", "Note", "Foto", "Posizione condivisa",
        "Vento (nodi)", "Raffiche (nodi)", "Direzione vento (°)", "Onde (m)", "Periodo onde (s)",
        "Pressione (hPa)", "Pressione in 3 ore (hPa)", "Acqua (°C)", "Aria (°C)", "Marea", "Prossima marea",
        "Luna", "Indice di attività",
    )

    /**
     * @param specie la specie del catalogo per id (null se non c'è più)
     * @param data giorno della cattura come "24/11/2026", nel fuso del telefono
     * @param ora ora come "07:40", nel fuso del telefono
     */
    fun crea(
        catture: List<Cattura>,
        specie: (String) -> Specie?,
        data: (Long) -> String,
        ora: (Long) -> String,
    ): String {
        val righe = mutableListOf(COLONNE)
        catture.sortedWith(compareBy({ it.dataOra }, { it.id })).forEach { c ->
            val s = c.specieId?.let(specie)
            val m = MeteoRepository.decodifica(c.meteoJson)
            righe += listOf(
                data(c.dataOra),
                ora(c.dataOra),
                if (c.senzaCatture) "Nessuna cattura" else s?.nome ?: c.specieLibera ?: c.specieId.orEmpty(),
                s?.scientifico.orEmpty(),
                if (s == null && !c.senzaCatture) "sì" else "",
                c.numero.toString(),
                if (c.rilasciati) "sì" else "",
                numero(c.lunghezzaCm, 1),
                numero(c.pesoKg, 2),
                c.luogo.orEmpty(),
                numero(c.lat, 6),
                numero(c.lon, 6),
                c.tecnica.orEmpty(),
                c.esca.orEmpty(),
                c.note?.takeUnless { it == DiarioRepository.SEGNO_IMPORT }.orEmpty(),
                when {
                    c.fotoPath == null -> ""
                    c.fotoCondivisa -> "condivisa"
                    else -> "privata"
                },
                if (c.posizioneCondivisa && c.haPosizione) "sì" else "",
                numero(m?.ventoKn, 0),
                numero(m?.raffiche, 0),
                m?.direzioneVento?.toString().orEmpty(),
                numero(m?.onde, 1),
                numero(m?.periodoOnde, 0),
                numero(m?.pressione, 0),
                numero(m?.tendenzaPressione, 1),
                numero(m?.tempAcqua, 1),
                numero(m?.tempAria, 0),
                when (m?.mareaCrescente) { true -> "crescente"; false -> "calante"; null -> "" },
                m?.prossimaMarea?.let { "${if (it.tipo == TipoMarea.ALTA) "alta" else "bassa"} ${ora(it.t * 1000)}" }.orEmpty(),
                m?.faseLunare?.let(Astro::nomeFase).orEmpty(),
                m?.indiceAttivita?.toString().orEmpty(),
            )
        }
        return righe.joinToString("\r\n", postfix = "\r\n") { riga -> riga.joinToString(";") { campo(it) } }
    }

    /** Racchiude tra virgolette i campi con ";", virgolette o a capo (regola CSV). */
    internal fun campo(testo: String): String =
        if (testo.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + testo.replace("\"", "\"\"") + "\""
        else testo

    /** Numero con la virgola e al più [decimali] cifre, senza zeri inutili: 14,5 · 45,68 · 3. */
    internal fun numero(valore: Double?, decimali: Int): String {
        if (valore == null) return ""
        val fattore = 10.0.pow(decimali)
        val arrotondato = (abs(valore) * fattore).roundToLong()
        val intera = arrotondato / fattore.toLong()
        val resto = (arrotondato % fattore.toLong()).toString().padStart(decimali, '0').trimEnd('0')
        val segno = if (valore < 0 && arrotondato != 0L) "-" else ""
        return segno + intera + if (resto.isEmpty()) "" else ",$resto"
    }
}
