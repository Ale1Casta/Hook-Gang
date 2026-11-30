package it.hookgang.shared.catalogo

import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Controlla che catalogo/specie.json sia valido prima di pubblicarlo su GitHub. */
class FileCatalogoTest {
    private val cartella = File("../catalogo")
    private val json = Json { ignoreUnknownKeys = false }

    @Test
    fun specieJsonEValidoECoerente() {
        val catalogo = json.decodeFromString<Catalogo>(File(cartella, "specie.json").readText())
        val versione = json.decodeFromString<VersioneCatalogo>(File(cartella, "versione.json").readText())

        assertEquals(versione.versione, catalogo.versione, "versione.json e specie.json devono avere la stessa versione")
        assertTrue(catalogo.specie.isNotEmpty())
        assertEquals(catalogo.specie.size, catalogo.specie.map { it.id }.toSet().size, "id duplicati")

        for (s in catalogo.specie) {
            assertTrue(s.mesiMigliori.all { it in 1..12 }, "${s.id}: mese non valido")
            s.foto?.let { assertTrue(File(cartella, it).isFile, "${s.id}: manca la foto $it") }
        }
    }
}
