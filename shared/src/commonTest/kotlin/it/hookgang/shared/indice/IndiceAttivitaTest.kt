package it.hookgang.shared.indice

import it.hookgang.shared.astro.Astro
import it.hookgang.shared.astro.TipoAstro
import it.hookgang.shared.meteo.EventoMarea
import it.hookgang.shared.meteo.OraMeteo
import it.hookgang.shared.meteo.PrevisioneMeteo
import it.hookgang.shared.meteo.TipoMarea
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IndiceAttivitaTest {
    private val lat = 45.65
    private val lon = 13.77
    /** 30/11/2026 00:00 UTC */
    private val inizio = 1_795_996_800L

    private fun previsione(ore: Int = 48, maree: List<EventoMarea> = emptyList(), ora: (Long) -> OraMeteo = { OraMeteo(it) }) =
        PrevisioneMeteo(lat, lon, 0, (0 until ore).map { ora(inizio + it * 3600L) }, maree, 0)

    @Test
    fun valoriTra0E100PerOgniOra() {
        val voci = IndiceAttivita.calcola(previsione())
        assertEquals(48, voci.size)
        assertTrue(voci.all { it.valore in 0..100 })
    }

    @Test
    fun ilPiccoSoloLunareCadeVicinoAUnTransito() {
        val voci = IndiceAttivita.calcola(previsione())
        val transiti = Astro.eventi(inizio * 1000, (inizio + 48 * 3600) * 1000, lat, lon)
            .filter { it.tipo == TipoAstro.LUNA_TRANSITO_SUP || it.tipo == TipoAstro.LUNA_TRANSITO_INF }
        val migliore = voci.maxBy { it.valore }
        val distanzaMin = transiti.minOf { kotlin.math.abs(it.t / 1000 - (migliore.t + 1800)) } / 60
        // Il massimo può anche essere a un'alba vicina al transito: entro 2 ore basta.
        assertTrue(distanzaMin <= 120 || Motivo.ALBA_TRAMONTO in migliore.motivi, "distanza $distanzaMin min")
        assertTrue(voci.any { Motivo.TRANSITO_LUNA in it.motivi })
    }

    @Test
    fun cambioMareaAlzaLIndice() {
        val t = inizio + 10 * 3600
        val senza = IndiceAttivita.calcola(previsione()).first { it.t == t }
        val con = IndiceAttivita.calcola(previsione(maree = listOf(EventoMarea(t + 1800, TipoMarea.ALTA, 0.3)))).first { it.t == t }
        assertTrue(con.valore > senza.valore)
        assertTrue(Motivo.CAMBIO_MAREA in con.motivi)
    }

    @Test
    fun mareMossoEVentoForteAbbassanoLIndice() {
        val calmo = IndiceAttivita.calcola(previsione(ora = { OraMeteo(it, onde = 0.3, ventoKn = 5.0) }))
        val burrasca = IndiceAttivita.calcola(previsione(ora = { OraMeteo(it, onde = 3.0, ventoKn = 35.0) }))
        calmo.zip(burrasca).forEach { (c, b) ->
            assertTrue(b.valore <= c.valore)
        }
        assertTrue(burrasca.all { Motivo.MARE_MOSSO in it.motivi && Motivo.VENTO_FORTE in it.motivi })
    }

    @Test
    fun pressioneInForteCalo() {
        val voci = IndiceAttivita.calcola(previsione(ora = { t -> OraMeteo(t, pressione = 1020.0 - (t - inizio) / 3600.0 * 2) }))
        assertTrue(voci.drop(3).all { Motivo.PRESSIONE_IN_CALO in it.motivi }, "6 hPa in 3 ore")
    }

    @Test
    fun pesiPersonalizzati() {
        // Fase che non conta e nessun periodo favorevole: ogni ora vale metà del giorno.
        val piatto = PesiIndice(faseMassimo = 60.0, faseMinimo = 60.0, oraMinima = 0.5, pesoTransito = 0.0, pesoSorgere = 0.0, pesoAlba = 0.0, pesoMarea = 0.0)
        assertTrue(IndiceAttivita.calcola(previsione(), piatto).all { it.valore == 30 })
    }

    @Test
    fun ilGiornoDipendeDallaFaseLunare() {
        // Luna nuova il 9 dicembre 2026, primo quarto il 17.
        val lunaNuova = 1_796_817_600_000L // 9/12 12:00 UTC
        val primoQuarto = 1_797_487_200_000L // 17/12 06:00 UTC
        assertTrue(IndiceAttivita.valoreFase(lunaNuova) >= 90, "${IndiceAttivita.valoreFase(lunaNuova)}")
        assertTrue(IndiceAttivita.valoreFase(primoQuarto) <= 30, "${IndiceAttivita.valoreFase(primoQuarto)}")
        // Quattro giorni dopo la luna nuova: attività media.
        val quattroDopo = lunaNuova + 4 * 86_400_000L
        assertEquals("media", IndiceAttivita.livello(IndiceAttivita.valoreFase(quattroDopo).toInt()))
    }

    @Test
    fun nessunOraSuperaIlValoreDelGiorno() {
        val voci = IndiceAttivita.calcola(previsione(ore = 72))
        voci.forEach { v -> assertTrue(v.valore <= IndiceAttivita.valoreFase(v.t * 1000 + 1_800_000).toInt() + 2, "${v.t}: ${v.valore}") }
        // Le ore morte restano sotto metà del giorno, le migliori ci si avvicinano.
        val perGiorno = voci.groupBy { it.t / 86_400 }
        perGiorno.values.forEach { g -> assertTrue(g.maxOf { it.valore } > 2 * g.minOf { it.valore }) }
    }

    @Test
    fun momentiMiglioriRaggruppaLeOreVicineAlMassimo() {
        val valori = listOf(10, 20, 70, 80, 75, 20, 10, 66, 10, 30, 30, 30)
        val voci = valori.mapIndexed { i, v -> VoceIndice(inizio + i * 3600L, v, if (v > 60) listOf(Motivo.TRANSITO_LUNA) else emptyList()) }
        val m = IndiceAttivita.momentiMigliori(voci)
        assertEquals(2, m.size)
        assertEquals(inizio + 2 * 3600, m[0].da)
        assertEquals(inizio + 5 * 3600, m[0].a)
        assertEquals(80, m[0].picco)
        assertEquals(66, m[1].picco)
        assertEquals(listOf(Motivo.TRANSITO_LUNA), m[0].motivi)
    }

    @Test
    fun giornataDebole() {
        val voci = (0 until 24).map { VoceIndice(inizio + it * 3600L, 15, emptyList()) }
        assertTrue(IndiceAttivita.momentiMigliori(voci).isEmpty())
    }
}
