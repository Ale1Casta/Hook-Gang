package it.hookgang.shared.astro

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

@Serializable
enum class TipoAstro { ALBA, TRAMONTO, LUNA_SORGE, LUNA_TRAMONTA, LUNA_TRANSITO_SUP, LUNA_TRANSITO_INF }

/** Un evento di sole o luna. Tempo in millisecondi dal 1/1/1970 (UTC). */
@Serializable
data class EventoAstro(val t: Long, val tipo: TipoAstro)

/**
 * Sole e luna calcolati sul telefono, senza rete. Formule semplificate di posizione
 * (le stesse di SunCalc e del sito Astronomy Answers): precisione di qualche minuto,
 * più che sufficiente per la pesca.
 */
object Astro {
    private const val RAD = PI / 180
    private const val GIORNO_MS = 86_400_000.0
    private const val J1970 = 2440588.0
    private const val J2000 = 2451545.0
    private const val OBLIQUITA = RAD * 23.4397

    /** Altezza dell'orizzonte per alba e tramonto del sole (rifrazione e disco). */
    private const val H0_SOLE = -0.833 * RAD

    /** Per la luna: parallasse meno rifrazione e semidiametro. */
    private const val H0_LUNA = 0.133 * RAD

    private const val PASSO_MS = 5 * 60 * 1000L

    private fun giorni(ms: Long) = ms / GIORNO_MS - 0.5 + J1970 - J2000

    private fun ascensioneRetta(l: Double, b: Double) =
        atan2(sin(l) * cos(OBLIQUITA) - tan(b) * sin(OBLIQUITA), cos(l))

    private fun declinazione(l: Double, b: Double) =
        asin(sin(b) * cos(OBLIQUITA) + cos(b) * sin(OBLIQUITA) * sin(l))

    private fun tempoSidereo(d: Double, lw: Double) = RAD * (280.16 + 360.9856235 * d) - lw

    private class Coordinate(val ra: Double, val dec: Double, val longitudineEclittica: Double)

    private fun sole(d: Double): Coordinate {
        val m = RAD * (357.5291 + 0.98560028 * d)
        val c = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        val l = m + c + RAD * 102.9372 + PI
        return Coordinate(ascensioneRetta(l, 0.0), declinazione(l, 0.0), l)
    }

    private fun luna(d: Double): Coordinate {
        val l0 = RAD * (218.316 + 13.176396 * d)
        val m = RAD * (134.963 + 13.064993 * d)
        val f = RAD * (93.272 + 13.229350 * d)
        val l = l0 + RAD * 6.289 * sin(m)
        val b = RAD * 5.128 * sin(f)
        return Coordinate(ascensioneRetta(l, b), declinazione(l, b), l)
    }

    /** Angolo orario normalizzato in (-π, π]: 0 al transito superiore, ±π a quello inferiore. */
    private fun angoloOrario(ms: Long, lat: Double, lon: Double, corpo: (Double) -> Coordinate): Pair<Double, Double> {
        val d = giorni(ms)
        val c = corpo(d)
        var h = tempoSidereo(d, RAD * -lon) - c.ra
        h = ((h + PI) % (2 * PI) + 2 * PI) % (2 * PI) - PI
        val phi = RAD * lat
        val altezza = asin(sin(phi) * sin(c.dec) + cos(phi) * cos(c.dec) * cos(h))
        return h to altezza
    }

    /** Altezza del sole sull'orizzonte, in gradi. */
    fun altezzaSole(ms: Long, lat: Double, lon: Double): Double = angoloOrario(ms, lat, lon, ::sole).second / RAD

    /** Altezza della luna sull'orizzonte, in gradi. */
    fun altezzaLuna(ms: Long, lat: Double, lon: Double): Double = angoloOrario(ms, lat, lon, ::luna).second / RAD

    /**
     * Fase lunare da 0 a 1: 0 luna nuova, 0,25 primo quarto, 0,5 piena, 0,75 ultimo quarto.
     */
    fun faseLunare(ms: Long): Double {
        val d = giorni(ms)
        val elongazione = luna(d).longitudineEclittica - sole(d).longitudineEclittica
        return ((elongazione / (2 * PI)) % 1.0 + 1.0) % 1.0
    }

    /** Frazione illuminata del disco lunare, da 0 a 1. */
    fun illuminazione(ms: Long): Double = (1 - cos(2 * PI * faseLunare(ms))) / 2

    /** Alba, tramonto, sorgere, tramonto e transiti della luna tra [da] e [a] (millisecondi), in ordine. */
    fun eventi(da: Long, a: Long, lat: Double, lon: Double): List<EventoAstro> {
        val risultato = mutableListOf<EventoAstro>()
        var t = da
        var precSole = angoloOrario(t, lat, lon, ::sole)
        var precLuna = angoloOrario(t, lat, lon, ::luna)
        while (t < a) {
            val t2 = t + PASSO_MS
            val sole2 = angoloOrario(t2, lat, lon, ::sole)
            val luna2 = angoloOrario(t2, lat, lon, ::luna)

            attraversa(t, t2, precSole.second - H0_SOLE, sole2.second - H0_SOLE)?.let { (tx, sale) ->
                risultato += EventoAstro(tx, if (sale) TipoAstro.ALBA else TipoAstro.TRAMONTO)
            }
            attraversa(t, t2, precLuna.second - H0_LUNA, luna2.second - H0_LUNA)?.let { (tx, sale) ->
                risultato += EventoAstro(tx, if (sale) TipoAstro.LUNA_SORGE else TipoAstro.LUNA_TRAMONTA)
            }
            val h1 = precLuna.first
            val h2 = luna2.first
            if (abs(h2 - h1) < PI) {
                // Passaggio per 0: transito superiore (la luna è a sud, più alta).
                attraversa(t, t2, h1, h2)?.let { (tx, sale) -> if (sale) risultato += EventoAstro(tx, TipoAstro.LUNA_TRANSITO_SUP) }
            } else if (h1 > 0 && h2 < 0) {
                // Salto da +π a -π: transito inferiore.
                val f = (PI - h1) / ((PI - h1) + (h2 + PI))
                risultato += EventoAstro(t + (f * PASSO_MS).toLong(), TipoAstro.LUNA_TRANSITO_INF)
            }
            precSole = sole2
            precLuna = luna2
            t = t2
        }
        return risultato.filter { it.t in da until a }.sortedBy { it.t }
    }

    /** Se il valore cambia segno tra t1 e t2, l'istante interpolato e se sta salendo. */
    private fun attraversa(t1: Long, t2: Long, v1: Double, v2: Double): Pair<Long, Boolean>? {
        if (v1 == v2 || (v1 < 0) == (v2 < 0)) return null
        val f = v1 / (v1 - v2)
        return (t1 + (f * (t2 - t1)).toLong()) to (v2 > v1)
    }

    /** Nome italiano della fase. */
    fun nomeFase(fase: Double): String = when {
        fase < 0.03 || fase >= 0.97 -> "Luna nuova"
        fase < 0.22 -> "Luna crescente"
        fase < 0.28 -> "Primo quarto"
        fase < 0.47 -> "Gibbosa crescente"
        fase < 0.53 -> "Luna piena"
        fase < 0.72 -> "Gibbosa calante"
        fase < 0.78 -> "Ultimo quarto"
        else -> "Luna calante"
    }
}
