package it.hookgang.shared.meteo

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Un'ora di previsione. Tempo in secondi dal 1/1/1970 (UTC). I dati marini sono null sulla terraferma. */
@Serializable
data class OraMeteo(
    val t: Long,
    val tempAria: Double? = null,
    val ventoKn: Double? = null,
    val direzioneVento: Int? = null,
    val raffiche: Double? = null,
    val pressione: Double? = null,
    val onde: Double? = null,
    val direzioneOnde: Int? = null,
    val periodoOnde: Double? = null,
    val tempAcqua: Double? = null,
    /** Livello del mare in metri, marea più effetto della pressione. */
    val livelloMare: Double? = null,
    /** Codice WMO del tempo (sereno, pioggia, temporale…): vedi [Tempo]. */
    val codiceTempo: Int? = null,
    /** Pioggia (o neve fusa) nell'ora, in mm. */
    val pioggiaMm: Double? = null,
    /** Probabilità di pioggia, 0–100. */
    val probPioggia: Int? = null,
    /** Di giorno (sole sopra l'orizzonte): serve per scegliere sole o luna nell'icona. */
    val diGiorno: Boolean? = null,
)

@Serializable
enum class TipoMarea { ALTA, BASSA }

@Serializable
data class EventoMarea(val t: Long, val tipo: TipoMarea, val livello: Double)

@Serializable
data class PrevisioneMeteo(
    val lat: Double,
    val lon: Double,
    val utcOffsetSec: Int,
    val ore: List<OraMeteo>,
    val maree: List<EventoMarea>,
    /** Quando è stata scaricata, in millisecondi. */
    val scaricata: Long,
    /**
     * Dove sta il mare attorno al punto: 16 direzioni (da nord, ogni 22,5° in senso orario),
     * ognuna con la quota di punti in mare (0–1). Null se non è stato possibile saperlo.
     */
    val mare: List<Double>? = null,
) {
    val haMare: Boolean get() = ore.any { it.onde != null || it.livelloMare != null }

    /** L'ora di previsione più vicina all'istante indicato (in secondi), se entro 90 minuti. */
    fun oraVicina(tSec: Long): OraMeteo? =
        ore.minByOrNull { abs(it.t - tSec) }?.takeIf { abs(it.t - tSec) <= 90 * 60 }

    /** Variazione di pressione nelle ore precedenti (hPa), per vedere se sta calando. */
    fun tendenzaPressione(tSec: Long, ore: Int = 3): Double? {
        val adesso = oraVicina(tSec)?.pressione ?: return null
        val prima = oraVicina(tSec - ore * 3600L)?.pressione ?: return null
        return adesso - prima
    }

    fun statoMarea(tSec: Long): StatoMarea? {
        val prossima = maree.firstOrNull { it.t > tSec } ?: return null
        val precedente = maree.lastOrNull { it.t <= tSec }
        return StatoMarea(
            crescente = prossima.tipo == TipoMarea.ALTA,
            prossima = prossima,
            precedente = precedente,
        )
    }
}

data class StatoMarea(val crescente: Boolean, val prossima: EventoMarea, val precedente: EventoMarea?)

/**
 * Trova alta e bassa marea nella serie oraria del livello del mare.
 * Le oscillazioni più piccole di [ampiezzaMinima] metri (rumore, sesse) vengono ignorate.
 */
fun trovaMaree(ore: List<OraMeteo>, ampiezzaMinima: Double = 0.05): List<EventoMarea> {
    val punti = ore.mapNotNull { o -> o.livelloMare?.let { o.t to it } }
    if (punti.size < 3) return emptyList()

    // 1. Tutti i punti di svolta (i tratti piatti contano una volta sola).
    val estremi = mutableListOf<EventoMarea>()
    var direzione = 0
    for (i in 1 until punti.size) {
        val diff = punti[i].second - punti[i - 1].second
        val nuova = if (diff > 0) 1 else if (diff < 0) -1 else 0
        if (nuova == 0) continue
        if (direzione != 0 && nuova != direzione) {
            // Svolta tra i-1 e i: il valore estremo è nell'ultimo tratto prima di i.
            var j = i - 1
            while (j > 0 && punti[j - 1].second == punti[j].second) j--
            val (t, livello) = punti[(j + i - 1) / 2]
            estremi += EventoMarea(t, if (direzione > 0) TipoMarea.ALTA else TipoMarea.BASSA, livello)
        }
        direzione = nuova
    }

    // 2. Toglie le coppie alta/bassa troppo vicine in altezza, partendo dalla più piccola.
    while (estremi.size >= 2) {
        val i = (0 until estremi.size - 1).minByOrNull { abs(estremi[it].livello - estremi[it + 1].livello) }!!
        if (abs(estremi[i].livello - estremi[i + 1].livello) >= ampiezzaMinima) break
        // Togliere una coppia interna mantiene l'alternanza; ai bordi si toglie solo l'estremo esterno.
        when (i) {
            0 -> estremi.removeAt(0)
            estremi.size - 2 -> estremi.removeAt(estremi.size - 1)
            else -> { estremi.removeAt(i + 1); estremi.removeAt(i) }
        }
    }
    return estremi
}
