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
            val pl = s.pesoLunghezza
            assertTrue(pl != null, "${s.id}: manca pesoLunghezza (FishBase)")
            assertTrue(pl.a in 0.001..0.1 && pl.b in 2.5..3.5, "${s.id}: pesoLunghezza fuori scala")
            s.foto?.let { assertTrue(File(cartella, it).isFile, "${s.id}: manca la foto $it") }
            assertTrue(s.nome.isNotBlank() && s.scientifico.isNotBlank(), "${s.id}: nome o nome scientifico vuoto")
            assertTrue(s.catture.all { Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}").matches(it) }, "${s.id}: uuid di cattura non valido")
        }

        // Un nome (o alias) e una cattura possono portare a una sola scheda, altrimenti il collegamento è ambiguo.
        val nomi = catalogo.specie.flatMap { s -> (listOf(s.nome) + s.alias).map { normalizzaNome(it) to s.id }.distinct() }
        val nomiDoppi = nomi.groupBy({ it.first }, { it.second }).filterValues { it.distinct().size > 1 }
        assertTrue(nomiDoppi.isEmpty(), "nomi o alias in più schede: $nomiDoppi")
        val cattureDoppie = catalogo.specie.flatMap { s -> s.catture.map { it to s.id } }.groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
        assertTrue(cattureDoppie.isEmpty(), "catture in più schede: $cattureDoppie")
    }
}
