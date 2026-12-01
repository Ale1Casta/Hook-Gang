package it.hookgang.shared.gruppo

import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import it.hookgang.shared.diario.Cattura
import it.hookgang.shared.diario.CatturaDao
import it.hookgang.shared.diario.EliminazioneDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Serializable
data class Gruppo(
    val id: String,
    val nome: String,
    @SerialName("codice_invito") val codiceInvito: String,
)

enum class Periodo(val chiave: String, val titolo: String) {
    Mese("mese", "Mese"),
    Anno("anno", "Anno"),
    Sempre("sempre", "Sempre"),
}

@Serializable
data class PostoClassifica(
    @SerialName("profilo_id") val profiloId: String,
    val nome: String,
    /** Pesci presi nel periodo, rilasciati compresi. */
    val totale: Int,
    /** Quante catture (registrazioni) nel periodo. */
    @SerialName("uscite") val catture: Int,
    @SerialName("ultima_cattura") val ultimaCattura: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    /** Link temporaneo alla foto profilo. */
    @kotlinx.serialization.Transient val urlAvatar: String? = null,
)

/** Una cattura di un compagno di gruppo, per la bacheca. */
data class CatturaGruppo(
    val id: String,
    val profiloId: String,
    val nome: String,
    val specieId: String?,
    val specieLibera: String?,
    val numero: Int,
    val rilasciati: Int,
    val lunghezzaCm: Double?,
    /** Millisecondi dal 1/1/1970. */
    val dataOra: Long,
    /** Link temporaneo alla foto, se condivisa. */
    val urlFoto: String?,
    /** Solo se l'autore ha condiviso la posizione. */
    val lat: Double? = null,
    val lon: Double? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    /** Meteo al momento della cattura, nello stesso formato del diario. */
    val meteoJson: String? = null,
    val urlAvatar: String? = null,
) {
    /** Foto o posizione condivise: le altre contano nelle statistiche ma non si mostrano nel calendario. */
    val condivisa: Boolean get() = urlFoto != null || lat != null

    /** Uscita senza catture: conta nei giorni di pesca, non nella classifica né nella bacheca. */
    val senzaCatture: Boolean get() = numero == 0
}

/** A che punto è l'utente: accesso, nome, gruppo. */
sealed interface StatoGruppo {
    data object Caricamento : StatoGruppo
    data object Ospite : StatoGruppo
    data class SenzaNome(val email: String?) : StatoGruppo
    data class SenzaGruppo(val nome: String) : StatoGruppo
    data class NelGruppo(
        val nome: String,
        val gruppo: Gruppo,
        val admin: Boolean,
        val avatarPath: String? = null,
        val urlAvatar: String? = null,
    ) : StatoGruppo
    /** Accesso fatto ma il server non risponde: si riprova più tardi. */
    data class NonRaggiungibile(val messaggio: String) : StatoGruppo
}

/**
 * Il gruppo di amici: profilo, gruppo con codice di invito, invio delle catture e classifica.
 *
 * Cosa arriva al server di ogni cattura: specie, numero, rilasciati, misura e data.
 * Con "Condividi posizione" anche coordinate, meteo, tecnica ed esca; con "Condividi foto" la foto.
 * Luogo e note non lasciano mai il telefono.
 */
