package it.hookgang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private const val MASSIMO = 5f
private const val DOPPIO_TOCCO = 2.5f

/**
 * La foto di una cattura a tutto schermo, intera (non tagliata come nella scheda). Si ingrandisce con
 * due dita; un doppio tocco passa da 1× a 2,5× e ritorno; ingrandita si sposta trascinandola. Si
 * chiude con la X o con il tasto Indietro.
 *
 * [foto] disegna la foto adattata allo spazio che riceve (ContentScale.Fit) e, appena caricata, ne
 * dice le dimensioni: servono perché ingrandita non si possa spostare oltre i suoi bordi.
 */
@Composable
fun VisoreFoto(onChiudi: () -> Unit, foto: @Composable (modifier: Modifier, caricata: (Size) -> Unit) -> Unit) {
    Dialog(onDismissRequest = onChiudi, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scala by remember { mutableFloatStateOf(1f) }
        var spostamento by remember { mutableStateOf(Offset.Zero) }
        var lato by remember { mutableStateOf(IntSize.Zero) }
        var originale by remember { mutableStateOf(Size.Unspecified) }

        /** Fin dove si può spostare la foto ingrandita a [s]: solo finché c'è foto da vedere. */
        fun limita(o: Offset, s: Float): Offset {
            val w = lato.width.toFloat()
            val h = lato.height.toFloat()
            val adatta = if (originale.isSpecified && originale.width > 0 && originale.height > 0) {
                minOf(w / originale.width, h / originale.height)
            } else {
                null
            }
            val larga = adatta?.let { originale.width * it } ?: w
            val alta = adatta?.let { originale.height * it } ?: h
            val mx = maxOf(0f, (larga * s - w) / 2)
            val my = maxOf(0f, (alta * s - h) / 2)
            return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
        }

        /** Ingrandisce a [s] tenendo fermo il punto [p] della foto (rispetto al centro), spostato in [verso]. */
        fun ingrandisci(s: Float, p: Offset, verso: Offset = p) {
            val nuova = s.coerceIn(1f, MASSIMO)
            val prima = scala
            scala = nuova
            spostamento = if (nuova == 1f) Offset.Zero else limita(verso - (p - spostamento) * (nuova / prima), nuova)
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { lato = it }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { punto ->
                        val p = punto - Offset(lato.width / 2f, lato.height / 2f)
                        if (scala > 1f) ingrandisci(1f, p) else ingrandisci(DOPPIO_TOCCO, p)
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centro, pan, zoom, _ ->
                        val c = centro - Offset(lato.width / 2f, lato.height / 2f)
                        ingrandisci(scala * zoom, c - pan, c)
                    }
                },
        ) {
            foto(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scala
                    scaleY = scala
                    translationX = spostamento.x
                    translationY = spostamento.y
                },
            ) { originale = it }
            IconButton(
                onClick = onChiudi,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.45f), contentColor = Color.White),
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            ) { Icon(Icons.Outlined.Close, contentDescription = "Chiudi") }
        }
    }
}
