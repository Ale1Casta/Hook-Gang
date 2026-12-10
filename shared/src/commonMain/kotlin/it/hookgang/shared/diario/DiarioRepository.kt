package it.hookgang.shared.diario

import it.hookgang.shared.catalogo.specieDaSchedare
import it.hookgang.shared.catalogo.SPECIE_SCONOSCIUTA
import it.hookgang.shared.catalogo.Catalogo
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
    val pesoKg: Double? = null,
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

/** Messaggio da mostrare se la specie è protetta e non è segnata come rilasciata. */
fun avvisoProtetta(specie: Specie?, rilasciati: Boolean): String? {
    if (specie?.protetta != true || rilasciati) return null
    return "${specie.nome} è una specie protetta: non si può tenere, va liberata subito. Segna la cattura come rilasciata."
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
            when {
                // Un'uscita senza catture non ha specie, misura né rilasci.
                it.senzaCatture -> it.copy(specieId = null, specieLibera = null, lunghezzaCm = null, pesoKg = null, rilasciati = false)
                // "Non so la specie": la foto la vede il gruppo, serve a riconoscerla.
                it.specieId == null && it.specieLibera == SPECIE_SCONOSCIUTA -> it.copy(fotoCondivisa = it.fotoPath != null)
                else -> it
            }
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

    /**
     * Collega alle schede del catalogo le catture "da schedare" che ora ci sono (per nome, nome
     * alternativo o perché riconosciute dalla foto). Restituisce quante ne ha collegate.
     */
    suspend fun ricollega(catalogo: Catalogo): Int {
        var n = 0
        for (c in dao.daSchedare()) {
            val s = catalogo.specieDaSchedare(c.uuid, c.specieLibera) ?: continue
            dao.aggiorna(c.copy(specieId = s.id, specieLibera = null, modificata = adesso()))
            n++
        }
        return n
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
        pesoKg = pesoKg,
        rilasciati = rilasciati,
        fotoPath = fotoPath,
        fotoCondivisa = fotoCondivisa,
        posizioneCondivisa = posizioneCondivisa,
        creata = creata,
        modificata = modificata,
    )

    private fun String?.pulito(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        /** Nota delle catture importate dal vecchio documento "Diario di pesca" (le versioni fino alla 0.14). */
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
    pesoKg = pesoKg,
    rilasciati = rilasciati,
    fotoPath = fotoPath,
    fotoCondivisa = fotoCondivisa,
    posizioneCondivisa = posizioneCondivisa,
)
