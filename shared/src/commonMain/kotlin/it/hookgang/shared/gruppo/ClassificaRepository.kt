package it.hookgang.shared.gruppo

import io.ktor.http.HttpMethod
import it.hookgang.shared.catalogo.Catalogo
import it.hookgang.shared.catalogo.DaSchedare
import it.hookgang.shared.catalogo.specieDaSchedare
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Classifica e catture del gruppo: i conti della classifica fatti dal server, le righe per la copia
 * sul telefono ([CopiaGruppo]), i link alle foto e le specie da schedare.
 *
 * Gli altri del gruppo leggono le catture dalla vista "catture_visibili", che mostra sempre tecnica ed
 * esca, coordinate e meteo solo con "Condividi posizione", la foto solo con "Condividi foto", e mai
 * luogo e note.
 */
class ClassificaRepository(val gruppo: GruppoRepository) {
    private val server get() = gruppo.server

    suspend fun classifica(periodo: Periodo): List<PostoClassifica> {
        val g = gruppo.gruppoAttuale ?: return emptyList()
        val posti = server.leggi(
            "/rest/v1/classifica_gruppo?select=profilo_id,nome,totale,uscite,ultima_cattura,avatar_path" +
                "&gruppo_id=eq.${g.id}&periodo=eq.${periodo.chiave}&order=totale.desc,ultima_cattura.desc.nullslast,nome.asc",
            PostoClassifica.serializer(),
        )
        val link = gruppo.linkAvatar(posti.mapNotNull { it.avatarPath })
        return posti.map { it.copy(urlAvatar = it.avatarPath?.let(link::get)) }
    }

    // ------------------------------------------------------------------ righe per la copia (novita.sql)

    /**
     * Le catture del gruppo dalla vista "catture_visibili" (anche le proprie si vedono come le vedono gli
     * altri: coordinate e meteo solo se condivisi, la foto solo se condivisa). Con [dal] solo quelle
     * cambiate da allora; con [conNovita] false senza le colonne di novita.sql.
     */
    suspend fun righeCatture(gruppoId: String, dal: Long?, conNovita: Boolean): List<CatturaDelGruppo> {
        val filtro = dal?.let { "&aggiornata=gte.${iso(it)}" }.orEmpty()
        return server.leggiTutte(
            "/rest/v1/catture_visibili?select=${CatturaVisibile.colonne(conNovita)}&gruppo_id=eq.$gruppoId$filtro&order=id.asc",
            CatturaVisibile.serializer(),
        ).map { it.perIlGruppo() }
    }

    /** Nome e percorso della foto profilo delle persone indicate. */
    suspend fun profili(ids: List<String>): Map<String, ProfiloCopia> {
        if (ids.isEmpty()) return emptyMap()
        return server.leggi("/rest/v1/profili?select=id,nome,avatar_path&id=in.(${ids.joinToString(",")})", ProfiloServer.serializer())
            .filter { it.id.isNotEmpty() }
            .associate { it.id to ProfiloCopia(it.nome ?: "?", it.avatarPath) }
    }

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
            val link = runCatching { server.firma(BUCKET_FOTO, richieste.values.map { it.first }.distinct()) }.getOrDefault(emptyMap())
            val scade = server.adessoSecondi() + 3000
            richieste.forEach { (chiave, r) ->
                val url = link[r.first]
                if (url != null) cacheFoto[chiave] = url to scade
                r.second.complete(url)
            }
        }
        return attesa.await()
    }

    // ------------------------------------------------------------------ specie da schedare

    /** true se questo account cura il catalogo (tabella curatori_catalogo): vede le specie da schedare. */
    suspend fun curoIlCatalogo(): Boolean =
        runCatching { server.leggiLista("/rest/v1/curatori_catalogo?select=profilo_id").isNotEmpty() }.getOrDefault(false)

    /**
     * Le catture del gruppo (dalla copia, [CopiaGruppo]) con una specie non ancora in catalogo, per
     * l'elenco "da schedare", con i link alle foto.
     */
    suspend fun daSchedare(catture: List<CatturaGruppo>): List<DaSchedare.Cattura> {
        val l = catture.filter { it.specieId == null && it.numero > 0 }.sortedByDescending { it.dataOra }
        val link = l.mapNotNull { it.fotoPath }.takeIf { it.isNotEmpty() }?.let { server.firma(BUCKET_FOTO, it) }.orEmpty()
        return l.map { DaSchedare.Cattura(it.id, it.specieLibera, it.nome, it.numero, it.dataOra, it.fotoPath?.let(link::get)) }
    }

    /**
     * Collega alle schede del catalogo le catture "da schedare" del gruppo che il catalogo ora riconosce
     * (funzione collega_da_schedare, solo per chi cura il catalogo). Restituisce gli uuid collegati;
     * se il server rifiuta (script non eseguito, non curatore) nessuno.
     */
    suspend fun collegaDaSchedare(catalogo: Catalogo, catture: List<DaSchedare.Cattura>): Set<String> {
        val coppie = catture.mapNotNull { c -> catalogo.specieDaSchedare(c.uuid, c.nome)?.let { Collegamento(c.uuid, it.id) } }
        if (coppie.isEmpty()) return emptySet()
        return runCatching {
            val risposta = server.manda(
                HttpMethod.Post, "/rest/v1/rpc/collega_da_schedare", Collegamenti(coppie), Collegamenti.serializer(), minimale = false,
            )
            // Il server dice quante ne ha cambiate: solo allora si avvisano classifica e liste (niente giri a vuoto).
            val n = risposta.trim().toIntOrNull() ?: 0
            if (n > 0) gruppo.segnalaCambio()
            if (n > 0) coppie.map { it.id }.toSet() else emptySet()
        }.getOrDefault(emptySet())
    }
}

/** La cattura come la vede il gruppo, per la copia sul telefono. */
internal fun CatturaVisibile.perIlGruppo(): CatturaDelGruppo {
    val creata = creata ?: dataOra ?: 0L
    return CatturaDelGruppo(
        id = id,
        profiloId = profiloId,
        specieId = specieId,
        specieLibera = specieLibera,
        numero = numero ?: 1,
        rilasciati = rilasciati,
        lunghezzaCm = lunghezzaCm,
        pesoKg = pesoKg,
        dataOra = dataOra ?: 0L,
        creata = creata,
        arrivata = arrivata ?: creata,
        aggiornata = aggiornata ?: 0L,
        fotoPath = if (fotoCondivisa) fotoPath else null,
        lat = if (posizioneCondivisa) lat else null,
        lon = if (posizioneCondivisa) lon else null,
        tecnica = tecnica,
        esca = esca,
        meteoJson = if (posizioneCondivisa) (meteo as? kotlinx.serialization.json.JsonObject)?.toString() else null,
    )
}
