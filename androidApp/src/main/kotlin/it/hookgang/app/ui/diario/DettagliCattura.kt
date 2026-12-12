package it.hookgang.app.ui.diario

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

// Il fondo del modulo della cattura: misura, peso, tecnica ed esca con le proposte, e cosa condividere col gruppo.

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Dettagli(ui: FormUi, vm: FormCatturaViewModel) {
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
internal fun Condivisione(ui: FormUi, vm: FormCatturaViewModel) {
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
