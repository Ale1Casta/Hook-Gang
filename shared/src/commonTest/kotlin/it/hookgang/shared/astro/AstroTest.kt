package it.hookgang.shared.astro

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AstroTest {
    private val trieste = 45.65 to 13.77
    private val minuto = 60_000L

    private fun ms(anno: Int, mese: Int, giorno: Int, ora: Int, minuti: Int): Long {
        // Giorni dal 1/1/1970 (calendario gregoriano), senza librerie di date.
        val a = if (mese <= 2) anno - 1 else anno
        val era = a / 400
        val yoe = a - era * 400
        val doy = (153 * (mese + (if (mese > 2) -3 else 9)) + 2) / 5 + giorno - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val giorni = era * 146097L + doe - 719468
        return (giorni * 1440 + ora * 60 + minuti) * minuto
    }

    @Test
    fun faseLunareSuLunazioniNote() {
        // Luna piena 13/01/2025 22:27 UTC, luna nuova 29/01/2025 12:36 UTC.
        assertEquals(0.5, Astro.faseLunare(ms(2025, 1, 13, 22, 27)), 0.02)
        val nuova = Astro.faseLunare(ms(2025, 1, 29, 12, 36))
        assertTrue(nuova < 0.02 || nuova > 0.98, "luna nuova, fase=$nuova")
        assertTrue(Astro.illuminazione(ms(2025, 1, 13, 22, 27)) > 0.99)
    }

    @Test
    fun albaETramontoAlSolstizioATrieste() {
        val giorno = ms(2026, 6, 21, 0, 0)
        val eventi = Astro.eventi(giorno, giorno + 86_400_000, trieste.first, trieste.second)
        val alba = eventi.single { it.tipo == TipoAstro.ALBA }.t
        val tramonto = eventi.single { it.tipo == TipoAstro.TRAMONTO }.t
        // Trieste: alba 5:13 e tramonto 20:57 ora legale (3:13 e 18:57 UTC), con 10 minuti di tolleranza.
        assertTrue(abs(alba - ms(2026, 6, 21, 3, 13)) < 10 * minuto, "alba ${(alba - giorno) / minuto} min")
        assertTrue(abs(tramonto - ms(2026, 6, 21, 18, 57)) < 10 * minuto, "tramonto ${(tramonto - giorno) / minuto} min")
    }

    @Test
    fun transitiLunariCoerenti() {
        val giorno = ms(2026, 11, 30, 0, 0)
        val (lat, lon) = trieste
        val eventi = Astro.eventi(giorno, giorno + 3 * 86_400_000L, lat, lon)
        val sup = eventi.filter { it.tipo == TipoAstro.LUNA_TRANSITO_SUP }
        val inf = eventi.filter { it.tipo == TipoAstro.LUNA_TRANSITO_INF }
        // Circa uno al giorno ciascuno (il giorno lunare dura ~24 h 50 min).
        assertTrue(sup.size in 2..3 && inf.size in 2..3, "sup=${sup.size} inf=${inf.size}")
        // Al transito superiore la luna è al punto più alto: un'ora prima e dopo è più bassa.
        sup.forEach { e ->
            val h = Astro.altezzaLuna(e.t, lat, lon)
            assertTrue(h > Astro.altezzaLuna(e.t - 60 * minuto, lat, lon))
            assertTrue(h > Astro.altezzaLuna(e.t + 60 * minuto, lat, lon))
        }
        // Al sorgere l'altezza è circa zero.
        eventi.filter { it.tipo == TipoAstro.LUNA_SORGE }.forEach { e ->
            assertEquals(0.0, Astro.altezzaLuna(e.t, lat, lon), 0.5)
        }
        assertEquals(eventi.sortedBy { it.t }, eventi)
    }

    @Test
    fun nomiDelleFasi() {
        assertEquals("Luna nuova", Astro.nomeFase(0.0))
        assertEquals("Luna piena", Astro.nomeFase(0.5))
        assertEquals("Primo quarto", Astro.nomeFase(0.25))
    }
}
