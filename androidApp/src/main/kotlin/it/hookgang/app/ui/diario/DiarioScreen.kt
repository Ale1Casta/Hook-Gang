package it.hookgang.app.ui.diario

import androidx.compose.material.icons.outlined.DoNotDisturbOn
import java.time.LocalDate
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.FileDownload
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import it.hookgang.app.ui.tema.spazioBarra
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.foundation.shape.CircleShape
import it.hookgang.app.ui.tema.SelettorePillola
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Phishing
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.catalogo.Etichetta
import it.hookgang.app.ui.catalogo.FotoSpecie
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiarioScreen(
    onNuovaCattura: () -> Unit,
    onApriCattura: (Long) -> Unit,
    onApriSpecie: (String) -> Unit,
    vm: DiarioViewModel = viewModel(factory = DiarioViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var scheda by rememberSaveable { mutableIntStateOf(0) }
    val contesto = LocalContext.current
    val scope = rememberCoroutineScope()
    // Esporta in CSV: si sceglie dove salvarlo (Download, Drive…), poi lo si apre con Excel o Fogli.
    val esporta = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val n = vm.esportaCsv(uri, contesto.contentResolver)
            Toast.makeText(
                contesto,
                when (n) { null -> "Non riesco a scrivere il file"; 1 -> "Esportata 1 cattura"; else -> "Esportate $n catture" },
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Diario", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    if (ui.catture.isNotEmpty()) {
                        IconButton(onClick = { esporta.launch("hook-gang-diario-${LocalDate.now()}.csv") }) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = "Esporta in CSV")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNuovaCattura,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 2.dp),
                modifier = Modifier.padding(bottom = spazioBarra()),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Nuova cattura") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SelettorePillola(
                voci = listOf("Catture", "Per specie"),
                selezionata = scheda,
                onSeleziona = { scheda = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                !ui.caricato -> Unit
                ui.catture.isEmpty() -> DiarioVuoto(
                    puoImportare = !ui.diarioDocumentoImportato,
                    onImporta = vm::importaDiarioDocumento,
                )
                scheda == 0 -> ElencoCatture(ui.catture, onApriCattura)
                else -> ElencoPerSpecie(ui, onApriSpecie)
            }
        }
    }
}

@Composable
private fun ElencoCatture(catture: List<VoceCattura>, onApri: (Long) -> Unit) {
    val perGiorno = catture.groupBy { Formati.data(it.cattura.dataOra) }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + spazioBarra()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        perGiorno.forEach { (_, voci) ->
            item(key = "g-${voci.first().cattura.dataOra}-${voci.first().cattura.id}") {
                val pesci = voci.sumOf { it.cattura.numero }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp)) {
                    Text(
                        Formati.giornoLungo(voci.first().cattura.dataOra),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        Formati.pesci(pesci),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(voci, key = { it.cattura.id }) { voce -> RigaCattura(voce) { onApri(voce.cattura.id) } }
        }
    }
}

@Composable
private fun RigaCattura(voce: VoceCattura, onClick: () -> Unit) {
    val c = voce.cattura
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniaturaCattura(voce, Modifier.size(width = 72.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(voce.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val dettagli = listOfNotNull(Formati.ora(c.dataOra), c.luogo, c.esca).joinToString(" · ")
                Text(
                    dettagli,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (voce.daSchedare || c.rilasciati) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (voce.daSchedare) Etichetta("Da schedare", evidenza = false)
                        if (c.rilasciati) Etichetta("Rilasciati", evidenza = false, stagione = true)
                    }
                }
            }
            if (!c.senzaCatture) Text(
                "× ${c.numero}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun ElencoPerSpecie(ui: DiarioUi, onApriSpecie: (String) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp + spazioBarra()),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Text(
                "${Formati.pesci(ui.totalePesci)} in ${ui.numeroCatture} catture, ${ui.riepilogo.size} specie",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        items(ui.riepilogo, key = { (it.riepilogo.specieId ?: "libera") + it.nome }) { voce ->
            val id = voce.specie?.id
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = id != null) { id?.let(onApriSpecie) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(voce.nome, style = MaterialTheme.typography.titleMedium)
                        if (voce.specie == null) {
                            Spacer(Modifier.width(8.dp))
                            Etichetta("Da schedare", evidenza = false)
                        }
                    }
                    Text(
                        "${voce.riepilogo.catture} uscite · ultima ${Formati.giornoBreve(voce.riepilogo.ultima)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "${voce.riepilogo.pesci}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = if (id != null) MaterialTheme.colorScheme.outline else Color.Transparent,
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun DiarioVuoto(puoImportare: Boolean, onImporta: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp).padding(bottom = spazioBarra()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.MenuBook,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(12.dp))
        Text("Nessuna cattura ancora", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Tocca \"Nuova cattura\": specie, numero e salva. Data, ora e posizione si compilano da sole.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (puoImportare) {
            Spacer(Modifier.height(24.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Dal documento \"Diario di pesca\"",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "3 menole, 1 fragolino, 1 mormora e 1 tanuta del 24/11/2026.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = onImporta) { Text("Importa queste catture") }
                }
            }
        }
    }
}

@Composable
fun MiniaturaCattura(voce: VoceCattura, modifier: Modifier) {
    val foto = voce.cattura.fotoPath
    when {
        foto != null -> AsyncImage(
            model = File(foto),
            contentDescription = voce.nome,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        voce.specie != null -> FotoSpecie(voce.specie, urlRete = voce.urlFotoSpecie, modifier = modifier)
        else -> Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(
                if (voce.cattura.senzaCatture) Icons.Outlined.DoNotDisturbOn else Icons.Outlined.Phishing,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
