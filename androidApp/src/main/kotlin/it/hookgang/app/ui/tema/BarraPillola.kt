package it.hookgang.app.ui.tema

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** [pallino]: il colore del pallino se c'è qualcosa di nuovo da vedere nella scheda ([PALLINO_ROSSO], [PALLINO_BLU]). */
data class VoceBarra(val titolo: String, val icona: ImageVector, val pallino: Color? = null)

/** Quanto spazio lascia in fondo una pagina perché l'ultimo elemento non resti sotto la barra sospesa. */
val LocalSpazioBarra = compositionLocalOf { 0.dp }

@Composable
fun spazioBarra(): Dp = LocalSpazioBarra.current

/** Altezza della barra: pillola da 64 dp più i margini sopra e sotto (senza i tasti di sistema). */
val ALTEZZA_BARRA = 82.dp

/**
 * Barra in basso a pillola, sospesa e di vetro: ogni scheda è un'icona,
 * quella aperta si allarga, si riempie di verde e mostra il nome.
 */
@Composable
fun BarraPillola(voci: List<VoceBarra>, selezionata: Int, onSeleziona: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colori = MaterialTheme.colorScheme
    val vetro = LocalVetro.current
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clip(CircleShape)
                .background(vetro.barra)
                .border(1.dp, vetro.bordo, CircleShape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            voci.forEachIndexed { i, voce ->
                val scelta = i == selezionata
                val peso by animateFloatAsState(if (scelta) 2.6f else 1f, spring(dampingRatio = 0.8f, stiffness = 500f), label = "peso")
                val fondo by animateColorAsState(if (scelta) colori.primary else Color.Transparent, label = "fondo")
                val tinta by animateColorAsState(if (scelta) colori.onPrimary else colori.onSurfaceVariant, label = "tinta")
                Row(
                    Modifier.weight(peso).height(52.dp)
                        .clip(CircleShape)
                        .background(fondo)
                        .clickable(role = Role.Tab) { onSeleziona(i) }
                        .semantics { selected = scelta; contentDescription = voce.titolo },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Icon(voce.icona, contentDescription = null, tint = tinta)
                        if (voce.pallino != null) {
                            Box(
                                Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                                    .padding(top = 0.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(voce.pallino)
                                    .semantics { contentDescription = if (voce.pallino == PALLINO_BLU) "catture nuove" else "novità" },
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = scelta,
                        enter = expandHorizontally() + fadeIn(),
                        exit = shrinkHorizontally() + fadeOut(),
                    ) {
                        Row {
                            Spacer(Modifier.width(8.dp))
                            Text(voce.titolo, color = tinta, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
