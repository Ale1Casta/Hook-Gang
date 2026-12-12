package it.hookgang.app.ui.diario

import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.text.style.TextOverflow
import it.hookgang.shared.diario.Spot
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.catalogo.FotoSpecie
import it.hookgang.shared.catalogo.Specie
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

// I campi del modulo della cattura: specie, numero, data e ora, posizione, luogo e foto.

@Composable
internal fun SceltaSpecie(ui: FormUi, vm: FormCatturaViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Titolo("Specie")
        val scelta = ui.specie
        val libera = ui.bozza.specieLibera
        if (scelta != null || !libera.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (scelta != null) {
                        FotoSpecie(scelta, null, Modifier.size(64.dp, 46.dp).clip(RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(scelta?.nome ?: libera.orEmpty(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            scelta?.scientifico ?: if (ui.sconosciuta) {
                                "Aggiungi una foto: la vedrà il gruppo e servirà a riconoscerla per il catalogo"
                            } else {
                                "Specie da schedare: la scheda arriverà nel catalogo"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = if (scelta != null) FontStyle.Italic else FontStyle.Normal,
                        )
                    }
                    TextButton(onClick = vm::cambiaSpecie) { Text("Cambia") }
                }
            }
        } else {
            OutlinedTextField(
                value = ui.ricercaSpecie,
                onValueChange = vm::cercaSpecie,
                placeholder = { Text("Cerca nel catalogo o scrivi il nome") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ui.suggerimenti.take(6).forEachIndexed { i, specie ->
                    if (i > 0) HorizontalDivider()
                    RigaSuggerimento(specie) { vm.scegliSpecie(specie) }
                }
                val testo = ui.ricercaSpecie.trim()
                val esatta = ui.suggerimenti.any { it.nome.equals(testo, ignoreCase = true) }
                if (ui.suggerimenti.isNotEmpty() || testo.isNotEmpty()) HorizontalDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = vm::nonSoLaSpecie)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Non so la specie", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Con una foto: la riconosciamo e la aggiungiamo al catalogo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (testo.isNotEmpty() && !esatta) {
                    HorizontalDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClick = vm::usaSpecieLibera)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Usa \"$testo\" come specie da schedare", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun RigaSuggerimento(specie: Specie, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FotoSpecie(specie, null, Modifier.size(56.dp, 40.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(specie.nome, style = MaterialTheme.typography.bodyLarge)
            Text(
                specie.scientifico,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun Numero(numero: Int, onCambia: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Titolo("Numero")
            Text(
                "Quanti pesci di questa specie",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(onClick = { onCambia(-1) }, enabled = numero > 1) {
            Icon(Icons.Outlined.Remove, contentDescription = "Uno in meno")
        }
        Text(
            "$numero",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.width(56.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        FilledTonalIconButton(onClick = { onCambia(+1) }) {
            Icon(Icons.Outlined.Add, contentDescription = "Uno in più")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DataOra(
    dataOra: Long,
    onData: (java.time.LocalDate) -> Unit,
    onOra: (Int, Int) -> Unit,
) {
    var mostraData by remember { mutableStateOf(false) }
    var mostraOra by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Titolo("Quando")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = { mostraData = true },
                label = { Text(Formati.giornoBreve(dataOra)) },
                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, Modifier.size(18.dp)) },
            )
            AssistChip(
                onClick = { mostraOra = true },
                label = { Text(Formati.ora(dataOra)) },
                leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null, Modifier.size(18.dp)) },
            )
        }
    }

    if (mostraData) {
        // Il DatePicker lavora in UTC: si converte il giorno locale a mezzanotte UTC e ritorno.
        val giorno = Formati.data(dataOra)
        val stato = rememberDatePickerState(
            initialSelectedDateMillis = giorno.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { mostraData = false },
            confirmButton = {
                TextButton(onClick = {
                    stato.selectedDateMillis?.let {
                        onData(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    mostraData = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { mostraData = false }) { Text("Annulla") } },
        ) { DatePicker(state = stato) }
    }

    if (mostraOra) {
        val ora = Instant.ofEpochMilli(dataOra).atZone(Formati.zona()).toLocalTime()
        val stato = rememberTimePickerState(initialHour = ora.hour, initialMinute = ora.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { mostraOra = false },
            confirmButton = {
                TextButton(onClick = { onOra(stato.hour, stato.minute); mostraOra = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { mostraOra = false }) { Text("Annulla") } },
            text = { TimePicker(state = stato) },
        )
    }
}

@Composable
internal fun PosizioneCattura(
    ui: FormUi,
    onRileva: () -> Unit,
    onChiediPermesso: () -> Unit,
    onRimuovi: () -> Unit,
    onSpot: (Spot) -> Unit,
    onMappa: () -> Unit,
) {
    val b = ui.bozza
    val colori = MaterialTheme.colorScheme
    var menuSpot by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Titolo("Posizione")
        Card(
            colors = CardDefaults.cardColors(containerColor = colori.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    ui.posizione == StatoPosizione.IN_CORSO -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    ui.posizione != StatoPosizione.TROVATA -> Icon(Icons.Outlined.LocationOff, null, tint = colori.outline)
                    ui.origine == OriginePosizione.SPOT -> Icon(Icons.Outlined.Bookmark, null, tint = colori.tertiary)
                    ui.origine == OriginePosizione.MAPPA -> Icon(Icons.Outlined.Place, null, tint = colori.primary)
                    else -> Icon(Icons.Outlined.MyLocation, null, tint = colori.secondary)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val coordinate = if (b.lat != null && b.lon != null) {
                        "%.5f, %.5f".format(java.util.Locale.ROOT, b.lat, b.lon) + (b.precisioneM?.let { " (±${it.toInt()} m)" } ?: "")
                    } else null
                    val titolo = when (ui.posizione) {
                        StatoPosizione.IN_CORSO -> "Rilevo la posizione…"
                        StatoPosizione.TROVATA -> when (ui.origine) {
                            OriginePosizione.GPS -> "Qui (GPS)"
                            OriginePosizione.SPOT -> ui.nomePosizione ?: "Spot salvato"
                            OriginePosizione.MAPPA -> ui.nomePosizione ?: "Punto sulla mappa"
                            null -> "Posizione salvata"
                        }
                        StatoPosizione.SENZA_PERMESSO -> "GPS: permesso non concesso"
                        StatoPosizione.NON_DISPONIBILE -> "GPS: posizione non disponibile"
                        StatoPosizione.RIMOSSA -> "Nessuna posizione"
                    }
                    Text(titolo, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (ui.posizione == StatoPosizione.TROVATA && coordinate != null) {
                        Text(coordinate, style = MaterialTheme.typography.bodySmall, color = colori.onSurfaceVariant)
                    }
                }
                when (ui.posizione) {
                    StatoPosizione.TROVATA -> IconButton(onClick = onRimuovi) { Icon(Icons.Outlined.Close, contentDescription = "Togli posizione") }
                    StatoPosizione.IN_CORSO -> TextButton(onClick = onRimuovi) { Text("Salta") }
                    else -> Unit
                }
            }
        }

        if (ui.forseAltrove) {
            Text(
                "La cattura è di qualche ora fa: se non sei più dove hai pescato, scegli lo spot o il punto sulla mappa.",
                style = MaterialTheme.typography.bodySmall,
                color = colori.tertiary,
            )
        }

        // Tre modi per dire dove: il GPS di adesso, uno spot salvato, un punto sulla mappa.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = if (ui.posizione == StatoPosizione.SENZA_PERMESSO) onChiediPermesso else onRileva,
                label = { Text("Qui") },
                leadingIcon = { Icon(Icons.Outlined.MyLocation, null, Modifier.size(18.dp)) },
            )
            Box {
                AssistChip(
                    onClick = { menuSpot = true },
                    label = { Text("Spot") },
                    leadingIcon = { Icon(Icons.Outlined.Bookmark, null, Modifier.size(18.dp)) },
                    trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp)) },
                )
                DropdownMenu(expanded = menuSpot, onDismissRequest = { menuSpot = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    if (ui.spot.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Nessuno spot salvato: scegli il punto sulla mappa e salvalo") },
                            onClick = { menuSpot = false; onMappa() },
                        )
                    }
                    ui.spot.forEach { sp ->
                        DropdownMenuItem(
                            text = { Text(sp.nome) },
                            leadingIcon = { Icon(Icons.Outlined.Bookmark, null, tint = colori.tertiary) },
                            onClick = { menuSpot = false; onSpot(sp) },
                        )
                    }
                }
            }
            AssistChip(
                onClick = onMappa,
                label = { Text("Mappa") },
                leadingIcon = { Icon(Icons.Outlined.Map, null, Modifier.size(18.dp)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Luogo(ui: FormUi, vm: FormCatturaViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = ui.bozza.luogo.orEmpty(),
            onValueChange = { t -> vm.modifica { it.copy(luogo = t) } },
            label = { Text("Luogo (facoltativo)") },
            placeholder = { Text("Es. Diga Barcola") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        val altri = ui.luoghiRecenti.filter { it != ui.bozza.luogo }
        if (altri.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                altri.forEach { luogo ->
                    FilterChip(
                        selected = false,
                        onClick = { vm.modifica { it.copy(luogo = luogo) } },
                        label = { Text(luogo) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun FotoCattura(ui: FormUi, onScatta: () -> Unit, onGalleria: () -> Unit, onRimuovi: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Titolo(if (ui.sconosciuta) "Foto (obbligatoria)" else "Foto (facoltativa)")
        val percorso = ui.bozza.fotoPath
        when {
            ui.fotoInCaricamento -> Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            percorso != null -> Box {
                AsyncImage(
                    model = File(percorso),
                    contentDescription = "Foto della cattura",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(12.dp)),
                )
                FilledTonalIconButton(
                    onClick = onRimuovi,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                ) { Icon(Icons.Outlined.Delete, contentDescription = "Togli la foto") }
            }

            else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onScatta, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scatta")
                }
                OutlinedButton(onClick = onGalleria, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Galleria")
                }
            }
        }
        if (ui.erroreFoto) {
            Text("Non riesco a leggere questa immagine.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
