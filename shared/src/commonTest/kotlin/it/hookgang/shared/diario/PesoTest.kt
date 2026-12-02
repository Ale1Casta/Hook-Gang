package it.hookgang.shared.diario

import it.hookgang.shared.catalogo.PesoLunghezza
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.gruppo.CatturaGruppo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PesoTest {
    private val orata = Specie(
        id = "sparus-aurata", nome = "Orata", tagliaComuneCm = listOf(25, 40), tagliaMaxCm = 70,
        pesoLunghezza = PesoLunghezza(0.01202, 3.02),
    )
    private val ora = 3_600_000L
    private val giorno: (Long) -> Long = { it / (24 * ora) }

    @Test
    fun stimaDallaMisura() {
        val kg = orata.pesoStimatoKg(30.0)!!
        assertTrue(kg in 0.33..0.37, "orata di 30 cm: $kg kg")
        assertNull(orata.copy(pesoLunghezza = null).pesoStimatoKg(30.0))
        assertEquals("circa 0,2–0,83 kg (max ~4,5 kg)", orata.pesoTipicoTesto)
    }

    @Test
    fun testoDelPeso() {
        assertEquals("80 g", Peso.testo(0.081))
        assertEquals("0,35 kg", Peso.testo(0.349))
        assertEquals("1,3 kg", Peso.testo(1.26))
        assertEquals("12 kg", Peso.testo(12.4))
    }

    private fun voce(oraDelGiorno: Long, kg: Double?, numero: Int = 1, rilasciati: Boolean = false, corrente: Boolean = false) =
        Peso.Voce(oraDelGiorno * ora, numero, rilasciati, kg, null, orata, corrente)

    @Test
    fun usciteDiCinqueOre() {
        val u = Peso.uscite(listOf(voce(6, 1.0), voce(10, 1.0), voce(11, 1.0), voce(30, 1.0)), giorno)
        assertEquals(listOf(2, 1, 1), u.map { it.size })
    }

    @Test
    fun avvisoSopraCinqueChili() {
        val voci = listOf(voce(6, 2.0), voce(7, 2.0), voce(8, 1.5, corrente = true))
        assertNotNull(Peso.avvisoLimite(voci, giorno))
        // I pesci liberati non contano.
        assertNull(Peso.avvisoLimite(listOf(voce(6, 2.0), voce(7, 2.0, rilasciati = true), voce(8, 1.5, corrente = true)), giorno))
        // Un'altra uscita (oltre 5 ore) non si somma.
        assertNull(Peso.avvisoLimite(listOf(voce(1, 4.0), voce(7, 2.0, corrente = true)), giorno))
        // Un solo pesce più pesante del limite è permesso.
        assertNull(Peso.avvisoLimite(listOf(voce(6, 7.0, corrente = true)), giorno))
    }

    @Test
    fun avvisoConStima() {
        // 10 orate di almeno 35 cm: oltre 5 kg anche senza bilancia.
        val v = Peso.Voce(6 * ora, 10, false, null, 35.0, orata, corrente = true)
        assertTrue(Peso.avvisoLimite(listOf(v), giorno)!!.contains("circa"))
    }

    private fun gruppo(id: String, numero: Int, kg: Double?, cm: Double?, data: Long = 0) = CatturaGruppo(
        id = id, profiloId = "p", nome = "Ale", specieId = "sparus-aurata", specieLibera = null, numero = numero,
        rilasciati = 0, lunghezzaCm = cm, pesoKg = kg, dataOra = data, urlFoto = null,
    )

    @Test
    fun pesceRecord() {
        val catture = listOf(
            gruppo("a", 1, 1.5, null),
            gruppo("b", 1, null, 50.0),          // ~1,7 kg stimati
            gruppo("c", 3, 9.0, 40.0),           // più pesci: non conta
            gruppo("d", 1, 0.5, null, data = 100),
        )
        val r = Peso.piuGrande(catture, { orata }, da = null)!!
        assertEquals("b", r.cattura.id)
        assertTrue(r.stimato)
        assertEquals("d", Peso.piuGrande(catture, { orata }, da = 50)!!.cattura.id)
    }
}
