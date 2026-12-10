package it.hookgang.app.ui.diario


import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import it.hookgang.app.ui.tema.ALTEZZA_BARRA
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import it.hookgang.app.ui.tema.SelettorePillola
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.text.style.TextOverflow
import it.hookgang.shared.diario.Spot
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.catalogo.FotoSpecie
import it.hookgang.shared.catalogo.Specie
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormCatturaScreen(
    onChiudi: () -> Unit,
    onSalvata: (Long) -> Unit,
    onScegliSullaMappa: () -> Unit = {},
    vm: FormCatturaViewModel = viewModel(factory = FormCatturaViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    val permessoPosizione = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { risposte -> vm.permessoPosizione(risposte.values.any { it }) }
    val galleria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(vm::importaFoto)
    }
    val fotocamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        vm.scattoTerminato(ok)
    }
    val chiediPosizione = {
        permessoPosizione.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    // Nuova cattura senza permesso: lo chiede subito, una volta sola.
    var giaChiesto by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.caricato, ui.posizione) {
        if (ui.caricato && !ui.modifica && ui.posizione == StatoPosizione.SENZA_PERMESSO && !giaChiesto) {
            giaChiesto = true
            chiediPosizione()
        }
    }
    LaunchedEffect(ui.salvataId) { ui.salvataId?.let(onSalvata) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    when {
                        ui.senzaCatture && ui.modifica -> "Modifica uscita"
                        ui.senzaCatture -> "Uscita senza catture"
                        ui.modifica -> "Modifica cattura"
                        else -> "Nuova cattura"
                    }
                )
            },
            navigationIcon = {
                IconButton(onClick = onChiudi) { Icon(Icons.Outlined.Close, contentDescription = "Chiudi senza salvare") }
            },
        )
        if (!ui.caricato) return@Column

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(0.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelettorePillola(
                    voci = listOf("Cattura", "Senza catture"),
                    selezionata = if (ui.senzaCatture) 1 else 0,
                    onSeleziona = { vm.senzaCatture(it == 1) },
                )
                if (ui.senzaCatture) {
                    Text(
                        "Sei uscito ma non hai preso niente: registrarlo aiuta l'indice a capire anche quando non abboccano.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!ui.senzaCatture) {
                SceltaSpecie(ui, vm)
                Numero(ui.bozza.numero, vm::numero)
            }
            DataOra(ui.bozza.dataOra, vm::impostaData, vm::impostaOra)
            PosizioneCattura(
                ui,
                onRileva = vm::rilevaPosizione,
                onChiediPermesso = chiediPosizione,
                onRimuovi = vm::rimuoviPosizione,
                onSpot = vm::usaSpot,
                onMappa = onScegliSullaMappa,
            )
            Luogo(ui, vm)
            if (!ui.senzaCatture) {
                FotoCattura(
                    ui = ui,
                    onScatta = { fotocamera.launch(vm.nuovoScatto()) },
                    onGalleria = { galleria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onRimuovi = vm::rimuoviFoto,
                )
            }
            Dettagli(ui, vm)
            Condivisione(ui, vm)
            // Spazio per il tasto sospeso, così l'ultimo interruttore non ci resta sotto.
            Spacer(Modifier.navigationBarsPadding().height(ALTEZZA_BARRA + 8.dp))
        }
    }

    if (ui.caricato) {
        // Un solo tasto sospeso a pillola, alla stessa altezza della barra delle sezioni.
        Button(
            onClick = vm::salva,
            enabled = ui.puoSalvare,
            shape = CircleShape,
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 2.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)
                .height(56.dp),
        ) {
            run {
                if (ui.salvataggio) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(
                    when {
                        ui.senzaCatture -> "Salva uscita"
                        ui.mancaFoto -> "Aggiungi una foto per salvare"
                        ui.haSpecie -> "Salva cattura"
                        else -> "Scegli la specie per salvare"
                    }
                )
            }
        }
    }
    }
}

