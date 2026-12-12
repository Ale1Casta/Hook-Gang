package it.hookgang.shared.gruppo

import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import it.hookgang.shared.diario.Cattura
import it.hookgang.shared.diario.CatturaDao
import it.hookgang.shared.diario.EliminazioneDao
import it.hookgang.shared.diario.Spot
import it.hookgang.shared.diario.SpotDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * La copia di sicurezza del diario sul server. Sul server finisce tutto il diario (anche luogo, note,
 * coordinate e foto non condivise) e gli spot, così si recupera cambiando telefono; cosa vede il gruppo
 * lo decidono "posizione_condivisa" e "foto_condivisa" (vista catture_visibili).
 */
class SincronizzazioneDiario(
    private val gruppo: GruppoRepository,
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
    private val server get() = gruppo.server
    private val invio = Mutex()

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
        val g = gruppo.gruppoAttuale ?: return@withLock 0
        val io = sessione.utenteId

        val tolte = eliminazioni.tutte().map { it.uuid }
        if (tolte.isNotEmpty()) {
            val elenco = tolte.joinToString(",")
            server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/catture?id=in.($elenco)") {})
            if (spot != null) server.controlla(server.chiama(HttpMethod.Delete, "/rest/v1/spot?id=in.($elenco)") {})
            runCatching { server.eliminaFile(BUCKET_FOTO, tolte.map { percorsoFoto(g, io, it) }) }
            eliminazioni.togli(tolte)
            gruppo.segnalaCambio()
        }

        scaricaCatture(io)
        if (spot != null) sincronizzaSpot(io, spot)

        val daMandare = catture.daInviare()
        if (daMandare.isEmpty()) return@withLock 0

        val fotoDaTogliere = mutableListOf<String>()
        val righe = daMandare.map { c ->
            val percorso = percorsoFoto(g, io, c.uuid)
            val conFoto = c.fotoPath != null && caricaFoto(percorso, c.fotoPath)
            // Foto tolta dalla cattura: via anche dal server, se c'era.
            if (!conFoto && c.inviata != null) fotoDaTogliere += percorso
            rigaServer(c, io, g.id, if (conFoto) percorso else null)
        }
        server.salvaRighe("catture", righe, CatturaInvio.serializer())
        if (fotoDaTogliere.isNotEmpty()) runCatching { server.eliminaFile(BUCKET_FOTO, fotoDaTogliere) }
        daMandare.forEach { catture.segnaInviata(it.id, it.modificata) }
        gruppo.segnalaCambio()
        daMandare.size
    }

    /** Porta sul telefono le proprie catture nuove o cambiate altrove e toglie quelle cancellate altrove. */
    private suspend fun scaricaCatture(io: String) {
        val righe = server.leggi("/rest/v1/catture_visibili?select=*&profilo_id=eq.$io", CatturaVisibile.serializer())
        val locali = catture.elenco().associateBy { it.uuid }
        val sulServer = mutableSetOf<String>()
        for (o in righe) {
            sulServer += o.id
            val modificata = o.modificata ?: continue
            val locale = locali[o.id]
            // Cambiata qui e non ancora mandata, oppure già uguale: resta com'è.
            if (locale != null && (locale.inviata != locale.modificata || locale.modificata >= modificata)) continue
            var foto = locale?.fotoPath
            val percorso = o.fotoPath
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
        val righe = server.leggi("/rest/v1/spot?select=*&profilo_id=eq.$io", SpotServer.serializer())
        val locali = dao.elenco().associateBy { it.uuid }
        val sulServer = mutableSetOf<String>()
        for (o in righe) {
            sulServer += o.id
            val modificato = o.modificato ?: continue
            val locale = locali[o.id]
            if (locale != null && (locale.inviato != locale.modificato || locale.modificato >= modificato)) continue
            val s = Spot(
                id = locale?.id ?: 0,
                uuid = o.id,
                nome = o.nome ?: continue,
                lat = o.lat ?: continue,
                lon = o.lon ?: continue,
                creato = o.creato ?: modificato,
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
        server.salvaRighe("spot", daMandare.map { rigaSpot(it, io) }, SpotServer.serializer())
        daMandare.forEach { dao.segnaInviato(it.id, it.modificato) }
    }

    /** Scarica una propria foto dal server e la salva sul telefono; null se non ci riesce. */
    private suspend fun scaricaFoto(percorso: String): String? = runCatching {
        val r = server.chiama(HttpMethod.Get, "/storage/v1/object/authenticated/$BUCKET_FOTO/$percorso") {}
        if (!r.status.isSuccess()) return@runCatching null
        salvaFoto(r.readRawBytes())
    }.getOrNull()

    private suspend fun caricaFoto(percorso: String, locale: String): Boolean {
        val byte = leggiFoto(locale) ?: return false
        val r = server.chiama(HttpMethod.Post, "/storage/v1/object/$BUCKET_FOTO/$percorso") {
            header("x-upsert", "true")
            header("cache-control", "3600")
            contentType(ContentType.Image.JPEG)
            setBody(byte)
        }
        server.controlla(r)
        return true
    }

    internal companion object {
        fun percorsoFoto(gruppo: Gruppo, utente: String, cattura: String) = "${gruppo.id}/$utente/$cattura.jpg"

        /**
         * La riga della tabella catture sul server: tutta la cattura, anche quello che non si condivide.
         * Cosa vede il gruppo lo decidono "posizione_condivisa" e "foto_condivisa" (vista catture_visibili).
         */
        fun rigaServer(c: Cattura, utente: String, gruppo: String, fotoPath: String?) = CatturaInvio(
            id = c.uuid,
            profiloId = utente,
            gruppoId = gruppo,
            specieId = c.specieId,
            specieLibera = if (c.specieId == null && !c.senzaCatture) c.specieLibera ?: "?" else null,
            numero = c.numero.coerceIn(0, 999),
            rilasciati = if (c.rilasciati && !c.senzaCatture) c.numero.coerceIn(1, 999) else 0,
            lunghezzaCm = c.lunghezzaCm,
            pesoKg = c.pesoKg,
            dataOra = c.dataOra,
            tecnica = c.tecnica,
            esca = c.esca,
            luogo = c.luogo,
            note = c.note,
            fotoPath = fotoPath,
            fotoCondivisa = c.fotoCondivisa && fotoPath != null,
            lat = c.lat,
            lon = c.lon,
            precisioneM = c.precisioneM,
            posizioneCondivisa = c.posizioneCondivisa && c.haPosizione,
            meteo = c.meteoJson?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() },
            creata = c.creata,
            modificata = c.modificata,
        )

        fun rigaSpot(s: Spot, utente: String) = SpotServer(
            id = s.uuid,
            profiloId = utente,
            nome = s.nome,
            lat = s.lat,
            lon = s.lon,
            creato = s.creato,
            modificato = s.modificato,
        )

        /** La cattura del diario a partire dalla riga del server (le proprie, complete). */
        fun catturaDaServer(o: CatturaVisibile, id: Long, fotoPath: String?): Cattura? {
            val modificata = o.modificata ?: return null
            return Cattura(
                id = id,
                uuid = o.id,
                specieId = o.specieId,
                specieLibera = o.specieLibera?.takeUnless { o.specieId != null },
                numero = o.numero ?: return null,
                dataOra = o.dataOra ?: return null,
                lat = o.lat,
                lon = o.lon,
                precisioneM = o.precisioneM,
                luogo = o.luogo,
                tecnica = o.tecnica,
                esca = o.esca,
                note = o.note,
                lunghezzaCm = o.lunghezzaCm,
                pesoKg = o.pesoKg,
                rilasciati = o.rilasciati > 0,
                fotoPath = fotoPath,
                fotoCondivisa = fotoPath != null && o.fotoCondivisa,
                posizioneCondivisa = o.posizioneCondivisa,
                meteoJson = (o.meteo as? JsonObject)?.toString(),
                creata = o.creata ?: modificata,
                modificata = modificata,
                inviata = modificata,
            )
        }
    }
}
