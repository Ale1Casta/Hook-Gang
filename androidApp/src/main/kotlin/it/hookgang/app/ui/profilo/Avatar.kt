package it.hookgang.app.ui.profilo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest

/**
 * Foto profilo tonda; senza foto, l'iniziale del nome su sfondo colorato.
 * [chiave] (il percorso sul server) tiene la foto in cache anche se il link temporaneo cambia.
 */
@Composable
fun Avatar(
    url: String?,
    nome: String,
    colore: Color,
    dimensione: Dp,
    modifier: Modifier = Modifier,
    bordo: Color? = null,
    chiave: String? = null,
) {
    val m = modifier.size(dimensione).clip(CircleShape)
        .let { if (bordo != null) it.border(2.dp, bordo, CircleShape) else it }
    val iniziale = @Composable {
        Box(Modifier.size(dimensione).background(colore), contentAlignment = Alignment.Center) {
            Text(
                nome.trim().firstOrNull()?.uppercase() ?: "?",
                fontSize = (dimensione.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1B1F27),
            )
        }
    }
    if (url == null) {
        Box(m) { iniziale() }
        return
    }
    val contesto = LocalContext.current
    val richiesta = ImageRequest.Builder(contesto).data(url).apply {
        val k = chiave ?: url.substringBefore('?')
        memoryCacheKey(k)
        diskCacheKey(k)
    }.build()
    SubcomposeAsyncImage(
        model = richiesta,
        contentDescription = nome,
        contentScale = ContentScale.Crop,
        modifier = m.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        error = { iniziale() },
    )
}
