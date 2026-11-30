package it.hookgang.app.ui.meteo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.hookgang.app.HookGangApplication
import it.hookgang.shared.diario.Spot
import it.hookgang.shared.meteo.Luogo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import java.util.Locale

/** Il punto scelto sulla mappa: da un tocco, dalla ricerca, da uno spot salvato o dal GPS. */
internal data class Scelta(val punto: GeoPoint, val nome: String?, val spot: Spot? = null, val attuale: Boolean = false)

/**
 * Scelta di un posto per pianificare un'uscita: ricerca per nome o tocco sulla mappa.
 * Il punto scelto si può guardare subito o salvare come spot.
 */
@Composable
fun SceltaLuogoScreen(vm: MeteoViewModel, onIndietro: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Si parte dal luogo che si sta già guardando.
    val iniziale = remember {
        when (val l = ui.luogo) {
            is LuogoScelto.DiSpot -> Scelta(GeoPoint(l.spot.lat, l.spot.lon), l.spot.nome, spot = l.spot)
            is LuogoScelto.Punto -> Scelta(GeoPoint(l.lat, l.lon), l.nome)
            LuogoScelto.Attuale -> ui.lat?.let { la -> ui.lon?.let { lo -> Scelta(GeoPoint(la, lo), l.nome, attuale = true) } }
        }
    }
    MappaScelta(
        iniziale = iniziale,
        spot = ui.spot,
        vicinoLat = ui.lat,
        vicinoLon = ui.lon,
        suggerimento = "Tocca la mappa dove vuoi pescare",
        testoConferma = "Vedi meteo",
        testoSalvaConferma = "Salva e vedi meteo",
        onSalvaSpot = { nome, q ->
            vm.salvaSpot(nome, q.punto.latitude, q.punto.longitude)
            onIndietro()
        },
        onConferma = { q ->
            vm.scegli(
                when {
                    q.spot != null -> LuogoScelto.DiSpot(q.spot)
                    q.attuale -> LuogoScelto.Attuale
                    else -> LuogoScelto.Punto(q.nome ?: "Punto sulla mappa", q.punto.latitude, q.punto.longitude)
                },
            )
            onIndietro()
        },
        onIndietro = onIndietro,
    )
}

/**
 * Mappa a tutto schermo per scegliere un punto: ricerca per nome, tocco sulla mappa, spot salvati o GPS.
 * Usata dal Meteo e dal modulo della cattura.
 */
