package it.hookgang.app.ui.gruppo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.hookgang.app.ui.profilo.Avatar
import it.hookgang.shared.gruppo.PostoClassifica
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val ORO_CHIARO = Color(0xFFFBE7A1)
private val ORO_SCURO = Color(0xFFA87B14)
private val ORO_BORDO = Color(0xFF8A6410)

private fun Color.chiaro(f: Float) = lerp(this, Color.White, f)
private fun Color.scuro(f: Float) = lerp(this, Color.Black, f)

/** Podio dei primi tre: gradini in rilievo color medaglia che escono dal mare, corona e alloro per il primo. */
@Composable
internal fun Podio(primi: List<PostoClassifica>, io: String?, periodo: Any, onApriProfilo: (String) -> Unit) {
    // Ordine del podio: secondo, primo, terzo.
    val ordine = listOfNotNull(primi.getOrNull(1), primi.getOrNull(0), primi.getOrNull(2))
    val mare = MaterialTheme.colorScheme.primary
    // Il mare copre il fondo dei gradini: sembrano usciti dall'acqua.
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // key(periodo): cambiando periodo le colonne e la corona rifanno l'animazione.
            // Scorrendo, l'elemento della lista esce e rientra: l'animazione riparte da sola.
            ordine.forEach { p -> key(periodo, p.profiloId) {
                val pos = posizione(primi, p)
                // Sul podio ognuno ha il colore del suo posto, anche con zero pesci.
                val colore = coloreMedaglia(pos, 1) ?: MaterialTheme.colorScheme.surfaceContainerHighest
                Posto(pos, p, colore, mare, p.profiloId == io, Modifier.weight(1f).clickable { onApriProfilo(p.profiloId) })
            } }
        }
        Onde(Modifier.align(Alignment.BottomCenter).fillMaxWidth())
    }
}

@Composable
private fun Posto(pos: Int, p: PostoClassifica, colore: Color, mare: Color, sonoIo: Boolean, modifier: Modifier) {
    val lato = if (pos == 1) 62.dp else 50.dp
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (pos == 1) Corona()
        Box(Modifier.size(lato)) {
            if (pos == 1) Alloro(Modifier.align(Alignment.Center).requiredSize(lato + 28.dp))
            // Foto senza anello, con un alone del colore della medaglia.
            Canvas(Modifier.align(Alignment.Center).requiredSize(lato + 20.dp)) {
                drawCircle(
                    Brush.radialGradient(
                        0.55f to colore.copy(alpha = 0.75f), 1f to Color.Transparent,
                        center = center, radius = size.minDimension / 2,
                    ),
                )
            }
            Avatar(p.urlAvatar, p.nome, colore.chiaro(0.7f), lato - 6.dp, Modifier.align(Alignment.Center), chiave = p.avatarPath)
            val medaglia = if (pos == 1) 25.dp else 22.dp
            Box(
                Modifier.align(Alignment.BottomEnd).offset(5.dp, 4.dp).size(medaglia)
                    .shadow(3.dp, CircleShape)
                    .background(Brush.radialGradient(listOf(colore.chiaro(0.7f), colore, colore.scuro(0.45f))), CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$pos", fontSize = if (pos == 1) 13.sp else 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B1F27))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (sonoIo) "${p.nome} (tu)" else p.nome, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (sonoIo) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(6.dp))
        Gradino(pos, p.totale, colore, mare)
    }
}

/** Gradino: il colore della medaglia in alto sfuma nel colore del mare verso il fondo; sale dal basso all'apertura. */
@Composable
private fun Gradino(pos: Int, totale: Int, colore: Color, mare: Color) {
    val altezza = when (pos) { 1 -> 150.dp; 2 -> 122.dp; else -> 102.dp }
    val sale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(when (pos) { 1 -> 150L; 2 -> 0L; else -> 300L })
        sale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 220f))
    }
    val forma = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    Box(
        Modifier.padding(top = 8.dp).fillMaxWidth().height(altezza)
            .graphicsLayer { scaleY = sale.value; transformOrigin = TransformOrigin(0.5f, 1f) }
            .clip(forma)
            .background(
                Brush.verticalGradient(
                    0f to colore.chiaro(0.2f), 0.3f to colore, 0.75f to lerp(colore, mare, 0.65f), 1f to mare,
                ),
            ),
    ) {
        // Riga di luce sul bordo di sopra.
        Canvas(Modifier.fillMaxWidth().height(2.dp)) { drawRect(Color.White.copy(alpha = 0.4f)) }
        Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val testo = colore.scuro(0.75f)
            Text("$totale", fontSize = if (pos == 1) 34.sp else 28.sp, fontWeight = FontWeight.ExtraBold, color = testo, lineHeight = 34.sp)
            Text(if (totale == 1) "pesce" else "pesci", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = testo.copy(alpha = 0.8f))
        }
    }
}

