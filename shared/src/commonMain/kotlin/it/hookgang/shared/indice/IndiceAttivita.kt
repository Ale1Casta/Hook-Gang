package it.hookgang.shared.indice

import it.hookgang.shared.astro.Astro
import it.hookgang.shared.astro.EventoAstro
import it.hookgang.shared.astro.TipoAstro
import it.hookgang.shared.meteo.EventoMarea
import it.hookgang.shared.meteo.PrevisioneMeteo
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Pesi dell'indice di attività. Stanno in config/indice.json su GitHub:
 * si possono regolare senza toccare il codice né reinstallare l'app.
 * Le durate sono in minuti, le soglie nelle unità del meteo (hPa, metri, nodi).
 */
@Serializable
data class PesiIndice(
    val versione: Int = 1,
    /** Punteggio di partenza di ogni ora. */
    val base: Double = 10.0,
    /** Periodo forte: luna al transito sopra o sotto lo spot. */
    val transitoLuna: Double = 40.0,
    val durataTransitoMin: Int = 120,
    /** Periodo debole: sorgere e tramonto della luna. */
    val sorgereTramontoLuna: Double = 20.0,
    val durataSorgereMin: Int = 60,
    /** Peso dei periodi solunari ai quarti di luna (1 a luna nuova e piena). */
    val pesoFaseMinimo: Double = 0.6,
    val albaTramonto: Double = 20.0,
    val durataAlbaMin: Int = 120,
    val cambioMarea: Double = 20.0,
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
 * Indice di attività del pesce ("mangianza"), come nelle app di pesca più diffuse:
 * base solunare (transiti e sorgere/tramonto della luna, pesati con la fase)
 * più correzioni marine (alba e tramonto, cambio di marea, pressione, onde, vento).
 * Non è una legge scientifica: è un aiuto a scegliere l'ora.
 */
object IndiceAttivita {

    fun calcola(p: PrevisioneMeteo, pesi: PesiIndice = PesiIndice()): List<VoceIndice> {
        if (p.ore.isEmpty()) return emptyList()
        val margine = 4 * 3600_000L
        val eventi = Astro.eventi(p.ore.first().t * 1000 - margine, p.ore.last().t * 1000 + margine, p.lat, p.lon)
        return p.ore.map { o -> voce(o.t, p, eventi, p.maree, pesi) }
    }

    private fun voce(
        tSec: Long,
        p: PrevisioneMeteo,
        eventi: List<EventoAstro>,
        maree: List<EventoMarea>,
        pesi: PesiIndice,
    ): VoceIndice {
        val centroMs = tSec * 1000 + 30 * 60_000 // metà dell'ora
        val motivi = mutableListOf<Motivo>()

        fun vicinanza(tipi: Set<TipoAstro>, durataMin: Int): Double =
            eventi.filter { it.tipo in tipi }.maxOfOrNull { forma(abs(it.t - centroMs) / 60_000.0, durataMin) } ?: 0.0

        // Solunare.
        val fase = Astro.faseLunare(centroMs)
        val pesoFase = pesi.pesoFaseMinimo + (1 - pesi.pesoFaseMinimo) * abs(cos(2 * PI * fase))
        val transito = vicinanza(setOf(TipoAstro.LUNA_TRANSITO_SUP, TipoAstro.LUNA_TRANSITO_INF), pesi.durataTransitoMin)
        val sorgere = vicinanza(setOf(TipoAstro.LUNA_SORGE, TipoAstro.LUNA_TRAMONTA), pesi.durataSorgereMin)
        val solunare = maxOf(transito * pesi.transitoLuna, sorgere * pesi.sorgereTramontoLuna) * pesoFase
        if (transito >= 0.5) motivi += Motivo.TRANSITO_LUNA
        else if (sorgere >= 0.5) motivi += Motivo.SORGERE_LUNA
        if (solunare > 0 && pesoFase >= 0.9 && (transito >= 0.5 || sorgere >= 0.5)) motivi += Motivo.LUNA_NUOVA_PIENA

        // Alba e tramonto.
        val sole = vicinanza(setOf(TipoAstro.ALBA, TipoAstro.TRAMONTO), pesi.durataAlbaMin)
        if (sole >= 0.5) motivi += Motivo.ALBA_TRAMONTO

        // Cambio di marea: vicino agli orari di alta e bassa.
        val marea = maree.maxOfOrNull { forma(abs(it.t * 1000 - centroMs) / 60_000.0, pesi.durataMareaMin) } ?: 0.0
        if (marea >= 0.5) motivi += Motivo.CAMBIO_MAREA

        var punti = pesi.base + solunare + sole * pesi.albaTramonto + marea * pesi.cambioMarea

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
        val soglia = maxOf(massimo - 15, 25)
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
