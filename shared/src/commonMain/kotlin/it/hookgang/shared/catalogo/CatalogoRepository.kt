package it.hookgang.shared.catalogo

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

enum class OrigineCatalogo { NESSUNA, INCLUSO, CACHE, RETE }

sealed interface StatoAggiornamento {
    data object MaiControllato : StatoAggiornamento
    data object InCorso : StatoAggiornamento
    data object GiaAggiornato : StatoAggiornamento
    data class Aggiornato(val daVersione: Int?, val aVersione: Int) : StatoAggiornamento
    data class Errore(val messaggio: String) : StatoAggiornamento
}

data class StatoCatalogo(
    val catalogo: Catalogo? = null,
    val origine: OrigineCatalogo = OrigineCatalogo.NESSUNA,
    val aggiornamento: StatoAggiornamento = StatoAggiornamento.MaiControllato,
)

/**
 * Catalogo delle specie: legge la copia locale (cache o inclusa nell'app) e,
 * quando richiesto, controlla su GitHub se c'è una versione più nuova.
 *
 * @param urlBase indirizzo della cartella catalogo/ con la barra finale, per esempio
 *   "https://raw.githubusercontent.com/utente/repo/main/catalogo/".
 */
class CatalogoRepository(
    private val urlBase: String,
    private val archivio: CatalogoArchivio,
    private val http: HttpClient = HttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    private val _stato = MutableStateFlow(StatoCatalogo())
    val stato: StateFlow<StatoCatalogo> = _stato.asStateFlow()

    fun urlFoto(specie: Specie): String? = specie.foto?.let { urlBase + it }

    fun specie(id: String): Specie? = _stato.value.catalogo?.specie?.firstOrNull { it.id == id }

    /** Carica la copia locale: prima la cache, poi quella inclusa nell'app (la più recente delle due). */
    suspend fun caricaLocale() = mutex.withLock {
        if (_stato.value.catalogo != null) return@withLock
        val cache = archivio.leggiCache()?.let(::decodifica)
        val incluso = archivio.leggiIncluso()?.let(::decodifica)
        val (catalogo, origine) = when {
            cache != null && (incluso == null || cache.versione >= incluso.versione) ->
                cache to OrigineCatalogo.CACHE
            incluso != null -> incluso to OrigineCatalogo.INCLUSO
            else -> null to OrigineCatalogo.NESSUNA
        }
        _stato.update { it.copy(catalogo = catalogo, origine = origine) }
    }

    /**
     * Scarica versione.json e, solo se la versione è maggiore di quella locale,
     * scarica specie.json e lo salva in cache.
     */
    suspend fun aggiorna(): StatoAggiornamento {
        caricaLocale()
        return mutex.withLock {
            _stato.update { it.copy(aggiornamento = StatoAggiornamento.InCorso) }
            val esito = try {
                scaricaSeNuovo()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StatoAggiornamento.Errore(messaggioErrore(e))
            }
            _stato.update { it.copy(aggiornamento = esito) }
            esito
        }
    }

    private suspend fun scaricaSeNuovo(): StatoAggiornamento {
        val locale = _stato.value.catalogo?.versione
        val remota = json.decodeFromString<VersioneCatalogo>(scarica("versione.json")).versione
        if (locale != null && remota <= locale) return StatoAggiornamento.GiaAggiornato

        val testo = scarica("specie.json")
        val nuovo = decodifica(testo)
            ?: return StatoAggiornamento.Errore("Il file specie.json su GitHub non è valido")
        archivio.scriviCache(testo)
        _stato.update { it.copy(catalogo = nuovo, origine = OrigineCatalogo.RETE) }
        return StatoAggiornamento.Aggiornato(locale, nuovo.versione)
    }

    private suspend fun scarica(nome: String): String {
        val risposta = http.get(urlBase + nome)
        if (!risposta.status.isSuccess()) {
            throw RispostaNonValida(risposta.status.value)
        }
        return risposta.bodyAsText()
    }

    private fun decodifica(testo: String): Catalogo? =
        try {
            json.decodeFromString<Catalogo>(testo)
        } catch (e: Exception) {
            null
        }

    private fun messaggioErrore(e: Exception): String = when (e) {
        is RispostaNonValida ->
            if (e.codice == 404) "Catalogo non trovato su GitHub (404)" else "Errore dal server (${e.codice})"
        else -> "Nessuna connessione"
    }

    private class RispostaNonValida(val codice: Int) : Exception("HTTP $codice")
}
