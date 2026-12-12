package it.hookgang.shared.gruppo

import io.ktor.http.HttpMethod

/**
 * Reazioni e commenti alle catture del gruppo (supabase/commenti.sql). Le novità per tutta l'app le
 * tiene [CopiaInterazioni]; qui ci sono le letture di una cattura e le scritture.
 */
class SocialRepository(val gruppo: GruppoRepository) {
    private val server get() = gruppo.server

    /** Le reazioni di una cattura: chi → emoji. */
    suspend fun reazioniDi(catturaId: String): Map<String, String> =
        server.leggi("/rest/v1/reazioni?select=profilo_id,emoji&cattura_id=eq.$catturaId", ReazioneServer.serializer())
            .associate { it.profiloId to it.emoji }

    suspend fun commentiDi(catturaId: String): List<Commento> {
        val righe = server.leggi(
            "/rest/v1/commenti?select=id,profilo_id,testo,creato&cattura_id=eq.$catturaId&order=creato.asc",
            CommentoServer.serializer(),
        )
        val ids = righe.map { it.profiloId }.filter { it.isNotEmpty() }.distinct()
        val profili = if (ids.isEmpty()) emptyMap() else server.leggi(
            "/rest/v1/profili?select=id,nome,avatar_path&id=in.(${ids.joinToString(",")})", ProfiloServer.serializer(),
        ).associateBy { it.id }
        val avatar = gruppo.linkAvatar(profili.values.mapNotNull { it.avatarPath }.distinct())
        return righe.map { o ->
            val p = profili[o.profiloId]
            Commento(
                id = o.id,
                profiloId = o.profiloId,
                nome = p?.nome ?: "?",
                urlAvatar = p?.avatarPath?.let(avatar::get),
                avatarPath = p?.avatarPath,
                testo = o.testo,
                creato = o.creato,
            )
        }
    }

    suspend fun scriviCommento(catturaId: String, testo: String) {
        server.manda(HttpMethod.Post, "/rest/v1/commenti", NuovoCommento(catturaId, testo.trim().take(500)), NuovoCommento.serializer())
    }

    suspend fun eliminaCommento(id: String) {
        server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/commenti?id=eq.$id") {})
    }

    /** Mette la reazione (una a testa: sostituisce quella di prima) o la toglie con null. */
    suspend fun reagisci(catturaId: String, emoji: String?) {
        val io = server.sessione.value?.utenteId ?: throw ErroreServer("Serve rifare l'accesso")
        if (emoji != null) {
            server.salvaRighe("reazioni", listOf(NuovaReazione(catturaId, io, emoji)), NuovaReazione.serializer(), "cattura_id,profilo_id")
        } else {
            server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/reazioni?cattura_id=eq.$catturaId&profilo_id=eq.$io") {})
        }
    }

    // ------------------------------------------------------------------ novità (per CopiaInterazioni)

    /**
     * Reazioni e commenti visibili (il server filtra da solo per gruppo), da [dal] in poi.
     * "catture(profilo_id)" arriva solo per le proprie catture: così si sa quali sono le proprie.
     */
    suspend fun reazioniDal(dal: Long?): List<RigaReazione> =
        server.leggiTutte(
            "/rest/v1/reazioni?select=cattura_id,profilo_id,emoji,creata,catture(profilo_id)" +
                dal?.let { "&creata=gte.${iso(it)}" }.orEmpty() + "&order=cattura_id.asc,profilo_id.asc",
            ReazioneServer.serializer(),
        ).filter { it.catturaId.isNotEmpty() && it.profiloId.isNotEmpty() }
            .map { RigaReazione(it.catturaId, it.profiloId, it.emoji, it.creata, it.mia) }

    suspend fun commentiDal(dal: Long?): List<RigaCommento> =
        server.leggiTutte(
            "/rest/v1/commenti?select=id,cattura_id,profilo_id,creato,catture(profilo_id)" +
                dal?.let { "&creato=gte.${iso(it)}" }.orEmpty() + "&order=id.asc",
            CommentoServer.serializer(),
        ).filter { it.id.isNotEmpty() && it.catturaId.isNotEmpty() && it.profiloId.isNotEmpty() }
            .map { RigaCommento(it.id, it.catturaId, it.profiloId, it.creato, it.mia) }

    // ------------------------------------------------------------------ catture già viste (per LettureCondivise)

    /** Le proprie catture viste (supabase/letture.sql) cambiate da [dal] in poi. */
    internal suspend fun lettureDal(io: String, dal: Long?): List<LetturaServer> =
        server.leggiTutte(
            "/rest/v1/letture?select=cattura_id,aperta,aggiornata&profilo_id=eq.$io" +
                dal?.let { "&aggiornata=gte.${iso(it)}" }.orEmpty() + "&order=aggiornata.asc,cattura_id.asc",
            LetturaServer.serializer(),
        ).filter { it.catturaId.isNotEmpty() }

    /** Catture viste: righe nuove, quelle che ci sono già restano come sono. */
    internal suspend fun segnaViste(io: String, ids: Collection<String>) {
        server.salvaRighe("letture", ids.map { LetturaVista(io, it) }, LetturaVista.serializer(), "profilo_id,cattura_id", lasciaLeVecchie = true)
    }

    /** Cattura aperta adesso (l'ora la mette il server). */
    internal suspend fun segnaAperta(io: String, catturaId: String, ora: Long) {
        server.salvaRighe("letture", listOf(LetturaAperta(io, catturaId, iso(ora))), LetturaAperta.serializer(), "profilo_id,cattura_id")
    }
}
