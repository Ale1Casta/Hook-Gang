package it.hookgang.shared.indice

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Controlla config/indice.json prima di pubblicarlo: niente nomi sbagliati, valori sensati. */
class FilePesiTest {
    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun indiceJsonValido() {
        val testo = File("../config/indice.json").readText()
        val chiavi = Json.parseToJsonElement(testo).jsonObject.keys.filterNot { it.startsWith("_") }
        val note = PesiIndice.serializer().descriptor.let { d -> (0 until d.elementsCount).map(d::getElementName) }
        assertEquals(emptyList(), chiavi - note.toSet(), "chiavi sconosciute (errore di battitura?)")

        val pesi = Json { ignoreUnknownKeys = true }.decodeFromString<PesiIndice>(testo)
        assertTrue(pesi.versione >= 1)
        assertTrue(pesi.pesoFaseMinimo in 0.0..1.0)
        assertTrue(pesi.sogliaCaloPressione < 0)
        assertTrue(pesi.ondeMassimeM > pesi.sogliaOndeM && pesi.ventoMassimoKn > pesi.sogliaVentoKn)
    }
}