@Composable
private fun Titolo(testo: String) {
    Text(testo, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SceltaSpecie(ui: FormUi, vm: FormCatturaViewModel) {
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
private fun Numero(numero: Int, onCambia: (Int) -> Unit) {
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
private fun DataOra(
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
private fun PosizioneCattura(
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
private fun Luogo(ui: FormUi, vm: FormCatturaViewModel) {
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
private fun FotoCattura(ui: FormUi, onScatta: () -> Unit, onGalleria: () -> Unit, onRimuovi: () -> Unit) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dettagli(ui: FormUi, vm: FormCatturaViewModel) {
    val b = ui.bozza
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Titolo("Dettagli (facoltativi)")

        if (!ui.senzaCatture) OutlinedTextField(
            value = ui.lunghezzaTesto,
            onValueChange = vm::lunghezza,
            label = { Text("Lunghezza del pesce più piccolo (cm)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            supportingText = ui.specie?.misuraMinimaCm?.let { { Text("Misura minima: $it cm") } },
        )
        ui.avvisoMisura?.let { AvvisoForm(it) }
        if (!ui.senzaCatture) OutlinedTextField(
            value = ui.pesoTesto,
            onValueChange = vm::peso,
            label = { Text(if (b.numero > 1) "Peso totale (kg)" else "Peso (kg)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            supportingText = ui.stimaPeso?.let { { Text(it) } },
        )
        ui.avvisoLimite?.let { AvvisoForm(it) }

        CampoConProposte(
            etichetta = "Tecnica",
            valore = b.tecnica.orEmpty(),
            proposte = ui.specie?.tecniche ?: TECNICHE_COMUNI,
            onCambia = { t -> vm.modifica { it.copy(tecnica = t) } },
        )
        CampoConProposte(
            etichetta = "Esca",
            valore = b.esca.orEmpty(),
            proposte = ui.specie?.esche ?: ESCHE_COMUNI,
            onCambia = { t -> vm.modifica { it.copy(esca = t) } },
        )

        if (!ui.senzaCatture) RigaInterruttore(
            titolo = "Rilasciati",
            descrizione = "Contano comunque in classifica",
            attivo = b.rilasciati,
            onCambia = { v -> vm.modifica { it.copy(rilasciati = v) } },
        )
        ui.avvisoProtetta?.let { AvvisoForm(it) }

        OutlinedTextField(
            value = b.note.orEmpty(),
            onValueChange = { t -> vm.modifica { it.copy(note = t) } },
            label = { Text("Note") },
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampoConProposte(etichetta: String, valore: String, proposte: List<String>, onCambia: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = valore,
            onValueChange = onCambia,
            label = { Text(etichetta) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            proposte.forEach { p ->
                FilterChip(
                    selected = valore.equals(p, ignoreCase = true),
                    onClick = { onCambia(if (valore.equals(p, ignoreCase = true)) "" else p) },
                    label = { Text(p) },
                    // Scelto: verde pieno, ben visibile anche sul vetro.
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = valore.equals(p, ignoreCase = true),
                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun Condivisione(ui: FormUi, vm: FormCatturaViewModel) {
    val b = ui.bozza
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Titolo("Condivisione con il gruppo")
        Text(
            if (ui.senzaCatture) {
                "Al gruppo arrivano data, tecnica ed esca: conta nei tuoi giorni di pesca, non in classifica né in bacheca. " +
                    "Con la posizione condivisa anche il punto e il meteo. Luogo e note restano privati."
            } else {
                "Al gruppo arrivano specie, numero, misura, peso, data, tecnica ed esca. Con la posizione condivisa anche " +
                    "il punto e il meteo. Luogo e note restano sempre privati. Tutto il resto ha comunque una copia privata sul server."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!ui.senzaCatture) RigaInterruttore(
            titolo = "Condividi foto",
            descrizione = when {
                ui.sconosciuta -> "Sempre condivisa per una specie sconosciuta"
                b.fotoPath == null -> "Nessuna foto"
                else -> null
            },
            attivo = b.fotoCondivisa || (ui.sconosciuta && b.fotoPath != null),
            abilitato = b.fotoPath != null && !ui.sconosciuta,
            onCambia = { v -> vm.modifica { it.copy(fotoCondivisa = v) } },
        )
        RigaInterruttore(
            titolo = "Condividi posizione",
            descrizione = if (b.lat == null) "Nessuna posizione" else null,
            attivo = b.posizioneCondivisa,
            abilitato = b.lat != null,
            onCambia = { v -> vm.modifica { it.copy(posizioneCondivisa = v) } },
        )
    }
}

@Composable
private fun RigaInterruttore(
    titolo: String,
    descrizione: String?,
    attivo: Boolean,
    onCambia: (Boolean) -> Unit,
    abilitato: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = abilitato) { onCambia(!attivo) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titolo, style = MaterialTheme.typography.bodyLarge)
            descrizione?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = attivo, onCheckedChange = onCambia, enabled = abilitato)
    }
}

private val TECNICHE_COMUNI = listOf("Bolentino", "Bolognese", "Surfcasting", "Spinning", "Light rockfishing")
private val ESCHE_COMUNI = listOf("Coreano", "Gamberetto", "Calamaro", "Sarda", "Artificiale")

@Composable
private fun AvvisoForm(testo: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(testo, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