/** Corona dorata sopra il primo. */
@Composable
private fun Corona() {
    val scende = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(500)
        scende.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f))
    }
    Canvas(
        Modifier.padding(bottom = 2.dp).size(34.dp, 24.dp).graphicsLayer {
            alpha = scende.value.coerceIn(0f, 1f); scaleX = 0.4f + 0.6f * scende.value; scaleY = scaleX
            translationY = (1 - scende.value) * 10.dp.toPx()
        },
    ) {
        val k = size.width / 40f
        val oro = Brush.verticalGradient(listOf(ORO_CHIARO, Color(0xFFE2B33C), ORO_SCURO))
        val punte = Path().apply {
            moveTo(3 * k, 24 * k); lineTo(1 * k, 7 * k); lineTo(11 * k, 15 * k); lineTo(20 * k, 2 * k)
            lineTo(29 * k, 15 * k); lineTo(39 * k, 7 * k); lineTo(37 * k, 24 * k); close()
        }
        drawPath(punte, oro)
        drawPath(punte, ORO_BORDO, style = Stroke(1.2f * k, join = StrokeJoin.Round))
        drawRoundRect(oro, Offset(3 * k, 22 * k), Size(34 * k, 5 * k), androidx.compose.ui.geometry.CornerRadius(1.5f * k))
        listOf(1.5f to 6.5f, 20f to 2f, 38.5f to 6.5f).forEach { (x, y) -> drawCircle(ORO_CHIARO, 2 * k, Offset(x * k, y * k)) }
        drawCircle(Color(0xFFD9483B), 2.4f * k, Offset(20 * k, 17 * k))
    }
}

/** Corona d'alloro: due rami di foglie dorate che salgono dai lati della foto. */
@Composable
private fun Alloro(modifier: Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.width / 2 - 14.dp.toPx() + 5.dp.toPx()
        val stelo = Stroke(1.4.dp.toPx())
        for (lato in listOf(-1, 1)) {
            // Stelo: arco dal basso fin quasi in cima.
            val inizio = 90f - lato * 8f
            drawArc(
                ORO_SCURO, startAngle = if (lato == 1) 90f - 135f else inizio, sweepAngle = 127f, useCenter = false,
                topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), style = stelo,
            )
            for (i in 0 until 8) {
                val gradi = 90f - lato * (12f + i * 17f)
                val a = gradi * PI.toFloat() / 180f
                val fuori = (if (i % 2 == 0) 3f else -1f) * density
                val centro = Offset(c.x + (r + fuori) * cos(a), c.y + (r + fuori) * sin(a))
                val dir = gradi - lato * 90f + (if (i % 2 == 0) -lato * 28f else lato * 28f)
                val g = 1f - i * 0.04f
                val w = 14.dp.toPx() * g
                val h = 6.2.dp.toPx() * g
                rotate(dir, centro) {
                    val tl = Offset(centro.x - w / 2, centro.y - h / 2)
                    drawOval(Brush.linearGradient(listOf(ORO_CHIARO, Color(0xFFE2B33C), ORO_SCURO), tl, tl + Offset(w, h)), tl, Size(w, h))
                    drawOval(ORO_BORDO, tl, Size(w, h), style = Stroke(0.7.dp.toPx()))
                }
            }
        }
    }
}

/** Il mare da cui escono i gradini: due onde che scorrono piano in versi opposti e qualche bolla. */
@Composable
private fun Onde(modifier: Modifier) {
    val mare = MaterialTheme.colorScheme.primary
    val fondo = MaterialTheme.colorScheme.background
    val t = rememberInfiniteTransition(label = "mare")
    val dietro by t.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "dietro")
    val davanti by t.animateFloat(1f, 0f, infiniteRepeatable(tween(4500, easing = LinearEasing)), label = "davanti")
    val bolle by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "bolle")
    Canvas(modifier.height(46.dp)) {
        fun onda(fase: Float, alto: Float, ampiezza: Float): Path {
            val lunghezza = size.width / 2
            return Path().apply {
                moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width) {
                    val y = alto + ampiezza * sin(2 * PI.toFloat() * (x / lunghezza + fase))
                    lineTo(x, y); x += 4f
                }
                lineTo(size.width, size.height); close()
            }
        }
        val raggio = 18.dp.toPx()
        clipPath(
            Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(raggio, raggio), bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(raggio, raggio)))
            },
        ) {
            drawPath(onda(dietro, size.height * 0.3f, 4.dp.toPx()), lerp(mare, fondo, 0.3f))
            drawPath(onda(davanti, size.height * 0.5f, 3.dp.toPx()), mare)
            listOf(0.18f to 0f, 0.52f to 0.35f, 0.81f to 0.65f).forEach { (x, ritardo) ->
                val f = (bolle + ritardo) % 1f
                val alpha = if (f < 0.2f) f / 0.2f else 1f - f
                drawCircle(
                    Color.White.copy(alpha = 0.8f * alpha), 2.5.dp.toPx(),
                    Offset(size.width * x, size.height - 3.dp.toPx() - f * 24.dp.toPx()), style = Stroke(1.dp.toPx()),
                )
            }
        }
    }
}
