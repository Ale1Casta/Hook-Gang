package it.hookgang.shared.gruppo

import it.hookgang.shared.catalogo.specieDaSchedare
import it.hookgang.shared.catalogo.Catalogo
import it.hookgang.shared.catalogo.DaSchedare
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import it.hookgang.shared.diario.Cattura
import it.hookgang.shared.diario.CatturaDao
import it.hookgang.shared.diario.EliminazioneDao
import it.hookgang.shared.diario.Spot
import it.hookgang.shared.diario.SpotDao
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

/** Un'uscita di "Sono a pesca" come sta sul server ([fine] null finché è in corso). */
data class UscitaServer(
    val id: String,
    val inizio: Long,
    val fine: Long?,
    val luogo: String?,
    val lat: Double?,
    val lon: Double?,
    val tecnica: String?,
    val esca: String?,
    val modificata: Long,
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
    /** Peso in kg (di tutti i pesci della cattura), se inserito. */
    val pesoKg: Double? = null,
    /** Millisecondi dal 1/1/1970. */
    val dataOra: Long,
    /** Quando è stata registrata (per le frecce della classifica). */
    val creata: Long = dataOra,
    /** Percorso della foto sul server, se condivisa; il link si chiede con [GruppoRepository.linkFoto]. */
    val fotoPath: String? = null,
    /** Solo se l'autore ha condiviso la posizione. */
    val lat: Double? = null,
    val lon: Double? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    /** Meteo al momento della cattura, nello stesso formato del diario. */
    val meteoJson: String? = null,
    val urlAvatar: String? = null,
    /** Quando è arrivata al server la prima volta (pallino blu delle catture nuove); senza novita.sql = creata. */
    val arrivata: Long = creata,
    /** Ultima modifica sul server (novita.sql): se cambia, cambia anche il link della foto. */
    val aggiornata: Long = 0,
) {
    /** Foto o posizione condivise: le altre contano nelle statistiche ma non si mostrano nel calendario. */
    val condivisa: Boolean get() = fotoPath != null || lat != null

    /** Uscita senza catture: conta nei giorni di pesca, non nella classifica né nella bacheca. */
    val senzaCatture: Boolean get() = numero == 0
}

/**
 * Una cattura del gruppo come si salva nella copia sul telefono ([CopiaGruppo]): senza nome e foto
 * profilo dell'autore, che si aggiungono leggendo.
 */
@Serializable
data class CatturaDelGruppo(
    val id: String,
    val profiloId: String,
    val specieId: String? = null,
    val specieLibera: String? = null,
    val numero: Int = 1,
    val rilasciati: Int = 0,
    val lunghezzaCm: Double? = null,
    val pesoKg: Double? = null,
    val dataOra: Long = 0,
    val creata: Long = 0,
    val arrivata: Long = 0,
    val aggiornata: Long = 0,
    val fotoPath: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    val meteoJson: String? = null,
) {
    fun conAutore(nome: String, urlAvatar: String?) = CatturaGruppo(
        id = id, profiloId = profiloId, nome = nome, specieId = specieId, specieLibera = specieLibera,
        numero = numero, rilasciati = rilasciati, lunghezzaCm = lunghezzaCm, pesoKg = pesoKg, dataOra = dataOra,
        creata = creata, fotoPath = fotoPath, lat = lat, lon = lon, tecnica = tecnica, esca = esca,
        meteoJson = meteoJson, urlAvatar = urlAvatar, arrivata = arrivata, aggiornata = aggiornata,
    )
}

/** Nome e foto profilo di un autore, nella copia. */
@Serializable
data class ProfiloCopia(val nome: String, val avatarPath: String? = null)

/** Una riga della tabella "cancellate" (novita.sql). */
data class Cancellata(val tabella: String, val chiave: String, val catturaId: String, val quando: Long)

data class RigaReazione(val catturaId: String, val profiloId: String, val emoji: String, val creata: Long, val mia: Boolean)

data class RigaCommento(val id: String, val catturaId: String, val profiloId: String, val creato: Long, val mia: Boolean)

