package it.hookgang.shared.gruppo

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Catture viste e aperte su un dispositivo: lo sanno anche gli altri (supabase/letture.sql). */
@OptIn(ExperimentalTime::class)
class LettureCondiviseTest {
    private class Lettura(val cattura: String, var aperta: Long?, var aggiornata: Long)

    private val letture = mutableListOf<Lettura>()
    private val mandate = mutableListOf<String>()
    private val richieste = mutableListOf<String>()
    private var senzaTabella = false
    private val file = mutableMapOf<String, String>()

    private val archivio = object : ArchivioCopie {
        override suspend fun leggi(chiave: String) = file[chiave]
        override suspend fun scrivi(chiave: String, testo: String) { file[chiave] = testo }
        override suspend fun svuota() = file.clear()
    }

    private fun iso(ms: Long) = Instant.fromEpochMilliseconds(ms).toString()

    private val motore = MockEngine { req ->
        val p = req.url.parameters
        val percorso = req.url.encodedPath
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val corpo = when (percorso) {
            "/auth/v1/verify" -> """{"access_token":"a","refresh_token":"r","expires_in":3600,"expires_at":99999999999,"user":{"id":"io","email":"x@y.it"}}"""
            "/rest/v1/profili" -> if (p["id"] == "eq.io") """[{"nome":"Ale"}]""" else """[{"id":"io","nome":"Ale"},{"id":"m2","nome":"Marco"}]"""
            "/rest/v1/membri_gruppo" -> """[{"ruolo":"membro","gruppi":{"id":"g1","nome":"Prova","codice_invito":"ABC"}}]"""
            "/rest/v1/catture_visibili" -> listOf("a" to 1_000_000L, "b" to 2_000_000L, "c" to 3_000_000L).joinToString(",", "[", "]") { (id, t) ->
                """{"id":"$id","profilo_id":"m2","numero":1,"data_ora":"${iso(t)}","creata":"${iso(t)}","arrivata":"${iso(t)}","aggiornata":"${iso(t)}","foto_condivisa":false,"posizione_condivisa":false}"""
            }
            "/rest/v1/letture" -> {
                if (senzaTabella) return@MockEngine respond("""{"code":"PGRST205","message":"no table"}""", HttpStatusCode.NotFound, json)
                if (req.method == HttpMethod.Post) {
                    richieste += "manda"
                    mandate += req.headers["Prefer"].orEmpty() + " " + (req.body as TextContent).text
                    "[]"
                } else {
                    richieste += "letture" + (p["aggiornata"]?.let { " dal" } ?: "")
                    assertEquals("eq.io", p["profilo_id"], "solo le proprie")
                    val dal = p["aggiornata"]?.removePrefix("gte.")?.let { Instant.parse(it).toEpochMilliseconds() }
                    letture.filter { dal == null || it.aggiornata >= dal }.joinToString(",", "[", "]") {
                        """{"cattura_id":"${it.cattura}","aperta":${it.aperta?.let { a -> "\"${iso(a)}\"" } ?: "null"},"aggiornata":"${iso(it.aggiornata)}"}"""
                    }
                }
            }
            else -> "[]"
        }
        respond(corpo, HttpStatusCode.OK, json)
    }

    private suspend fun social(): SocialRepository {
        val sessione = object : ArchivioSessione {
            var t: String? = null
            override fun leggi() = t
            override fun scrivi(json: String?) { t = json }
        }
        val g = GruppoRepository(Supabase("https://p.supabase.co", "chiave", sessione, HttpClient(motore)) { 1000 })
        g.server.verificaCodice("x@y.it", "123456")
        g.aggiorna()
        return SocialRepository(g)
    }

    @Test
    fun leRigheDelServerSiUnisconoEPoiArrivanoSoloLeNuove() = runTest {
        val s = social()
        val l = LettureCondivise(s, archivio) { 50_000_000 }
        letture += Lettura("a", null, 10_000_000)
        letture += Lettura("b", 9_000_000, 11_000_000)
        l.aggiorna()
        assertEquals(mapOf("a" to 0L, "b" to 9_000_000L), l.aperte.value)
        assertEquals(listOf("letture"), richieste, "la prima volta tutto")

        // Aperta "a" sulla web app: arriva solo quella, dal cursore in poi.
        letture.first { it.cattura == "a" }.apply { aperta = 20_000_000; aggiornata = 20_000_000 }
        richieste.clear()
        l.aggiorna()
        assertEquals(listOf("letture dal"), richieste)
        assertEquals(mapOf("a" to 20_000_000L, "b" to 9_000_000L), l.aperte.value)

        // Riaprendo l'app le letture sono già sul telefono.
        val riaperta = LettureCondivise(s, archivio)
        riaperta.caricaLocale()
        assertEquals(l.aperte.value, riaperta.aperte.value)
    }

    @Test
    fun lAperturaSiMandaSoloSeCeQualcosaDiNuovoDegliAltri() = runTest {
        val l = LettureCondivise(social(), archivio) { 50_000_000 }
        letture += Lettura("b", 9_000_000, 11_000_000)
        l.aggiorna()

        l.aperta("b", 8_000_000)
        assertTrue(mandate.isEmpty(), "il commento più recente era già letto sull'altro dispositivo")
        l.aperta("b", 12_000_000)
        assertEquals(1, mandate.size)
        assertTrue(mandate[0].startsWith("resolution=merge-duplicates") && "\"aperta\"" in mandate[0], mandate[0])
        l.aperta("b", 12_000_000)
        assertEquals(1, mandate.size, "già mandata: non si rimanda ogni 30 secondi")

        // Viste: solo quelle che il server non conosce, senza toccare le aperture che ci sono già.
        l.viste(listOf("b", "c"))
        assertEquals(2, mandate.size)
        assertTrue(mandate[1].startsWith("resolution=ignore-duplicates") && "\"c\"" in mandate[1] && "\"b\"" !in mandate[1], mandate[1])
    }

    @Test
    fun senzaLettureSqlNonSiChiedeNiente() = runTest {
        val l = LettureCondivise(social(), archivio)
        senzaTabella = true
        l.aggiorna()
        assertTrue(l.aperte.value.isEmpty())
        richieste.clear()
        l.aggiorna()
        l.aperta("a", 1_000_000)
        l.viste(listOf("a"))
        assertTrue(richieste.isEmpty(), richieste.toString())
    }

    @Test
    fun unaCatturaVistaSullAltroDispositivoNonEPiuNuova() = runTest {
        val s = social()
        val l = LettureCondivise(s, archivio)
        val scope = CoroutineScope(SupervisorJob())
        // Base = la prima volta: "a" e "b" già viste; "c" la si fa arrivare dopo.
        val copia = CopiaGruppo(ClassificaRepository(s.gruppo), archivio, scope, letture = l) { 10_000_000 }
        file["catture-io-g1"] = CopiaGruppo.formato.encodeToString(
            CopiaGruppo.Copia.serializer(), CopiaGruppo.Copia(utente = "io", gruppo = "g1", sincronizzata = 9_000_000, base = 2_000_000, cursore = 2_000_000),
        )
        assertEquals(setOf("c"), copia.sincronizza()!!.nuove)

        letture += Lettura("c", null, 4_000_000)
        l.aggiorna()
        // Il ricalcolo parte da solo appena cambiano le letture.
        val dopo = withContext(Dispatchers.Default) { withTimeout(5_000) { copia.stato.first { it?.nuove?.isEmpty() == true } } }
        assertTrue(dopo!!.nuove.isEmpty(), "vista sulla web app")
        scope.cancel()
    }
}
