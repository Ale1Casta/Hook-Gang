package it.hookgang.shared.meteo

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import it.hookgang.shared.diario.BozzaCattura
import it.hookgang.shared.diario.DiarioDatabase
import it.hookgang.shared.diario.DiarioRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AllegaMeteoTest {
    private val db = Room.inMemoryDatabaseBuilder<DiarioDatabase>()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    @AfterTest fun chiudi() = db.close()

    private val ora = 1_795_993_200_000L // millisecondi
    private val t = ora / 1000

    private fun meteo(rete: Boolean) = MeteoRepository(
        OpenMeteoClient(HttpClient(MockEngine { req ->
            when {
                !rete -> respondError(HttpStatusCode.ServiceUnavailable)
                req.url.host.startsWith("marine") ->
                    respond("""{"hourly":{"time":[$t],"wave_height":[0.5],"sea_level_height_msl":[0.1]}}""")
                else -> respond("""{"hourly":{"time":[${t - 3 * 3600},$t],"wind_speed_10m":[8,10],"pressure_msl":[1018,1015]}}""")
            }
        })),
        object : MeteoArchivio {
            override suspend fun leggi(): String? = null
            override suspend fun scrivi(json: String) {}
        },
        adesso = { ora },
    )

    @Test
    fun allegaIlMeteoSoloAlleCattureConPosizione() = runTest {
        val diario = DiarioRepository(db.catture(), adesso = { ora })
        val conGps = diario.salva(BozzaCattura(specieId = "x", dataOra = ora, lat = 45.6, lon = 13.7))
        val senzaGps = diario.salva(BozzaCattura(specieId = "x", dataOra = ora))

        assertEquals(0, meteo(rete = false).allegaMancanti(diario), "senza rete non succede nulla")
        assertEquals(1, meteo(rete = true).allegaMancanti(diario))

        val m = assertNotNull(MeteoRepository.decodifica(diario.leggi(conGps)!!.meteoJson))
        assertEquals(10.0, m.ventoKn)
        assertEquals(-3.0, m.tendenzaPressione)
        assertEquals(0.5, m.onde)
        assertNull(diario.leggi(senzaGps)!!.meteoJson)
        assertEquals(0, meteo(rete = true).allegaMancanti(diario), "già fatto")
    }
}
