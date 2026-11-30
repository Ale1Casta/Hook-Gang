package it.hookgang.app.ui.meteo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.hookgang.shared.meteo.OraMeteo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Un segno verticale sul grafico (per esempio alta e bassa marea). */
data class Segno(val indice: Int, val etichetta: String)

/**
 * Grafico orario a linea. Tutti i grafici della schermata condividono l'ora selezionata:
 * toccando o trascinando su uno si spostano tutti.
 */
@Composable
fun GraficoOrario(
    titolo: String,
    ore: List<OraMeteo>,
    valore: (OraMeteo) -> Double?,
    formato: (Double) -> String,
    colore: Color,
    selezionata: Int,
    onSeleziona: (Int) -> Unit,
    modifier: Modifier = Modifier,
    secondario: ((OraMeteo) -> Double?)? = null,
    etichettaSecondario: String? = null,
    segni: List<Segno> = emptyList(),
    daZero: Boolean = false,
    /** Se c'è, il grafico ha i valori sull'asse verticale e una linea orizzontale sull'ora scelta. */
    formatoAsse: ((Double) -> String)? = null,
) {
    val valori = ore.map(valore)
    val valori2 = secondario?.let { ore.map(it) }
    if (valori.all { it == null }) return

    // I gesti restano attivi tra una ricomposizione e l'altra: usano sempre la callback più recente
    // (cambiando giorno la selezione è uno stato nuovo).
    val seleziona by rememberUpdatedState(onSeleziona)
    val misuratore = rememberTextMeasurer()
    val coloreTesto = MaterialTheme.colorScheme.onSurfaceVariant
    val coloreGriglia = MaterialTheme.colorScheme.outlineVariant
    val coloreSelezione = MaterialTheme.colorScheme.onSurface
    val zona = ZoneId.systemDefault()
    val giorno = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)

    val tutti = (valori + valori2.orEmpty()).filterNotNull()
    var minimo = tutti.min()
    var massimo = tutti.max()
    if (daZero) minimo = minOf(0.0, minimo)
    if (massimo - minimo < 1e-6) { massimo += 0.5; minimo -= 0.5 }
    val margine = (massimo - minimo) * 0.1
    minimo -= if (daZero && minimo >= 0) 0.0 else margine
    massimo += margine

    val sel = selezionata.coerceIn(0, ore.lastIndex)
    val valoreSel = valori.getOrNull(sel)
    val valoreSel2 = valori2?.getOrNull(sel)

    // Con l'asse, i valori stanno in una colonna a sinistra, larga quanto il valore più lungo
    // (più un piccolo stacco): il grafico comincia subito dopo e i numeri non coprono la curva.
    val passoAsse = passoTondo((massimo - minimo) / 4)
    val valoriAsse = if (formatoAsse == null) emptyList() else buildList {
        var v = kotlin.math.ceil(minimo / passoAsse) * passoAsse
        while (v <= massimo + 1e-9) {
            add(if (kotlin.math.abs(v) < passoAsse / 1000) 0.0 else v)
            v += passoAsse
        }
    }
    val stileAsse = TextStyle(fontSize = 10.sp, color = coloreTesto)
    val densita = LocalDensity.current
    val margineSx = if (formatoAsse == null) 0.dp else with(densita) {
        (valoriAsse.maxOfOrNull { misuratore.measure(formatoAsse(it), stileAsse).size.width } ?: 0).toDp() + 6.dp
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text(titolo, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                buildString {
                    append(valoreSel?.let(formato) ?: "—")
                    if (valoreSel2 != null && etichettaSecondario != null) append("  ·  $etichettaSecondario ${formato(valoreSel2)}")
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colore,
            )
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .semantics { contentDescription = "Grafico $titolo, da ${formato(tutti.min())} a ${formato(tutti.max())}" }
                .pointerInput(ore.size) {
                    detectTapGestures { p ->
                        val sx = margineSx.toPx()
                        seleziona(indice(p.x - sx, size.width - sx, ore.size))
                    }
                }
                .pointerInput(ore.size) {
                    detectHorizontalDragGestures { cambio, _ ->
                        val sx = margineSx.toPx()
                        seleziona(indice(cambio.position.x - sx, size.width - sx, ore.size))
                    }
                },
        ) {
            val basso = size.height - 16.dp.toPx() // spazio per le etichette dei giorni
            val alto = 2.dp.toPx()
            val sx = margineSx.toPx()
            val fine = size.width
            fun x(i: Int) = if (ore.size <= 1) sx else sx + i * (fine - sx) / (ore.size - 1)
            fun y(v: Double) = (basso - (v - minimo) / (massimo - minimo) * (basso - alto)).toFloat()

            // Un giorno solo: ore 0, 6, 12, 18. Più giorni: linea e nome a mezzanotte.
            val unGiorno = ore.size <= 30
            ore.forEachIndexed { i, o ->
                val ora = Instant.ofEpochSecond(o.t).atZone(zona)
                if (unGiorno) {
                    if (ora.hour % 6 == 0) {
                        val testo = misuratore.measure("${ora.hour}", TextStyle(fontSize = 10.sp, color = coloreTesto))
                        val xs = (x(i) - testo.size.width / 2f).coerceIn(sx, fine - testo.size.width)
                        drawText(testo, topLeft = Offset(xs, basso + 2.dp.toPx()))
                    }
                } else if (ora.hour == 0 || i == 0) {
                    if (i > 0) drawLine(coloreGriglia, Offset(x(i), 0f), Offset(x(i), basso), strokeWidth = 1.dp.toPx())
                    val testo = misuratore.measure(
                        giorno.format(ora).replaceFirstChar { it.titlecase(Locale.ITALIAN) },
                        TextStyle(fontSize = 10.sp, color = coloreTesto),
                    )
                    if (x(i) + testo.size.width < size.width) {
                        drawText(testo, topLeft = Offset(x(i) + 3.dp.toPx(), basso + 2.dp.toPx()))
                    }
                }
            }
            // Asse verticale: linee orizzontali a valori tondi, con il valore a sinistra.
            if (formatoAsse != null) {
                valoriAsse.forEach { v ->
                    val yy = y(v)
                    if (yy in alto..basso) {
                        drawLine(coloreGriglia.copy(alpha = 0.6f), Offset(sx, yy), Offset(fine, yy), strokeWidth = 1.dp.toPx())
                        val t = misuratore.measure(formatoAsse(v), stileAsse)
                        val ys = (yy - t.size.height / 2f).coerceIn(0f, basso - t.size.height)
                        drawText(t, topLeft = Offset(0f, ys))
                    }
                }
            }
            // Zero (per il livello del mare).
            if (minimo < 0 && massimo > 0) {
                drawLine(coloreGriglia, Offset(sx, y(0.0)), Offset(fine, y(0.0)),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
            // Segni (maree).
            segni.forEach { s ->
                drawLine(colore.copy(alpha = 0.35f), Offset(x(s.indice), 0f), Offset(x(s.indice), basso), strokeWidth = 1.dp.toPx())
                val t = misuratore.measure(s.etichetta, TextStyle(fontSize = 9.sp, color = colore))
                val xs = (x(s.indice) - t.size.width / 2f).coerceIn(sx, fine - t.size.width)
                drawText(t, topLeft = Offset(xs, 0f))
            }

            fun linea(serie: List<Double?>, tratteggio: Boolean) {
                val path = Path()
                var aperto = false
                serie.forEachIndexed { i, v ->
                    if (v == null) { aperto = false; return@forEachIndexed }
                    if (!aperto) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v))
                    aperto = true
                }
                drawPath(
                    path,
                    color = if (tratteggio) colore.copy(alpha = 0.5f) else colore,
                    style = Stroke(
                        width = if (tratteggio) 1.5.dp.toPx() else 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (tratteggio) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null,
                    ),
                )
            }
            valori2?.let { linea(it, tratteggio = true) }
            linea(valori, tratteggio = false)

            // Ora selezionata: linea verticale e, con l'asse, anche quella orizzontale sul valore.
            drawLine(coloreSelezione.copy(alpha = 0.6f), Offset(x(sel), 0f), Offset(x(sel), basso), strokeWidth = 1.dp.toPx())
            if (formatoAsse != null) valoreSel?.let {
                drawLine(
                    colore.copy(alpha = 0.7f), Offset(sx, y(it)), Offset(fine, y(it)),
                    strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
                )
            }
            valoreSel?.let { drawCircle(colore, radius = 4.5.dp.toPx(), center = Offset(x(sel), y(it))) }
        }
    }
}

/** Passo "tondo" per l'asse: 1, 2, 2,5 o 5 per una potenza di dieci. */
private fun passoTondo(grezzo: Double): Double {
    if (grezzo <= 0) return 1.0
    val potenza = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(grezzo)))
    val n = grezzo / potenza
    return potenza * when {
        n <= 1.0 -> 1.0
        n <= 2.0 -> 2.0
        n <= 2.5 -> 2.5
        n <= 5.0 -> 5.0
        else -> 10.0
    }
}

private fun indice(x: Float, larghezza: Float, n: Int): Int =
    if (n <= 1 || larghezza <= 0f) 0 else ((x / larghezza) * (n - 1)).toInt().coerceIn(0, n - 1).let {
        // arrotonda all'ora più vicina
        val esatto = (x / larghezza) * (n - 1)
        if (esatto - it >= 0.5f && it < n - 1) it + 1 else it
    }
