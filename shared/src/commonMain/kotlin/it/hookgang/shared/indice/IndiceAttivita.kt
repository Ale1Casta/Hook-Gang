package it.hookgang.shared.indice

import it.hookgang.shared.astro.Astro
import it.hookgang.shared.astro.EventoAstro
import it.hookgang.shared.astro.TipoAstro
import it.hookgang.shared.meteo.PrevisioneMeteo
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pesi dell'indice di attività. Stanno in config/indice.json su GitHub:
 * si possono regolare senza toccare il codice né reinstallare l'app.
 * Le durate sono in minuti, le soglie nelle unità del meteo (hPa, metri, nodi).
 *
 * Dalla versione 2 il valore di un giorno viene dalla fase lunare (come nelle tabelle solunari)
 * e le ore se ne prendono una parte: le ore morte [oraMinima], quelle con transito, alba o cambio
 * di marea fino al valore pieno del giorno.
 */
@Serializable
data class PesiIndice(
    val versione: Int = 2,
    /** Valore del giorno a luna nuova o piena… */
    val faseMassimo: Double = 95.0,
    /** …e ai quarti di luna. */
    val faseMinimo: Double = 25.0,
    /** Più è alto, più il valore cala in fretta allontanandosi da luna nuova o piena. */
    val esponenteFase: Double = 1.5,
    /** Punti in più (o in meno) per le maree più ampie (o più deboli) della media della previsione. */
    val bonusMarea: Double = 8.0,
    /** Quota del valore del giorno nelle ore senza nessun periodo favorevole. */
    val oraMinima: Double = 0.4,
    /** Peso (0–1) di ogni periodo favorevole: si combinano senza superare il valore del giorno. */
    val pesoTransito: Double = 0.9,
    val durataTransitoMin: Int = 120,
    val pesoSorgere: Double = 0.6,
    val durataSorgereMin: Int = 60,
    val pesoAlba: Double = 0.6,
    val durataAlbaMin: Int = 120,
    val pesoMarea: Double = 0.5,
    val durataMareaMin: Int = 120,
    val malusPressione: Double = 15.0,
    /** Calo in 3 ore oltre il quale scatta il malus (negativo). */
    val sogliaCaloPressione: Double = -3.0,
    val malusOnde: Double = 20.0,
    val sogliaOndeM: Double = 1.5,
    val ondeMassimeM: Double = 2.5,
    val malusVento: Double = 15.0,
    val sogliaVentoKn: Double = 18.0,
    val ventoMassimoKn: Double = 30.0,
)

@Serializable
enum class Motivo(val testo: String) {
    TRANSITO_LUNA("luna al transito"),
    SORGERE_LUNA("sorgere o tramonto della luna"),
    LUNA_NUOVA_PIENA("vicino a luna nuova o piena"),
    ALBA_TRAMONTO("alba o tramonto"),
    CAMBIO_MAREA("cambio di marea"),
    PRESSIONE_IN_CALO("pressione in forte calo"),
    MARE_MOSSO("mare mosso"),
    VENTO_FORTE("vento forte"),
}

/** Indice di un'ora (t in secondi, inizio dell'ora) da 0 a 100. */
data class VoceIndice(val t: Long, val valore: Int, val motivi: List<Motivo>)

/** Una fascia oraria buona per pescare: da [da] ad [a] escluso, in secondi. */
data class Finestra(val da: Long, val a: Long, val picco: Int, val motivi: List<Motivo>)

/**
 * Indice di attività del pesce ("mangianza"), come nelle tabelle solunari:
 * il valore del giorno viene dalla fase lunare (alto vicino a luna nuova e piena, basso ai quarti),
 * corretto con l'ampiezza della marea; dentro il giorno contano i periodi solunari (transiti,
 * sorgere e tramonto della luna), alba e tramonto e i cambi di marea; pressione in calo, onde e
 * vento tolgono punti. Non è una legge scientifica: è un aiuto a scegliere il giorno e l'ora.
 */
object IndiceAttivita {

    /** Giorni del mese lunare. */
    private const val MESE_LUNARE = 29.530588

