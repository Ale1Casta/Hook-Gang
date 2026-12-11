package it.hookgang.app.ui.catalogo

import it.hookgang.app.ui.tema.SelettorePillola
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import it.hookgang.app.ui.tema.spazioBarra
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.shared.catalogo.OrigineCatalogo
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.catalogo.StatoAggiornamento
import java.time.LocalDate
import androidx.compose.foundation.background
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogoScreen(
    onApriSpecie: (String) -> Unit,
    onDaSchedare: () -> Unit = {},
    onApriMia: (Long) -> Unit = {},
    onApriDelGruppo: (String) -> Unit = {},
    vm: CatalogoViewModel = viewModel(factory = CatalogoViewModel.Factory),
    vmMappa: MappaCatalogoViewModel = viewModel(factory = MappaCatalogoViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var sezione by rememberSaveable { mutableIntStateOf(0) }
    var tendina by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val inCorso = ui.aggiornamento is StatoAggiornamento.InCorso

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Catalogo", style = MaterialTheme.typography.headlineMedium) },
            actions = {
                if (sezione == 1) Unit
                else if (inCorso) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = vm::aggiorna) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Controlla aggiornamenti")
                    }
                }
            },
        )

        SelettorePillola(
            voci = listOf("Specie", "Mappa"),
            selezionata = sezione,
            onSeleziona = { sezione = it; focus.clearFocus() },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        if (sezione == 1) {
            MappaCatalogo(vmMappa, onApriMia = onApriMia, onApriDelGruppo = onApriDelGruppo)
            return@Column
        }

        OutlinedTextField(
            value = ui.ricerca,
            onValueChange = vm::cerca,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("Cerca per nome, tecnica o esca") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ui.ricerca.isNotEmpty()) {
                        IconButton(onClick = { vm.cerca("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Cancella ricerca")
                        }
                    }
                    if (ui.totale > 0) {
                        val quanti = ui.filtri.attivi.size + if (ui.filtri.tecnica != null) 1 else 0
                        IconButton(
                            onClick = { tendina = !tendina; focus.clearFocus() },
                            colors = if (tendina) IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) else IconButtonDefaults.iconButtonColors(),
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            BadgedBox(badge = {
                                if (quanti > 0) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("$quanti") }
                            }) { Icon(Icons.Outlined.Tune, contentDescription = "Filtri") }
                        }
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )

        if (ui.totale > 0) TendinaFiltri(ui, vm, aperta = tendina, onChiudi = { tendina = false })
        RigaStato(ui, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))

        PullToRefreshBox(
            isRefreshing = inCorso,
            onRefresh = vm::aggiorna,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                !ui.caricato -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                ui.totale == 0 -> MessaggioVuoto("Il catalogo è vuoto.\nTira giù per scaricarlo da GitHub.")
                ui.cercate == 0 -> MessaggioVuoto("Nessuna specie trovata per \"${ui.ricerca}\".")
                ui.risultati.isEmpty() -> Column(
                    Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Nessuna specie con questi filtri.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onClick = vm::togliFiltri) { Text("Togli i filtri") }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + spazioBarra()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (ui.ricerca.isEmpty() && ui.filtri.vuoti) item(key = "da-schedare") { AvvisoDaSchedare(onApri = onDaSchedare) }
                    items(ui.risultati, key = { it.id }) { specie ->
                        SchedaElenco(
                            specie = specie,
                            urlFoto = vm.urlFoto(specie),
                            onClick = { focus.clearFocus(); onApriSpecie(specie.id) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tendina dei filtri sotto la ricerca: tutte le voci in vista, divise tra "Mostra solo" e "Tecnica".
 * A tendina chiusa restano in vista i filtri scelti, ognuno con la sua ✕.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TendinaFiltri(ui: CatalogoUi, vm: CatalogoViewModel, aperta: Boolean, onChiudi: () -> Unit) {
    val f = ui.filtri
    val colori = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
    )
    AnimatedVisibility(visible = aperta, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Mostra solo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filtro.entries.forEach { x ->
                        FilterChip(
                            selected = x in f.attivi, onClick = { vm.tocca(x) }, label = { Text(x.titolo) },
                            shape = RoundedCornerShape(50), colors = colori,
                        )
                    }
                }
                Text("Tecnica", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.tecniche.forEach { t ->
                        FilterChip(
                            selected = f.tecnica == t, onClick = { vm.tecnica(if (f.tecnica == t) null else t) }, label = { Text(t) },
                            shape = RoundedCornerShape(50), colors = colori,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!f.vuoti) TextButton(onClick = vm::togliFiltri, modifier = Modifier.weight(1f)) { Text("Togli i filtri") }
                    Button(onClick = onChiudi, modifier = Modifier.weight(1f)) {
                        Text(if (ui.risultati.size == 1) "Mostra 1 specie" else "Mostra ${ui.risultati.size} specie")
                    }
                }
            }
        }
    }
    if (!aperta && !f.vuoti) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp),
        ) {
            val togli = @Composable { testo: String, fa: () -> Unit ->
                FilterChip(
                    selected = true, onClick = fa, label = { Text(testo) },
                    trailingIcon = { Icon(Icons.Outlined.Close, "Togli $testo", Modifier.size(16.dp)) },
                    shape = RoundedCornerShape(50), colors = colori,
                )
            }
            Filtro.entries.filter { it in f.attivi }.forEach { x -> togli(x.titolo) { vm.tocca(x) } }
            f.tecnica?.let { t -> togli(t) { vm.tecnica(null) } }
        }
    }
}

@Composable
private fun RigaStato(ui: CatalogoUi, modifier: Modifier = Modifier) {
    val versione = ui.versione?.let { "Versione $it" } ?: "Nessun catalogo"
    val (icona, testo) = when (val a = ui.aggiornamento) {
        is StatoAggiornamento.Aggiornato -> Icons.Outlined.CloudDone to "aggiornato ora da GitHub"
        StatoAggiornamento.GiaAggiornato -> Icons.Outlined.CloudDone to "aggiornato"
        is StatoAggiornamento.Errore -> Icons.Outlined.CloudOff to "offline · ${a.messaggio.lowercase()}"
        StatoAggiornamento.InCorso -> Icons.Outlined.Refresh to "controllo aggiornamenti…"
        StatoAggiornamento.MaiControllato -> Icons.Outlined.CloudOff to when (ui.origine) {
            OrigineCatalogo.INCLUSO -> "copia inclusa nell'app"
            OrigineCatalogo.CACHE -> "copia salvata"
            else -> ""
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icona, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(6.dp))
        Text(
            listOf(versione, if (ui.filtri.vuoti) "${ui.totale} specie" else "${ui.risultati.size} di ${ui.totale} specie", testo).filter { it.isNotEmpty() }.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SchedaElenco(specie: Specie, urlFoto: String?, onClick: () -> Unit) {
    val meseCorrente = LocalDate.now().monthValue
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            FotoSpecie(
                specie = specie,
                urlRete = urlFoto,
                modifier = Modifier
                    .size(width = 104.dp, height = 72.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(specie.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    specie.scientifico,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Etichetta(
                        testo = specie.misuraMinimaCm?.let { "Min $it cm" } ?: "Nessuna minima",
                        evidenza = specie.misuraMinimaCm != null,
                    )
                    if (meseCorrente in specie.mesiMigliori) {
                        Etichetta(testo = "In stagione", evidenza = false, stagione = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessaggioVuoto(testo: String) {
    // Colonna scorrevole così il "tira giù per aggiornare" funziona anche a elenco vuoto.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(32.dp)) {
        item {
            Text(
                testo,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
