package it.hookgang.shared.meteo

import kotlin.test.Test
import kotlin.test.assertEquals

class TempoTest {
    @Test
    fun descrizioniEdEmoji() {
        assertEquals("Sereno", Tempo.descrizione(0))
        assertEquals("🌙", Tempo.emoji(0, diGiorno = false))
        assertEquals("Temporale con grandine", Tempo.descrizione(99))
        assertEquals("⛈️", Tempo.emoji(95))
    }

    @Test
    fun ilGiornoPrendeIlMomentoPeggiore() {
        val ore = listOf(0, 1, 61, 2, 95).mapIndexed { i, c -> OraMeteo(t = i.toLong(), codiceTempo = c) }
        // Tutte "di giorno": vince il temporale.
        assertEquals(95, Tempo.delGiorno(ore) { 12 })
        val senzaTemporale = ore.dropLast(1)
        assertEquals(61, Tempo.delGiorno(senzaTemporale) { 12 })
    }

    @Test
    fun leggeICampiDaOpenMeteo() {
        val meteo = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"utc_offset_seconds":3600,"hourly":{"time":[0,3600],"weather_code":[3,63],"precipitation":[0,1.2],
            |"precipitation_probability":[10,80],"is_day":[0,1]}}""".trimMargin(),
        ) as kotlinx.serialization.json.JsonObject
        val p = OpenMeteoClient.unisci(0.0, 0.0, meteo, null, 0)
        assertEquals(63, p.ore[1].codiceTempo)
        assertEquals(1.2, p.ore[1].pioggiaMm)
        assertEquals(80, p.ore[1].probPioggia)
        assertEquals(false, p.ore[0].diGiorno)
    }
}