@OptIn(ExperimentalTime::class)
class GruppoRepository(
    val server: Supabase,
    private val catture: CatturaDao,
    private val eliminazioni: EliminazioneDao,
    /** I byte della foto compressa salvata sul telefono, o null se il file non c'è più. */
    private val leggiFoto: suspend (String) -> ByteArray?,
) {
    private val json get() = server.json
    private val _stato = MutableStateFlow<StatoGruppo>(
        if (server.sessione.value == null) StatoGruppo.Ospite else StatoGruppo.Caricamento
    )
    val stato: StateFlow<StatoGruppo> = _stato.asStateFlow()

    private val invio = Mutex()

    private val gruppoAttuale get() = (stato.value as? StatoGruppo.NelGruppo)?.gruppo

    /** Rilegge profilo e gruppo dal server. */
    suspend fun aggiorna(): StatoGruppo {
        val sessione = server.sessione.value ?: return StatoGruppo.Ospite.also { _stato.value = it }
        val nuovo = try {
            val profilo = leggiLista("/rest/v1/profili?select=nome,avatar_path&id=eq.${sessione.utenteId}")
                .firstOrNull() as? JsonObject
            val nome = profilo?.testo("nome")
            val avatar = profilo?.testo("avatar_path")
            if (nome == null) {
                StatoGruppo.SenzaNome(sessione.email)
            } else {
                val membro = leggiLista(
                    "/rest/v1/membri_gruppo?select=ruolo,entrato,gruppi(id,nome,codice_invito)" +
                        "&profilo_id=eq.${sessione.utenteId}&order=entrato.desc&limit=1"
                ).firstOrNull() as? JsonObject
                val gruppo = membro?.get("gruppi")?.let { json.decodeFromJsonElement(Gruppo.serializer(), it) }
                if (gruppo == null) StatoGruppo.SenzaGruppo(nome)
                else StatoGruppo.NelGruppo(
                    nome, gruppo, admin = membro.testo("ruolo") == "admin",
                    avatarPath = avatar,
                    urlAvatar = avatar?.let { linkAvatarSicuri(listOf(it))[it] },
                )
            }
        } catch (e: ErroreServer) {
            if (server.sessione.value == null) StatoGruppo.Ospite else StatoGruppo.NonRaggiungibile(e.message.orEmpty())
        }
        _stato.value = nuovo
        return nuovo
    }

    suspend fun inviaCodice(email: String) = server.inviaCodice(email)

    suspend fun entra(email: String, codice: String): StatoGruppo {
        server.verificaCodice(email, codice)
        return aggiorna()
    }

    suspend fun esci() {
        server.esci()
        _stato.value = StatoGruppo.Ospite
    }

    suspend fun salvaNome(nome: String): StatoGruppo {
        val id = server.sessione.value?.utenteId ?: throw ErroreServer("Serve rifare l'accesso")
        val pulito = nome.trim().take(40)
        require(pulito.isNotEmpty())
        val r = server.chiama(HttpMethod.Post, "/rest/v1/profili?on_conflict=id") {
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            with(server) { corpo(buildJsonObject { put("id", id); put("nome", pulito) }) }
        }
        server.controlla(r)
        return aggiorna()
    }

    suspend fun creaGruppo(nome: String): StatoGruppo = rpcGruppo("crea_gruppo", "nome", nome.trim())

    suspend fun entraNelGruppo(codice: String): StatoGruppo = rpcGruppo("entra_nel_gruppo", "codice", codice.trim())

    private suspend fun rpcGruppo(funzione: String, parametro: String, valore: String): StatoGruppo {
        val r = server.chiama(HttpMethod.Post, "/rest/v1/rpc/$funzione") {
            with(server) { corpo(buildJsonObject { put(parametro, valore) }) }
        }
        server.controlla(r)
        // Gruppo nuovo: tutte le catture del diario vanno mandate lì.
        catture.reimpostaInvii()
        return aggiorna()
    }

    // ------------------------------------------------------------------ classifica e bacheca

    suspend fun classifica(periodo: Periodo): List<PostoClassifica> {
        val g = gruppoAttuale ?: return emptyList()
        val lista = leggiLista(
            "/rest/v1/classifica_gruppo?select=profilo_id,nome,totale,uscite,ultima_cattura,avatar_path" +
                "&gruppo_id=eq.${g.id}&periodo=eq.${periodo.chiave}&order=totale.desc,ultima_cattura.desc.nullslast,nome.asc"
        )
        val posti = json.decodeFromJsonElement(ListSerializer(PostoClassifica.serializer()), lista)
        val link = linkAvatarSicuri(posti.mapNotNull { it.avatarPath })
        return posti.map { it.copy(urlAvatar = it.avatarPath?.let(link::get)) }
    }

    /** Le ultime catture del gruppo, con i link alle foto condivise (validi un'ora). */
    suspend fun bacheca(quante: Int = 30): List<CatturaGruppo> {
        val g = gruppoAttuale ?: return emptyList()
        return leggiCatture("&gruppo_id=eq.${g.id}&numero=gt.0&order=data_ora.desc&limit=$quante")
    }

    /** Tutte le catture di un compagno nel gruppo, per il suo profilo. */
    suspend fun catturePersona(profiloId: String): List<CatturaGruppo> {
        val g = gruppoAttuale ?: return emptyList()
        return leggiCatture("&gruppo_id=eq.${g.id}&profilo_id=eq.$profiloId&order=data_ora.desc")
    }

    private suspend fun leggiCatture(filtro: String): List<CatturaGruppo> {
        val righe = leggiLista(
            "/rest/v1/catture?select=id,profilo_id,specie_id,specie_libera,numero,rilasciati,lunghezza_cm," +
                "data_ora,foto_path,lat,lon,tecnica,esca,meteo,profili(nome,avatar_path)$filtro"
        ).map { it as JsonObject }
        val percorsi = righe.mapNotNull { it.testo("foto_path") }
        val link = if (percorsi.isEmpty()) emptyMap() else linkFoto(percorsi)
        val avatar = linkAvatarSicuri(righe.mapNotNull { (it["profili"] as? JsonObject)?.testo("avatar_path") }.distinct())
        return righe.map { o ->
            CatturaGruppo(
                id = o.testo("id").orEmpty(),
                profiloId = o.testo("profilo_id").orEmpty(),
                nome = (o["profili"] as? JsonObject)?.testo("nome") ?: "?",
                specieId = o.testo("specie_id"),
                specieLibera = o.testo("specie_libera"),
                numero = o.testo("numero")?.toIntOrNull() ?: 1,
                rilasciati = o.testo("rilasciati")?.toIntOrNull() ?: 0,
                lunghezzaCm = o.testo("lunghezza_cm")?.toDoubleOrNull(),
                dataOra = o.testo("data_ora")?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() } ?: 0L,
                urlFoto = o.testo("foto_path")?.let { link[it] },
                lat = o.testo("lat")?.toDoubleOrNull(),
                lon = o.testo("lon")?.toDoubleOrNull(),
                tecnica = o.testo("tecnica"),
                esca = o.testo("esca"),
                meteoJson = (o["meteo"] as? JsonObject)?.toString(),
                urlAvatar = (o["profili"] as? JsonObject)?.testo("avatar_path")?.let(avatar::get),
            )
        }
    }

    // ------------------------------------------------------------------ foto profilo

    /** Carica la nuova foto profilo (JPEG quadrato) e toglie quella vecchia. */
    suspend fun cambiaAvatar(jpeg: ByteArray, adessoMs: Long): StatoGruppo {
        val id = server.sessione.value?.utenteId ?: throw ErroreServer("Serve rifare l'accesso")
        val vecchio = (stato.value as? StatoGruppo.NelGruppo)?.avatarPath
        // Un nome nuovo a ogni cambio: chi ha in memoria la foto vecchia vede subito quella nuova.
        val percorso = "$id/$adessoMs.jpg"
        val r = server.chiama(HttpMethod.Post, "/storage/v1/object/$BUCKET_AVATAR/$percorso") {
            header("x-upsert", "true")
            contentType(ContentType.Image.JPEG)
            setBody(jpeg)
        }
        server.controlla(r)
        val p = server.chiama(HttpMethod.Patch, "/rest/v1/profili?id=eq.$id") {
            header("Prefer", "return=minimal")
            with(server) { corpo(buildJsonObject { put("avatar_path", percorso) }) }
        }
        server.controlla(p)
        if (vecchio != null && vecchio != percorso) runCatching { eliminaFoto(listOf(vecchio), BUCKET_AVATAR) }
        return aggiorna()
    }

    /** Link alle foto profilo, tenuti in memoria per 50 minuti (valgono un'ora). */
    private val cacheAvatar = mutableMapOf<String, Pair<String, Long>>()

    private suspend fun linkAvatar(percorsi: List<String>): Map<String, String> {
        val ora = server.adessoSecondi()
        val mancanti = percorsi.filter { p -> cacheAvatar[p]?.let { it.second > ora } != true }
        if (mancanti.isNotEmpty()) {
            linkFoto(mancanti, BUCKET_AVATAR).forEach { (p, u) -> cacheAvatar[p] = u to ora + 3000 }
        }
        return percorsi.mapNotNull { p -> cacheAvatar[p]?.let { p to it.first } }.toMap()
    }

    /** Come [linkAvatar], ma senza foto profilo se il server non le dà (per esempio prima dell'SQL avatar). */
    private suspend fun linkAvatarSicuri(percorsi: List<String>): Map<String, String> =
        if (percorsi.isEmpty()) emptyMap()
        else try { linkAvatar(percorsi) } catch (e: ErroreServer) { emptyMap() }

    private suspend fun linkFoto(percorsi: List<String>, bucket: String = BUCKET): Map<String, String> {
        val r = server.chiama(HttpMethod.Post, "/storage/v1/object/sign/$bucket") {
            with(server) {
                corpo(buildJsonObject {
                    put("expiresIn", 3600)
                    putJsonArray("paths") { percorsi.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
                })
            }
        }
        val lista = json.decodeFromString(ListSerializer(LinkFirmato.serializer()), server.controlla(r))
        return lista.mapNotNull { l ->
            val p = l.path ?: return@mapNotNull null
            val u = l.signedUrl ?: return@mapNotNull null
            p to server.url + "/storage/v1" + (if (u.startsWith("/")) u else "/$u")
        }.toMap()
    }

    // ------------------------------------------------------------------ invio delle catture

    /**
     * Manda al gruppo le catture nuove o cambiate e cancella quelle tolte dal diario.
     * Restituisce quante catture ha mandato; 0 se non si è in un gruppo.
     */
    suspend fun sincronizza(): Int = invio.withLock {
        val sessione = server.sessione.value ?: return@withLock 0
        val gruppo = gruppoAttuale ?: return@withLock 0

        val tolte = eliminazioni.tutte().map { it.uuid }
        if (tolte.isNotEmpty()) {
            server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/catture?id=in.(${tolte.joinToString(",")})") {})
            eliminaFoto(tolte.map { percorsoFoto(gruppo, sessione.utenteId, it) })
            eliminazioni.togli(tolte)
        }

        val daMandare = catture.daInviare()
        if (daMandare.isEmpty()) return@withLock 0

        val fotoDaTogliere = mutableListOf<String>()
        val righe = daMandare.map { c ->
            val percorso = percorsoFoto(gruppo, sessione.utenteId, c.uuid)
            val conFoto = c.fotoCondivisa && c.fotoPath != null && caricaFoto(percorso, c.fotoPath)
            // Foto non più condivisa (o tolta): via anche dal server, se c'era.
            if (!conFoto && c.inviata != null) fotoDaTogliere += percorso
            rigaServer(c, sessione.utenteId, gruppo.id, if (conFoto) percorso else null)
        }
        val r = server.chiama(HttpMethod.Post, "/rest/v1/catture?on_conflict=id") {
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(JsonArray(righe).toString())
        }
        server.controlla(r)
        if (fotoDaTogliere.isNotEmpty()) runCatching { eliminaFoto(fotoDaTogliere) }
        daMandare.forEach { catture.segnaInviata(it.id, it.modificata) }
        daMandare.size
    }

    private suspend fun caricaFoto(percorso: String, locale: String): Boolean {
        val byte = leggiFoto(locale) ?: return false
        val r = server.chiama(HttpMethod.Post, "/storage/v1/object/$BUCKET/$percorso") {
            header("x-upsert", "true")
            header("cache-control", "3600")
            contentType(ContentType.Image.JPEG)
            setBody(byte)
        }
        server.controlla(r)
        return true
    }

    private suspend fun eliminaFoto(percorsi: List<String>, bucket: String = BUCKET) {
        server.chiama(HttpMethod.Delete, "/storage/v1/object/$bucket") {
            with(server) { corpo(buildJsonObject { putJsonArray("prefixes") { percorsi.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } } }) }
        }
    }

    private suspend fun leggiLista(percorso: String): JsonArray {
        val testo = server.controlla(server.chiama(HttpMethod.Get, percorso) {})
        return json.parseToJsonElement(testo) as? JsonArray ?: JsonArray(emptyList())
    }

    internal companion object {
        const val BUCKET = "foto"
        const val BUCKET_AVATAR = "avatar"

        fun percorsoFoto(gruppo: Gruppo, utente: String, cattura: String) = "${gruppo.id}/$utente/$cattura.jpg"

        /** La riga della tabella catture sul server: solo quello che si è scelto di condividere. */
        fun rigaServer(c: Cattura, utente: String, gruppo: String, fotoPath: String?): JsonObject {
            val posizione = c.posizioneCondivisa && c.lat != null && c.lon != null
            fun JsonElement?.oNull() = this ?: JsonNull
            return buildJsonObject {
                put("id", c.uuid)
                put("profilo_id", utente)
                put("gruppo_id", gruppo)
                put("specie_id", c.specieId)
                put("specie_libera", if (c.specieId == null && !c.senzaCatture) c.specieLibera ?: "?" else null)
                put("numero", c.numero.coerceIn(0, 999))
                put("rilasciati", if (c.rilasciati && !c.senzaCatture) c.numero.coerceIn(1, 999) else 0)
                put("lunghezza_cm", c.lunghezzaCm)
                put("data_ora", Instant.fromEpochMilliseconds(c.dataOra).toString())
                put("tecnica", if (posizione) c.tecnica else null)
                put("esca", if (posizione) c.esca else null)
                put("foto_path", fotoPath)
                put("foto_condivisa", fotoPath != null)
                put("lat", if (posizione) c.lat else null)
                put("lon", if (posizione) c.lon else null)
                put("posizione_condivisa", posizione)
                put("meteo", (if (posizione) c.meteoJson?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) }.getOrNull() } else null).oNull())
            }
        }

        fun JsonObject.testo(chiave: String): String? =
            (get(chiave) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    }
}
