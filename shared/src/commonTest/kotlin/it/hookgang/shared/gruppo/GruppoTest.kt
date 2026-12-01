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

    @Test
    fun senzaCondivisioneArrivaTuttoMaSegnatoComePrivato() {
        // Copia di sicurezza: sul server va tutto; cosa vede il gruppo lo decidono i due interruttori.
        val r = GruppoRepository.rigaServer(cattura, "u", "g", fotoPath = "g/u/x.jpg")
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
        val riga = GruppoRepository.rigaServer(c, "u", "g", fotoPath = "g/u/x.jpg")
        val tornata = GruppoRepository.catturaDaServer(riga, id = 7, fotoPath = "/foto/a.jpg")!!
        assertEquals(c.copy(inviata = c.modificata), tornata)
    }

    @Test
    fun uscitaSenzaCattureArrivaConNumeroZeroESenzaSpecie() {
        val vuota = cattura.copy(specieId = null, numero = 0, rilasciati = true, posizioneCondivisa = true)
        val r = GruppoRepository.rigaServer(vuota, "u", "g", fotoPath = null)
        assertEquals(0, r["numero"]!!.jsonPrimitive.content.toInt())
        assertEquals(0, r["rilasciati"]!!.jsonPrimitive.content.toInt())
        assertEquals(JsonNull, r["specie_id"]); assertEquals(JsonNull, r["specie_libera"])
        assertEquals("""{"vento":3}""", r["meteo"].toString())
    }

    @Test
    fun conPosizioneCondivisaArrivanoCoordinateEMeteo() {
        val r = GruppoRepository.rigaServer(cattura.copy(posizioneCondivisa = true), "u", "g", fotoPath = "g/u/x.jpg")
        assertEquals(45.68, r["lat"]!!.jsonPrimitive.content.toDouble())
        assertEquals("""{"vento":3}""", r["meteo"].toString())
        assertEquals("false", r["foto_condivisa"]!!.jsonPrimitive.content) // foto caricata ma non condivisa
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
