package it.hookgang.app.ui.meteo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import java.util.Locale

/**
 * Riquadro con la mappa del luogo scelto, in cima al Meteo. Si sposta e si ingrandisce col dito;
 * in alto la tendina per cambiare luogo, in basso a destra i pulsanti per tornare al punto e alla
 * posizione attuale. Tenendo premuto si sceglie un punto nuovo, toccando uno spot lo si sceglie.
 */
@Composable
fun MappaLuogo(
    ui: MeteoUi,
    vm: MeteoViewModel,
    onScegliLuogo: () -> Unit,
    onPosizioneAttuale: () -> Unit,
    onToccoMappa: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val contesto = LocalContext.current
    val colori = MaterialTheme.colorScheme
    val coordinate = coordinateLuogo(ui)
    val centro = coordinate?.let { (la, lo) -> GeoPoint(la, lo) }
    val mappa = rememberMappa(interattiva = true, centro = centro, zoom = 12.0)
    val segnaposto = remember { nuovoSegnaposto(mappa, iconaSegnaposto(contesto, colori.primary.toArgb(), 40f)) }
    val iconaSpot = remember { iconaSegnaposto(contesto, colori.tertiary.toArgb(), 28f) }
    // Il punto su cui la mappa è stata centrata l'ultima volta: si ricentra solo quando cambia luogo.
    val ultimoCentro = remember { mutableStateOf<GeoPoint?>(centro) }
    val scegli by rememberUpdatedState<(LuogoScelto) -> Unit>(vm::scegli)
    val toccoMappa by rememberUpdatedState(onToccoMappa)

    var dialogoSpot by remember { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Card(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().height(240.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                factory = {
                    mappa.apply {
                        overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint) = false

                            override fun longPressHelper(p: GeoPoint): Boolean {
                                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                scegli(LuogoScelto.Punto("Punto sulla mappa", p.latitude, p.longitude))
                                return true
                            }
                        }))
                    }
                },
                update = { m ->
                    mostraSpot(m, ui.spot, iconaSpot) { s -> scegli(LuogoScelto.DiSpot(s)) }
                    m.overlays.remove(segnaposto)
                    if (centro != null) {
                        segnaposto.position = centro
                        m.overlays += segnaposto
                        if (ultimoCentro.value?.let { it.latitude == centro.latitude && it.longitude == centro.longitude } != true) {
                            if (ultimoCentro.value == null) m.controller.setZoom(12.0)
                            m.controller.animateTo(centro)
                            ultimoCentro.value = centro
                        }
                    }
                    m.invalidate()
                },
                modifier = Modifier
                    .fillMaxSize()
                    // Segnala alla pagina quando un dito è sulla mappa, così non scorre.
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            toccoMappa(true)
                            do {
                                val evento = awaitPointerEvent(PointerEventPass.Initial)
                            } while (evento.changes.any { it.pressed })
                            toccoMappa(false)
                        }
                    },
            )

            TendinaLuoghi(ui, vm, Modifier.align(Alignment.TopStart).padding(10.dp))

            Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                PulsanteMappa(Icons.Outlined.Search, "Cerca e apri la mappa grande", onScegliLuogo)
            }

            Column(Modifier.align(Alignment.BottomEnd).padding(10.dp)) {
                if (centro != null && ui.luogo != LuogoScelto.Attuale) {
                    PulsanteMappa(Icons.Outlined.Place, "Torna al luogo scelto") { mappa.controller.animateTo(centro) }
                    Spacer(Modifier.height(8.dp))
                }
                PulsanteMappa(Icons.Outlined.MyLocation, "Meteo della posizione attuale") {
                    // Se la posizione non era stata trovata (o manca il permesso), il bottone riprova.
                    if (ui.luogo == LuogoScelto.Attuale && ui.problema == null && centro != null) mappa.controller.animateTo(centro)
                    else onPosizioneAttuale()
                }
            }
        }
    }

    // Un punto scelto sulla mappa si può tenere come spot.
    val punto = ui.luogo as? LuogoScelto.Punto
    if (punto != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Punto non salvato",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            FilledTonalButton(onClick = { dialogoSpot = true }) {
                Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Salva spot")
            }
        }
    }
    }

    if (dialogoSpot) {
        val punto = ui.luogo as? LuogoScelto.Punto
        var nome by remember { mutableStateOf(punto?.nome?.takeIf { it != "Punto sulla mappa" }.orEmpty()) }
        AlertDialog(
            onDismissRequest = { dialogoSpot = false },
            icon = { Icon(Icons.Outlined.BookmarkAdd, null) },
            title = { Text("Nuovo spot") },
            text = {
                OutlinedTextField(
                    value = nome,
                    onValueChange = { nome = it },
                    label = { Text("Nome") },
                    placeholder = { Text("Es. Diga Barcola") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(enabled = nome.isNotBlank() && punto != null, onClick = {
                    if (punto != null) vm.salvaSpot(nome, punto.lat, punto.lon)
                    dialogoSpot = false
                }) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { dialogoSpot = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun PulsanteMappa(icona: androidx.compose.ui.graphics.vector.ImageVector, descrizione: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.primary,
        shadowElevation = 3.dp,
        modifier = Modifier.size(42.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icona, contentDescription = descrizione, Modifier.size(22.dp)) }
    }
}

/** Il nome del luogo sulla mappa: toccandolo si apre l'elenco degli spot e delle altre scelte. */
@Composable
private fun TendinaLuoghi(
    ui: MeteoUi,
    vm: MeteoViewModel,
    modifier: Modifier,
) {
    var aperta by remember { mutableStateOf(false) }
    val contesto = LocalContext.current
    val colori = MaterialTheme.colorScheme

    Box(modifier) {
        Surface(
            onClick = { aperta = true },
            shape = RoundedCornerShape(50),
            color = colori.surfaceContainerHigh,
            shadowElevation = 3.dp,
        ) {
            Row(Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (ui.luogo) {
                        LuogoScelto.Attuale -> Icons.Outlined.MyLocation
                        is LuogoScelto.DiSpot -> Icons.Outlined.Bookmark
                        is LuogoScelto.Punto -> Icons.Outlined.Place
                    },
                    null, Modifier.size(18.dp), tint = colori.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    ui.luogo.nome,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 200.dp),
                )
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Cambia luogo")
            }
        }
        DropdownMenu(expanded = aperta, onDismissRequest = { aperta = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                if (ui.spot.isEmpty()) "Nessuno spot salvato" else "I tuoi spot",
                style = MaterialTheme.typography.labelMedium,
                color = colori.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            ui.spot.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.nome) },
                    leadingIcon = { Icon(Icons.Outlined.Bookmark, null, tint = colori.tertiary) },
                    trailingIcon = {
                        IconButton(onClick = { aperta = false; vm.eliminaSpot(s) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Elimina ${s.nome}")
                        }
                    },
                    onClick = { aperta = false; vm.scegli(s) },
                )
            }
            HorizontalDivider()
            if (ui.lat != null && ui.lon != null) {
                DropdownMenuItem(
                    text = { Text("Apri in Windy") },
                    leadingIcon = { Icon(Icons.Outlined.OpenInNew, null) },
                    onClick = {
                        aperta = false
                        val uri = Uri.parse("https://www.windy.com/?%.4f,%.4f,11".format(Locale.ROOT, ui.lat, ui.lon))
                        try {
                            contesto.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        } catch (_: ActivityNotFoundException) {
                        }
                    },
                )
            }
            Text(
                "Suggerimento: tieni premuto sulla mappa\nper vedere il meteo di quel punto.",
                style = MaterialTheme.typography.bodySmall,
                color = colori.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
