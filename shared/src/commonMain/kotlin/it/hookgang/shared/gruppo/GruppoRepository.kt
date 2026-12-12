package it.hookgang.shared.gruppo

import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Il gruppo di amici: accesso con il codice via email, profilo (nome e foto) e gruppo con il codice
 * di invito. Le altre parti lavorano sopra questa:
 * - [ClassificaRepository]: classifica, catture del gruppo e loro foto, specie da schedare;
 * - [SocialRepository]: reazioni e commenti;
 * - [UsciteRepository]: le uscite di "Sono a pesca";
 * - [SincronizzazioneDiario]: la copia di sicurezza del diario sul server.
 */
class GruppoRepository(
    val server: Supabase,
    /** Entrati in un gruppo nuovo: tutto il diario va mandato lì. */
    private val dopoNuovoGruppo: suspend () -> Unit = {},
) {
    private val _stato = MutableStateFlow<StatoGruppo>(
        if (server.sessione.value == null) StatoGruppo.Ospite else StatoGruppo.Caricamento
    )
    val stato: StateFlow<StatoGruppo> = _stato.asStateFlow()

    private val _invii = MutableStateFlow(0)
    /** Cresce ogni volta che il server riceve catture nuove, cambiate o cancellate: classifica e liste si ricaricano. */
    val invii: StateFlow<Int> = _invii.asStateFlow()

    /** Le catture del gruppo sul server sono cambiate (per [invii]). */
    internal fun segnalaCambio() {
        _invii.value++
    }

    /** Il gruppo in cui si è, o null. */
    val gruppoAttuale: Gruppo? get() = (stato.value as? StatoGruppo.NelGruppo)?.gruppo

    /** Rilegge profilo e gruppo dal server. */
    suspend fun aggiorna(): StatoGruppo {
        val sessione = server.sessione.value ?: return StatoGruppo.Ospite.also { _stato.value = it }
        val nuovo = try {
            val profilo = server.leggi("/rest/v1/profili?select=nome,avatar_path&id=eq.${sessione.utenteId}", ProfiloServer.serializer())
                .firstOrNull()
            val nome = profilo?.nome
            val avatar = profilo?.avatarPath
            if (nome == null) {
                StatoGruppo.SenzaNome(sessione.email)
            } else {
                val membro = server.leggi(
                    "/rest/v1/membri_gruppo?select=ruolo,entrato,gruppi(id,nome,codice_invito)" +
                        "&profilo_id=eq.${sessione.utenteId}&order=entrato.desc&limit=1",
                    MembroServer.serializer(),
                ).firstOrNull()
                val gruppo = membro?.gruppi
                if (gruppo == null) StatoGruppo.SenzaGruppo(nome)
                else StatoGruppo.NelGruppo(
                    nome, gruppo, admin = membro.ruolo == "admin",
                    avatarPath = avatar,
                    urlAvatar = avatar?.let { linkAvatar(listOf(it))[it] },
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
        server.salvaRighe("profili", listOf(NomeProfilo(id, pulito)), NomeProfilo.serializer())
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
        dopoNuovoGruppo()
        return aggiorna()
    }

    /** Cosa è stato cancellato nel gruppo da [dal] in poi (tabella "cancellate", novita.sql). */
    suspend fun cancellate(gruppoId: String, dal: Long?, soloCatture: Boolean): List<Cancellata> {
        val filtro = (if (soloCatture) "&tabella=eq.catture" else "") + dal?.let { "&quando=gte.${iso(it)}" }.orEmpty()
        return server.leggiTutte(
            "/rest/v1/cancellate?select=tabella,chiave,cattura_id,quando&gruppo_id=eq.$gruppoId$filtro&order=quando.asc",
            CancellataServer.serializer(),
        ).map { Cancellata(it.tabella, it.chiave, it.catturaId, it.quando) }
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
        server.manda(HttpMethod.Patch, "/rest/v1/profili?id=eq.$id", AvatarProfilo(percorso), AvatarProfilo.serializer())
        if (vecchio != null && vecchio != percorso) runCatching { server.eliminaFile(BUCKET_AVATAR, listOf(vecchio)) }
        return aggiorna()
    }

    /** Link alle foto profilo, tenuti in memoria per 50 minuti (valgono un'ora). */
    private val cacheAvatar = mutableMapOf<String, Pair<String, Long>>()

    /** Link alle foto profilo; senza quelle che il server non dà (per esempio prima dell'SQL avatar). */
    suspend fun linkAvatar(percorsi: List<String>): Map<String, String> {
        if (percorsi.isEmpty()) return emptyMap()
        return try {
            val ora = server.adessoSecondi()
            val mancanti = percorsi.filter { p -> cacheAvatar[p]?.let { it.second > ora } != true }
            if (mancanti.isNotEmpty()) {
                server.firma(BUCKET_AVATAR, mancanti).forEach { (p, u) -> cacheAvatar[p] = u to ora + 3000 }
            }
            percorsi.mapNotNull { p -> cacheAvatar[p]?.let { p to it.first } }.toMap()
        } catch (e: ErroreServer) {
            emptyMap()
        }
    }
}
