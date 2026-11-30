package it.hookgang.app.ui.meteo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.hookgang.app.ui.Formati
import it.hookgang.shared.astro.Astro
import it.hookgang.shared.astro.TipoAstro
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val SOLE = Color(0xFFF2B33D)
private val LUNA_CHIARA = Color(0xFFFFF4CC)
private val LUNA_SCURA = Color(0xFF3B4357)
private val CIELO_GIORNO = Color(0xFFD9EAFB)
private val CIELO_CREPUSCOLO = Color(0xFF8FA5C6)
private val CIELO_NOTTE = Color(0xFF2E3546)
private val TESTO_GIORNO = Color(0xFF1C2B3D)
private val TESTO_NOTTE = Color(0xFFE6EAF2)

private const val PASSO_MS = 10 * 60_000L
private const val GIORNO_MS = 24 * 3600_000L

/** Sole e luna di un giorno calcolati una volta: eventi e fasce in cui stanno sopra l'orizzonte. */
private class GiornoAstro(val inizio: Long, private val lat: Double, private val lon: Double) {
    val eventi = Astro.eventi(inizio, inizio + GIORNO_MS, lat, lon)
    val sole = fasce { Astro.altezzaSole(it, lat, lon) > -0.833 }

    /** Crepuscolo civile: il sole è sotto l'orizzonte ma meno di 6°, c'è ancora luce. */
    val chiaro = fasce { Astro.altezzaSole(it, lat, lon) > -6.0 }
    val luna = fasce { Astro.altezzaLuna(it, lat, lon) > 0.125 }
    val fase = Astro.faseLunare(inizio + GIORNO_MS / 2)
    val illuminata = Astro.illuminazione(inizio + GIORNO_MS / 2)
    val minutiLuce = sole.sumOf { it.second - it.first } / 60_000

    /** Mezzogiorno vero: quando il sole è più alto. */
    val mezzogiorno: Long = run {
        var migliore = inizio
        var t = inizio
        while (t <= inizio + GIORNO_MS) {
            if (Astro.altezzaSole(t, lat, lon) > Astro.altezzaSole(migliore, lat, lon)) migliore = t
            t += PASSO_MS
        }
        (migliore - PASSO_MS..migliore + PASSO_MS step 60_000L).maxBy { Astro.altezzaSole(it, lat, lon) }
    }

    fun primo(tipo: TipoAstro) = eventi.firstOrNull { it.tipo == tipo }?.t
    fun ora(tipo: TipoAstro) = eventi.filter { it.tipo == tipo }.joinToString(", ") { Formati.ora(it.t) }.ifEmpty { "—" }
    fun soleSu(t: Long) = Astro.altezzaSole(t, lat, lon) > -0.833

    /** Intervalli [da, a) del giorno in cui vale la condizione, campionati ogni 10 minuti. */
    private fun fasce(sopra: (Long) -> Boolean): List<Pair<Long, Long>> {
        val risultato = mutableListOf<Pair<Long, Long>>()
        var da: Long? = null
        var t = inizio
        while (t <= inizio + GIORNO_MS) {
            val su = sopra(t)
            if (su && da == null) da = t
            if ((!su || t == inizio + GIORNO_MS) && da != null) { risultato += da to t; da = null }
            t += PASSO_MS
        }
        return risultato
    }
}

/**
 * Sole e luna come un quadrante di 24 ore: mezzanotte in basso, mezzogiorno in alto, la mattina a sinistra
 * e la sera a destra (come li vede chi guarda a sud). Dentro, il cielo del giorno, del crepuscolo e della
 * notte; intorno, l'anello della luna sopra l'orizzonte con i due transiti; al centro la fase lunare.
 * La lancetta è l'ora scelta nei grafici.
 */
@Composable
fun SoleELuna(inizio: Long, lat: Double, lon: Double, selezionata: Long) {
    val g = remember(inizio, lat, lon) { GiornoAstro(inizio, lat, lon) }
    val colori = MaterialTheme.colorScheme
    val coloreLuna = colori.tertiary

    Card(colors = CardDefaults.cardColors(containerColor = colori.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sole e luna", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    "${Astro.nomeFase(g.fase)} · ${(g.illuminata * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = colori.onSurfaceVariant,
                )
            }
            Quadrante(g, selezionata, coloreLuna)
            HorizontalDivider()
            Row {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Voce(Pallino(coloreLuna, LUNA_CHIARA), "Transito sopra", g.ora(TipoAstro.LUNA_TRANSITO_SUP))
                    Voce(Pallino(coloreLuna), "Luna sorge", g.ora(TipoAstro.LUNA_SORGE))
                }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Voce(Pallino(coloreLuna, LUNA_SCURA), "Transito sotto", g.ora(TipoAstro.LUNA_TRANSITO_INF))
                    Voce(Pallino(coloreLuna), "Luna tramonta", g.ora(TipoAstro.LUNA_TRAMONTA))
                }
            }
        }
    }
}

