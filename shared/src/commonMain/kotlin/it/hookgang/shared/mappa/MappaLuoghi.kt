package it.hookgang.shared.mappa

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Che cosa rappresenta un punto sulla mappa del Catalogo (e il suo colore). */
enum class TipoPunto {
    /** Posizione condivisa con almeno un pesce: verde. */
    CATTURA,
    /** Posizione condivisa di un'uscita senza catture: grigio. */
    VUOTA,
    /** Una propria cattura (o uscita) con la posizione non condivisa: azzurro. */
    PRIVATA,
}

/** Una cattura o un'uscita con posizione, propria o di un compagno di gruppo. */
data class PuntoMappa(
    /** uuid della cattura. */
    val id: String,
    val lat: Double,
    val lon: Double,
    val tipo: TipoPunto,
    val mio: Boolean,
    val dataOra: Long,
    val numero: Int,
    /** Specie (o "Uscita senza catture"). */
    val titolo: String,
    /** Chi l'ha presa. */
    val persona: String,
    /** id nel diario del telefono, per le proprie. */
    val idLocale: Long? = null,
)

data class SpotMappa(val id: Long, val nome: String, val lat: Double, val lon: Double)

/**
 * Un posto sulla mappa: uno spot con le catture fatte lì, oppure catture vicine tra loro.
 * Diventa un solo segnaposto, con il numero delle catture.
 */
data class Luogo(val lat: Double, val lon: Double, val spot: SpotMappa?, val punti: List<PuntoMappa>) {
    /** Il tipo più importante tra i punti: con catture, poi senza, poi private. Null per uno spot vuoto. */
    val tipo: TipoPunto? get() = punti.minOfOrNull { it.tipo.ordinal }?.let { TipoPunto.entries[it] }
    val chiave: String get() = spot?.let { "s${it.id}" } ?: "p${punti.first().id}"
}

/** Filtri della tendina: quali tipi mostrare, solo i propri, da quando. */
data class FiltriMappa(
    val conCatture: Boolean = true,
    val senzaCatture: Boolean = true,
    val private: Boolean = true,
    val spot: Boolean = true,
    /** Le pubbliche solo se proprie. */
    val soloMie: Boolean = false,
    val periodo: PeriodoMappa = PeriodoMappa.SEMPRE,
)

enum class PeriodoMappa(val titolo: String) { SEMPRE("Sempre"), ANNO("Quest'anno"), MESE("Questo mese") }

object MappaLuoghi {
    /** Catture entro questa distanza da uno spot (o tra loro) sono lo stesso posto. */
    const val RAGGIO_M = 50.0

    /** Distanza in metri tra due punti (formula dell'emisenoverso). */
    fun distanzaM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val f1 = lat1 * PI / 180
        val f2 = lat2 * PI / 180
        val df = (lat2 - lat1) * PI / 180
        val dl = (lon2 - lon1) * PI / 180
        val a = sin(df / 2) * sin(df / 2) + cos(f1) * cos(f2) * sin(dl / 2) * sin(dl / 2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /**
     * I punti che passano i filtri.
     * @param da inizio del periodo scelto in millisecondi (null = sempre)
     */
    fun filtra(punti: List<PuntoMappa>, filtri: FiltriMappa, da: Long?): List<PuntoMappa> = punti.filter { p ->
        val tipoOk = when (p.tipo) {
            TipoPunto.CATTURA -> filtri.conCatture
            TipoPunto.VUOTA -> filtri.senzaCatture
            TipoPunto.PRIVATA -> filtri.private
        }
        val chiOk = p.tipo == TipoPunto.PRIVATA || !filtri.soloMie || p.mio
        tipoOk && chiOk && (da == null || p.dataOra >= da)
    }

    /**
     * Raggruppa i punti per posto: ognuno va allo spot più vicino entro [raggio]; gli altri si uniscono
     * al primo gruppo entro [raggio] (dal più recente). Gli spot senza catture restano come posti vuoti.
     */
    fun raggruppa(punti: List<PuntoMappa>, spot: List<SpotMappa>, raggio: Double = RAGGIO_M): List<Luogo> {
        val perSpot = spot.associate { it.id to mutableListOf<PuntoMappa>() }
        val liberi = mutableListOf<Pair<PuntoMappa, MutableList<PuntoMappa>>>()
        for (p in punti.sortedByDescending { it.dataOra }) {
            val vicino = spot
                .map { it to distanzaM(p.lat, p.lon, it.lat, it.lon) }
                .filter { it.second <= raggio }
                .minByOrNull { it.second }?.first
            if (vicino != null) {
                perSpot.getValue(vicino.id) += p
                continue
            }
            val gruppo = liberi.firstOrNull { (centro, _) -> distanzaM(p.lat, p.lon, centro.lat, centro.lon) <= raggio }
            if (gruppo != null) gruppo.second += p else liberi += p to mutableListOf(p)
        }
        return spot.map { Luogo(it.lat, it.lon, it, perSpot.getValue(it.id)) } +
            liberi.map { (centro, l) -> Luogo(centro.lat, centro.lon, null, l) }
    }
}
