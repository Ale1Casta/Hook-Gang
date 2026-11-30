package it.hookgang.app.ui.meteo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.hookgang.shared.indice.VoceIndice
import java.time.Instant
import java.time.ZoneId

/** Colore dell'indice: dal grigio (basso) al verde acqua (alto). */
@Composable
fun coloreIndice(valore: Int): Color {
    val basso = MaterialTheme.colorScheme.surfaceContainerHighest
    val alto = MaterialTheme.colorScheme.primary
    return lerp(basso, alto, forzaIndice(valore))
}

/** Colore del numero sopra [coloreIndice]: chiaro sul verde pieno, scuro sul verde tenue. */
@Composable
fun testoIndice(valore: Int): Color =
    if (forzaIndice(valore) > 0.55f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

private fun forzaIndice(valore: Int) = (valore / 80f).coerceIn(0.15f, 1f)

/** Barre orarie dell'indice di attività per un giorno; tocca o trascina per scegliere l'ora. */
@Composable
fun GraficoIndice(voci: List<VoceIndice>, selezionata: Int, onSeleziona: (Int) -> Unit) {
    if (voci.isEmpty()) return
    // I gesti restano attivi tra una ricomposizione e l'altra: usano sempre la callback più recente
    // (cambiando giorno la selezione è uno stato nuovo).
    val seleziona by rememberUpdatedState(onSeleziona)
    val misuratore = rememberTextMeasurer()
    val coloreTesto = MaterialTheme.colorScheme.onSurfaceVariant
    val colori = voci.map { coloreIndice(it.valore) }
    val evidenza = MaterialTheme.colorScheme.onSurface
    val zona = ZoneId.systemDefault()
    val migliore = voci.maxBy { it.valore }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .semantics { contentDescription = "Indice di attività ora per ora, massimo ${migliore.valore} su 100" }
            .pointerInput(voci.size) {
                detectTapGestures { p -> seleziona((p.x / size.width * voci.size).toInt().coerceIn(0, voci.lastIndex)) }
            }
            .pointerInput(voci.size) {
                detectHorizontalDragGestures { c, _ ->
                    seleziona((c.position.x / size.width * voci.size).toInt().coerceIn(0, voci.lastIndex))
                }
            },
    ) {
        val basso = size.height - 16.dp.toPx()
        val larghezza = size.width / voci.size
        val spazio = larghezza * 0.18f
        voci.forEachIndexed { i, v ->
            val altezza = (basso * (v.valore.coerceAtLeast(3) / 100f))
            drawRoundRect(
                color = colori[i],
                topLeft = Offset(i * larghezza + spazio / 2, basso - altezza),
                size = Size(larghezza - spazio, altezza),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            if (i == selezionata) {
                drawRoundRect(
                    color = evidenza,
                    topLeft = Offset(i * larghezza + spazio / 2, basso - altezza),
                    size = Size(larghezza - spazio, altezza),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                )
            }
            val ora = Instant.ofEpochSecond(v.t).atZone(zona).hour
            if (ora % 6 == 0) {
                val t = misuratore.measure("$ora", TextStyle(fontSize = 10.sp, color = coloreTesto))
                drawText(t, topLeft = Offset(i * larghezza + (larghezza - t.size.width) / 2, basso + 2.dp.toPx()))
            }
        }
    }
}
