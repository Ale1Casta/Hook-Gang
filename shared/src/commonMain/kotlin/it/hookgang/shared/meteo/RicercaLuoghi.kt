package it.hookgang.shared.meteo

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs

@Serializable
data class Luogo(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    val admin1: String? = null,
    val admin2: String? = null,
    /** Che cos'è, quando non è un centro abitato: "Porticciolo", "Spiaggia", "Molo"… */
    val tipo: String? = null,
) {
    /** "Porticciolo · Trieste, Friuli Venezia Giulia, Italia" */
    val dettaglio: String
        get() = listOfNotNull(tipo, listOfNotNull(admin2, admin1, country).distinct().joinToString(", ").ifEmpty { null })
            .joinToString(" · ")
}

@Serializable
private data class RispostaLuoghi(val results: List<Luogo> = emptyList())

/**
 * Ricerca di luoghi per nome. Prima Photon, costruito sui dati di OpenStreetMap e pensato per
 * la ricerca mentre si scrive: trova anche porticcioli, moli, spiagge e scogliere. Se non risponde,
 * l'API Geocoding di Open-Meteo, che conosce solo le località abitate. Entrambi gratuiti e senza chiave.
 */
class RicercaLuoghi(
    private val http: HttpClient = HttpClient(),
    private val urlPhoton: String = "https://photon.komoot.io/api/",
    private val urlOpenMeteo: String = "https://geocoding-api.open-meteo.com/v1/search",
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** [vicinoLat]/[vicinoLon]: a parità di nome, prima i risultati vicini a questo punto. */
    suspend fun cerca(nome: String, quanti: Int = 10, vicinoLat: Double? = null, vicinoLon: Double? = null): List<Luogo> {
        val testo = nome.trim()
        if (testo.length < 2) return emptyList()
        val photon = try {
            cercaPhoton(testo, quanti, vicinoLat, vicinoLon)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (!photon.isNullOrEmpty()) return photon
        return cercaOpenMeteo(testo, quanti)
    }

    private suspend fun cercaPhoton(testo: String, quanti: Int, lat: Double?, lon: Double?): List<Luogo> {
        val risposta = http.get(urlPhoton) {
            parameter("q", testo)
            parameter("limit", quanti)
            if (lat != null && lon != null) {
                parameter("lat", lat)
                parameter("lon", lon)
            }
        }
        if (!risposta.status.isSuccess()) throw ErroreMeteo("Ricerca non disponibile (${risposta.status.value})")
        return leggiPhoton(risposta.bodyAsText())
    }

    internal fun leggiPhoton(testo: String): List<Luogo> {
        val risultati = json.parseToJsonElement(testo).jsonObject["features"]?.jsonArray.orEmpty().mapNotNull { f ->
            val p = f.jsonObject["properties"]?.jsonObject ?: return@mapNotNull null
            val c = f.jsonObject["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: return@mapNotNull null
            fun s(chiave: String) = p.testo(chiave)
            val nome = s("name") ?: return@mapNotNull null
            Luogo(
                name = nome,
                latitude = c[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null,
                longitude = c[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null,
                country = s("country"),
                admin1 = s("state"),
                admin2 = s("city") ?: s("county"),
                tipo = TIPI[s("osm_value")],
            )
        }
        // Lo stesso posto compare spesso due volte (per esempio il porticciolo e la località omonima).
        val unici = mutableListOf<Luogo>()
        risultati.forEach { l ->
            val doppione = unici.any {
                it.name.substringBefore(" / ") == l.name.substringBefore(" / ") &&
                    abs(it.latitude - l.latitude) < 0.005 && abs(it.longitude - l.longitude) < 0.005
            }
            if (!doppione) unici += l
        }
        return unici.sortedBy { if (it.country == "Italia") 0 else 1 }
    }

    private suspend fun cercaOpenMeteo(testo: String, quanti: Int): List<Luogo> {
        val risposta = http.get(urlOpenMeteo) {
            parameter("name", testo)
            parameter("count", quanti)
            parameter("language", "it")
            parameter("format", "json")
        }
        if (!risposta.status.isSuccess()) throw ErroreMeteo("Ricerca non disponibile (${risposta.status.value})")
        // L'Italia per prima: è dove si pesca di solito.
        return json.decodeFromString<RispostaLuoghi>(risposta.bodyAsText()).results
            .sortedBy { if (it.country == "Italia") 0 else 1 }
    }

    private companion object {
        fun JsonObject.testo(chiave: String) = get(chiave)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

        /** Tipi di OpenStreetMap utili a chi pesca; per città e paesi non serve dirlo. */
        val TIPI = mapOf(
            "marina" to "Porticciolo",
            "harbour" to "Porto",
            "slipway" to "Scivolo",
            "pier" to "Molo",
            "breakwater" to "Diga",
            "groyne" to "Pennello",
            "beach" to "Spiaggia",
            "bay" to "Baia",
            "cape" to "Capo",
            "cliff" to "Scogliera",
            "reef" to "Scogli",
            "islet" to "Isolotto",
            "island" to "Isola",
            "lighthouse" to "Faro",
            "river" to "Fiume",
            "stream" to "Torrente",
            "lake" to "Lago",
            "water" to "Specchio d'acqua",
            "lagoon" to "Laguna",
            "locality" to "Località",
            "peninsula" to "Penisola",
            "strait" to "Stretto",
            "fishing" to "Pesca",
        )
    }
}
