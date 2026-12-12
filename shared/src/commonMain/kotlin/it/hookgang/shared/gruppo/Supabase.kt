package it.hookgang.shared.gruppo

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Accesso fatto: i "biglietti" per parlare con il server a nome dell'utente. */
@Serializable
data class Sessione(
    val accessToken: String,
    val refreshToken: String,
    /** Secondi dal 1/1/1970 in cui [accessToken] scade (dura un'ora). */
    val scade: Long,
    val utenteId: String,
    val email: String?,
)

/** Dove il telefono tiene la sessione tra un avvio e l'altro. */
interface ArchivioSessione {
    fun leggi(): String?
    fun scrivi(json: String?)
}

/** Errore con un messaggio già pronto da mostrare. */
/** [codice]: lo stato HTTP; [codiceServer]: il codice di PostgreSQL o PostgREST (es. 42703 = colonna che manca). */
class ErroreServer(messaggio: String, val codice: Int = 0, val codiceServer: String? = null) : Exception(messaggio) {
    /** Colonna o tabella che il server non ha ancora (uno script SQL non eseguito). */
    val mancaSulServer: Boolean get() = codiceServer in setOf("42703", "42P01", "PGRST200", "PGRST204", "PGRST205")
}

/**
 * Collegamento al progetto Supabase del gruppo, con le sole chiamate HTTP che servono:
 * accesso con codice via email (Auth), tabelle e funzioni (PostgREST), foto (Storage).
 *
 * [chiave] è la chiave "publishable": può stare nell'app, i dati li proteggono le regole RLS.
 */
