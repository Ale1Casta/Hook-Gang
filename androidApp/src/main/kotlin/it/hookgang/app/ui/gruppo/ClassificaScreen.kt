package it.hookgang.app.ui.gruppo

import it.hookgang.app.ui.tema.spazioBarra
import it.hookgang.app.ui.tema.SelettorePillola
import it.hookgang.app.ui.tema.PALLINO_BLU
import it.hookgang.app.ui.tema.PALLINO_ROSSO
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.profilo.Avatar
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.Periodo
import it.hookgang.shared.gruppo.StatoGruppo

/** Scheda Classifica: accesso, nome, gruppo e poi classifica con la bacheca delle catture. */
@Composable
fun ClassificaScreen(
    vm: GruppoViewModel = viewModel(factory = GruppoViewModel.Factory),
    onApriCattura: (String) -> Unit = {},
    onApriProfilo: (String) -> Unit = {},
) {
    val stato by vm.stato.collectAsStateWithLifecycle()
    val errore by vm.errore.collectAsStateWithLifecycle()
    val occupato by vm.occupato.collectAsStateWithLifecycle()

    when (val s = stato) {
        StatoGruppo.Caricamento -> Centro { CircularProgressIndicator() }
        StatoGruppo.Ospite -> Accesso(vm, occupato, errore)
        is StatoGruppo.SenzaNome -> SceltaNome(vm, occupato, errore)
        is StatoGruppo.SenzaGruppo -> SceltaGruppo(s.nome, vm, occupato, errore)
        is StatoGruppo.NelGruppo -> Classifica(s, vm, onApriCattura, onApriProfilo)
        is StatoGruppo.NonRaggiungibile -> Centro {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))
            Text(s.messaggio, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = vm::riprova, enabled = !occupato) { Text("Riprova") }
        }
    }
}

