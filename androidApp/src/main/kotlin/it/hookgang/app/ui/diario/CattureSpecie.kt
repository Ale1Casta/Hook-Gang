package it.hookgang.app.ui.diario

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.app.ui.Formati
import it.hookgang.shared.diario.DiarioRepository

/** Tabella "Catture" della scheda specie, come nel documento: data, numero, luogo, note. */
@Composable
fun CattureSpecie(
    specieId: String,
    onApriCattura: (Long) -> Unit,
    vm: DiarioViewModel = viewModel(factory = DiarioViewModel.Factory),
) {
    val flusso = remember(specieId) { vm.cattureDiSpecie(specieId) }
    val catture by flusso.collectAsState(initial = emptyList())

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Le tue catture", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (catture.isEmpty()) {
            Text(
                "Nessuna cattura nel diario per questa specie.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Riga("Data", "N.", "Luogo", "Note", intestazione = true)
            catture.forEach { c ->
                HorizontalDivider()
                Riga(
                    Formati.giornoNumerico(c.dataOra),
                    c.numero.toString(),
                    c.luogo ?: "—",
                    c.note?.takeUnless { it == DiarioRepository.SEGNO_IMPORT } ?: "",
                    modifier = Modifier.clickable { onApriCattura(c.id) },
                )
            }
            HorizontalDivider()
            Riga("Totale", catture.sumOf { it.numero }.toString(), "", "", intestazione = true)
        }
    }
}

@Composable
private fun Riga(
    data: String,
    numero: String,
    luogo: String,
    note: String,
    intestazione: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val stile = if (intestazione) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
    val peso = if (intestazione) FontWeight.SemiBold else FontWeight.Normal
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(data, style = stile, fontWeight = peso, modifier = Modifier.weight(1.1f))
        Text(numero, style = stile, fontWeight = peso, modifier = Modifier.weight(0.45f))
        Text(luogo, style = stile, fontWeight = peso, modifier = Modifier.weight(1.1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(note, style = stile, fontWeight = peso, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