@OptIn(ExperimentalTime::class)
class Supabase(
    url: String,
    private val chiave: String,
    private val archivio: ArchivioSessione,
    private val http: HttpClient = HttpClient(),
    internal val adessoSecondi: () -> Long = { Clock.System.now().epochSeconds },
) {
    val url = url.trimEnd('/')
    internal val json = Json { ignoreUnknownKeys = true }

    private val _sessione = MutableStateFlow(
        archivio.leggi()?.let { runCatching { json.decodeFromString<Sessione>(it) }.getOrNull() }
    )
    val sessione: StateFlow<Sessione?> = _sessione.asStateFlow()

    private val rinnovo = Mutex()

    // ------------------------------------------------------------------ accesso

    /** Manda all'indirizzo un codice per entrare; crea l'utente se è la prima volta. */
    suspend fun inviaCodice(email: String) {
        val r = chiama(HttpMethod.Post, "/auth/v1/otp", autenticata = false) {
            corpo(buildJsonObject {
                put("email", email.trim())
                put("create_user", true)
            })
        }
        controlla(r)
    }

    /** Verifica il codice ricevuto per email e salva la sessione. */
    suspend fun verificaCodice(email: String, codice: String) {
        val r = chiama(HttpMethod.Post, "/auth/v1/verify", autenticata = false) {
            corpo(buildJsonObject {
                put("type", "email")
                put("email", email.trim())
                put("token", codice.filter { it.isDigit() })
            })
        }
        salvaRisposta(controlla(r))
    }

    /** Esce: dimentica la sessione sul telefono (e prova a chiuderla anche sul server). */
    suspend fun esci() {
        runCatching { chiama(HttpMethod.Post, "/auth/v1/logout") {} }
        imposta(null)
    }

    private suspend fun rinnova(vecchia: Sessione): Sessione? = rinnovo.withLock {
        // Un'altra chiamata potrebbe averla già rinnovata nel frattempo.
        val attuale = _sessione.value
        if (attuale == null || attuale.accessToken != vecchia.accessToken) return@withLock attuale
        val r = chiama(HttpMethod.Post, "/auth/v1/token?grant_type=refresh_token", autenticata = false) {
            corpo(buildJsonObject { put("refresh_token", vecchia.refreshToken) })
        }
        if (r.status.isSuccess()) {
            salvaRisposta(r.bodyAsText())
        } else if (r.status.value in 400..499) {
            // Sessione revocata o scaduta del tutto: serve rifare l'accesso.
            imposta(null)
        } else {
            controlla(r)
        }
        _sessione.value
    }

    private fun salvaRisposta(testo: String) {
        val o = json.parseToJsonElement(testo).jsonObject
        fun s(chiave: String) = o[chiave]?.jsonPrimitive?.contentOrNull
        val utente = o["user"]?.jsonObject
        val durata = s("expires_in")?.toLongOrNull() ?: 3600
        imposta(
            Sessione(
                accessToken = s("access_token") ?: throw ErroreServer("Risposta del server non valida"),
                refreshToken = s("refresh_token") ?: throw ErroreServer("Risposta del server non valida"),
                scade = s("expires_at")?.toLongOrNull() ?: (adessoSecondi() + durata),
                utenteId = utente?.get("id")?.jsonPrimitive?.contentOrNull
                    ?: _sessione.value?.utenteId ?: throw ErroreServer("Risposta del server non valida"),
                email = utente?.get("email")?.jsonPrimitive?.contentOrNull ?: _sessione.value?.email,
            )
        )
    }

    private fun imposta(s: Sessione?) {
        _sessione.value = s
        archivio.scrivi(s?.let { json.encodeToString(Sessione.serializer(), it) })
    }

    // ------------------------------------------------------------------ chiamate

    /**
     * Chiamata al server. Se [autenticata], usa la sessione (rinnovandola se sta per scadere)
     * e, se il server la rifiuta, la rinnova e riprova una volta.
     */
    internal suspend fun chiama(
        metodo: HttpMethod,
        percorso: String,
        autenticata: Boolean = true,
        richiesta: HttpRequestBuilder.() -> Unit,
    ): HttpResponse {
        if (!autenticata) return invia(metodo, percorso, null, richiesta)
        var s = _sessione.value ?: throw ErroreServer("Serve rifare l'accesso", 401)
        if (s.scade - adessoSecondi() < 60) s = rinnova(s) ?: throw ErroreServer("Serve rifare l'accesso", 401)
        val r = invia(metodo, percorso, s.accessToken, richiesta)
        if (r.status != HttpStatusCode.Unauthorized) return r
        val nuova = rinnova(s) ?: throw ErroreServer("Serve rifare l'accesso", 401)
        return invia(metodo, percorso, nuova.accessToken, richiesta)
    }

    private suspend fun invia(
        metodo: HttpMethod,
        percorso: String,
        token: String?,
        richiesta: HttpRequestBuilder.() -> Unit,
    ): HttpResponse = try {
        http.request(url + percorso) {
            method = metodo
            header("apikey", chiave)
            if (token != null) header("Authorization", "Bearer $token")
            richiesta()
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: ErroreServer) {
        throw e
    } catch (e: Exception) {
        throw ErroreServer("Nessuna connessione al server")
    }

    internal fun HttpRequestBuilder.corpo(o: Any) {
        contentType(ContentType.Application.Json)
        setBody(o.toString())
    }

    /** Il testo della risposta se è andata bene; altrimenti un [ErroreServer] in italiano. */
    internal suspend fun controlla(r: HttpResponse): String {
        val testo = r.bodyAsText()
        if (r.status.isSuccess()) return testo
        val codice = runCatching { (json.parseToJsonElement(testo) as? JsonObject)?.get("code")?.jsonPrimitive?.contentOrNull }.getOrNull()
        throw ErroreServer(traduci(r.status.value, testo), r.status.value, codice)
    }

    internal fun traduci(stato: Int, testo: String): String {
        val o = runCatching { json.parseToJsonElement(testo) as? JsonObject }.getOrNull()
        val msg = listOf("msg", "message", "error_description", "error")
            .firstNotNullOfOrNull { o?.get(it)?.jsonPrimitive?.contentOrNull }
            .orEmpty()
        val codice = o?.get("error_code")?.jsonPrimitive?.contentOrNull.orEmpty()
        val secondi = Regex("after (\\d+) seconds?").find(msg)?.groupValues?.get(1)
        return when {
            secondi != null -> "Aspetta $secondi secondi prima di chiedere un altro codice"
            codice == "otp_expired" || "expired" in msg.lowercase() || "invalid" in msg.lowercase() && "token" in msg.lowercase() ->
                "Codice sbagliato o scaduto"
            codice == "over_email_send_rate_limit" || "rate limit" in msg.lowercase() || stato == 429 ->
                "Troppe richieste: riprova tra qualche minuto"
            codice == "email_address_invalid" || "email" in msg.lowercase() && "invalid" in msg.lowercase() ->
                "Indirizzo email non valido"
            "Error sending" in msg -> "Il server non riesce a spedire l'email: controlla la configurazione SMTP"
            o?.get("code")?.jsonPrimitive?.contentOrNull == "42501" ->
                "Il database non dà i permessi all'app: va rieseguito supabase/schema.sql"
            // Messaggi scritti da noi nelle funzioni SQL (raise exception): già in italiano.
            o?.get("code")?.jsonPrimitive?.contentOrNull == "P0001" && msg.isNotBlank() -> msg
            stato >= 500 -> "Il server non risponde, riprova più tardi"
            msg.isNotBlank() -> msg
            else -> "Errore del server ($stato)"
        }
    }
}

/** Risposta di Storage alla richiesta di link temporanei alle foto. */
@Serializable
internal data class LinkFirmato(
    val path: String? = null,
    @SerialName("signedURL") val signedUrl: String? = null,
    val error: String? = null,
)