    /** "molto alta", "alta", "media" o "bassa". */
    fun livello(valore: Int): String = when {
        valore >= 80 -> "molto alta"
        valore >= 60 -> "alta"
        valore >= 40 -> "media"
        else -> "bassa"
    }

    /** Giorni che mancano (o sono passati) alla luna nuova o piena più vicina. */
    fun giorniDaSizigia(ms: Long): Double {
        val fase = Astro.faseLunare(ms)
        return minOf(fase, abs(fase - 0.5), 1 - fase) * MESE_LUNARE
    }

    /** Valore del giorno dalla sola fase lunare, tra [PesiIndice.faseMinimo] e [PesiIndice.faseMassimo]. */
    fun valoreFase(ms: Long, pesi: PesiIndice = PesiIndice()): Double {
        val d = giorniDaSizigia(ms).coerceAtMost(MESE_LUNARE / 4)
        val forma = ((1 + cos(PI * d / (MESE_LUNARE / 4))) / 2).pow(pesi.esponenteFase)
        return pesi.faseMinimo + (pesi.faseMassimo - pesi.faseMinimo) * forma
    }

    fun calcola(p: PrevisioneMeteo, pesi: PesiIndice = PesiIndice()): List<VoceIndice> {
        if (p.ore.isEmpty()) return emptyList()
        val margine = 4 * 3600_000L
        val eventi = Astro.eventi(p.ore.first().t * 1000 - margine, p.ore.last().t * 1000 + margine, p.lat, p.lon)

        // Valore di ogni giorno (ora locale del punto): fase lunare a mezzogiorno più l'ampiezza della marea.
        val ampiezze = p.maree.zipWithNext { a, b -> b.t to abs(b.livello - a.livello) }
        val mediaAmpiezza = ampiezze.map { it.second }.average().takeIf { !it.isNaN() && it > 0.02 }
        val giorni = mutableMapOf<Long, Double>()
        fun giorno(tSec: Long): Double = giorni.getOrPut((tSec + p.utcOffsetSec).floorDiv(86_400L)) {
            val chiave = (tSec + p.utcOffsetSec).floorDiv(86_400L)
            val mezzogiorno = (chiave * 86_400L - p.utcOffsetSec + 12 * 3600) * 1000
            var v = valoreFase(mezzogiorno, pesi)
            if (mediaAmpiezza != null) {
                val delGiorno = ampiezze.filter { (it.first + p.utcOffsetSec).floorDiv(86_400L) == chiave }.maxOfOrNull { it.second }
                if (delGiorno != null) v += pesi.bonusMarea * ((delGiorno / mediaAmpiezza - 1) / 0.5).coerceIn(-1.0, 1.0)
            }
            v.coerceIn(0.0, 100.0)
        }
        return p.ore.map { o -> voce(o.t, giorno(o.t), p, eventi, pesi) }
    }