/** Le reazioni veloci possibili (le stesse ammesse dal server). */
val REAZIONI = listOf("🔥", "👏", "😍", "😂", "😮", "🎣")

data class MetaCommento(val profiloId: String, val creato: Long)

/** Chi ha messo una reazione e quando (cambiandola la data si aggiorna, reazioni_nuove.sql). */
data class MetaReazione(val profiloId: String, val creata: Long)

/**
 * Per ogni cattura: le reazioni (chi → emoji, e quando) e i commenti (solo chi e quando).
 * [mie] sono le proprie catture tra queste.
 */
data class Interazioni(
    val reazioni: Map<String, Map<String, String>> = emptyMap(),
    val commenti: Map<String, List<MetaCommento>> = emptyMap(),
    val quandoReazioni: Map<String, List<MetaReazione>> = emptyMap(),
    val mie: Set<String> = emptySet(),
)

data class Commento(
    val id: String,
    val profiloId: String,
    val nome: String,
    val urlAvatar: String?,
    val avatarPath: String?,
    val testo: String,
    val creato: Long,
)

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
 * Il gruppo di amici: profilo, gruppo con codice di invito, copia di sicurezza del diario e classifica.
 *
 * Sul server finisce tutto il diario (anche luogo, note, coordinate e foto non condivise) e gli spot,
 * così si recupera cambiando telefono. Gli altri del gruppo leggono le catture dalla vista
 * "catture_visibili", che mostra sempre tecnica ed esca, coordinate e meteo solo con "Condividi posizione",
 * la foto solo con "Condividi foto", e mai luogo e note.
 */
