package it.hookgang.shared.meteo

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ErroreMeteo(messaggio: String) : Exception(messaggio)

/**
 * Open-Meteo: Forecast API (vento, pressione, aria) e Marine API (onde, acqua, livello del mare).
 * Gratuito e senza chiave.
 */
class OpenMeteoClient(
    private val http: HttpClient = HttpClient(),
    private val urlForecast: String = "https://api.open-meteo.com/v1/forecast",
    private val urlMarine: String = "https://marine-api.open-meteo.com/v1/marine",
    private val urlAltitudine: String = "https://api.open-meteo.com/v1/elevation",
) {
    suspend fun scarica(
        lat: Double,
        lon: Double,
        giorniPassati: Int = 0,
        giorniFuturi: Int = 3,
        adessoMillis: Long,
        /** Cerca anche da che parte c'è il mare (serve per la previsione, non per le catture). */
        conCosta: Boolean = false,
    ): PrevisioneMeteo = coroutineScope {
        val meteo = async { richiesta(urlForecast, lat, lon, giorniPassati, giorniFuturi, VARIABILI_METEO) }
        // Il mare è facoltativo: sulla terraferma o se il servizio non risponde si va avanti senza.
        val mare = async {
            try {
                richiesta(urlMarine, lat, lon, giorniPassati, giorniFuturi, VARIABILI_MARE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
        val costa = async {
            if (!conCosta) return@async null
            try {
                mareAttorno(lat, lon)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
        unisci(lat, lon, meteo.await(), mare.await(), adessoMillis).copy(mare = costa.await())
    }

    /** Altitudine di 48 punti attorno (Copernicus DEM, 0 m in mare): da che parte c'è il mare. */
    private suspend fun mareAttorno(lat: Double, lon: Double): List<Double>? {
        val punti = Costa.punti(lat, lon)
        val risposta = http.get(urlAltitudine) {
            parameter("latitude", punti.joinToString(",") { ((it.first * 1e5).toLong() / 1e5).toString() })
            parameter("longitude", punti.joinToString(",") { ((it.second * 1e5).toLong() / 1e5).toString() })
        }
        if (!risposta.status.isSuccess()) return null
        val quote = (json.parseToJsonElement(risposta.bodyAsText()).jsonObject["elevation"] as? JsonArray)
            ?.map { (it as? JsonPrimitive)?.doubleOrNull } ?: return null
        return Costa.mareDaAltitudini(quote)
    }

    private suspend fun richiesta(
        url: String,
        lat: Double,
        lon: Double,
        giorniPassati: Int,
        giorniFuturi: Int,
        variabili: String,
    ): JsonObject {
        val risposta = http.get(url) {
            parameter("latitude", lat)
            parameter("longitude", lon)
            parameter("hourly", variabili)
            parameter("wind_speed_unit", "kn")
            parameter("timeformat", "unixtime")
            parameter("timezone", "auto")
            parameter("past_days", giorniPassati)
            parameter("forecast_days", giorniFuturi)
        }
        if (!risposta.status.isSuccess()) throw ErroreMeteo("Open-Meteo ha risposto ${risposta.status.value}")
        return json.parseToJsonElement(risposta.bodyAsText()).jsonObject
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        const val VARIABILI_METEO = "temperature_2m,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl," +
            "weather_code,precipitation,precipitation_probability,is_day"
        const val VARIABILI_MARE = "wave_height,wave_direction,wave_period,sea_surface_temperature,sea_level_height_msl"

        /** Unisce le due risposte per orario. Pubblica per i test. */
        fun unisci(lat: Double, lon: Double, meteo: JsonObject, mare: JsonObject?, adessoMillis: Long): PrevisioneMeteo {
            val m = Colonne(meteo)
            val s = mare?.let(::Colonne)
            val indiceMare = s?.tempi?.withIndex()?.associate { (i, t) -> t to i }.orEmpty()
            val ore = m.tempi.mapIndexed { i, t ->
                val j = indiceMare[t]
                OraMeteo(
                    t = t,
                    tempAria = m.d("temperature_2m", i),
                    ventoKn = m.d("wind_speed_10m", i),
                    direzioneVento = m.d("wind_direction_10m", i)?.toInt(),
                    raffiche = m.d("wind_gusts_10m", i),
                    pressione = m.d("pressure_msl", i),
                    onde = j?.let { s?.d("wave_height", it) },
                    direzioneOnde = j?.let { s?.d("wave_direction", it)?.toInt() },
                    periodoOnde = j?.let { s?.d("wave_period", it) },
                    tempAcqua = j?.let { s?.d("sea_surface_temperature", it) },
                    livelloMare = j?.let { s?.d("sea_level_height_msl", it) },
                    codiceTempo = m.d("weather_code", i)?.toInt(),
                    pioggiaMm = m.d("precipitation", i),
                    probPioggia = m.d("precipitation_probability", i)?.toInt(),
                    diGiorno = m.d("is_day", i)?.let { it > 0.5 },
                )
            }
            val offset = (meteo["utc_offset_seconds"] as? JsonPrimitive)?.intOrNull ?: 0
            return PrevisioneMeteo(lat, lon, offset, ore, trovaMaree(ore), adessoMillis)
        }
    }

    private class Colonne(radice: JsonObject) {
        private val orarie = radice["hourly"]?.jsonObject ?: throw ErroreMeteo("Risposta senza dati orari")
        val tempi: List<Long> = (orarie["time"] as? JsonArray)?.map { it.jsonPrimitive.doubleOrNull!!.toLong() }
            ?: throw ErroreMeteo("Risposta senza orari")

        fun d(nome: String, i: Int): Double? =
            ((orarie[nome] as? JsonArray)?.getOrNull(i) as? JsonPrimitive)?.doubleOrNull
    }
}