/** Il segno della legenda: un trattino come l'anello della luna, o un pallino come i transiti. */
private class Pallino(val anello: Color, val riempimento: Color? = null)

@Composable
private fun Voce(pallino: Pallino, etichetta: String, valore: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
            if (pallino.riempimento == null) {
                Box(Modifier.size(width = 14.dp, height = 5.dp).clip(CircleShape).background(pallino.anello))
            } else {
                Box(Modifier.size(12.dp).clip(CircleShape).background(pallino.riempimento).border(1.5.dp, pallino.anello, CircleShape))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            etichetta,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(valore, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Quadrante(g: GiornoAstro, selezionata: Long, coloreLuna: Color) {
    val colori = MaterialTheme.colorScheme
    val misuratore = rememberTextMeasurer()
    val testo = colori.onSurfaceVariant
    val forte = colori.onSurface
    val sfondoCarta = colori.surfaceContainerHigh
    val bordo = colori.outlineVariant
    val contorno = colori.outline
    val angoloSel by animateFloatAsState(angolo(selezionata - g.inizio), label = "lancetta")
    val soleSu = g.soleSu(selezionata)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(236.dp)
            .semantics {
                contentDescription = "Quadrante di sole e luna. Alba ${g.ora(TipoAstro.ALBA)}, " +
                    "tramonto ${g.ora(TipoAstro.TRAMONTO)}, ora scelta ${Formati.ora(selezionata)}"
            },
    ) {
        val r = 76.dp.toPx() // il cielo
        val rLuna = r + 9.dp.toPx()
        val sLuna = 6.dp.toPx()
        val c = Offset(size.width / 2, 24.dp.toPx() + rLuna + sLuna)

        fun punto(raggio: Float, gradi: Float) =
            Offset(c.x + raggio * cos(gradi * PI.toFloat() / 180), c.y + raggio * sin(gradi * PI.toFloat() / 180))

        fun settore(colore: Color, da: Long, a: Long) = drawArc(
            colore, angolo(da - g.inizio), (a - da) / 240_000f, useCenter = true,
            topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r),
        )

        fun anello(colore: Color, da: Float, ampiezza: Float) = drawArc(
            colore, da, ampiezza, useCenter = false,
            topLeft = Offset(c.x - rLuna, c.y - rLuna), size = Size(2 * rLuna, 2 * rLuna),
            style = Stroke(sLuna, cap = StrokeCap.Butt),
        )

        fun scrivi(t: String, stile: TextStyle, x: Float, y: Float, allinea: Float) {
            val m = misuratore.measure(t, stile)
            drawText(m, topLeft = Offset((x - m.size.width * allinea).coerceIn(0f, size.width - m.size.width), y))
        }

        // Il cielo: notte, crepuscolo, giorno.
        drawCircle(CIELO_NOTTE, r, c)
        g.chiaro.forEach { (da, a) -> settore(CIELO_CREPUSCOLO, da, a) }
        g.sole.forEach { (da, a) -> settore(CIELO_GIORNO, da, a) }
        drawCircle(bordo, r, c, style = Stroke(1.dp.toPx()))

        // Tacche delle ore e numeri 0, 6, 12, 18, chiari o scuri a seconda del cielo dietro.
        for (h in 0 until 24) {
            val a = 90f + h * 15f
            val colore = if (g.soleSu(g.inizio + h * 3600_000L)) TESTO_GIORNO else TESTO_NOTTE
            val lunga = h % 6 == 0
            drawLine(
                colore.copy(alpha = if (lunga) 0.7f else 0.35f),
                punto(r - 1.dp.toPx(), a), punto(r - (if (lunga) 7 else 4).dp.toPx(), a),
                strokeWidth = (if (lunga) 1.5f else 1f).dp.toPx(),
            )
            if (lunga) {
                val t = misuratore.measure("$h", TextStyle(fontSize = 10.sp, color = colore.copy(alpha = 0.8f)))
                val p = punto(r - 16.dp.toPx(), a)
                drawText(t, topLeft = Offset(p.x - t.size.width / 2f, p.y - t.size.height / 2f))
            }
        }

        // Durata del giorno e della notte, sopra e sotto la luna.
        val minuti = g.minutiLuce
        val notte = 24 * 60 - minuti
        fun durata(m: Long) = "${m / 60} h ${"%02d".format(m % 60)}"
        scrivi("Giorno", TextStyle(fontSize = 10.sp, color = TESTO_GIORNO.copy(alpha = 0.7f)), c.x, c.y - 52.dp.toPx(), 0.5f)
        scrivi(durata(minuti), TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TESTO_GIORNO), c.x, c.y - 40.dp.toPx(), 0.5f)
        scrivi(durata(notte), TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TESTO_NOTTE), c.x, c.y + 22.dp.toPx(), 0.5f)
        scrivi("Notte", TextStyle(fontSize = 10.sp, color = TESTO_NOTTE.copy(alpha = 0.7f)), c.x, c.y + 38.dp.toPx(), 0.5f)

        // Anello della luna sopra l'orizzonte e i suoi transiti.
        anello(bordo.copy(alpha = 0.5f), 0f, 360f)
        g.luna.forEach { (da, a) -> anello(coloreLuna, angolo(da - g.inizio), (a - da) / 240_000f) }
        g.eventi.forEach { e ->
            val riempimento = when (e.tipo) {
                TipoAstro.LUNA_TRANSITO_SUP -> LUNA_CHIARA
                TipoAstro.LUNA_TRANSITO_INF -> LUNA_SCURA
                else -> return@forEach
            }
            val p = punto(rLuna, angolo(e.t - g.inizio))
            drawCircle(sfondoCarta, 7.dp.toPx(), p)
            drawCircle(riempimento, 5.dp.toPx(), p)
            drawCircle(coloreLuna, 5.dp.toPx(), p, style = Stroke(1.8.dp.toPx()))
        }

        // Alba e tramonto ai lati, con l'inizio e la fine della luce; mezzogiorno in alto.
        val piccolo = TextStyle(fontSize = 10.sp, color = testo)
        val ora = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = forte)
        fun etichetta(t: Long?, nome: String, luce: Long?) {
            if (t == null) return
            val a = angolo(t - g.inizio)
            val p = punto(rLuna + 10.dp.toPx(), a)
            val allinea = if (p.x < c.x) 1f else 0f
            val y = p.y - 20.dp.toPx()
            drawLine(testo.copy(alpha = 0.5f), punto(r, a), punto(rLuna + 6.dp.toPx(), a), strokeWidth = 1.dp.toPx())
            scrivi(nome, piccolo, p.x, y, allinea)
            scrivi(Formati.ora(t), ora, p.x, y + 12.dp.toPx(), allinea)
            luce?.let { scrivi("luce ${Formati.ora(it)}", piccolo, p.x, y + 29.dp.toPx(), allinea) }
        }
        etichetta(g.primo(TipoAstro.ALBA), "Alba", g.chiaro.firstOrNull()?.first?.takeIf { it > g.inizio })
        etichetta(g.primo(TipoAstro.TRAMONTO), "Tramonto", g.chiaro.lastOrNull()?.second?.takeIf { it < g.inizio + GIORNO_MS })
        scrivi("Mezzogiorno ${Formati.ora(g.mezzogiorno)}", piccolo, c.x, 2.dp.toPx(), 0.5f)

        // Fase lunare al centro.
        disegnaLuna(c, 17.dp.toPx(), g.fase, contorno)

        // Lancetta dell'ora scelta: col sole in punta quando è giorno.
        val punta = punto(r - 2.dp.toPx(), angoloSel)
        drawLine(
            forte.copy(alpha = 0.85f), punto(21.dp.toPx(), angoloSel), punto(rLuna + sLuna, angoloSel),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
        )
        if (soleSu) {
            for (i in 0 until 8) {
                val a = i * 45f * PI.toFloat() / 180
                val d = Offset(cos(a), sin(a))
                drawLine(SOLE, punta + d * 8.dp.toPx(), punta + d * 11.dp.toPx(), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            }
            drawCircle(SOLE, 6.dp.toPx(), punta)
        } else {
            drawCircle(sfondoCarta, 5.dp.toPx(), punta)
            drawCircle(forte, 3.5.dp.toPx(), punta)
        }
    }
}