@OptIn(ExperimentalTime::class)
class GruppoRepository(
    val server: Supabase,
    private val catture: CatturaDao,
    private val eliminazioni: EliminazioneDao,
    /** I byte della foto compressa salvata sul telefono, o null se il file non c'è più. */
    private val leggiFoto: suspend (String) -> ByteArray?,
    private val spot: SpotDao? = null,
    /** Salva sul telefono una foto scaricata dal server e restituisce il percorso del file. */
    private val salvaFoto: suspend (ByteArray) -> String? = { null },
    /** Cancella dal telefono una foto che non serve più. */
    private val eliminaFotoLocale: (String) -> Unit = {},
) {
    private val json get() = server.json
    private val _stato = MutableStateFlow<StatoGruppo>(
        if (server.sessione.value == null) StatoGruppo.Ospite else StatoGruppo.Caricamento
    )
    val stato: StateFlow<StatoGruppo> = _stato.asStateFlow()

    private val invio = Mutex()

    private val _invii = MutableStateFlow(0)
    /** Cresce ogni volta che il server riceve catture nuove, cambiate o cancellate: classifica e bacheca si ricaricano. */
    val invii: StateFlow<Int> = _invii.asStateFlow()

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

    // ------------------------------------------------------------------ reazioni e commenti (supabase/commenti.sql)

    /** Le reazioni di una cattura: chi → emoji. */
    suspend fun reazioniDi(catturaId: String): Map<String, String> =
        leggiLista("/rest/v1/reazioni?select=profilo_id,emoji&cattura_id=eq.$catturaId").map { it as JsonObject }
            .associate { it.testo("profilo_id").orEmpty() to it.testo("emoji").orEmpty() }

    suspend fun commentiDi(catturaId: String): List<Commento> {
        val righe = leggiLista("/rest/v1/commenti?select=id,profilo_id,testo,creato&cattura_id=eq.$catturaId&order=creato.asc")
            .map { it as JsonObject }
        val ids = righe.mapNotNull { it.testo("profilo_id") }.distinct()
        val profili = if (ids.isEmpty()) emptyMap() else leggiLista(
            "/rest/v1/profili?select=id,nome,avatar_path&id=in.(${ids.joinToString(",")})"
        ).map { it as JsonObject }.associateBy { it.testo("id") }
        val avatar = linkAvatarSicuri(profili.values.mapNotNull { it.testo("avatar_path") }.distinct())
        return righe.map { o ->
            val p = profili[o.testo("profilo_id")]
            Commento(
                id = o.testo("id").orEmpty(),
                profiloId = o.testo("profilo_id").orEmpty(),
                nome = p?.testo("nome") ?: "?",
                urlAvatar = p?.testo("avatar_path")?.let(avatar::get),
                avatarPath = p?.testo("avatar_path"),
                testo = o.testo("testo").orEmpty(),
                creato = o.istante("creato") ?: 0L,
            )
        }
    }

    suspend fun scriviCommento(catturaId: String, testo: String) {
        val r = server.chiama(HttpMethod.Post, "/rest/v1/commenti") {
            header("Prefer", "return=minimal")
            with(server) { corpo(buildJsonObject { put("cattura_id", catturaId); put("testo", testo.trim().take(500)) }) }
        }
        server.controlla(r)
    }

    suspend fun eliminaCommento(id: String) {
        server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/commenti?id=eq.$id") {})
    }

    /** Mette la reazione (una a testa: sostituisce quella di prima) o la toglie con null. */
    suspend fun reagisci(catturaId: String, emoji: String?) {
        val io = server.sessione.value?.utenteId ?: throw ErroreServer("Serve rifare l'accesso")
        val r = if (emoji != null) {
            server.chiama(HttpMethod.Post, "/rest/v1/reazioni?on_conflict=cattura_id,profilo_id") {
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                with(server) { corpo(buildJsonObject { put("cattura_id", catturaId); put("profilo_id", io); put("emoji", emoji) }) }
            }
        } else {
            server.chiama(HttpMethod.Delete, "/rest/v1/reazioni?cattura_id=eq.$catturaId&profilo_id=eq.$io") {}
        }
        server.controlla(r)
    }

    /** Le proprie uscite di "Sono a pesca" (tabella uscite, solo proprie), più recenti per prime. */
    suspend fun uscite(): List<UscitaServer> =
        leggiLista("/rest/v1/uscite?select=*&order=inizio.desc&limit=1000").mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            UscitaServer(
                id = o.testo("id") ?: return@mapNotNull null,
                inizio = o.istante("inizio") ?: return@mapNotNull null,
                fine = o.istante("fine"),
                luogo = o.testo("luogo"),
                lat = o.testo("lat")?.toDoubleOrNull(),
                lon = o.testo("lon")?.toDoubleOrNull(),
                tecnica = o.testo("tecnica"),
                esca = o.testo("esca"),
                modificata = o.istante("modificata") ?: 0L,
            )
        }

    /** Manda (nuove o modificate) le uscite: vince la versione con "modificata" più recente. */
    suspend fun inviaUscite(uscite: List<UscitaServer>) {
        if (uscite.isEmpty()) return
        val io = server.sessione.value?.utenteId ?: throw ErroreServer("Serve rifare l'accesso")
        val r = server.chiama(HttpMethod.Post, "/rest/v1/uscite?on_conflict=id") {
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(JsonArray(uscite.map { u ->
                buildJsonObject {
                    put("id", u.id)
                    put("profilo_id", io)
                    put("inizio", iso(u.inizio))
                    put("fine", u.fine?.let(::iso))
                    put("luogo", u.luogo?.ifBlank { null })
                    put("lat", u.lat)
                    put("lon", u.lon)
                    put("tecnica", u.tecnica?.ifBlank { null })
                    put("esca", u.esca?.ifBlank { null })
                    put("modificata", iso(u.modificata))
                }
            }).toString())
        }
        server.controlla(r)
    }

    /** true se questo account cura il catalogo (tabella curatori_catalogo): vede le specie da schedare. */
    suspend fun curoIlCatalogo(): Boolean =
        runCatching { leggiLista("/rest/v1/curatori_catalogo?select=profilo_id").isNotEmpty() }.getOrDefault(false)

    /**
     * Le catture del gruppo (dalla copia, [CopiaGruppo]) con una specie non ancora in catalogo, per
     * l'elenco "da schedare", con i link alle foto.
     */
    suspend fun daSchedare(catture: List<CatturaGruppo>): List<DaSchedare.Cattura> {
        val l = catture.filter { it.specieId == null && it.numero > 0 }.sortedByDescending { it.dataOra }
        val link = l.mapNotNull { it.fotoPath }.takeIf { it.isNotEmpty() }?.let { linkFoto(it) }.orEmpty()
        return l.map { DaSchedare.Cattura(it.id, it.specieLibera, it.nome, it.numero, it.dataOra, it.fotoPath?.let(link::get)) }
    }

    /**
     * Collega alle schede del catalogo le catture "da schedare" del gruppo che il catalogo ora riconosce
     * (funzione collega_da_schedare, solo per chi cura il catalogo). Restituisce gli uuid collegati;
     * se il server rifiuta (script non eseguito, non curatore) nessuno.
     */
    suspend fun collegaDaSchedare(catalogo: Catalogo, catture: List<DaSchedare.Cattura>): Set<String> {
        val coppie = catture.mapNotNull { c -> catalogo.specieDaSchedare(c.uuid, c.nome)?.let { c.uuid to it.id } }
        if (coppie.isEmpty()) return emptySet()
        return runCatching {
            val r = server.chiama(HttpMethod.Post, "/rest/v1/rpc/collega_da_schedare") {
                with(server) {
                    corpo(buildJsonObject {
                        putJsonArray("collegamenti") {
                            coppie.forEach { (id, specie) -> add(buildJsonObject { put("id", id); put("specie_id", specie) }) }
                        }
                    })
                }
            }
            // Il server dice quante ne ha cambiate: solo allora si avvisano classifica e liste (niente giri a vuoto).
            val n = server.controlla(r).trim().toIntOrNull() ?: 0
            if (n > 0) _invii.value++
            if (n > 0) coppie.map { it.first }.toSet() else emptySet()
        }.getOrDefault(emptySet())
    }

    // ------------------------------------------------------------------ letture per le copie (novita.sql)

    /**
     * Le catture del gruppo dalla vista "catture_visibili" (anche le proprie si vedono come le vedono gli
     * altri: coordinate e meteo solo se condivisi, la foto solo se condivisa). Con [dal] solo quelle
     * cambiate da allora; con [conNovita] false senza le colonne di novita.sql.
     */
    suspend fun righeCatture(gruppoId: String, dal: Long?, conNovita: Boolean): List<CatturaDelGruppo> {
        val colonne = "id,profilo_id,specie_id,specie_libera,numero,rilasciati,lunghezza_cm,peso_kg,data_ora,creata," +
            "foto_path,foto_condivisa,lat,lon,posizione_condivisa,tecnica,esca,meteo" + if (conNovita) ",arrivata,aggiornata" else ""
        val filtro = dal?.let { "&aggiornata=gte.${iso(it)}" }.orEmpty()
        return leggiPagine("/rest/v1/catture_visibili?select=$colonne&gruppo_id=eq.$gruppoId$filtro&order=id.asc").mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val posizione = o.vero("posizione_condivisa")
            val creata = o.istante("creata") ?: o.istante("data_ora") ?: 0L
            CatturaDelGruppo(
                id = o.testo("id") ?: return@mapNotNull null,
                profiloId = o.testo("profilo_id").orEmpty(),
                specieId = o.testo("specie_id"),
                specieLibera = o.testo("specie_libera"),
                numero = o.testo("numero")?.toIntOrNull() ?: 1,
                rilasciati = o.testo("rilasciati")?.toIntOrNull() ?: 0,
                lunghezzaCm = o.testo("lunghezza_cm")?.toDoubleOrNull(),
                pesoKg = o.testo("peso_kg")?.toDoubleOrNull(),
                dataOra = o.istante("data_ora") ?: 0L,
                creata = creata,
                arrivata = o.istante("arrivata") ?: creata,
                aggiornata = o.istante("aggiornata") ?: 0L,
                fotoPath = if (o.vero("foto_condivisa")) o.testo("foto_path") else null,
                lat = if (posizione) o.testo("lat")?.toDoubleOrNull() else null,
                lon = if (posizione) o.testo("lon")?.toDoubleOrNull() else null,
                tecnica = o.testo("tecnica"),
                esca = o.testo("esca"),
                meteoJson = if (posizione) (o["meteo"] as? JsonObject)?.toString() else null,
            )
        }
    }

    /** Cosa è stato cancellato nel gruppo da [dal] in poi (tabella "cancellate", novita.sql). */
    suspend fun cancellate(gruppoId: String, dal: Long?, soloCatture: Boolean): List<Cancellata> {
        val filtro = (if (soloCatture) "&tabella=eq.catture" else "") + dal?.let { "&quando=gte.${iso(it)}" }.orEmpty()
        return leggiPagine("/rest/v1/cancellate?select=tabella,chiave,cattura_id,quando&gruppo_id=eq.$gruppoId$filtro&order=quando.asc")
            .mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                Cancellata(
                    tabella = o.testo("tabella") ?: return@mapNotNull null,
                    chiave = o.testo("chiave") ?: return@mapNotNull null,
                    catturaId = o.testo("cattura_id").orEmpty(),
                    quando = o.istante("quando") ?: 0L,
                )
            }
    }

    /**
     * Reazioni e commenti visibili (il server filtra da solo per gruppo), da [dal] in poi.
     * "catture(profilo_id)" arriva solo per le proprie catture: così si sa quali sono le proprie.
     */
    suspend fun reazioniDal(dal: Long?): List<RigaReazione> =
        leggiPagine(
            "/rest/v1/reazioni?select=cattura_id,profilo_id,emoji,creata,catture(profilo_id)" +
                dal?.let { "&creata=gte.${iso(it)}" }.orEmpty() + "&order=cattura_id.asc,profilo_id.asc"
        ).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            RigaReazione(
                catturaId = o.testo("cattura_id") ?: return@mapNotNull null,
                profiloId = o.testo("profilo_id") ?: return@mapNotNull null,
                emoji = o.testo("emoji").orEmpty(),
                creata = o.istante("creata") ?: 0L,
                mia = o["catture"] is JsonObject,
            )
        }

    suspend fun commentiDal(dal: Long?): List<RigaCommento> =
        leggiPagine(
            "/rest/v1/commenti?select=id,cattura_id,profilo_id,creato,catture(profilo_id)" +
                dal?.let { "&creato=gte.${iso(it)}" }.orEmpty() + "&order=id.asc"
        ).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            RigaCommento(
                id = o.testo("id") ?: return@mapNotNull null,
                catturaId = o.testo("cattura_id") ?: return@mapNotNull null,
                profiloId = o.testo("profilo_id") ?: return@mapNotNull null,
                creato = o.istante("creato") ?: 0L,
                mia = o["catture"] is JsonObject,
            )
        }

    /** Nome e percorso della foto profilo delle persone indicate. */
    suspend fun profili(ids: List<String>): Map<String, ProfiloCopia> {
        if (ids.isEmpty()) return emptyMap()
        return leggiLista("/rest/v1/profili?select=id,nome,avatar_path&id=in.(${ids.joinToString(",")})")
            .mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                (o.testo("id") ?: return@mapNotNull null) to ProfiloCopia(o.testo("nome") ?: "?", o.testo("avatar_path"))
            }.toMap()
    }

    /** Link alle foto profilo (tenuti 50 minuti); senza quelli che il server non dà. */
    suspend fun linkAvatarDi(percorsi: List<String>): Map<String, String> = linkAvatarSicuri(percorsi)

    // ------------------------------------------------------------------ foto delle catture

    /**
     * Link alle foto delle catture del gruppo: si chiedono solo per le foto che si mostrano, tutte
     * insieme (chi arriva per primo aspetta un attimo e firma anche per gli altri) e si tengono
     * 50 minuti. Se la cattura cambia ([CatturaGruppo.aggiornata]) il link si richiede.
     */
    private val cacheFoto = mutableMapOf<String, Pair<String, Long>>()
    private val fotoInAttesa = mutableMapOf<String, Pair<String, CompletableDeferred<String?>>>()
    private var giroFoto = false
    private val bloccoFoto = Mutex()

    private fun chiaveFoto(c: CatturaGruppo) = "${c.fotoPath}#${c.aggiornata}"

    /** Il link già pronto, se c'è. */
    fun linkInMemoria(c: CatturaGruppo): String? {
        c.fotoPath ?: return null
        return cacheFoto[chiaveFoto(c)]?.takeIf { it.second > server.adessoSecondi() }?.first
    }

    suspend fun linkFoto(c: CatturaGruppo): String? {
        val percorso = c.fotoPath ?: return null
        linkInMemoria(c)?.let { return it }
        val k = chiaveFoto(c)
        val (attesa, primo) = bloccoFoto.withLock {
            val d = fotoInAttesa.getOrPut(k) { percorso to CompletableDeferred() }.second
            val primo = !giroFoto
            giroFoto = true
            d to primo
        }
        if (primo) withContext(NonCancellable) {
            delay(40)
            val richieste = bloccoFoto.withLock { fotoInAttesa.toMap().also { fotoInAttesa.clear(); giroFoto = false } }
            val link = runCatching { linkFoto(richieste.values.map { it.first }.distinct()) }.getOrDefault(emptyMap())
            val scade = server.adessoSecondi() + 3000
            richieste.forEach { (chiave, r) ->
                val url = link[r.first]
                if (url != null) cacheFoto[chiave] = url to scade
                r.second.complete(url)
            }
        }
        return attesa.await()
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

    // ------------------------------------------------------------------ copia di sicurezza

    /**
     * Allinea il diario del telefono con il server, nei due sensi:
     * 1. cancella sul server quello che si è cancellato qui;
     * 2. scarica le catture e gli spot nuovi o cambiati altrove (per esempio dalla web app) e toglie
     *    quelli cancellati altrove; dopo una reinstallazione rimette così tutto il diario, foto comprese;
     * 3. manda quello che è nuovo o cambiato qui, foto comprese.
     * Se una cattura è cambiata sia qui che altrove, vince quella del telefono.
     * Restituisce quante catture ha mandato; 0 se non si è in un gruppo.
     */
    suspend fun sincronizza(): Int = invio.withLock {
        val sessione = server.sessione.value ?: return@withLock 0
        val gruppo = gruppoAttuale ?: return@withLock 0
        val io = sessione.utenteId

        val tolte = eliminazioni.tutte().map { it.uuid }
        if (tolte.isNotEmpty()) {
            val elenco = tolte.joinToString(",")
            server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/catture?id=in.($elenco)") {})
            if (spot != null) server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/spot?id=in.($elenco)") {})
            runCatching { eliminaFoto(tolte.map { percorsoFoto(gruppo, io, it) }) }
            eliminazioni.togli(tolte)
            _invii.value++
        }

        scaricaCatture(io)
        if (spot != null) sincronizzaSpot(io, spot)

        val daMandare = catture.daInviare()
        if (daMandare.isEmpty()) return@withLock 0

        val fotoDaTogliere = mutableListOf<String>()
        val righe = daMandare.map { c ->
            val percorso = percorsoFoto(gruppo, io, c.uuid)
            val conFoto = c.fotoPath != null && caricaFoto(percorso, c.fotoPath)
            // Foto tolta dalla cattura: via anche dal server, se c'era.
            if (!conFoto && c.inviata != null) fotoDaTogliere += percorso
            rigaServer(c, io, gruppo.id, if (conFoto) percorso else null)
        }
        val r = server.chiama(HttpMethod.Post, "/rest/v1/catture?on_conflict=id") {
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(JsonArray(righe).toString())
        }
        server.controlla(r)
        if (fotoDaTogliere.isNotEmpty()) runCatching { eliminaFoto(fotoDaTogliere) }
        daMandare.forEach { catture.segnaInviata(it.id, it.modificata) }
        _invii.value++
        daMandare.size
    }

    /** Porta sul telefono le proprie catture nuove o cambiate altrove e toglie quelle cancellate altrove. */
    private suspend fun scaricaCatture(io: String) {
        val righe = leggiLista("/rest/v1/catture_visibili?select=*&profilo_id=eq.$io").map { it as JsonObject }
        val locali = catture.elenco().associateBy { it.uuid }
        val sulServer = mutableSetOf<String>()
        for (o in righe) {
            val uuid = o.testo("id") ?: continue
            sulServer += uuid
            val modificata = o.istante("modificata") ?: continue
            val locale = locali[uuid]
            // Cambiata qui e non ancora mandata, oppure già uguale: resta com'è.
            if (locale != null && (locale.inviata != locale.modificata || locale.modificata >= modificata)) continue
            var foto = locale?.fotoPath
            val percorso = o.testo("foto_path")
            if (percorso == null) {
                foto?.let(eliminaFotoLocale)
                foto = null
            } else {
                scaricaFoto(percorso)?.let { nuova ->
                    foto?.let(eliminaFotoLocale)
                    foto = nuova
                }
            }
            val c = catturaDaServer(o, id = locale?.id ?: 0, fotoPath = foto) ?: continue
            if (locale == null) catture.inserisci(c) else catture.aggiorna(c)
        }
        // Cancellate altrove: erano già sul server e qui non sono cambiate.
        // Con il server vuoto non si cancella niente (meglio un dubbio in più che un diario perso).
        if (righe.isEmpty()) return
        locali.values
            .filter { it.uuid !in sulServer && it.inviata != null && it.inviata == it.modificata }
            .forEach { c ->
                catture.elimina(c)
                c.fotoPath?.let(eliminaFotoLocale)
            }
    }

    /** Spot: stesso giro delle catture (cancellati altrove, scaricati, mandati). */
    private suspend fun sincronizzaSpot(io: String, dao: SpotDao) {
        val righe = leggiLista("/rest/v1/spot?select=*&profilo_id=eq.$io").map { it as JsonObject }
        val locali = dao.elenco().associateBy { it.uuid }
        val sulServer = mutableSetOf<String>()
        for (o in righe) {
            val uuid = o.testo("id") ?: continue
            sulServer += uuid
            val modificato = o.istante("modificato") ?: continue
            val locale = locali[uuid]
            if (locale != null && (locale.inviato != locale.modificato || locale.modificato >= modificato)) continue
            val s = Spot(
                id = locale?.id ?: 0,
                uuid = uuid,
                nome = o.testo("nome") ?: continue,
                lat = o.testo("lat")?.toDoubleOrNull() ?: continue,
                lon = o.testo("lon")?.toDoubleOrNull() ?: continue,
                creato = o.istante("creato") ?: modificato,
                modificato = modificato,
                inviato = modificato,
            )
            if (locale == null) dao.inserisci(s) else dao.aggiorna(s)
        }
        if (righe.isNotEmpty()) {
            locali.values
                .filter { it.uuid !in sulServer && it.inviato != null && it.inviato == it.modificato }
                .forEach { dao.elimina(it) }
        }

        val daMandare = dao.daInviare()
        if (daMandare.isEmpty()) return
        val r = server.chiama(HttpMethod.Post, "/rest/v1/spot?on_conflict=id") {
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            contentType(ContentType.Application.Json)
            setBody(JsonArray(daMandare.map { rigaSpot(it, io) }).toString())
        }
        server.controlla(r)
        daMandare.forEach { dao.segnaInviato(it.id, it.modificato) }
    }

    /** Scarica una propria foto dal server e la salva sul telefono; null se non ci riesce. */
    private suspend fun scaricaFoto(percorso: String): String? = runCatching {
        val r = server.chiama(HttpMethod.Get, "/storage/v1/object/authenticated/$BUCKET/$percorso") {}
        if (!r.status.isSuccess()) return@runCatching null
        salvaFoto(r.readRawBytes())
    }.getOrNull()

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

    /** Tutte le pagine di una lettura: il server dà al massimo 1000 righe alla volta. */
    private suspend fun leggiPagine(percorso: String): List<JsonElement> {
        val righe = mutableListOf<JsonElement>()
        var da = 0
        while (true) {
            val pagina = leggiLista("$percorso&offset=$da&limit=$PAGINA")
            righe.addAll(pagina)
            if (pagina.size < PAGINA) return righe
            da += PAGINA
        }
    }

    private suspend fun leggiLista(percorso: String): JsonArray {
        val testo = server.controlla(server.chiama(HttpMethod.Get, percorso) {})
        return json.parseToJsonElement(testo) as? JsonArray ?: JsonArray(emptyList())
    }

    internal companion object {
        const val BUCKET = "foto"
        private const val PAGINA = 1000
        const val BUCKET_AVATAR = "avatar"

        fun percorsoFoto(gruppo: Gruppo, utente: String, cattura: String) = "${gruppo.id}/$utente/$cattura.jpg"

        /**
         * La riga della tabella catture sul server: tutta la cattura, anche quello che non si condivide.
         * Cosa vede il gruppo lo decidono "posizione_condivisa" e "foto_condivisa" (vista catture_visibili).
         */
        fun rigaServer(c: Cattura, utente: String, gruppo: String, fotoPath: String?): JsonObject = buildJsonObject {
            put("id", c.uuid)
            put("profilo_id", utente)
            put("gruppo_id", gruppo)
            put("specie_id", c.specieId)
            put("specie_libera", if (c.specieId == null && !c.senzaCatture) c.specieLibera ?: "?" else null)
            put("numero", c.numero.coerceIn(0, 999))
            put("rilasciati", if (c.rilasciati && !c.senzaCatture) c.numero.coerceIn(1, 999) else 0)
            put("lunghezza_cm", c.lunghezzaCm)
            put("peso_kg", c.pesoKg)
            put("data_ora", iso(c.dataOra))
            put("tecnica", c.tecnica)
            put("esca", c.esca)
            put("luogo", c.luogo)
            put("note", c.note)
            put("foto_path", fotoPath)
            put("foto_condivisa", c.fotoCondivisa && fotoPath != null)
            put("lat", c.lat)
            put("lon", c.lon)
            put("precisione_m", c.precisioneM)
            put("posizione_condivisa", c.posizioneCondivisa && c.haPosizione)
            put("meteo", c.meteoJson?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) }.getOrNull() } ?: JsonNull)
            put("creata", iso(c.creata))
            put("modificata", iso(c.modificata))
        }

        fun rigaSpot(s: Spot, utente: String): JsonObject = buildJsonObject {
            put("id", s.uuid)
            put("profilo_id", utente)
            put("nome", s.nome)
            put("lat", s.lat)
            put("lon", s.lon)
            put("creato", iso(s.creato))
            put("modificato", iso(s.modificato))
        }

        /** La cattura del diario a partire dalla riga del server (le proprie, complete). */
        fun catturaDaServer(o: JsonObject, id: Long, fotoPath: String?): Cattura? {
            val modificata = o.istante("modificata") ?: return null
            return Cattura(
                id = id,
                uuid = o.testo("id") ?: return null,
                specieId = o.testo("specie_id"),
                specieLibera = o.testo("specie_libera")?.takeUnless { o.testo("specie_id") != null },
                numero = o.testo("numero")?.toIntOrNull() ?: return null,
                dataOra = o.istante("data_ora") ?: return null,
                lat = o.testo("lat")?.toDoubleOrNull(),
                lon = o.testo("lon")?.toDoubleOrNull(),
                precisioneM = o.testo("precisione_m")?.toFloatOrNull(),
                luogo = o.testo("luogo"),
                tecnica = o.testo("tecnica"),
                esca = o.testo("esca"),
                note = o.testo("note"),
                lunghezzaCm = o.testo("lunghezza_cm")?.toDoubleOrNull(),
                pesoKg = o.testo("peso_kg")?.toDoubleOrNull(),
                rilasciati = (o.testo("rilasciati")?.toIntOrNull() ?: 0) > 0,
                fotoPath = fotoPath,
                fotoCondivisa = fotoPath != null && o.vero("foto_condivisa"),
                posizioneCondivisa = o.vero("posizione_condivisa"),
                meteoJson = (o["meteo"] as? JsonObject)?.toString(),
                creata = o.istante("creata") ?: modificata,
                modificata = modificata,
                inviata = modificata,
            )
        }

        internal fun iso(ms: Long) = Instant.fromEpochMilliseconds(ms).toString()

        fun JsonObject.vero(chiave: String): Boolean = testo(chiave) == "true"

        fun JsonObject.istante(chiave: String): Long? =
            testo(chiave)?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }

        fun JsonObject.testo(chiave: String): String? =
            (get(chiave) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    }
}
