package it.hookgang.shared.catalogo

import kotlin.test.Test
import kotlin.test.assertEquals

class RicercaSpecieTest {
    private val specie = listOf(
        Specie("spicara-maena", "Menola", "Spicara maena", esche = listOf("Coreano"), tecniche = listOf("Bolognese")),
        Specie("pagellus-erythrinus", "Pagello fragolino", "Pagellus erythrinus", esche = listOf("Gamberetto")),
        Specie("lithognathus-mormyrus", "Mormora", "Lithognathus mormyrus", esche = listOf("Coreano"), tecniche = listOf("Surfcasting")),
        Specie("spondyliosoma-cantharus", "Tanuta", "Spondyliosoma cantharus", esche = listOf("Cozza")),
    )

    private fun nomi(q: String) = specie.cerca(q).map { it.nome }

    @Test fun vuotaRestituisceTuttoInOrdineAlfabetico() =
        assertEquals(listOf("Menola", "Mormora", "Pagello fragolino", "Tanuta"), nomi("  "))

    @Test fun cercaPerNomeIgnorandoMaiuscole() = assertEquals(listOf("Tanuta"), nomi("TAN"))

    @Test fun cercaPerNomeScientifico() = assertEquals(listOf("Pagello fragolino"), nomi("erythr"))

    @Test fun cercaPerEsca() = assertEquals(listOf("Menola", "Mormora"), nomi("coreano"))

    @Test fun piuParoleDevonoEsserciTutte() = assertEquals(listOf("Mormora"), nomi("coreano surf"))

    @Test fun ignoraGliAccenti() = assertEquals(listOf("Menola"), nomi("mènola"))

    @Test fun nessunRisultato() = assertEquals(emptyList(), nomi("tonno"))
}
