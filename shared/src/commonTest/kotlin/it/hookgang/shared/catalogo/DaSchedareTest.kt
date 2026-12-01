package it.hookgang.shared.catalogo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DaSchedareTest {
    private fun c(uuid: String, nome: String?, persona: String, data: Long, foto: String? = null) =
        DaSchedare.Cattura(uuid, nome, persona, numero = 1, dataOra = data, urlFoto = foto)

    @Test
    fun stessoNomeInsiemeSconosciuteUnaPerUna() {
        val voci = DaSchedare.raggruppa(
            listOf(
                c("a", "Sarago", "Ale", 10),
                c("b", " sarago ", "Marco", 30, foto = "x"),
                c("c", SPECIE_SCONOSCIUTA, "Ale", 20, foto = "y"),
                c("d", SPECIE_SCONOSCIUTA, "Marco", 5, foto = "z"),
            )
        )
        assertEquals(listOf("Sarago", SPECIE_SCONOSCIUTA, SPECIE_SCONOSCIUTA), voci.map { it.nome })
        assertEquals(listOf("Marco", "Ale"), voci[0].persone)
        assertTrue(voci[1].sconosciuta && voci[1].catture.single().uuid == "c")
    }

    @Test
    fun testoConIdentificativiEFoto() {
        val voci = DaSchedare.raggruppa(listOf(c("u1", SPECIE_SCONOSCIUTA, "Ale", 10, foto = "x")))
        val t = DaSchedare.testo(voci, "Hook Gang", "01/12/2026", { "d$it" }) { "1-${it.uuid}.jpg" }
        assertTrue("1. Specie sconosciuta (da riconoscere dalla foto) · 1 cattura, 1 pesce · Ale · ultima d10" in t, t)
        assertTrue("catture: u1" in t && "foto: 1-u1.jpg" in t, t)
    }

    @Test
    fun collegamentoPerNomeAliasOFoto() {
        val cat = Catalogo(1, listOf(Specie("s", "Sarago maggiore", alias = listOf("Sarago")), Specie("o", "Orata", catture = listOf("u9"))))
        assertEquals("s", cat.specieDaSchedare("u1", "  SARAGO ")?.id)
        assertEquals("o", cat.specieDaSchedare("u9", SPECIE_SCONOSCIUTA)?.id)
        assertEquals(null, cat.specieDaSchedare("u2", SPECIE_SCONOSCIUTA))
    }
}
