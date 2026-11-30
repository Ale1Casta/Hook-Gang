package it.hookgang.shared.meteo

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MeteoTest {
    private val t0 = 1_795_993_200L

    /** Livello del mare reale del golfo di Trieste (Open-Meteo, 24 ore). */
    private val livelloTrieste = listOf(
        -0.42, -0.37, -0.36, -0.40, -0.45, -0.50, -0.55, -0.57, -0.58, -0.58, -0.57, -0.56,
        -0.54, -0.56, -0.61, -0.70, -0.79, -0.86, -0.90, -0.91, -0.89, -0.84, -0.76, -0.65,
    )

    private fun ore(livelli: List<Double>) = livelli.mapIndexed { i, l -> OraMeteo(t = t0 + i * 3600L, livelloMare = l) }

    @Test
    fun mareeTrovaAltaEBassaIgnorandoLeOscillazioniPiccole() {
        val maree = trovaMaree(ore(livelloTrieste))
        // Alta alle 2 (-0.36), la risalita a -0.54 alle 12 è solo di 4 cm e va ignorata, bassa alle 19 (-0.91).
        assertEquals(listOf(TipoMarea.ALTA, TipoMarea.BASSA), maree.map { it.tipo })
        assertEquals(t0 + 2 * 3600, maree[0].t)
        assertEquals(-0.91, maree[1].livello)
    }

    @Test
    fun mareeSuSinusoideSemidiurna() {
        val livelli = (0 until 48).map { h -> 0.4 * kotlin.math.sin(2 * kotlin.math.PI * h / 12.42) }
        val maree = trovaMaree(ore(livelli))
        assertEquals(7, maree.size, "circa due alte e due basse al giorno")
        assertTrue(maree.zipWithNext().all { (a, b) -> a.tipo != b.tipo }, "si alternano")
    }

    @Test
    fun mareePiatteOSenzaDati() {
        assertTrue(trovaMaree(ore(List(10) { 0.1 })).isEmpty())
        assertTrue(trovaMaree(emptyList()).isEmpty())
    }

    @Test
    fun statoMareaETendenzaPressione() {
        val p = PrevisioneMeteo(
            0.0, 0.0, 0,
            ore = (0..5).map { OraMeteo(t = t0 + it * 3600L, pressione = 1020.0 - it * 2) },
            maree = listOf(EventoMarea(t0 + 3600, TipoMarea.ALTA, 0.3), EventoMarea(t0 + 7 * 3600, TipoMarea.BASSA, -0.2)),
            scaricata = 0,
        )
        val s = assertNotNull(p.statoMarea(t0 + 2 * 3600))
        assertFalse(s.crescente)
        assertEquals(TipoMarea.BASSA, s.prossima.tipo)
        assertEquals(-6.0, p.tendenzaPressione(t0 + 3 * 3600))
        assertNull(p.oraVicina(t0 + 20 * 3600), "troppo lontana dalle ore disponibili")
    }

    private val rispostaMeteo = """
        {"utc_offset_seconds":3600,"hourly":{"time":[$t0,${t0 + 3600}],
        "temperature_2m":[4.7,4.5],"wind_speed_10m":[21.3,22.6],"wind_direction_10m":[63,61],
        "wind_gusts_10m":[30.1,null],"pressure_msl":[1021.2,1020.8]}}
    """.trimIndent()

    private val rispostaMare = """
        {"hourly":{"time":[${t0 + 3600}],"wave_height":[0.9],"wave_direction":[71],"wave_period":[3.5],
        "sea_surface_temperature":[11.6],"sea_level_height_msl":[-0.42]}}
    """.trimIndent()

    @Test
    fun unisceMeteoEMarePerOrario() {
        val p = OpenMeteoClient.unisci(
            45.6, 13.7,
            Json.parseToJsonElement(rispostaMeteo).jsonObject,
            Json.parseToJsonElement(rispostaMare).jsonObject,
            adessoMillis = 5,
        )
        assertEquals(2, p.ore.size)
        assertEquals(3600, p.utcOffsetSec)
        assertNull(p.ore[0].onde, "il mare manca per la prima ora")
        assertEquals(0.9, p.ore[1].onde)
        assertEquals(11.6, p.ore[1].tempAcqua)
        assertNull(p.ore[1].raffiche)
        assertEquals(63, p.ore[0].direzioneVento)
        assertTrue(p.haMare)
    }

    private class ArchivioFinto(var testo: String? = null) : MeteoArchivio {
        override suspend fun leggi() = testo
        override suspend fun scrivi(json: String) { testo = json }
    }

    private fun client(mareOk: Boolean = true, rete: Boolean = true, chiamate: MutableList<String> = mutableListOf()) =
        OpenMeteoClient(HttpClient(MockEngine { req ->
            chiamate += req.url.host
            when {
                !rete -> respondError(HttpStatusCode.ServiceUnavailable)
                req.url.host.startsWith("marine") -> if (mareOk) respond(rispostaMare) else respondError(HttpStatusCode.BadRequest)
                else -> respond(rispostaMeteo)
            }
        }))

    @Test
    fun senzaMareLaPrevisioneArrivaLostesso() = runTest {
        val p = client(mareOk = false).scarica(46.0, 13.2, adessoMillis = 0)
        assertFalse(p.haMare)
        assertEquals(2, p.ore.size)
    }

    @Test
    fun cacheDiTrentaMinutiEOffline() = runTest {
        val chiamate = mutableListOf<String>()
        var ora = 1_000_000L
        val archivio = ArchivioFinto()
        val repo = MeteoRepository(client(chiamate = chiamate), archivio, adesso = { ora })

        assertNotNull(repo.previsione(45.6, 13.7).previsione)
        assertEquals(2, chiamate.size)
        ora += 10 * 60 * 1000
        repo.previsione(45.6005, 13.7005)
        assertEquals(2, chiamate.size, "stesso punto e meno di 30 minuti: niente download")

        // Senza rete, nuova istanza: usa la copia salvata e lo dice.
        ora += 60 * 60 * 1000
        val offline = MeteoRepository(client(rete = false), archivio, adesso = { ora }).previsione(45.6, 13.7)
        assertNotNull(offline.previsione)
        assertTrue(offline.vecchia)
        assertNotNull(offline.errore)

        // Senza rete e punto diverso: nessuna previsione.
        val altrove = MeteoRepository(client(rete = false), archivio, adesso = { ora }).previsione(40.0, 9.0)
        assertNull(altrove.previsione)
    }

    @Test
    fun condizioniDiUnaCattura() {
        val p = OpenMeteoClient.unisci(
            45.6, 13.7,
            Json.parseToJsonElement(rispostaMeteo).jsonObject,
            Json.parseToJsonElement(rispostaMare).jsonObject,
            adessoMillis = 0,
        )
        val c = assertNotNull(MeteoRepository.condizioni(p, (t0 + 3600 + 600) * 1000))
        assertEquals(t0 + 3600, c.oraRiferimento)
        assertEquals(22.6, c.ventoKn)
        assertEquals(0.9, c.onde)
        assertNull(MeteoRepository.condizioni(p, (t0 + 50 * 3600) * 1000))
    }

    @Test
    fun codificaEDecodificaMeteoCattura() {
        val repo = MeteoRepository(client(), ArchivioFinto(), adesso = { 0 })
        val m = MeteoCattura(oraRiferimento = 5, ventoKn = 12.0, prossimaMarea = EventoMarea(9, TipoMarea.ALTA, 0.3))
        assertEquals(m, MeteoRepository.decodifica(repo.codifica(m)))
        assertNull(MeteoRepository.decodifica("non json"))
    }

    @Test
    fun catturaTroppoVecchiaSenzaMeteo() = runTest {
        val ora = 200L * 24 * 3600 * 1000
        val repo = MeteoRepository(client(), ArchivioFinto(), adesso = { ora })
        assertNull(repo.condizioniPerCattura(45.6, 13.7, ora - 100L * 24 * 3600 * 1000))
    }
}
