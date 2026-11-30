package it.hookgang.app.ui.mappa

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.OpenInFull
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import it.hookgang.app.ui.meteo.iconaSegnaposto
import it.hookgang.app.ui.meteo.nuovoSegnaposto
import it.hookgang.app.ui.meteo.rememberMappa
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

/** Mappa con un segnaposto sul punto indicato. */
@Composable
private fun MappaConPunto(lat: Double, lon: Double, interattiva: Boolean, zoom: Double, modifier: Modifier): MapView {
    val punto = remember(lat, lon) { GeoPoint(lat, lon) }
    val mappa = rememberMappa(interattiva = interattiva, centro = punto, zoom = zoom)
    val colore = MaterialTheme.colorScheme.primary.toArgb()
    val contesto = LocalContext.current
    AndroidView(
        factory = {
            mappa.apply {
                overlays += nuovoSegnaposto(this, iconaSegnaposto(contesto, colore)).apply { position = punto }
            }
        },
        modifier = modifier,
    )
    return mappa
}

/** Anteprima del punto dentro una pagina: toccandola si apre la mappa a tutto schermo. */
@Composable
fun AnteprimaPunto(lat: Double, lon: Double, onApri: () -> Unit, modifier: Modifier = Modifier) {
    Card(shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth().height(180.dp)) {
        Box(Modifier.fillMaxSize()) {
            MappaConPunto(lat, lon, interattiva = false, zoom = 14.0, modifier = Modifier.fillMaxSize())
            // Strato sopra la mappa: prende il tocco, così la pagina continua a scorrere.
            Box(Modifier.fillMaxSize().clickable(onClick = onApri))
            Surface(
                onClick = onApri,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                shadowElevation = 2.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.OpenInFull, "Apri la mappa", Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Mappa a tutto schermo con il punto di una cattura. */
@Composable
fun MappaPuntoScreen(lat: Double, lon: Double, titolo: String, onIndietro: () -> Unit) {
    val contesto = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        val mappa = MappaConPunto(lat, lon, interattiva = true, zoom = 15.0, modifier = Modifier.fillMaxSize())

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
            modifier = Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(),
        ) {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onIndietro) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Indietro") }
                Column(Modifier.weight(1f)) {
                    Text(titolo, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        Coordinate.testo(lat, lon),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Per chi vuole le indicazioni stradali: Google Maps o un'altra app di mappe.
                IconButton(onClick = {
                    val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(titolo)})")
                    try {
                        contesto.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (_: ActivityNotFoundException) {
                    }
                }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Apri in un'altra app") }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).size(48.dp),
        ) {
            IconButton(onClick = { mappa.controller.animateTo(GeoPoint(lat, lon), 15.0, 600L) }) {
                Icon(Icons.Outlined.CenterFocusStrong, "Centra sul punto")
            }
        }
    }
}

object Coordinate {
    /** "45,6834° N · 13,7563° E" */
    fun testo(lat: Double, lon: Double): String {
        fun f(v: Double) = "%.4f".format(java.util.Locale.ITALIAN, kotlin.math.abs(v))
        return "${f(lat)}° ${if (lat >= 0) "N" else "S"} · ${f(lon)}° ${if (lon >= 0) "E" else "O"}"
    }

    fun rotta(prefisso: String, lat: Double, lon: Double, titolo: String) =
        "$prefisso/mappa?lat=$lat&lon=$lon&titolo=${Uri.encode(titolo)}"
}