    private fun voce(
        tSec: Long,
        valoreGiorno: Double,
        p: PrevisioneMeteo,
        eventi: List<EventoAstro>,
        pesi: PesiIndice,
    ): VoceIndice {
        val centroMs = tSec * 1000 + 30 * 60_000 // metà dell'ora
        val motivi = mutableListOf<Motivo>()

        fun vicinanza(tipi: Set<TipoAstro>, durataMin: Int): Double =
            eventi.filter { it.tipo in tipi }.maxOfOrNull { forma(abs(it.t - centroMs) / 60_000.0, durataMin) } ?: 0.0

        val transito = vicinanza(setOf(TipoAstro.LUNA_TRANSITO_SUP, TipoAstro.LUNA_TRANSITO_INF), pesi.durataTransitoMin)
        val sorgere = vicinanza(setOf(TipoAstro.LUNA_SORGE, TipoAstro.LUNA_TRAMONTA), pesi.durataSorgereMin)
        val sole = vicinanza(setOf(TipoAstro.ALBA, TipoAstro.TRAMONTO), pesi.durataAlbaMin)
        val marea = p.maree.maxOfOrNull { forma(abs(it.t * 1000 - centroMs) / 60_000.0, pesi.durataMareaMin) } ?: 0.0
        if (transito >= 0.5) motivi += Motivo.TRANSITO_LUNA
        else if (sorgere >= 0.5) motivi += Motivo.SORGERE_LUNA
        if ((transito >= 0.5 || sorgere >= 0.5) && giorniDaSizigia(centroMs) <= 2.5) motivi += Motivo.LUNA_NUOVA_PIENA
        if (sole >= 0.5) motivi += Motivo.ALBA_TRAMONTO
        if (marea >= 0.5) motivi += Motivo.CAMBIO_MAREA

        // I periodi favorevoli si combinano: insieme si avvicinano al valore pieno del giorno senza superarlo.
        val favorevole = 1 - (1 - pesi.pesoTransito * transito) * (1 - pesi.pesoSorgere * sorgere) *
            (1 - pesi.pesoAlba * sole) * (1 - pesi.pesoMarea * marea)
        var punti = valoreGiorno * (pesi.oraMinima + (1 - pesi.oraMinima) * favorevole)

        // Malus.
        val ora = p.oraVicina(tSec)
        p.tendenzaPressione(tSec)?.let { calo ->
            if (calo <= pesi.sogliaCaloPressione) {
                punti -= pesi.malusPressione * (0.5 + (pesi.sogliaCaloPressione - calo) / 3).coerceIn(0.0, 1.0)
                motivi += Motivo.PRESSIONE_IN_CALO
            }
        }
        ora?.onde?.let { onde ->
            if (onde >= pesi.sogliaOndeM) {
                punti -= pesi.malusOnde * ((onde - pesi.sogliaOndeM) / (pesi.ondeMassimeM - pesi.sogliaOndeM)).coerceIn(0.3, 1.0)
                motivi += Motivo.MARE_MOSSO
            }
        }
        ora?.ventoKn?.let { vento ->
            if (vento >= pesi.sogliaVentoKn) {
                punti -= pesi.malusVento * ((vento - pesi.sogliaVentoKn) / (pesi.ventoMassimoKn - pesi.sogliaVentoKn)).coerceIn(0.3, 1.0)
                motivi += Motivo.VENTO_FORTE
            }
        }
        return VoceIndice(tSec, punti.roundToInt().coerceIn(0, 100), motivi)
    }

    /** 1 entro metà della durata dall'evento, poi scende a 0 in un'altra metà. */
    private fun forma(distanzaMin: Double, durataMin: Int): Double {
        val meta = durataMin / 2.0
        return when {
            distanzaMin <= meta -> 1.0
            distanzaMin >= 2 * meta -> 0.0
            else -> 1 - (distanzaMin - meta) / meta
        }
    }

    /**
     * I momenti migliori di un insieme di ore (di solito un giorno): fasce consecutive vicine al
     * massimo del giorno, al massimo [quante], in ordine di orario.
     */
    fun momentiMigliori(voci: List<VoceIndice>, quante: Int = 3): List<Finestra> {
        if (voci.isEmpty()) return emptyList()
        val massimo = voci.maxOf { it.valore }
        // Le ore che arrivano all'80% del massimo del giorno.
        val soglia = maxOf((massimo * 0.8).roundToInt(), 25)
        if (massimo < 25) return emptyList()

        val fasce = mutableListOf<List<VoceIndice>>()
        var corrente = mutableListOf<VoceIndice>()
        for (v in voci) {
            val contigua = corrente.isNotEmpty() && v.t - corrente.last().t <= 3600
            if (v.valore >= soglia && (corrente.isEmpty() || contigua)) {
                corrente += v
            } else {
                if (corrente.isNotEmpty()) fasce += corrente
                corrente = if (v.valore >= soglia) mutableListOf(v) else mutableListOf()
            }
        }
        if (corrente.isNotEmpty()) fasce += corrente

        return fasce
            .map { f ->
                val positivi = setOf(Motivo.TRANSITO_LUNA, Motivo.SORGERE_LUNA, Motivo.LUNA_NUOVA_PIENA, Motivo.ALBA_TRAMONTO, Motivo.CAMBIO_MAREA)
                val motivi = f.flatMap { it.motivi }.distinct().sortedBy { if (it in positivi) 0 else 1 }
                Finestra(f.first().t, f.last().t + 3600, f.maxOf { it.valore }, motivi)
            }
            .sortedByDescending { it.picco }
            .take(quante)
            .sortedBy { it.da }
    }
}
