package it.hookgang.shared.meteo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Aggiunte alla previsione: com'era il mare nei giorni prima, l'avviso di vento o mare forte e se il
 * vento arriva da terra o dal mare. La web app ha le stesse regole in web/src/dati/condizioni.ts.
 */

// ------------------------------------------------------------------ giorni prima

/** Pioggia, onde e vento nelle ore prima di un momento. */
data class Precedenti(
    val pioggiaMm: Double?,
    val ondeMax: Double?,
    val ventoMax: Double?,
    /** Abbastanza pioggia o mare da rendere l'acqua torbida sottocosta. */
    val torbida: Boolean,
)

const val PIOGGIA_TORBIDA_MM = 10.0
const val ONDE_TORBIDA_M = 1.5

/** Condizioni nelle [ore] prima di [daSec]; null se mancano quasi tutti i dati. */
fun PrevisioneMeteo.precedenti(daSec: Long, ore: Int = 72): Precedenti? {
    val finestra = this.ore.filter { it.t >= daSec - ore * 3600L && it.t < daSec }
    if (finestra.size < ore / 2) return null
    val pioggia = finestra.mapNotNull { it.pioggiaMm }.takeIf { it.isNotEmpty() }?.sum()
    val onde = finestra.mapNotNull { it.onde }.maxOrNull()
    val vento = finestra.mapNotNull { it.ventoKn }.maxOrNull()
    if (pioggia == null && onde == null && vento == null) return null
    return Precedenti(pioggia, onde, vento, (pioggia ?: 0.0) >= PIOGGIA_TORBIDA_MM || (onde ?: 0.0) >= ONDE_TORBIDA_M)
}

// ------------------------------------------------------------------ vento o mare forte

const val ONDE_MOSSO_M = 1.25
const val ONDE_AGITATO_M = 2.5
const val VENTO_FORTE_KN = 22.0
const val RAFFICHE_FORTI_KN = 30.0

/** Un periodo di ore consecutive con mare mosso o vento forte. */
data class Episodio(
    val da: Long,
    /** Ultima ora del periodo (inclusa). */
    val a: Long,
    val ondeMax: Double?,
    val ventoMax: Double?,
    val raffiche: Double?,
    /** Il periodo è già cominciato. */
    val inCorso: Boolean,
    /** Continua oltre la fine della previsione. */
    val oltre: Boolean,
) {
    val mareMosso: Boolean get() = (ondeMax ?: 0.0) >= ONDE_MOSSO_M
    val mareAgitato: Boolean get() = (ondeMax ?: 0.0) >= ONDE_AGITATO_M
    val ventoForte: Boolean get() = (ventoMax ?: 0.0) >= VENTO_FORTE_KN || (raffiche ?: 0.0) >= RAFFICHE_FORTI_KN

    val titolo: String
        get() {
            val mare = when { mareAgitato -> "Mare agitato"; mareMosso -> "Mare mosso"; else -> null }
            return when {
                mare != null && ventoForte -> "$mare e vento forte"
                mare != null -> mare
                else -> "Vento forte"
            }
        }
}

private fun OraMeteo.forte() =
    (onde ?: 0.0) >= ONDE_MOSSO_M || (ventoKn ?: 0.0) >= VENTO_FORTE_KN || (raffiche ?: 0.0) >= RAFFICHE_FORTI_KN

/**
 * Il primo periodo di mare mosso o vento forte da adesso alle prossime [entroOre] ore (o già in corso).
 * Un'ora sola (per esempio una raffica) non basta: servono almeno due ore, salvo mare agitato.
 */
fun PrevisioneMeteo.episodioForte(adessoSec: Long, entroOre: Int = 72): Episodio? {
    val future = ore.filter { it.t > adessoSec - 3600 }
    var da = 0
    while (true) {
        val inizio = (da until future.size).firstOrNull { future[it].forte() } ?: return null
        if (future[inizio].t > adessoSec + entroOre * 3600L) return null
        var fine = inizio
        // Un'ora tranquilla in mezzo non spezza il periodo.
        while (true) {
            val prossima = (fine + 1 until minOf(fine + 3, future.size)).firstOrNull { future[it].forte() } ?: break
            fine = prossima
        }
        val tratto = future.subList(inizio, fine + 1)
        if (tratto.count { it.forte() } >= 2 || tratto.any { (it.onde ?: 0.0) >= ONDE_AGITATO_M }) {
            return episodio(tratto, adessoSec, oltre = fine == future.lastIndex)
        }
        da = fine + 1
    }
}

private fun episodio(tratto: List<OraMeteo>, adessoSec: Long, oltre: Boolean): Episodio {
    return Episodio(
        da = tratto.first().t,
        a = tratto.last().t,
        ondeMax = tratto.mapNotNull { it.onde }.maxOrNull(),
        ventoMax = tratto.mapNotNull { it.ventoKn }.maxOrNull(),
        raffiche = tratto.mapNotNull { it.raffiche }.maxOrNull(),
        inCorso = tratto.first().t <= adessoSec,
        oltre = oltre,
    )
}

// ------------------------------------------------------------------ vento da terra o dal mare

enum class VentoCosta(val testo: String) {
    DA_TERRA("Da terra: sottocosta mare più calmo"),
    DAL_MARE("Dal mare: onda e risacca sottocosta"),
    LUNGO_COSTA("Lungo la costa"),
}

object Costa {
    const val DIREZIONI = 16
    private val DISTANZE_KM = listOf(0.4, 1.0, 2.0)

    /** Punti in cui chiedere l'altitudine: 16 direzioni × 3 distanze, in ordine. */
    fun punti(lat: Double, lon: Double): List<Pair<Double, Double>> = buildList {
        val kmLon = 111.32 * cos(lat * PI / 180)
        for (k in 0 until DIREZIONI) {
            val a = k * 2 * PI / DIREZIONI
            for (d in DISTANZE_KM) add(lat + d / 111.32 * cos(a) to lon + d / kmLon * sin(a))
        }
    }

    /** Dalle altitudini (0 m = mare) alla quota di mare per direzione. */
    fun mareDaAltitudini(altitudini: List<Double?>): List<Double>? {
        if (altitudini.size != DIREZIONI * DISTANZE_KM.size) return null
        return (0 until DIREZIONI).map { k ->
            val valori = altitudini.subList(k * DISTANZE_KM.size, (k + 1) * DISTANZE_KM.size).filterNotNull()
            if (valori.isEmpty()) 0.0 else valori.count { it <= 0.0 }.toDouble() / valori.size
        }
    }

    /** Il punto è vicino alla costa (c'è sia mare sia terra attorno). */
    fun sullaCosta(mare: List<Double>?): Boolean =
        mare != null && mare.size == DIREZIONI && !mare.all { it >= 0.67 } && !mare.all { it <= 0.33 }

    /** Il vento che arriva da [gradi] soffia da terra, dal mare o lungo la costa? Null in mare aperto o nell'entroterra. */
    fun tipo(mare: List<Double>?, gradi: Int?): VentoCosta? {
        if (mare == null || gradi == null || !sullaCosta(mare)) return null
        val k = ((((gradi % 360) + 360) % 360) / (360.0 / DIREZIONI)).roundToInt() % DIREZIONI
        val v = 0.5 * mare[k] + 0.25 * mare[(k + 1) % DIREZIONI] + 0.25 * mare[(k + DIREZIONI - 1) % DIREZIONI]
        return when {
            v >= 0.67 -> VentoCosta.DAL_MARE
            v <= 0.33 -> VentoCosta.DA_TERRA
            else -> VentoCosta.LUNGO_COSTA
        }
    }
}
