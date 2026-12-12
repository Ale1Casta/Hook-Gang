package it.hookgang.app.ui.diario

import it.hookgang.app.ui.tema.ALTEZZA_BARRA
import androidx.compose.foundation.shape.CircleShape
import it.hookgang.app.ui.tema.SelettorePillola
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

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
internal fun Titolo(testo: String) {
    Text(testo, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun AvvisoForm(testo: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(testo, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
