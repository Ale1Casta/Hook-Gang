package it.hookgang.app.ui.meteo

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.app.ui.Formati
import it.hookgang.shared.meteo.OraMeteo
import it.hookgang.shared.meteo.PrevisioneMeteo
import it.hookgang.shared.meteo.TipoMarea
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeteoScreen(vm: MeteoViewModel = viewModel(factory = MeteoViewModel.Factory)) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val permesso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) vm.permessoConcesso()
    }
    var chiestoUnaVolta by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.problema) {
        if (ui.problema == Problema.SENZA_PERMESSO && !chiestoUnaVolta) {
            chiestoUnaVolta = true
            permesso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Meteo e mare") },
            actions = {
                if (ui.caricamento) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = vm::aggiorna) { Icon(Icons.Outlined.Refresh, contentDescription = "Aggiorna") }
                }
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SceltaSpot(ui, vm)

            when {
                ui.problema == Problema.SENZA_PERMESSO -> Avviso(
                    "Per il meteo della posizione attuale serve il permesso di posizione. " +
                        "In alternativa scegli uno spot salvato.",
                    pulsante = "Consenti posizione",
                ) { permesso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
                ui.problema == Problema.SENZA_POSIZIONE -> Avviso(
                    "Non riesco a trovare la posizione. Controlla che il GPS sia acceso.",
                    pulsante = "Riprova",
                ) { vm.carica() }
                ui.previsione == null && ui.caricamento -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                ui.previsione == null -> Avviso(ui.errore ?: "Meteo non disponibile", pulsante = "Riprova") { vm.aggiorna() }
                else -> ContenutoMeteo(ui, ui.previsione!!)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SceltaSpot(ui: MeteoUi, vm: MeteoViewModel) {
    var menu by remember { mutableStateOf(false) }
    var dialogoNome by remember { mutableStateOf(false) }
    val contesto = LocalContext.current

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            AssistChip(
                onClick = { menu = true },
                label = { Text(ui.nomeLuogo) },
                leadingIcon = {
                    Icon(if (ui.spotScelto == null) Icons.Outlined.MyLocation else Icons.Outlined.Place, null, Modifier.size(18.dp))
                },
                trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Posizione attuale") },
                    leadingIcon = { Icon(Icons.Outlined.MyLocation, null) },
                    onClick = { menu = false; vm.scegli(null) },
                )
                if (ui.spot.isNotEmpty()) HorizontalDivider()
                ui.spot.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.nome) },
                        leadingIcon = { Icon(Icons.Outlined.Place, null) },
                        trailingIcon = {
                            IconButton(onClick = { menu = false; vm.eliminaSpot(s) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Elimina ${s.nome}")
                            }
                        },
                        onClick = { menu = false; vm.scegli(s) },
                    )
                }
                if (ui.spotScelto == null && ui.lat != null) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Salva questa posizione come spot") },
                        leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) },
                        onClick = { menu = false; dialogoNome = true },
                    )
                }
            }
        }
        if (ui.lat != null && ui.lon != null) {
            TextButton(onClick = {
                // Windy si apre sul punto: app se installata, altrimenti il sito.
                val uri = Uri.parse("https://www.windy.com/?%.4f,%.4f,11".format(Locale.ROOT, ui.lat, ui.lon))
                try {
                    contesto.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: ActivityNotFoundException) {
                }
            }) {
                Text("Apri in Windy")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Outlined.OpenInNew, null, Modifier.size(16.dp))
            }
        }
    }

    if (dialogoNome) {
        var nome by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { dialogoNome = false },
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
                TextButton(enabled = nome.isNotBlank(), onClick = { vm.salvaSpot(nome); dialogoNome = false }) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { dialogoNome = false }) { Text("Annulla") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContenutoMeteo(ui: MeteoUi, p: PrevisioneMeteo) {
    val adessoSec = System.currentTimeMillis() / 1000
    // Dalla ora in corso alle prossime 72 ore.
    val ore = remember(p) { p.ore.filter { it.t >= adessoSec - 3600 }.take(73) }
    if (ore.isEmpty()) {
        Avviso("La previsione salvata è scaduta. Collegati a internet per aggiornarla.", pulsante = null) {}
        return
    }
    var selezionata by remember(p) { mutableIntStateOf(0) }
    val o = ore[selezionata.coerceIn(0, ore.lastIndex)]

    if (ui.vecchia || ui.errore != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.width(6.dp))
            Text(
                "Offline · dati delle ${Formati.ora(p.scaricata)} del ${Formati.giornoNumerico(p.scaricata)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Riepilogo(p, o, selezionata == 0)

    val maree = p.maree.filter { it.t >= ore.first().t && it.t <= ore.last().t }
    if (maree.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Maree", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                maree.take(8).forEach { m ->
                    val ms = m.t * 1000
                    val giorno = if (Formati.data(ms) == Formati.data(System.currentTimeMillis())) "" else
                        Formati.giornoBreve(ms).substringBeforeLast(' ') + " "
                    AssistChip(
                        onClick = {},
                        label = {
                            Text("${if (m.tipo == TipoMarea.ALTA) "Alta" else "Bassa"} $giorno${Formati.ora(ms)} " +
                                "(${segno(m.livello)} m)")
                        },
                    )
                }
            }
        }
    }

    Text(
        "Tocca o trascina un grafico per vedere un'ora precisa.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val c = MaterialTheme.colorScheme
    GraficoOrario(
        "Vento (nodi)", ore, { it.ventoKn }, { "%.0f kn".format(it) }, c.primary, selezionata, { selezionata = it },
        secondario = { it.raffiche }, etichettaSecondario = "raffiche", daZero = true,
    )
    if (p.haMare) {
        GraficoOrario("Onde (m)", ore, { it.onde }, { "%.1f m".format(Locale.ITALIAN, it) }, c.secondary, selezionata, { selezionata = it }, daZero = true)
        val segni = maree.map { m ->
            Segno(ore.indexOfFirst { it.t >= m.t }.coerceAtLeast(0), if (m.tipo == TipoMarea.ALTA) "A" else "B")
        }
        GraficoOrario("Marea (livello del mare)", ore, { it.livelloMare }, { "${segno(it)} m" }, c.tertiary, selezionata, { selezionata = it }, segni = segni)
    }
    GraficoOrario("Pressione (hPa)", ore, { it.pressione }, { "%.0f hPa".format(it) }, c.onSurfaceVariant, selezionata, { selezionata = it })
    if (p.haMare) {
        GraficoOrario("Temperatura dell'acqua", ore, { it.tempAcqua }, { "%.1f °C".format(Locale.ITALIAN, it) }, c.secondary, selezionata, { selezionata = it })
    }
    GraficoOrario("Temperatura dell'aria", ore, { it.tempAria }, { "%.0f °C".format(it) }, c.tertiary, selezionata, { selezionata = it })

    Text(
        "Dati Open-Meteo. Il livello del mare include marea e pressione ma la griglia è di circa 8 km: " +
            "va bene per scegliere l'ora, non per la navigazione. Nei porti e nelle lagune confrontalo con il mareografo.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!p.haMare) {
        Text(
            "Qui Open-Meteo non ha dati marini (punto sulla terraferma): scegli uno spot sulla costa.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Riepilogo(p: PrevisioneMeteo, o: OraMeteo, adesso: Boolean) {
    val ms = o.t * 1000
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (adesso) "Adesso" else "${Formati.giornoLungo(ms)}, ${Formati.ora(ms)}",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Navigation,
                    contentDescription = null,
                    // La freccia indica dove va il vento: direzione di provenienza + 180°.
                    modifier = Modifier.size(36.dp).rotate(((o.direzioneVento ?: 0) + 180f) % 360f),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        o.ventoKn?.let { "%.0f nodi".format(it) } ?: "—",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        listOfNotNull(
                            o.direzioneVento?.let { nomeVento(it) },
                            o.raffiche?.let { "raffiche %.0f".format(it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Row {
                Valore("Onde", o.onde?.let { "%.1f m".format(Locale.ITALIAN, it) + (o.periodoOnde?.let { s -> " · %.0f s".format(s) } ?: "") }, Modifier.weight(1f))
                Valore("Acqua", o.tempAcqua?.let { "%.1f °C".format(Locale.ITALIAN, it) }, Modifier.weight(1f))
            }
            Row {
                val tendenza = p.tendenzaPressione(o.t)
                Valore(
                    "Pressione",
                    o.pressione?.let {
                        "%.0f hPa".format(it) + (tendenza?.let { d -> " (%s%.1f in 3 h)".format(Locale.ITALIAN, if (d >= 0) "+" else "", d) } ?: "")
                    },
                    Modifier.weight(1f),
                )
                Valore("Aria", o.tempAria?.let { "%.0f °C".format(it) }, Modifier.weight(1f))
            }
            p.statoMarea(o.t)?.let { m ->
                Valore(
                    "Marea",
                    "${if (m.crescente) "Crescente" else "Calante"}: ${if (m.prossima.tipo == TipoMarea.ALTA) "alta" else "bassa"} " +
                        "alle ${Formati.ora(m.prossima.t * 1000)}",
                )
            }
        }
    }
}

@Composable
private fun Valore(etichetta: String, valore: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(etichetta, style = MaterialTheme.typography.labelMedium)
        Text(valore ?: "—", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Avviso(testo: String, pulsante: String?, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Air, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(testo, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            if (pulsante != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onClick) { Text(pulsante) }
            }
        }
    }
}

/** Direzione di provenienza del vento in otto settori, con il nome tradizionale. */
fun nomeVento(gradi: Int): String {
    val nomi = listOf(
        "N · Tramontana", "NE · Grecale", "E · Levante", "SE · Scirocco",
        "S · Ostro", "SO · Libeccio", "O · Ponente", "NO · Maestrale",
    )
    return nomi[(((gradi % 360) + 360 + 22) % 360) / 45]
}

private fun segno(v: Double) = "%s%.2f".format(Locale.ITALIAN, if (v > 0) "+" else "", v)
