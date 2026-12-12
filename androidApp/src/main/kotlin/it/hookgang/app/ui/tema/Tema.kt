package it.hookgang.app.ui.tema

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Stile "Vetro": schede di vetro smerigliato (bianco traslucido di giorno, appena chiaro di notte)
 * sopra uno sfondo con macchie verdi sfumate. Il verde è quello dell'app di sempre.
 *
 * Le superfici "basse" (surfaceContainerLow e surfaceContainer, usate dalle schede) sono traslucide;
 * quelle "alte" (High e Highest, usate da dialoghi, menu e campi) restano piene per leggibilità.
 */

private val VerdeGiorno = Color(0xFF2E7D74)
private val VerdeNotte = Color(0xFF8FD4C9)

private val Chiaro = lightColorScheme(
    primary = VerdeGiorno,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEDE7),
    onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A635F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E8E3),
    onSecondaryContainer = Color(0xFF0B1F1C),
    tertiary = Color(0xFFB5542A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBCC),
    onTertiaryContainer = Color(0xFF3A0B00),
    background = Color.Transparent,
    onBackground = Color(0xFF14201D),
    surface = Color.Transparent,
    onSurface = Color(0xFF14201D),
    onSurfaceVariant = Color(0xFF4F5D59),
    surfaceContainerLowest = Color.White.copy(alpha = 0.70f),
    surfaceContainerLow = Color.White.copy(alpha = 0.55f),
    surfaceContainer = Color.White.copy(alpha = 0.55f),
    surfaceContainerHigh = Color(0xFFE6EFEC),
    surfaceContainerHighest = Color(0xFFDCE8E4),
    surfaceVariant = Color(0xFFDCE8E4),
    outline = Color(0xFF7A8A86),
    outlineVariant = Color(0xFFC3D2CE),
    inverseSurface = Color(0xFF283330),
    inverseOnSurface = Color(0xFFE9F2EF),
)

private val Scuro = darkColorScheme(
    primary = VerdeNotte,
    onPrimary = Color(0xFF0B2420),
    primaryContainer = Color(0xFF145149),
    onPrimaryContainer = Color(0xFFCDEDE7),
    secondary = Color(0xFFB1CCC6),
    onSecondary = Color(0xFF1C3531),
    secondaryContainer = Color(0xFF2A3F3B),
    onSecondaryContainer = Color(0xFFCDE8E2),
    tertiary = Color(0xFFFFB595),
    onTertiary = Color(0xFF5A1C00),
    tertiaryContainer = Color(0xFF7D2D0B),
    onTertiaryContainer = Color(0xFFFFDBCC),
    background = Color.Transparent,
    onBackground = Color(0xFFE6F0ED),
    surface = Color.Transparent,
    onSurface = Color(0xFFE6F0ED),
    onSurfaceVariant = Color(0xFFA9B8B4),
    surfaceContainerLowest = Color.White.copy(alpha = 0.05f),
    surfaceContainerLow = Color.White.copy(alpha = 0.07f),
    surfaceContainer = Color.White.copy(alpha = 0.08f),
    surfaceContainerHigh = Color(0xFF1C2725),
    surfaceContainerHighest = Color(0xFF24302D),
    surfaceVariant = Color(0xFF24302D),
    outline = Color(0xFF74837F),
    outlineVariant = Color(0xFF34413E),
    inverseSurface = Color(0xFFDCE7E4),
    inverseOnSurface = Color(0xFF1C2725),
)

/** Colori che Material non ha: lo sfondo sotto il vetro, i bordi del vetro, la barra in basso. */
@Immutable
data class Vetro(
    val fondo: Color,
    val bordo: Color,
    val barra: Color,
    val macchie: List<Color>,
    val scuro: Boolean,
)

private val VetroChiaro = Vetro(
    fondo = Color(0xFFF3F7F5),
    bordo = Color.White.copy(alpha = 0.75f),
    barra = Color.White.copy(alpha = 0.78f),
    macchie = listOf(Color(0xFF5EC4B0), Color(0xFF2E7D74), Color(0xFFB6E6D8)),
    scuro = false,
)

