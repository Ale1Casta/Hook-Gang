package it.hookgang.shared.gruppo

import io.ktor.client.request.header
import io.ktor.http.HttpMethod
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// Le righe delle tabelle di Supabase come classi, con i nomi delle colonne in un posto solo, e le
// chiamate comuni (letture a pagine, salvataggi, link firmati delle foto).

/** Per le righe: i null si scrivono sempre (svuotano la colonna), un null dove non va prende il valore predefinito. */
internal val righeJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    explicitNulls = true
}

@OptIn(ExperimentalTime::class)
internal fun iso(ms: Long) = Instant.fromEpochMilliseconds(ms).toString()

@OptIn(ExperimentalTime::class)
internal fun millisDa(testo: String): Long? = runCatching { Instant.parse(testo).toEpochMilliseconds() }.getOrNull()

/** Data e ora del server (timestamptz, testo ISO) come millisecondi dal 1/1/1970. */
internal object IstanteMs : KSerializer<Long> {
    override val descriptor = PrimitiveSerialDescriptor("IstanteMs", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString(iso(value))
    override fun deserialize(decoder: Decoder): Long =
        decoder.decodeString().let { millisDa(it) ?: throw SerializationException("Data non valida: $it") }
}

// ---------------------------------------------------------------------------------- catture

/**
 * Una riga della vista "catture_visibili": le proprie complete; quelle degli altri sempre con tecnica
 * ed esca, con coordinate e meteo solo se "posizione_condivisa", con la foto solo se "foto_condivisa",
 * mai con luogo e note. [arrivata] e [aggiornata] solo con novita.sql.
 */
@Serializable
internal data class CatturaVisibile(
    val id: String,
    @SerialName("profilo_id") val profiloId: String = "",
    @SerialName("specie_id") val specieId: String? = null,
    @SerialName("specie_libera") val specieLibera: String? = null,
    val numero: Int? = null,
    val rilasciati: Int = 0,
    @SerialName("lunghezza_cm") val lunghezzaCm: Double? = null,
    @SerialName("peso_kg") val pesoKg: Double? = null,
    @SerialName("data_ora") @Serializable(with = IstanteMs::class) val dataOra: Long? = null,
    @Serializable(with = IstanteMs::class) val creata: Long? = null,
    @Serializable(with = IstanteMs::class) val modificata: Long? = null,
    @Serializable(with = IstanteMs::class) val arrivata: Long? = null,
    @Serializable(with = IstanteMs::class) val aggiornata: Long? = null,
    @SerialName("foto_path") val fotoPath: String? = null,
    @SerialName("foto_condivisa") val fotoCondivisa: Boolean = false,
    val lat: Double? = null,
    val lon: Double? = null,
    @SerialName("precisione_m") val precisioneM: Float? = null,
    @SerialName("posizione_condivisa") val posizioneCondivisa: Boolean = false,
    val luogo: String? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    val note: String? = null,
    val meteo: JsonElement? = null,
) {
    companion object {
        /** Le colonne che servono alle copie del gruppo; con [conNovita] anche quelle di novita.sql. */
        fun colonne(conNovita: Boolean) =
            "id,profilo_id,specie_id,specie_libera,numero,rilasciati,lunghezza_cm,peso_kg,data_ora,creata," +
                "foto_path,foto_condivisa,lat,lon,posizione_condivisa,tecnica,esca,meteo" +
                if (conNovita) ",arrivata,aggiornata" else ""
    }
}

/** La riga che il telefono manda alla tabella "catture": tutto il diario, anche quello che non si condivide. */
@Serializable
internal data class CatturaInvio(
    val id: String,
    @SerialName("profilo_id") val profiloId: String,
    @SerialName("gruppo_id") val gruppoId: String,
    @SerialName("specie_id") val specieId: String?,
    @SerialName("specie_libera") val specieLibera: String?,
    val numero: Int,
    val rilasciati: Int,
    @SerialName("lunghezza_cm") val lunghezzaCm: Double?,
    @SerialName("peso_kg") val pesoKg: Double?,
    @SerialName("data_ora") @Serializable(with = IstanteMs::class) val dataOra: Long,
    val tecnica: String?,
    val esca: String?,
    val luogo: String?,
    val note: String?,
    @SerialName("foto_path") val fotoPath: String?,
    @SerialName("foto_condivisa") val fotoCondivisa: Boolean,
    val lat: Double?,
    val lon: Double?,
    @SerialName("precisione_m") val precisioneM: Float?,
    @SerialName("posizione_condivisa") val posizioneCondivisa: Boolean,
    val meteo: JsonElement?,
    @Serializable(with = IstanteMs::class) val creata: Long,
    @Serializable(with = IstanteMs::class) val modificata: Long,
)

/** Una riga di "cancellate" (novita.sql): [chiave] è l'id della cattura o del commento, o "cattura/persona". */
@Serializable
internal data class CancellataServer(
    val tabella: String,
    val chiave: String,
    @SerialName("cattura_id") val catturaId: String = "",
    @Serializable(with = IstanteMs::class) val quando: Long = 0,
)

/** Per "collega_da_schedare": la cattura e la scheda del catalogo a cui collegarla. */
@Serializable
internal data class Collegamento(val id: String, @SerialName("specie_id") val specieId: String)

@Serializable
internal data class Collegamenti(val collegamenti: List<Collegamento>)

// ---------------------------------------------------------------------------------- spot e uscite

@Serializable
internal data class SpotServer(
    val id: String,
    @SerialName("profilo_id") val profiloId: String = "",
    val nome: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    @Serializable(with = IstanteMs::class) val creato: Long? = null,
    @Serializable(with = IstanteMs::class) val modificato: Long? = null,
)

@Serializable
internal data class UscitaRiga(
    val id: String,
    @SerialName("profilo_id") val profiloId: String = "",
    @Serializable(with = IstanteMs::class) val inizio: Long,
    @Serializable(with = IstanteMs::class) val fine: Long? = null,
    val luogo: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    @Serializable(with = IstanteMs::class) val modificata: Long = 0,
)

// ---------------------------------------------------------------------------------- profili e gruppo

@Serializable
internal data class ProfiloServer(
    val id: String = "",
    val nome: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
)

@Serializable
internal data class NomeProfilo(val id: String, val nome: String)

@Serializable
internal data class AvatarProfilo(@SerialName("avatar_path") val avatarPath: String)

@Serializable
internal data class MembroServer(val ruolo: String? = null, val gruppi: Gruppo? = null)

// ---------------------------------------------------------------------------------- reazioni e commenti

/** [catture] arriva (con profilo_id) solo per le proprie catture: il server non fa leggere direttamente le altre. */
@Serializable
internal data class ReazioneServer(
    @SerialName("cattura_id") val catturaId: String = "",
    @SerialName("profilo_id") val profiloId: String = "",
    val emoji: String = "",
    @Serializable(with = IstanteMs::class) val creata: Long = 0,
    val catture: JsonElement? = null,
) {
    val mia: Boolean get() = catture is JsonObject
}

@Serializable
internal data class NuovaReazione(
    @SerialName("cattura_id") val catturaId: String,
    @SerialName("profilo_id") val profiloId: String,
    val emoji: String,
)

@Serializable
internal data class CommentoServer(
    val id: String = "",
    @SerialName("cattura_id") val catturaId: String = "",
    @SerialName("profilo_id") val profiloId: String = "",
    val testo: String = "",
    @Serializable(with = IstanteMs::class) val creato: Long = 0,
    val catture: JsonElement? = null,
) {
    val mia: Boolean get() = catture is JsonObject
}

@Serializable
internal data class NuovoCommento(@SerialName("cattura_id") val catturaId: String, val testo: String)

// ---------------------------------------------------------------------------------- catture già viste

/** Una cattura vista (supabase/letture.sql); [aperta] null se è stata solo vista, mai aperta. */
@Serializable
internal data class LetturaServer(
    @SerialName("cattura_id") val catturaId: String = "",
    @Serializable(with = IstanteMs::class) val aperta: Long? = null,
    @Serializable(with = IstanteMs::class) val aggiornata: Long = 0,
)

@Serializable
internal data class LetturaVista(
    @SerialName("profilo_id") val profiloId: String,
    @SerialName("cattura_id") val catturaId: String,
)

/** L'ora la rimette il server: qui basta che ci sia. */
@Serializable
internal data class LetturaAperta(
    @SerialName("profilo_id") val profiloId: String,
    @SerialName("cattura_id") val catturaId: String,
    val aperta: String,
)

// ---------------------------------------------------------------------------------- storage

@Serializable
internal data class RichiestaLink(val expiresIn: Int, val paths: List<String>)

@Serializable
internal data class RichiestaEliminazione(val prefixes: List<String>)

@Serializable
internal data class LinkFirmato(
    val path: String? = null,
    @SerialName("signedURL") val signedUrl: String? = null,
    val error: String? = null,
)

// ---------------------------------------------------------------------------------- chiamate comuni

internal suspend fun Supabase.leggiLista(percorso: String): JsonArray {
    val testo = controlla(chiama(HttpMethod.Get, percorso) {})
    return json.parseToJsonElement(testo) as? JsonArray ?: JsonArray(emptyList())
}

/** Le righe di una lettura come [T]; quelle che non si riescono a leggere si saltano. */
internal suspend fun <T> Supabase.leggi(percorso: String, tipo: KSerializer<T>): List<T> =
    leggiLista(percorso).mapNotNull { runCatching { righeJson.decodeFromJsonElement(tipo, it) }.getOrNull() }

private const val PAGINA = 1000

/** Come [leggi], ma tutte le pagine: il server dà al massimo 1000 righe alla volta. */
internal suspend fun <T> Supabase.leggiTutte(percorso: String, tipo: KSerializer<T>): List<T> {
    val righe = mutableListOf<T>()
    var da = 0
    while (true) {
        val pagina = leggiLista("$percorso&offset=$da&limit=$PAGINA")
        pagina.mapNotNullTo(righe) { runCatching { righeJson.decodeFromJsonElement(tipo, it) }.getOrNull() }
        if (pagina.size < PAGINA) return righe
        da += PAGINA
    }
}

/**
 * Inserisce le righe nella [tabella], o le aggiorna se ci sono già (stessa [conflitto]); con
 * [lasciaLeVecchie] quelle che ci sono già restano come sono.
 */
internal suspend fun <T> Supabase.salvaRighe(
    tabella: String, righe: List<T>, tipo: KSerializer<T>, conflitto: String = "id", lasciaLeVecchie: Boolean = false,
) {
    if (righe.isEmpty()) return
    val r = chiama(HttpMethod.Post, "/rest/v1/$tabella?on_conflict=$conflitto") {
        header("Prefer", "resolution=${if (lasciaLeVecchie) "ignore" else "merge"}-duplicates,return=minimal")
        corpo(righeJson.encodeToJsonElement(ListSerializer(tipo), righe))
    }
    controlla(r)
}

/**
 * Una chiamata con un corpo JSON: riga nuova o modificata ([minimale]: il server non rimanda la riga)
 * o funzione del database. Restituisce il testo della risposta.
 */
internal suspend fun <T> Supabase.manda(
    metodo: HttpMethod, percorso: String, dati: T, tipo: KSerializer<T>, minimale: Boolean = true,
): String {
    val r = chiama(metodo, percorso) {
        if (minimale) header("Prefer", "return=minimal")
        corpo(righeJson.encodeToJsonElement(tipo, dati))
    }
    return controlla(r)
}

/** Link temporanei (un'ora) ai file privati del [bucket]; senza quelli che il server non dà. */
internal suspend fun Supabase.firma(bucket: String, percorsi: List<String>): Map<String, String> {
    val r = chiama(HttpMethod.Post, "/storage/v1/object/sign/$bucket") {
        corpo(righeJson.encodeToJsonElement(RichiestaLink.serializer(), RichiestaLink(3600, percorsi)))
    }
    val lista = righeJson.decodeFromString(ListSerializer(LinkFirmato.serializer()), controlla(r))
    return lista.mapNotNull { l ->
        val p = l.path ?: return@mapNotNull null
        val u = l.signedUrl ?: return@mapNotNull null
        p to url + "/storage/v1" + (if (u.startsWith("/")) u else "/$u")
    }.toMap()
}

/** Cancella i file dal [bucket] (senza controllare la risposta: un file già sparito va bene lo stesso). */
internal suspend fun Supabase.eliminaFile(bucket: String, percorsi: List<String>) {
    chiama(HttpMethod.Delete, "/storage/v1/object/$bucket") {
        corpo(righeJson.encodeToJsonElement(RichiestaEliminazione.serializer(), RichiestaEliminazione(percorsi)))
    }
}

internal const val BUCKET_FOTO = "foto"
internal const val BUCKET_AVATAR = "avatar"
