package it.hookgang.shared.mappa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MappaLuoghiTest {
    private fun p(id: String, lat: Double, lon: Double, tipo: TipoPunto = TipoPunto.CATTURA, mio: Boolean = false, data: Long = 0) =
        PuntoMappa(id, lat, lon, tipo, mio, data, numero = 1, titolo = "Orata", persona = "Ale")

    private val diga = SpotMappa(1, "Diga", 45.6800, 13.7500)

    @Test
    fun distanzaInMetri() {
        // Un millesimo di grado di latitudine è circa 111 m.
        val d = MappaLuoghi.distanzaM(45.0, 13.0, 45.001, 13.0)
        assertTrue(d in 110.0..112.5, "$d")
    }

    @Test
    fun lePosizioniVicineAlloSpotSiUnisconoNelloSpot() {
        val punti = listOf(
            p("a", 45.6801, 13.7501), // ~14 m dallo spot
            p("b", 45.6800, 13.7500, TipoPunto.PRIVATA, mio = true),
            p("c", 45.6900, 13.7500), // ~1,1 km
            p("d", 45.6902, 13.7501, TipoPunto.VUOTA), // ~23 m da c
        )
        val luoghi = MappaLuoghi.raggruppa(punti, listOf(diga, SpotMappa(2, "Molo", 45.70, 13.80)))
        val allaDiga = luoghi.single { it.spot?.id == 1L }
        assertEquals(setOf("a", "b"), allaDiga.punti.map { it.id }.toSet())
        assertEquals(TipoPunto.CATTURA, allaDiga.tipo, "verde se c'è almeno una cattura")
        assertNull(luoghi.single { it.spot?.id == 2L }.tipo, "spot senza catture")
        val libero = luoghi.single { it.spot == null }
        assertEquals(setOf("c", "d"), libero.punti.map { it.id }.toSet())
    }

    @Test
    fun filtriPerTipoPersonaEPeriodo() {
        val punti = listOf(
            p("mia", 45.0, 13.0, mio = true, data = 100),
            p("altrui", 45.0, 13.0, data = 100),
            p("vuota", 45.0, 13.0, TipoPunto.VUOTA, data = 100),
            p("privata", 45.0, 13.0, TipoPunto.PRIVATA, mio = true, data = 10),
        )
        assertEquals(4, MappaLuoghi.filtra(punti, FiltriMappa(), null).size)
        assertEquals(listOf("mia", "privata"), MappaLuoghi.filtra(punti, FiltriMappa(soloMie = true), null).map { it.id })
        assertEquals(listOf("mia", "altrui"), MappaLuoghi.filtra(punti, FiltriMappa(senzaCatture = false, private = false), null).map { it.id })
        assertEquals(3, MappaLuoghi.filtra(punti, FiltriMappa(), da = 50).size)
    }
}
