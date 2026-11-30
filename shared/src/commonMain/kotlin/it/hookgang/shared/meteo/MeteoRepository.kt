package it.hookgang.shared.meteo

import it.hookgang.shared.diario.DiarioRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/** Dove salvare l'ultima previsione scaricata, per vederla anche offline. */
interface MeteoArchivio {
    suspend fun leggi(): String?
    suspend fun scrivi(json: String)
}

data class EsitoMeteo(
    val previsione: PrevisioneMeteo?,
    /** true se la previsione è quella salvata e non si è riusciti ad aggiornarla. */
    val vecchia: Boolean = false,
    val errore: String? = null,
)

/** Condizioni al momento di una cattura, salvate nel campo meteoJson. Base per l'indice personale. */
@Serializable
data class MeteoCattura(
    val oraRiferimento: Long,
    val ventoKn: Double? = null,
    val raffiche: Double? = null,
    val direzioneVento: Int? = null,
    val pressione: Double? = null,
    /** Variazione di pressione nelle 3 ore precedenti, hPa. */
    val tendenzaPressione: Double? = null,
    val tempAria: Double? = null,
    val onde: Double? = null,
    val periodoOnde: Double? = null,
    val direzioneOnde: Int? = null,
    val tempAcqua: Double? = null,
    val livelloMare: Double? = null,
    val mareaCrescente: Boolean? = null,
    val prossimaMarea: EventoMarea? = null,
    /** Fase lunare 0–1 (0 nuova, 0,5 piena): calcolata dalla fase 5. */
    val faseLunare: Double? = null,
    val fonte: String = "Open-Meteo",
)

class MeteoRepository(
    private val client: OpenMeteoClient,
    private val archivio: MeteoArchivio,
    private val adesso: () -> Long,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val mutex = Mutex()
    private var ultima: PrevisioneMeteo? = null

    /**
     * Previsione per il punto indicato: se ce n'è una recente (30 minuti) per lo stesso punto
     * la riusa, altrimenti la scarica. Senza rete restituisce l'ultima salvata, se è dello stesso punto.
     */
    suspend fun previsione(lat: Double, lon: Double, forza: Boolean = false): EsitoMeteo = mutex.withLock {
        val salvata = ultima ?: archivio.leggi()?.let { runCatching { json.decodeFromString<PrevisioneMeteo>(it) }.getOrNull() }
        ultima = salvata
        val stessoPunto = salvata != null && vicino(salvata.lat, salvata.lon, lat, lon)
        if (!forza && stessoPunto && adesso() - salvata!!.scaricata < VALIDITA_MS) {
            return@withLock EsitoMeteo(salvata)
        }
        try {
            val nuova = client.scarica(lat, lon, giorniPassati = 1, giorniFuturi = 3, adessoMillis = adesso())
            ultima = nuova
            archivio.scrivi(json.encodeToString(nuova))
            EsitoMeteo(nuova)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EsitoMeteo(
                previsione = salvata.takeIf { stessoPunto },
                vecchia = stessoPunto,
                errore = "Meteo non aggiornato: controlla la connessione",
            )
        }
    }

    /**
     * Condizioni meteo-marine nel punto e nell'ora di una cattura (millisecondi).
     * Open-Meteo dà fino a 92 giorni nel passato; oltre restituisce null.
     */
    suspend fun condizioniPerCattura(lat: Double, lon: Double, dataOraMillis: Long): MeteoCattura? {
        val ora = adesso()
        val giorniFa = ceil((ora - dataOraMillis) / GIORNO_MS.toDouble()).toInt()
        if (giorniFa > 92 || dataOraMillis - ora > 15 * GIORNO_MS) return null
        val previsione = client.scarica(
            lat, lon,
            giorniPassati = (giorniFa + 1).coerceIn(1, 92),
            giorniFuturi = if (dataOraMillis > ora) ceil((dataOraMillis - ora) / GIORNO_MS.toDouble()).toInt() + 1 else 1,
            adessoMillis = ora,
        )
        return condizioni(previsione, dataOraMillis)
    }

    /**
     * Allega il meteo alle catture con posizione che non lo hanno ancora (ultimi 92 giorni).
     * Si richiama all'avvio e dopo ogni salvataggio: senza rete riprova la volta dopo.
     * @return quante catture sono state completate.
     */
    suspend fun allegaMancanti(diario: DiarioRepository): Int {
        var fatte = 0
        for (c in diario.senzaMeteo(adesso() - 92 * GIORNO_MS)) {
            val meteo = try {
                condizioniPerCattura(c.lat ?: continue, c.lon ?: continue, c.dataOra)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return fatte // niente rete: inutile provare le altre adesso
            } ?: continue
            diario.allegaMeteo(c.id, codifica(meteo))
            fatte++
        }
        return fatte
    }

    fun codifica(meteo: MeteoCattura): String = json.encodeToString(meteo)

    companion object {
        private val jsonLettura = Json { ignoreUnknownKeys = true }

        fun decodifica(testo: String?): MeteoCattura? =
            testo?.let { runCatching { jsonLettura.decodeFromString<MeteoCattura>(it) }.getOrNull() }

        private const val VALIDITA_MS = 30 * 60 * 1000L
        private const val GIORNO_MS = 24 * 3600 * 1000L

        /** Fotografia delle condizioni in un istante (millisecondi), dalla previsione oraria. */
        fun condizioni(p: PrevisioneMeteo, dataOraMillis: Long): MeteoCattura? {
            val tSec = (dataOraMillis / 1000.0).roundToLong()
            val o = p.oraVicina(tSec) ?: return null
            val marea = p.statoMarea(tSec)
            return MeteoCattura(
                oraRiferimento = o.t,
                ventoKn = o.ventoKn,
                raffiche = o.raffiche,
                direzioneVento = o.direzioneVento,
                pressione = o.pressione,
                tendenzaPressione = p.tendenzaPressione(tSec),
                tempAria = o.tempAria,
                onde = o.onde,
                periodoOnde = o.periodoOnde,
                direzioneOnde = o.direzioneOnde,
                tempAcqua = o.tempAcqua,
                livelloMare = o.livelloMare,
                mareaCrescente = marea?.crescente,
                prossimaMarea = marea?.prossima,
            )
        }

        /** Stesso punto se a meno di circa 1 km. */
        fun vicino(lat1: Double, lon1: Double, lat2: Double, lon2: Double) =
            abs(lat1 - lat2) < 0.01 && abs(lon1 - lon2) < 0.013
    }
}