@Composable
internal fun MappaScelta(
    iniziale: Scelta?,
    spot: List<Spot>,
    vicinoLat: Double?,
    vicinoLon: Double?,
    suggerimento: String,
    testoConferma: String,
    testoSalvaConferma: String,
    onSalvaSpot: (nome: String, Scelta) -> Unit,
    onConferma: (Scelta) -> Unit,
    onIndietro: () -> Unit,
) {
    val contesto = LocalContext.current
    val app = contesto.applicationContext as HookGangApplication
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var testo by remember { mutableStateOf("") }
    var risultati by remember { mutableStateOf<List<Luogo>>(emptyList()) }
    var cercando by remember { mutableStateOf(false) }
    var erroreRicerca by remember { mutableStateOf<String?>(null) }
    var dialogoSpot by remember { mutableStateOf(false) }
    var cercoPosizione by remember { mutableStateOf(false) }

    var scelta by remember { mutableStateOf(iniziale) }

    // Ricerca mentre scrivi, con una piccola pausa per non chiamare il servizio a ogni lettera.
    LaunchedEffect(testo) {
        erroreRicerca = null
        if (testo.trim().length < 2) { risultati = emptyList(); return@LaunchedEffect }
        delay(400)
        cercando = true
        risultati = try {
            app.ricercaLuoghi.cerca(testo, vicinoLat = vicinoLat, vicinoLon = vicinoLon)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            erroreRicerca = "Ricerca non disponibile senza connessione"
            emptyList()
        }
        cercando = false
    }

    val mappa = rememberMappa(interattiva = true, centro = scelta?.punto, zoom = 12.5)
    val colori = MaterialTheme.colorScheme
    val segnaposto = remember { nuovoSegnaposto(mappa, iconaSegnaposto(contesto, colori.primary.toArgb(), 46f)) }
    val iconaSpot = remember { iconaSegnaposto(contesto, colori.tertiary.toArgb(), 32f) }

    fun vaiA(s: Scelta, zoom: Double? = null) {
        scelta = s
        focus.clearFocus()
        risultati = emptyList()
        if (zoom != null) mappa.controller.animateTo(s.punto, zoom, 600L) else mappa.controller.animateTo(s.punto)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mappa.apply {
                    overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                            focus.clearFocus()
                            risultati = emptyList()
                            scelta = Scelta(p, null)
                            return true
                        }

                        override fun longPressHelper(p: GeoPoint) = false
                    }))
                }
            },
            update = { m ->
                mostraSpot(m, spot, iconaSpot) { s -> vaiA(Scelta(GeoPoint(s.lat, s.lon), s.nome, spot = s)) }
                val s = scelta
                m.overlays.remove(segnaposto)
                if (s != null) {
                    segnaposto.position = s.punto
                    m.overlays += segnaposto // sempre sopra agli spot
                }
                m.invalidate()
            },
            modifier = Modifier.fillMaxSize(),
        )

        // In alto: barra di ricerca galleggiante e risultati.
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 6.dp, color = colori.surfaceContainerHigh) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onIndietro) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Indietro") }
                    TextField(
                        value = testo,
                        onValueChange = { testo = it },
                        placeholder = { Text("Cerca una località o un porto") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        trailingIcon = {
                            when {
                                cercando -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                testo.isNotEmpty() -> IconButton(onClick = { testo = "" }) { Icon(Icons.Outlined.Close, "Cancella") }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (risultati.isNotEmpty() || erroreRicerca != null) {
                Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp, color = colori.surfaceContainerHigh) {
                    Column(Modifier.heightIn(max = 340.dp)) {
                        erroreRicerca?.let { Text(it, Modifier.padding(16.dp), color = colori.error) }
                        LazyColumn {
                            items(risultati) { l ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { vaiA(Scelta(GeoPoint(l.latitude, l.longitude), l.name), zoom = 13.0) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Place, null, tint = colori.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(l.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(l.dettaglio, style = MaterialTheme.typography.bodySmall, color = colori.onSurfaceVariant)
                                    }
                                }
                                if (l != risultati.last()) HorizontalDivider(Modifier.padding(start = 52.dp))
                            }
                        }
                    }
                }
            } else if (scelta == null) {
                Surface(shape = RoundedCornerShape(50), color = colori.inverseSurface.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TouchApp, null, Modifier.size(18.dp), tint = colori.inverseOnSurface)
                        Spacer(Modifier.width(8.dp))
                        Text(suggerimento, style = MaterialTheme.typography.labelLarge, color = colori.inverseOnSurface)
                    }
                }
            }
        }

        // In basso: pulsante posizione e scheda del punto scelto.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.End) {
            FloatingActionButton(
                onClick = {
                    cercoPosizione = true
                    scope.launch {
                        app.posizione.approssimata()?.let { p ->
                            vaiA(Scelta(GeoPoint(p.lat, p.lon), "Posizione attuale", attuale = true), zoom = 13.0)
                        }
                        cercoPosizione = false
                    }
                },
                shape = CircleShape,
                containerColor = colori.surfaceContainerHigh,
                contentColor = colori.primary,
                modifier = Modifier.padding(16.dp),
            ) {
                if (cercoPosizione) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.MyLocation, contentDescription = "Vai alla mia posizione")
            }

            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                shadowElevation = 12.dp,
                color = colori.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally)
                            .size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(colori.outlineVariant),
                    )
                    SchedaPunto(scelta)
                    val s = scelta
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (s?.spot != null) {
                            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Bookmark, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Spot salvato")
                            }
                        } else {
                            OutlinedButton(onClick = { dialogoSpot = true }, enabled = s != null, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.BookmarkAdd, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Salva spot")
                            }
                        }
                        Button(
                            onClick = { scelta?.let(onConferma) },
                            enabled = s != null,
                            modifier = Modifier.weight(1f),
                        ) { Text(testoConferma) }
                    }
                }
            }
        }
    }

    if (dialogoSpot) {
        var nome by remember { mutableStateOf(scelta?.nome?.takeIf { scelta?.attuale != true }.orEmpty()) }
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
                TextButton(enabled = nome.isNotBlank(), onClick = {
                    val q = scelta ?: return@TextButton
                    dialogoSpot = false
                    onSalvaSpot(nome.trim(), q)
                }) { Text(testoSalvaConferma) }
            },
            dismissButton = { TextButton(onClick = { dialogoSpot = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun SchedaPunto(s: Scelta?) {
    val colori = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(if (s == null) colori.surfaceContainerHighest else colori.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when {
                    s?.attuale == true -> Icons.Outlined.MyLocation
                    s?.spot != null -> Icons.Outlined.Bookmark
                    else -> Icons.Outlined.Place
                },
                null,
                tint = if (s == null) colori.outline else colori.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (s == null) {
                Text("Nessun punto scelto", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Cerca una località o tocca la mappa",
                    style = MaterialTheme.typography.bodySmall,
                    color = colori.onSurfaceVariant,
                )
            } else {
                Text(
                    s.nome ?: "Punto sulla mappa",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(coordinate(s.punto))
                        if (s.spot != null) append(" · spot salvato")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colori.onSurfaceVariant,
                )
            }
        }
    }
}

/** Coordinate leggibili: 45,6834° N · 13,7563° E. */
private fun coordinate(p: GeoPoint): String =
    "%.4f° %s · %.4f° %s".format(
        Locale.ITALIAN,
        kotlin.math.abs(p.latitude), if (p.latitude >= 0) "N" else "S",
        kotlin.math.abs(p.longitude), if (p.longitude >= 0) "E" else "O",
    )