private val VetroScuro = Vetro(
    fondo = Color(0xFF0B1311),
    bordo = Color.White.copy(alpha = 0.12f),
    barra = Color(0xFF1A2523).copy(alpha = 0.88f),
    macchie = listOf(Color(0xFF1D6B60), Color(0xFF0F4A42), Color(0xFF2B7F72)),
    scuro = true,
)

val LocalVetro = staticCompositionLocalOf { VetroChiaro }

private val Caratteri = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Medium),
    )
}

private val Forme = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun TemaHookGang(scuro: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalVetro provides if (scuro) VetroScuro else VetroChiaro) {
        MaterialTheme(
            colorScheme = if (scuro) Scuro else Chiaro,
            typography = Caratteri,
            shapes = Forme,
            content = content,
        )
    }
}

/** Sfondo dell'app: tinta chiara (o scura) con tre macchie verdi molto sfumate dietro al vetro. */
@Composable
fun SfondoVetro(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val v = LocalVetro.current
    // Prima c'era lo Scaffold a dare il colore del testo a tutta l'app: ora lo dà lo sfondo,
    // altrimenti i testi senza colore esplicito restano neri anche di notte.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Box(modifier.fillMaxSize().background(v.fondo)) {
        Canvas(Modifier.fillMaxSize()) {
            val forza = if (v.scuro) 0.55f else 0.45f
            val macchie = listOf(
                Triple(v.macchie[0], Offset(size.width * 0.15f, size.height * 0.22f), size.width * 0.75f),
                Triple(v.macchie[1], Offset(size.width * 0.95f, size.height * 0.55f), size.width * 0.80f),
                Triple(v.macchie[2], Offset(size.width * 0.10f, size.height * 0.92f), size.width * 0.70f),
            )
            macchie.forEach { (colore, centro, raggio) ->
                drawCircle(
                    Brush.radialGradient(
                        listOf(colore.copy(alpha = forza), colore.copy(alpha = forza * 0.35f), Color.Transparent),
                        center = centro,
                        radius = raggio,
                    ),
                    radius = raggio,
                    center = centro,
                )
            }
        }
        content()
    }
    }
}

/**
 * Scheda di vetro: stessa firma di quella di Material, con bordo chiaro sottile e niente ombra.
 * Si importa al posto di androidx.compose.material3.Card.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    colors: CardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    content: @Composable ColumnScope.() -> Unit,
) = androidx.compose.material3.Card(
    modifier = modifier,
    shape = shape,
    colors = colors,
    elevation = CardDefaults.cardElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
    border = BorderStroke(1.dp, LocalVetro.current.bordo),
    content = content,
)

@Composable
fun Card(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.large,
    colors: CardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    content: @Composable ColumnScope.() -> Unit,
) = androidx.compose.material3.Card(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    elevation = CardDefaults.cardElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
    border = BorderStroke(1.dp, LocalVetro.current.bordo),
    content = content,
)

/** Pallini delle novità: rosso per commenti e reazioni, blu per le catture nuove degli altri. */
val PALLINO_ROSSO = Color(0xFFE5484D)
val PALLINO_BLU = Color(0xFF2F80ED)

/** Selettore a pillola, come "Traduzione | Chat": la voce scelta è piena di verde. */
@Composable
fun SelettorePillola(
    voci: List<String>,
    selezionata: Int,
    onSeleziona: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Voci con il pallino accanto (qualcosa di nuovo da vedere), con il suo colore. */
    pallini: Map<Int, Color> = emptyMap(),
) {
    val colori = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth()
            .clip(CircleShape)
            .background(colori.surfaceContainerLow)
            .border(1.dp, LocalVetro.current.bordo, CircleShape)
            .padding(4.dp),
    ) {
        voci.forEachIndexed { i, voce ->
            val scelta = i == selezionata
            val fondo by animateColorAsState(if (scelta) colori.primary else Color.Transparent, label = "fondo")
            val testo by animateColorAsState(if (scelta) colori.onPrimary else colori.onSurfaceVariant, label = "testo")
            Box(
                Modifier.weight(1f).clip(CircleShape).background(fondo).clickable { onSeleziona(i) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        voce,
                        color = testo,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (scelta) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    pallini[i]?.let { colore ->
                        Box(Modifier.padding(start = 6.dp).size(8.dp).clip(CircleShape).background(colore))
                    }
                }
            }
        }
    }
}
