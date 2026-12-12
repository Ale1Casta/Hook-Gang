package it.hookgang.shared.gruppo

/** Le proprie uscite di "Sono a pesca" sul server (tabella uscite, supabase/uscite.sql: le vede solo chi le fa). */
class UsciteRepository(private val gruppo: GruppoRepository) {
    private val server get() = gruppo.server

    /** Le proprie uscite, più recenti per prime. */
    suspend fun uscite(): List<UscitaServer> =
        server.leggi("/rest/v1/uscite?select=*&order=inizio.desc&limit=1000", UscitaRiga.serializer()).map {
            UscitaServer(
                id = it.id,
                inizio = it.inizio,
                fine = it.fine,
                luogo = it.luogo,
                lat = it.lat,
                lon = it.lon,
                tecnica = it.tecnica,
                esca = it.esca,
                modificata = it.modificata,
            )
        }

    /** Manda (nuove o modificate) le uscite: vince la versione con "modificata" più recente. */
    suspend fun inviaUscite(uscite: List<UscitaServer>) {
        if (uscite.isEmpty()) return
        val io = server.sessione.value?.utenteId ?: throw ErroreServer("Serve rifare l'accesso")
        server.salvaRighe(
            "uscite",
            uscite.map { u ->
                UscitaRiga(
                    id = u.id,
                    profiloId = io,
                    inizio = u.inizio,
                    fine = u.fine,
                    luogo = u.luogo?.ifBlank { null },
                    lat = u.lat,
                    lon = u.lon,
                    tecnica = u.tecnica?.ifBlank { null },
                    esca = u.esca?.ifBlank { null },
                    modificata = u.modificata,
                )
            },
            UscitaRiga.serializer(),
        )
    }
}