// ---------------------------------------------------------------------------------- classifica

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Classifica(
    s: StatoGruppo.NelGruppo,
    vm: GruppoViewModel,
    onApriCattura: (String) -> Unit,
    onApriProfilo: (String) -> Unit,
) {
    val ui by vm.classifica.collectAsStateWithLifecycle()
    val social by vm.commenti.interazioni.collectAsStateWithLifecycle()
    val nuovi by vm.commenti.nuovi.collectAsStateWithLifecycle()
    val nuove by vm.nuove.collectAsStateWithLifecycle()
    // Le catture nuove già mostrate qui: tengono il pallino blu finché non si esce dalla Classifica.
    var nuoveQui by remember { mutableStateOf(emptySet<String>()) }
    var invito by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var esci by remember { mutableStateOf(false) }
    var riepilogo by remember { mutableStateOf<Selezione?>(null) }
    val elenco = androidx.compose.foundation.lazy.rememberLazyListState()
    /** La cattura raggiunta con "Vai" e il colore del suo bordo (rosso: novità, blu: cattura nuova). */
    var evidenzia by remember { mutableStateOf<Pair<String, Color>?>(null) }

    Scaffold { padding ->
        PullToRefreshBox(
            isRefreshing = ui.caricamento && ui.caricata,
            onRefresh = vm::aggiornaClassifica,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            val sel = ui.selezione
            val posti = remember(ui.membri, ui.catture, sel) { classificaDi(ui.membri, ui.catture, sel) }
            val mosse = remember(ui.membri, ui.catture, sel) { movimenti(ui.membri, ui.catture, sel) }
            // Le catture con novità fuori dal periodo scelto: in Catture pallino sulla freccia verso di loro e
            // riga "Vai" (in Classifica e Numeri le frecce restano senza). Rosso: commenti o reazioni nuovi.
            // Blu: catture nuove degli altri. Il rosso ha la precedenza.
            val fuori = ui.catture.filter { it.numero > 0 && it.id in nuovi && !sel.contiene(it) }.sortedByDescending { it.dataOra }
            val fuoriBlu = ui.catture.filter { it.id in nuove && !sel.contiene(it) }.sortedByDescending { it.dataOra }
            fun verso(l: List<CatturaGruppo>, prima: Boolean) =
                l.any { if (prima) it.dataOra < sel.intervallo.first else it.dataOra > sel.intervallo.last }
            fun freccia(prima: Boolean) = when {
                ui.sezione != Sezione.Catture -> null
                verso(fuori, prima) -> PALLINO_ROSSO
                verso(fuoriBlu, prima) -> PALLINO_BLU
                else -> null
            }
            val listaCatture = ui.catture.filter { it.numero > 0 && sel.contiene(it) }
            fun vaiA(c: CatturaGruppo, colore: Color) {
                val d = java.time.Instant.ofEpochMilli(c.dataOra).atZone(Formati.zona()).toLocalDate()
                vm.vaiAlPeriodo(if (sel is Selezione.Anno) Selezione.Anno(d.year) else Selezione.Mese(d.year, d.monthValue))
                evidenzia = c.id to colore
            }
            // Le catture nuove che si vedono in Catture contano come viste (il pallino resta fino all'uscita).
            val nuoveMostrate = if (ui.sezione == Sezione.Catture) listaCatture.filter { it.id in nuove }.map { it.id } else emptyList()
            LaunchedEffect(nuoveMostrate) {
                if (nuoveMostrate.isEmpty()) return@LaunchedEffect
                nuoveQui = nuoveQui + nuoveMostrate
                vm.segnaViste(nuoveMostrate)
            }
            // "Vai": cambiato il periodo si scorre fino alla cattura, che resta evidenziata un attimo.
            LaunchedEffect(evidenzia, sel, ui.sezione) {
                val id = evidenzia?.first ?: return@LaunchedEffect
                val posto = listaCatture.indexOfFirst { it.id == id }
                if (posto < 0) return@LaunchedEffect
                kotlinx.coroutines.delay(100)
                val visibile = elenco.layoutInfo.visibleItemsInfo.firstOrNull { (it.key as? String)?.startsWith("c-") == true }
                val base = visibile?.let { v -> v.index - listaCatture.indexOfFirst { "c-" + it.id == v.key } }
                    ?: elenco.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "novita" }?.let { it.index + 1 }
                if (base != null) elenco.animateScrollToItem(maxOf(0, base + posto - 1))
                kotlinx.coroutines.delay(2500)
                evidenzia = null
            }
            LazyColumn(
                state = elenco,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 16.dp + spazioBarra()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // La testata scorre con la pagina; un nome del gruppo lungo va a capo.
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f).padding(top = 4.dp)) {
                            Text(s.gruppo.nome, style = MaterialTheme.typography.headlineMedium)
                            Text(s.nome, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { invito = true }) { Icon(Icons.Outlined.PersonAdd, "Invita amici") }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Altro") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    DropdownMenuItem(
                                        text = { Text("Esci dall'account") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null) },
                                        onClick = { menu = false; esci = true },
                                    )
                                }
                            }
                            // In alto a destra: la propria foto, che apre il profilo.
                            IconButton(onClick = { vm.io?.let(onApriProfilo) }) {
                                Avatar(
                                    url = s.urlAvatar, nome = s.nome, colore = MaterialTheme.colorScheme.primaryContainer,
                                    dimensione = 34.dp, chiave = s.avatarPath,
                                )
                            }
                        }
                    }
                }
                item {
                    SelettorePillola(
                        voci = Sezione.entries.map { it.titolo },
                        selezionata = Sezione.entries.indexOf(ui.sezione),
                        onSeleziona = { vm.scegliSezione(Sezione.entries[it]) },
                        pallini = when {
                            nuovi.isNotEmpty() -> mapOf(Sezione.Catture.ordinal to PALLINO_ROSSO)
                            nuove.isNotEmpty() -> mapOf(Sezione.Catture.ordinal to PALLINO_BLU)
                            else -> emptyMap()
                        },
                    )
                }
                item {
                    SelettorePillola(
                        voci = Periodo.entries.map { it.titolo },
                        selezionata = Periodo.entries.indexOf(sel.periodo),
                        onSeleziona = { vm.scegliPeriodo(Periodo.entries[it]) },
                    )
                }
                if (sel != Selezione.Sempre) item { Navigatore(sel, vm::sposta, freccia(prima = true), freccia(prima = false)) }
                ui.errore?.let { e ->
                    item { Avviso(e) }
                }
                if (!ui.caricata && ui.caricamento) {
                    item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
                }
                if (ui.caricata) when (ui.sezione) {
                    Sezione.Classifica -> {
                        // Riepilogo del periodo scelto se è finito; nei primi 7 giorni del mese anche quello del mese appena chiuso.
                        val daRiepilogare = when {
                            sel.concluso() -> sel
                            sel is Selezione.Mese && sel.inCorso() && java.time.LocalDate.now(Formati.zona()).dayOfMonth <= 7 -> sel.sposta(-1)
                            else -> null
                        }?.takeIf { r -> ui.catture.any { it.numero > 0 && r.contiene(it) } }
                        daRiepilogare?.let { r ->
                            item(key = "riepilogo") {
                                val postiR = remember(ui.membri, ui.catture, r) { classificaDi(ui.membri, ui.catture, r) }
                                CartaRiepilogo(r, postiR, vm.io, specieDi(ui.catture, vm.io, r)) { riepilogo = r }
                            }
                        }
                        // Nei periodi finiti in cima c'è il riepilogo: il pesce più grande scende sotto il podio.
                        val record = vm.record(ui)
                        val passato = sel.concluso()
                        if (!passato) record?.let { r -> item(key = "record") { CartaRecord(r, vm) { onApriCattura(r.cattura.id) } } }
                        if (posti.size > 1 && posti.first().totale > 0) item { Podio(posti.take(3), vm.io, sel, onApriProfilo) }
                        if (passato) record?.let { r -> item(key = "record") { CartaRecord(r, vm) { onApriCattura(r.cattura.id) } } }
                        items(posti, key = { "p-" + it.profiloId }) { p ->
                            RigaClassifica(posizione(posti, p), p, io = p.profiloId == vm.io, mossa = mosse[p.profiloId] ?: 0) { onApriProfilo(p.profiloId) }
                        }
                        if (posti.size <= 1) item { InvitaAmici(s.gruppo) { invito = true } }
                    }
                    Sezione.Catture -> {
                        val lista = listaCatture
                        fuori.firstOrNull()?.let { c ->
                            item(key = "novita") { AvvisoNovita(c, fuori.size - 1, vm, blu = false) { vaiA(c, PALLINO_ROSSO) } }
                        }
                        fuoriBlu.firstOrNull()?.let { c ->
                            item(key = "nuove") { AvvisoNovita(c, fuoriBlu.size - 1, vm, blu = true) { vaiA(c, PALLINO_BLU) } }
                        }
                        if (lista.isEmpty()) item {
                            Text(
                                "Nessuna cattura in questo periodo. Le nuove arrivano qui da sole.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                        items(lista, key = { "c-" + it.id }) { c ->
                            CartaCattura(
                                c, vm,
                                reazioni = social?.reazioni?.get(c.id).orEmpty(),
                                commenti = social?.commenti?.get(c.id)?.size ?: 0,
                                nuovi = c.id in nuovi,
                                nuova = c.id in nuove || c.id in nuoveQui,
                                evidenziata = evidenzia?.takeIf { it.first == c.id }?.second,
                            ) { onApriCattura(c.id) }
                        }
                    }
                    Sezione.Numeri -> item {
                        val n = remember(ui.membri, ui.catture, sel) { numeri(ui.membri, ui.catture, sel, vm::nomeSpecie) }
                        SezioneNumeri(n)
                    }
                }
            }
        }
    }

    riepilogo?.let { r ->
        RiepilogoDialog(r, s.gruppo.nome, vm.io, ui.membri, ui.catture, vm) { riepilogo = null }
    }
    if (invito) Invito(s.gruppo) { invito = false }
    if (esci) ConfermaUscita(onConferma = { esci = false; vm.esci() }, onAnnulla = { esci = false })
}
