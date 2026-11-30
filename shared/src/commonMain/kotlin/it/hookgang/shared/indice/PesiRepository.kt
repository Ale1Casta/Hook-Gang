package it.hookgang.shared.indice

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import it.hookgang.shared.catalogo.CatalogoArchivio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * Pesi dell'indice: copia inclusa nell'app, cache e aggiornamento da config/indice.json su GitHub
 * (stesso meccanismo del catalogo, con il numero di versione).
 */
class PesiRepository(
    private val url: String,
    private val archivio: CatalogoArchivio,
    private val http: HttpClient = HttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _pesi = MutableStateFlow(PesiIndice())
    val pesi: StateFlow<PesiIndice> = _pesi.asStateFlow()
    private var caricati = false

    suspend fun caricaLocale() {
        if (caricati) return
        caricati = true
        val cache = archivio.leggiCache()?.let(::decodifica)
        val incluso = archivio.leggiIncluso()?.let(::decodifica)
        listOfNotNull(cache, incluso).maxByOrNull { it.versione }?.let { _pesi.value = it }
    }

    /** @return true se sono arrivati pesi nuovi. */
    suspend fun aggiorna(): Boolean {
        caricaLocale()
        return try {
            val risposta = http.get(url)
            if (!risposta.status.isSuccess()) return false
            val testo = risposta.bodyAsText()
            val nuovi = decodifica(testo) ?: return false
            if (nuovi.versione <= _pesi.value.versione) return false
            archivio.scriviCache(testo)
            _pesi.value = nuovi
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private fun decodifica(testo: String): PesiIndice? =
        runCatching { json.decodeFromString<PesiIndice>(testo) }.getOrNull()
}
