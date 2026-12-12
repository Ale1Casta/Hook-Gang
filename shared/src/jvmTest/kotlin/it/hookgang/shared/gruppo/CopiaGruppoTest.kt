package it.hookgang.shared.gruppo

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import it.hookgang.shared.diario.DiarioDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** La copia delle catture del gruppo: tutto la prima volta, poi solo le novità; pallino blu. */
@OptIn(ExperimentalTime::class)
class CopiaGruppoTest {
    private val db = Room.inMemoryDatabaseBuilder<DiarioDatabase>()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    @AfterTest fun chiudi() = db.close()

    private class Riga(val id: String, val profilo: String, val arrivata: Long, var aggiornata: Long, val numero: Int = 1)

    private val righe = mutableListOf<Riga>()
    private val cancellate = mutableListOf<Pair<String, Long>>()
    private val richieste = mutableListOf<String>()
    private var senzaNovita = false
    private val file = mutableMapOf<String, String>()

    private val archivio = object : ArchivioCopie {
        override suspend fun leggi(chiave: String) = file[chiave]
        override suspend fun scrivi(chiave: String, testo: String) { file[chiave] = testo }
        override suspend fun svuota() = file.clear()
    }

    private fun iso(ms: Long) = Instant.fromEpochMilliseconds(ms).toString()
    private fun gte(v: String?) = v?.removePrefix("gte.")?.let { Instant.parse(it).toEpochMilliseconds() }

    private val motore = MockEngine { req ->
        val p = req.url.parameters
        val percorso = req.url.encodedPath
        if (percorso.startsWith("/rest/v1/")) richieste += percorso.removePrefix("/rest/v1/") + (p["aggiornata"]?.let { " dal" } ?: "") + (p["quando"]?.let { " dal" } ?: "")
        val corpo = when (percorso) {
            "/auth/v1/verify" -> """{"access_token":"a","refresh_token":"r","expires_in":3600,"expires_at":99999999999,"user":{"id":"io","email":"x@y.it"}}"""
            "/rest/v1/profili" -> if (p["id"] == "eq.io") """[{"nome":"Ale"}]"""
                else """[{"id":"io","nome":"Ale"},{"id":"m2","nome":"Marco"}]"""
            "/rest/v1/membri_gruppo" -> """[{"ruolo":"membro","gruppi":{"id":"g1","nome":"Prova","codice_invito":"ABC"}}]"""
            "/rest/v1/catture_visibili" -> {
                if (senzaNovita && "arrivata" in p["select"].orEmpty()) {
                    return@MockEngine respond("""{"code":"42703","message":"column catture_visibili.arrivata does not exist"}""", HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                val dal = gte(p["aggiornata"])
                righe.filter { dal == null || it.aggiornata >= dal }.drop(p["offset"]!!.toInt()).joinToString(",", "[", "]") {
                    """{"id":"${it.id}","profilo_id":"${it.profilo}","numero":${it.numero},"data_ora":"${iso(it.arrivata)}","creata":"${iso(it.arrivata)}","arrivata":"${iso(it.arrivata)}","aggiornata":"${iso(it.aggiornata)}","foto_condivisa":false,"posizione_condivisa":false}"""
                }
            }
            "/rest/v1/cancellate" -> {
                if (senzaNovita) return@MockEngine respond("""{"code":"PGRST205","message":"no table"}""", HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, "application/json"))
                val dal = gte(p["quando"])
                cancellate.filter { dal == null || it.second >= dal }.joinToString(",", "[", "]") {
                    """{"tabella":"catture","chiave":"${it.first}","cattura_id":"${it.first}","quando":"${iso(it.second)}"}"""
                }
            }
            else -> "[]"
        }
        respond(corpo, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
    }

    private fun repo(): GruppoRepository {
        val sessione = object : ArchivioSessione {
            var t: String? = null
            override fun leggi() = t
            override fun scrivi(json: String?) { t = json }
        }
        return GruppoRepository(
            server = Supabase("https://p.supabase.co", "chiave", sessione, HttpClient(motore)) { 1000 },
            catture = db.catture(), eliminazioni = db.eliminazioni(), leggiFoto = { null },
        )
    }

    @Test
    fun primaTuttoPoiSoloLeNovitaConIlPallinoBlu() = runTest {
        val g = repo()
        g.server.verificaCodice("x@y.it", "123456")
        g.aggiorna()
        val scope = CoroutineScope(SupervisorJob())
        righe += Riga("a", "io", 1_000_000, 1_000_000)
        righe += Riga("b", "m2", 2_000_000, 2_000_000)
        val copia = CopiaGruppo(g, archivio, scope) { 10_000_000 }

        var stato = copia.sincronizza()!!
        assertEquals(listOf("b", "a"), stato.catture.map { it.id })
        assertEquals("Marco", stato.cattura("b")!!.nome)
        assertTrue(stato.nuove.isEmpty(), "la prima volta quello che c'è è già visto")
        assertTrue("catture_visibili" in richieste, "prima volta: tutto, senza filtro")

        // Una cattura nuova di Marco, una mia e una modifica.
        righe += Riga("c", "m2", 3_000_000, 3_000_000)
        righe += Riga("d", "io", 3_100_000, 3_100_000)
        righe.first { it.id == "a" }.aggiornata = 3_200_000
        richieste.clear()
        stato = copia.sincronizza()!!
        assertTrue("catture_visibili dal" in richieste && "cancellate dal" in richieste, richieste.toString())
        assertEquals(setOf("a", "b", "c", "d"), stato.catture.map { it.id }.toSet())
        assertEquals(setOf("c"), stato.nuove, "solo quella nuova degli altri")

        copia.segnaViste(listOf("c"))
        assertTrue(copia.stato.value!!.nuove.isEmpty())

        // Cancellata sul server: sparisce anche qui.
        righe.removeAll { it.id == "b" }
        cancellate += "b" to 3_300_000
        stato = copia.sincronizza()!!
        assertEquals(setOf("a", "c", "d"), stato.catture.map { it.id }.toSet())

        // Riaprendo l'app la copia è sul telefono, con il pallino già spento.
        val riaperta = CopiaGruppo(g, archivio, scope) { 10_000_000 }
        val locale = riaperta.caricaLocale()!!
        assertEquals(setOf("a", "c", "d"), locale.catture.map { it.id }.toSet())
        assertTrue(locale.nuove.isEmpty())

        // Server senza novita.sql: si scarica tutto come prima e l'app funziona lo stesso.
        senzaNovita = true
        righe += Riga("e", "m2", 4_000_000, 4_000_000)
        richieste.clear()
        stato = riaperta.sincronizza()!!
        assertEquals(setOf("a", "c", "d", "e"), stato.catture.map { it.id }.toSet())
        assertTrue(!riaperta.serverHaNovita)

        copia.dimentica()
        assertTrue(file.isEmpty())
    }
}