/** Gradi sul quadrante (0 = destra, in senso orario) per un istante dall'inizio del giorno. */
private fun angolo(dallInizio: Long): Float = 90f + dallInizio / 240_000f // 15° all'ora

/** La luna vista come in cielo: parte illuminata a destra quando cresce, a sinistra quando cala. */
private fun DrawScope.disegnaLuna(c: Offset, r: Float, fase: Double, bordo: Color) {
    drawCircle(LUNA_SCURA, r, c)
    val k = cos(2 * PI * fase).toFloat()
    val crescente = fase <= 0.5
    val passi = 48
    val luce = Path()
    // Bordo esterno illuminato dall'alto in basso, poi il terminatore dal basso in alto.
    for (i in 0..passi) {
        val y = -r + 2 * r * i / passi
        val w = sqrt((r * r - y * y).coerceAtLeast(0f))
        val x = if (crescente) w else -w
        if (i == 0) luce.moveTo(c.x + x, c.y + y) else luce.lineTo(c.x + x, c.y + y)
    }
    for (i in passi downTo 0) {
        val y = -r + 2 * r * i / passi
        val w = sqrt((r * r - y * y).coerceAtLeast(0f))
        val x = if (crescente) k * w else -k * w
        luce.lineTo(c.x + x, c.y + y)
    }
    luce.close()
    drawPath(luce, LUNA_CHIARA)
    drawCircle(bordo.copy(alpha = 0.5f), r, c, style = Stroke(1.dp.toPx()))
}
