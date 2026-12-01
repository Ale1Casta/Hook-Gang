package it.hookgang.shared.diario

import it.hookgang.shared.catalogo.Specie
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Dati inseriti nel modulo "Nuova cattura" (o "Modifica"). */
data class BozzaCattura(
    val id: Long = 0,
    val specieId: String? = null,
    val specieLibera: String? = null,
    val numero: Int = 1,
    val dataOra: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    val precisioneM: Float? = null,
    val luogo: String? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    val note: String? = null,
    val lunghezzaCm: Double? = null,
    val rilasciati: Boolean = false,
    val fotoPath: String? = null,
    val fotoCondivisa: Boolean = false,
    val posizioneCondivisa: Boolean = false,
)

sealed interface ErroreBozza {
    data object SpecieMancante : ErroreBozza
    data object NumeroNonValido : ErroreBozza
}

/** Messaggio da mostrare se il pesce misurato è sotto la misura minima di legge. */
fun avvisoSottoMisura(specie: Specie?, lunghezzaCm: Double?): String? {
    val minima = specie?.misuraMinimaCm ?: return null
    val misura = lunghezzaCm ?: return null
    if (misura <= 0 || misura >= minima) return null
    return "Sotto misura: per ${specie.nome.lowercase()} la minima è $minima cm. Va liberato subito."
}

/** Uscita senza catture: numero 0 e nessuna specie. */
val BozzaCattura.senzaCatture: Boolean get() = numero == 0

fun BozzaCattura.errore(): ErroreBozza? = when {
    numero < 0 -> ErroreBozza.NumeroNonValido
    senzaCatture -> null
    specieId == null && specieLibera.isNullOrBlank() -> ErroreBozza.SpecieMancante
    else -> null
}

@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class DiarioRepository(
    private val dao: CatturaDao,
    private val eliminazioni: EliminazioneDao? = null,
    private val adesso: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val nuovoUuid: () -> String = { Uuid.random().toString() },
) {
    fun catture(): Flow<List<Cattura>> = dao.tutte()

    fun cattura(id: Long): Flow<Cattura?> = dao.osserva(id)

    suspend fun leggi(id: Long): Cattura? = dao.leggi(id)

    fun cattureDiSpecie(specieId: String): Flow<List<Cattura>> = dao.perSpecie(specieId)

    fun riepilogoPerSpecie(): Flow<List<RiepilogoSpecie>> = dao.riepilogoPerSpecie()

    fun luoghiRecenti(quanti: Int = 6): Flow<List<String>> = dao.luoghiRecenti(quanti)

    /** Salva una cattura nuova o modificata e restituisce il suo id. */
    suspend fun salva(bozza: BozzaCattura): Long {
        require(bozza.errore() == null) { "Bozza non valida: ${bozza.errore()}" }
        val ora = adesso()
        val pulita = bozza.copy(
            specieLibera = if (bozza.specieId != null) null else bozza.specieLibera?.trim(),
            luogo = bozza.luogo.pulito(),
            tecnica = bozza.tecnica.pulito(),
            esca = bozza.esca.pulito(),
            note = bozza.note.pulito(),
        ).let {
            // Un'uscita senza catture non ha specie, misura né rilasci.
            if (it.senzaCatture) it.copy(specieId = null, specieLibera = null, lunghezzaCm = null, rilasciati = false) else it
        }
        val esistente = if (bozza.id != 0L) dao.leggi(bozza.id) else null
        return if (esistente == null) {
            dao.inserisci(pulita.inCattura(uuid = nuovoUuid(), creata = ora, modificata = ora))
        } else {
            dao.aggiorna(
                pulita.inCattura(uuid = esistente.uuid, creata = esistente.creata, modificata = ora)
                    .copy(inviata = esistente.inviata)
                    // Se cambiano posizione o ora, il meteo allegato non vale più: verrà riscaricato.
                    .copy(meteoJson = esistente.meteoJson.takeIf {
                        esistente.lat == pulita.lat && esistente.lon == pulita.lon && esistente.dataOra == pulita.dataOra
                    })
            )
            esistente.id
        }
    }

    suspend fun elimina(cattura: Cattura) {
        // Se era già arrivata al gruppo, la si cancella anche lì al prossimo invio.
        if (cattura.inviata != null) eliminazioni?.aggiungi(Eliminazione(cattura.uuid))
        dao.elimina(cattura)
    }

    /** Catture con posizione che aspettano ancora il meteo, dalla data indicata (millisecondi). */
    suspend fun senzaMeteo(da: Long): List<Cattura> = dao.senzaMeteo(da)

    suspend fun allegaMeteo(id: Long, meteoJson: String) = dao.allegaMeteo(id, meteoJson)

    /** true se le catture del documento "Diario di pesca" sono già state importate. */
    suspend fun diarioDocumentoImportato(): Boolean = dao.contaConNota("%$SEGNO_IMPORT%") > 0

    /**
     * Importa le catture del 24/11/2026 registrate nel documento "Diario di pesca".
     * @param dataOra il 24/11/2026 nel fuso del telefono (il documento non riporta l'ora).
     */
    suspend fun importaDiarioDocumento(dataOra: Long): Int {
        if (diarioDocumentoImportato()) return 0
        val ora = adesso()
        val catture = listOf(
            "spicara-maena" to 3,
            "pagellus-erythrinus" to 1,
            "lithognathus-mormyrus" to 1,
            "spondyliosoma-cantharus" to 1,
        ).map { (specie, numero) ->
            Cattura(
                uuid = nuovoUuid(),
                specieId = specie,
                specieLibera = null,
                numero = numero,
                dataOra = dataOra,
                note = SEGNO_IMPORT,
                creata = ora,
                modificata = ora,
            )
        }
        dao.inserisciTutte(catture)
        return catture.size
    }

    private fun BozzaCattura.inCattura(uuid: String, creata: Long, modificata: Long) = Cattura(
        id = id,
        uuid = uuid,
        specieId = specieId,
        specieLibera = specieLibera,
        numero = numero,
        dataOra = dataOra,
        lat = lat,
        lon = lon,
        precisioneM = precisioneM,
        luogo = luogo,
        tecnica = tecnica,
        esca = esca,
        note = note,
        lunghezzaCm = lunghezzaCm,
        rilasciati = rilasciati,
        fotoPath = fotoPath,
        fotoCondivisa = fotoCondivisa,
        posizioneCondivisa = posizioneCondivisa,
        creata = creata,
        modificata = modificata,
    )

    private fun String?.pulito(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        const val SEGNO_IMPORT = "Importata dal documento Diario di pesca"
    }
}

/** Bozza precompilata per modificare una cattura esistente. */
fun Cattura.inBozza() = BozzaCattura(
    id = id,
    specieId = specieId,
    specieLibera = specieLibera,
    numero = numero,
    dataOra = dataOra,
    lat = lat,
    lon = lon,
    precisioneM = precisioneM,
    luogo = luogo,
    tecnica = tecnica,
    esca = esca,
    note = note,
    lunghezzaCm = lunghezzaCm,
    rilasciati = rilasciati,
    fotoPath = fotoPath,
    fotoCondivisa = fotoCondivisa,
    posizioneCondivisa = posizioneCondivisa,
)
