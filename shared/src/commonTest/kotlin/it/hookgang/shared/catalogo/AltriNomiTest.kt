package it.hookgang.shared.catalogo

import it.hookgang.shared.diario.avvisoProtetta
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AltriNomiTest {
    @Test
    fun togliePluraliEDoppioni() {
        val s = Specie(id = "x", nome = "Spigola", alias = listOf("spigole", "branzino", "branzini", "bransin", "spigola comune"))
        assertEquals(listOf("branzino", "bransin", "spigola comune"), s.altriNomi)
        val t = Specie(id = "y", nome = "Tordo nero", alias = listOf("tordo", "tordi", "tordi neri", "merlo"))
        assertEquals(listOf("tordo", "merlo"), t.altriNomi)
    }

    @Test
    fun avvisaSoloSeProtettaENonRilasciata() {
        val v = Specie(id = "v", nome = "Verdesca", protetta = true)
        assertNotNull(avvisoProtetta(v, rilasciati = false))
        assertNull(avvisoProtetta(v, rilasciati = true))
        assertNull(avvisoProtetta(Specie(id = "o", nome = "Orata"), rilasciati = false))
        assertEquals("Protetta: si libera", v.misuraMinimaTesto)
    }
}
