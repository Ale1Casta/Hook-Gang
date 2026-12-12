package it.hookgang.shared.gruppo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// I dati del gruppo come li usano app e schermate. Le righe del server sono in RigheServer.kt.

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
