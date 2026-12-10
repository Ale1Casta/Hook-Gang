package it.hookgang.shared.meteo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CondizioniTest {
    private fun prev(ore: List<OraMeteo>, mare: List<Double>? = null) = PrevisioneMeteo(0.0, 0.0, 0, ore, emptyList(), 0, mare)
    private fun ora(h: Int, onde: Double? = 0.3, vento: Double? = 8.0, raffiche: Double? = 12.0, pioggia: Double? = 0.0) =
        OraMeteo(t = h * 3600L, onde = onde, ventoKn = vento, raffiche = raffiche, pioggiaMm = pioggia)

    @Test
    fun precedentiSommaLaPioggiaEPrendeIlMassimo() {
        val ore = (0 until 96).map { h -> ora(h, onde = if (h == 30) 1.8 else 0.4, pioggia = if (h in 10..14) 3.0 else 0.0) }
        val p = assertNotNull(prev(ore).precedenti(daSec = 80 * 3600L))
        assertEquals(15.0, p.pioggiaMm)
        assertEquals(1.8, p.ondeMax)
        assertTrue(p.torbida)
        val calmo = assertNotNull(prev(ore.map { it.copy(onde = 0.4, pioggiaMm = 0.0) }).precedenti(80 * 3600L))
        assertFalse(calmo.torbida)
        assertNull(prev(ore.take(10)).precedenti(10 * 3600L))
    }

    @Test
    fun episodioDiMareMossoConUnOraTranquillaInMezzo() {
        val ore = (0 until 48).map { h -> ora(h, onde = if (h in 20..25 && h != 23) 1.6 else 0.5, vento = if (h == 26) 24.0 else 8.0) }
        val e = assertNotNull(prev(ore).episodioForte(adessoSec = 2 * 3600L))
        assertEquals(20 * 3600L, e.da)
        assertEquals(26 * 3600L, e.a)
        assertEquals("Mare mosso e vento forte", e.titolo)
        assertFalse(e.inCorso)
        assertFalse(e.oltre)
        // Già in corso.
        assertTrue(prev(ore).episodioForte(adessoSec = 22 * 3600L)!!.inCorso)
        // Una raffica isolata non basta: si passa al periodo dopo.
        val conRaffica = ore.mapIndexed { h, o -> if (h == 5) o.copy(raffiche = 35.0) else o }
        assertEquals(20 * 3600L, prev(conRaffica).episodioForte(adessoSec = 2 * 3600L)!!.da)
        // Troppo lontano.
        assertNull(prev(ore).episodioForte(adessoSec = 2 * 3600L, entroOre = 10))
    }

    @Test
    fun ventoDaTerraODalMare() {
        // Mare a ovest (da 202,5° a 337,5°), terra a est.
        val mare = List(16) { k -> if (k in 9..15) 1.0 else 0.0 }
        assertEquals(VentoCosta.DAL_MARE, Costa.tipo(mare, 270))
        assertEquals(VentoCosta.DA_TERRA, Costa.tipo(mare, 90))
        // Costa dritta nord-sud: a sud e a nord metà mare e metà terra.
        val dritta = mare.mapIndexed { k, v -> if (k == 0 || k == 8) 0.5 else v }
        assertEquals(VentoCosta.LUNGO_COSTA, Costa.tipo(dritta, 180))
        assertNull(Costa.tipo(List(16) { 1.0 }, 90)) // mare aperto
        assertNull(Costa.tipo(List(16) { 0.0 }, 90)) // entroterra
        assertEquals(48, Costa.punti(43.5, 10.3).size)
        val quote = List(48) { i -> if (i / 3 in 9..15) 0.0 else 12.0 }
        assertEquals(mare, Costa.mareDaAltitudini(quote))
    }
}
