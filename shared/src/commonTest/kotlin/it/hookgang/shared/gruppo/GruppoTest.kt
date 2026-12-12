package it.hookgang.shared.gruppo

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import it.hookgang.shared.diario.Cattura
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GruppoTest {

    private class ArchivioMemoria(var testo: String? = null) : ArchivioSessione {
        override fun leggi() = testo
        override fun scrivi(json: String?) { testo = json }
    }

    private val cattura = Cattura(
        uuid = "11111111-2222-3333-4444-555555555555",
        specieId = "spicara-maena", specieLibera = null, numero = 3, dataOra = 1_764_500_000_000,
        lat = 45.68, lon = 13.75, luogo = "Diga Barcola", tecnica = "Bolognese", esca = "Bigattino",
        note = "segreto", lunghezzaCm = 14.5, rilasciati = true, fotoPath = "/foto/a.jpg",
        meteoJson = """{"vento":3}""", creata = 1, modificata = 2,
    )

    /** La riga che va al server, come JSON. */
    private fun riga(c: Cattura, utente: String, gruppo: String, fotoPath: String?) = righeJson.encodeToJsonElement(
        CatturaInvio.serializer(), SincronizzazioneDiario.rigaServer(c, utente, gruppo, fotoPath),
    ).jsonObject

    @Test
    fun senzaCondivisioneArrivaTuttoMaSegnatoComePrivato() {
        // Copia di sicurezza: sul server va tutto; cosa vede il gruppo lo decidono i due interruttori.
        val r = riga(cattura, "u", "g", fotoPath = "g/u/x.jpg")
        assertEquals("spicara-maena", r["specie_id"]!!.jsonPrimitive.content)
        assertEquals(3, r["rilasciati"]!!.jsonPrimitive.content.toInt())
        assertEquals(45.68, r["lat"]!!.jsonPrimitive.content.toDouble())
        assertEquals("Diga Barcola", r["luogo"]!!.jsonPrimitive.content)
        assertEquals("segreto", r["note"]!!.jsonPrimitive.content)
        assertEquals("g/u/x.jpg", r["foto_path"]!!.jsonPrimitive.content)
        assertEquals("false", r["posizione_condivisa"]!!.jsonPrimitive.content)
        assertEquals("false", r["foto_condivisa"]!!.jsonPrimitive.content)
        assertEquals("2025-11-30T10:53:20Z", r["data_ora"]!!.jsonPrimitive.content)
        assertEquals("1970-01-01T00:00:00.002Z", r["modificata"]!!.jsonPrimitive.content)
    }

    @Test
    fun laCatturaTornaUgualeDalServer() {
        val c = cattura.copy(id = 7, fotoCondivisa = true, posizioneCondivisa = true, precisioneM = 8f)
        val riga = riga(c, "u", "g", fotoPath = "g/u/x.jpg")
        val tornata = SincronizzazioneDiario.catturaDaServer(
            righeJson.decodeFromJsonElement(CatturaVisibile.serializer(), riga), id = 7, fotoPath = "/foto/a.jpg",
        )!!
        assertEquals(c.copy(inviata = c.modificata), tornata)
    }

    @Test
    fun uscitaSenzaCattureArrivaConNumeroZeroESenzaSpecie() {
        val vuota = cattura.copy(specieId = null, numero = 0, rilasciati = true, posizioneCondivisa = true)
        val r = riga(vuota, "u", "g", fotoPath = null)
        assertEquals(0, r["numero"]!!.jsonPrimitive.content.toInt())
        assertEquals(0, r["rilasciati"]!!.jsonPrimitive.content.toInt())
        assertEquals(JsonNull, r["specie_id"]); assertEquals(JsonNull, r["specie_libera"])
        assertEquals("""{"vento":3}""", r["meteo"].toString())
    }

    @Test
    fun conPosizioneCondivisaArrivanoCoordinateEMeteo() {
        val r = riga(cattura.copy(posizioneCondivisa = true), "u", "g", fotoPath = "g/u/x.jpg")
        assertEquals(45.68, r["lat"]!!.jsonPrimitive.content.toDouble())
        assertEquals("""{"vento":3}""", r["meteo"].toString())
        assertEquals("false", r["foto_condivisa"]!!.jsonPrimitive.content) // foto caricata ma non condivisa
    }

    @Test
    fun laRigaDelServerSiLeggeConITipiGiusti() {
        // Come la manda PostgREST: date con fuso e microsecondi, numeri, meteo come oggetto.
        val testo = """{"id":"a","profilo_id":"p","gruppo_id":"g","specie_id":null,"specie_libera":"Boh","numero":2,
            "rilasciati":0,"lunghezza_cm":34.5,"peso_kg":null,"data_ora":"2026-12-01T10:15:30.123456+00:00",
            "creata":"2026-12-01T10:16:00+00:00","modificata":"2026-12-01T10:16:00+00:00","foto_path":"g/p/a.jpg",
            "foto_condivisa":true,"lat":45.6,"lon":13.7,"posizione_condivisa":false,"meteo":{"vento":3},
            "tecnica":"Spinning","esca":null,"luogo":null,"arrivata":"2026-12-01T10:16:01.5+00:00",
            "aggiornata":"2026-12-02T08:00:00+00:00","colonna_nuova":1}"""
        val riga = righeJson.decodeFromString(CatturaVisibile.serializer(), testo)
        val c = riga.perIlGruppo()
        assertEquals(2, c.numero)
        assertEquals(34.5, c.lunghezzaCm)
        assertEquals("g/p/a.jpg", c.fotoPath)
        assertNull(c.lat, "posizione non condivisa")
        assertNull(c.meteoJson)
        assertEquals(millisDa("2026-12-01T10:15:30.123Z"), c.dataOra)
        assertEquals(millisDa("2026-12-01T10:16:01.500Z"), c.arrivata)
        assertEquals(millisDa("2026-12-02T08:00:00Z"), c.aggiornata)

        // La propria, nel diario: tutto, e il meteo anche senza posizione condivisa.
        val mia = SincronizzazioneDiario.catturaDaServer(riga, id = 3, fotoPath = "/foto/a.jpg")!!
        assertEquals("Boh", mia.specieLibera)
        assertEquals(45.6, mia.lat)
        assertEquals("""{"vento":3}""", mia.meteoJson)
        assertTrue(mia.fotoCondivisa)

        // Server senza novita.sql e numero mancante: come prima, arrivata = creata e un pesce.
        val vecchia = righeJson.decodeFromString(CatturaVisibile.serializer(), """{"id":"b","creata":"2026-01-01T00:00:00Z","numero":null}""").perIlGruppo()
        assertEquals(1, vecchia.numero)
        assertEquals(vecchia.creata, vecchia.arrivata)
        assertEquals(0L, vecchia.aggiornata)
    }

    @Test
    fun accessoConCodiceSalvaLaSessioneELaRinnovaQuandoScade() = runTest {
        val chiamate = mutableListOf<String>()
        var adesso = 1000L
        val motore = MockEngine { req ->
            chiamate += "${req.method.value} ${req.url.encodedPath}"
            assertEquals("chiave", req.headers["apikey"])
            val corpo = when (req.url.encodedPath) {
                "/auth/v1/verify" -> """{"access_token":"a1","refresh_token":"r1","expires_in":3600,"expires_at":4600,"user":{"id":"u1","email":"x@y.it"}}"""
                "/auth/v1/token" -> """{"access_token":"a2","refresh_token":"r2","expires_in":3600,"expires_at":9000,"user":{"id":"u1"}}"""
                else -> {
                    chiamate += "auth=" + req.headers["Authorization"]
                    "[]"
                }
            }
            respond(corpo, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val archivio = ArchivioMemoria()
        val s = Supabase("https://p.supabase.co/", "chiave", archivio, HttpClient(motore)) { adesso }
        s.verificaCodice("x@y.it", "123 456")
        assertEquals("u1", s.sessione.value?.utenteId)
        assertTrue(archivio.testo!!.contains("r1"))

        adesso = 4590 // a 10 secondi dalla scadenza: prima rinnova
        s.controlla(s.chiama(io.ktor.http.HttpMethod.Get, "/rest/v1/profili") {})
        assertEquals("a2", s.sessione.value?.accessToken)
        assertEquals("x@y.it", s.sessione.value?.email)
        assertEquals(listOf("POST /auth/v1/verify", "POST /auth/v1/token", "GET /rest/v1/profili", "auth=Bearer a2"), chiamate)

        // Riaprendo l'app la sessione c'è ancora.
        assertEquals("u1", Supabase("https://p.supabase.co", "chiave", archivio, HttpClient(motore)).sessione.value?.utenteId)
    }

    @Test
    fun gliErroriArrivanoInItaliano() = runTest {
        val motore = MockEngine {
            respond(
                """{"code":403,"error_code":"otp_expired","msg":"Token has expired or is invalid"}""",
                HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val s = Supabase("https://p.supabase.co", "chiave", ArchivioMemoria(), HttpClient(motore))
        val e = assertFailsWith<ErroreServer> { s.verificaCodice("x@y.it", "000000") }
        assertEquals("Codice sbagliato o scaduto", e.message)
        assertEquals(
            "Aspetta 42 secondi prima di chiedere un altro codice",
            s.traduci(429, """{"msg":"For security purposes, you can only request this after 42 seconds."}"""),
        )
        assertEquals("Codice di invito non valido", s.traduci(400, """{"code":"P0001","message":"Codice di invito non valido"}"""))
    }
}
