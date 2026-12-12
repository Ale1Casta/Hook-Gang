package it.hookgang.app.ui.gruppo

import it.hookgang.app.ui.tema.spazioBarra
import it.hookgang.app.ui.tema.SelettorePillola
import it.hookgang.app.ui.tema.PALLINO_BLU
import it.hookgang.app.ui.tema.PALLINO_ROSSO
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import it.hookgang.app.ui.tema.Card
import it.hookgang.shared.diario.Peso
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.profilo.Avatar
import androidx.compose.foundation.clickable
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.Gruppo
import it.hookgang.shared.gruppo.Periodo
import it.hookgang.shared.gruppo.PostoClassifica
import it.hookgang.shared.gruppo.StatoGruppo
import it.hookgang.shared.gruppo.REAZIONI
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.SetMeal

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

// ---------------------------------------------------------------------------------- accesso

@Composable
private fun Accesso(vm: GruppoViewModel, occupato: Boolean, errore: String?) {
    val a by vm.accesso.collectAsStateWithLifecycle()
    Pagina(
        icona = if (a.codiceInviato) Icons.Outlined.MarkEmailRead else Icons.Outlined.EmojiEvents,
        titolo = if (a.codiceInviato) "Controlla l'email" else "La classifica del gruppo",
        testo = if (a.codiceInviato) {
            "Ti abbiamo mandato un codice a ${a.email}. Scrivilo qui sotto. Se non lo trovi, guarda nello spam."
        } else {
            "Entra con la tua email: ti mandiamo un codice, niente password da ricordare. " +
                "Al gruppo arrivano solo le catture, e di ognuna solo quello che scegli di condividere."
        },
        errore = errore,
    ) {
        if (!a.codiceInviato) {
            OutlinedTextField(
                value = a.email,
                onValueChange = vm::cambiaEmail,
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (emailValida(a.email)) vm.inviaCodice() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Bottone("Mandami il codice", occupato, abilitato = emailValida(a.email), onClick = vm::inviaCodice)
        } else {
            OutlinedTextField(
                value = a.codice,
                onValueChange = vm::cambiaCodice,
                label = { Text("Codice") },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Monospace, letterSpacing = 6.sp, textAlign = TextAlign.Center,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (a.codice.length >= 6) vm.entra() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Bottone("Entra", occupato, abilitato = a.codice.length >= 6, onClick = vm::entra)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = vm::tornaAllEmail, enabled = !occupato) { Text("Cambia email") }
                TextButton(onClick = vm::inviaCodice, enabled = !occupato) { Text("Rimanda il codice") }
            }
        }
    }
}

private fun emailValida(e: String) = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(e)

@Composable
private fun SceltaNome(vm: GruppoViewModel, occupato: Boolean, errore: String?) {
    var nome by rememberSaveable { mutableStateOf("") }
    var esci by remember { mutableStateOf(false) }
    Pagina(
        icona = Icons.Outlined.Phishing,
        titolo = "Come ti chiamano?",
        testo = "È il nome che gli amici vedono in classifica.",
        errore = errore,
    ) {
        OutlinedTextField(
            value = nome,
            onValueChange = { nome = it.take(40) },
            label = { Text("Nome o soprannome") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (nome.isNotBlank()) vm.salvaNome(nome) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Bottone("Continua", occupato, abilitato = nome.isNotBlank()) { vm.salvaNome(nome) }
        TextButton(onClick = { esci = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Non sei tu? Esci dall'account")
        }
    }
    if (esci) ConfermaUscita(onConferma = { esci = false; vm.esci() }, onAnnulla = { esci = false })
}

@Composable
private fun SceltaGruppo(nome: String, vm: GruppoViewModel, occupato: Boolean, errore: String?) {
    var codice by rememberSaveable { mutableStateOf("") }
    var nomeGruppo by rememberSaveable { mutableStateOf("Hook Gang") }
    var esci by remember { mutableStateOf(false) }
    Pagina(
        icona = Icons.Outlined.Groups,
        titolo = "Ciao $nome",
        testo = "Entra nel gruppo con il codice che ti ha mandato un amico, oppure crea un gruppo nuovo e invita gli altri.",
        errore = errore,
    ) {
        Riquadro("Ho un codice di invito", Icons.Outlined.PersonAdd) {
            OutlinedTextField(
                value = codice,
                onValueChange = { v -> codice = v.uppercase().filter { it.isLetterOrDigit() }.take(6) },
                label = { Text("Codice (6 caratteri)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, letterSpacing = 4.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (codice.length == 6) vm.entraNelGruppo(codice) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Bottone("Entra nel gruppo", occupato, abilitato = codice.length == 6) { vm.entraNelGruppo(codice) }
        }
        Riquadro("Crea un gruppo nuovo", Icons.Outlined.GroupAdd) {
            OutlinedTextField(
                value = nomeGruppo,
                onValueChange = { nomeGruppo = it.take(60) },
                label = { Text("Nome del gruppo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Bottone("Crea", occupato, abilitato = nomeGruppo.isNotBlank(), tonale = true) { vm.creaGruppo(nomeGruppo) }
        }
        TextButton(onClick = { esci = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Esci dall'account") }
    }
    if (esci) ConfermaUscita(onConferma = { esci = false; vm.esci() }, onAnnulla = { esci = false })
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
            // Le catture con novità fuori dal periodo scelto: pallino sulla freccia verso di loro e riga "Vai".
            // Rosso: commenti o reazioni nuovi. Blu: catture nuove degli altri. Il rosso ha la precedenza.
            val fuori = ui.catture.filter { it.numero > 0 && it.id in nuovi && !sel.contiene(it) }.sortedByDescending { it.dataOra }
            val fuoriBlu = ui.catture.filter { it.id in nuove && !sel.contiene(it) }.sortedByDescending { it.dataOra }
            fun verso(l: List<CatturaGruppo>, prima: Boolean) =
                l.any { if (prima) it.dataOra < sel.intervallo.first else it.dataOra > sel.intervallo.last }
            fun freccia(prima: Boolean) = when {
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

/** Posizione in classifica, con gli ex aequo allo stesso posto. */
internal fun posizione(posti: List<PostoClassifica>, p: PostoClassifica) =
    1 + posti.count { it.totale > p.totale }

private val ORO = Color(0xFFE2B33C)
private val ARGENTO = Color(0xFFA9B4C2)
private val BRONZO = Color(0xFFC98A55)

internal fun coloreMedaglia(pos: Int, totale: Int) = when {
    totale == 0 -> null
    pos == 1 -> ORO
    pos == 2 -> ARGENTO
    pos == 3 -> BRONZO
    else -> null
}

@Composable
private fun RigaClassifica(pos: Int, p: PostoClassifica, io: Boolean, mossa: Int, onApri: () -> Unit) {
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(
            containerColor = if (io) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Sotto la posizione: ▲ salito, ▼ sceso con l'ultima cattura registrata, – fermo.
            Column(Modifier.width(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$pos", style = MaterialTheme.typography.titleMedium)
                when {
                    mossa > 0 -> Text("▲", color = Color(0xFF2FA36B), fontSize = 11.sp, lineHeight = 11.sp)
                    mossa < 0 -> Text("▼", color = Color(0xFFD0583A), fontSize = 11.sp, lineHeight = 11.sp)
                    else -> Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 12.sp)
                }
            }
            val medaglia = coloreMedaglia(pos, p.totale)
            Avatar(
                p.urlAvatar, p.nome, medaglia ?: MaterialTheme.colorScheme.surfaceContainerHighest, 38.dp,
                bordo = medaglia, chiave = p.avatarPath,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (io) "${p.nome} (tu)" else p.nome, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (p.catture) { 0 -> "Nessuna cattura"; 1 -> "1 cattura"; else -> "${p.catture} catture" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("${p.totale}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.Phishing, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Il pesce più grande del periodo: peso vero, o stimato dalla misura con la scheda della specie. */
@Composable
private fun CartaRecord(r: Peso.Record, vm: GruppoViewModel, onApri: () -> Unit) {
    val c = r.cattura
    val nomeSpecie = vm.specie(c.specieId)?.nome ?: c.specieLibera ?: "Specie da schedare"
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Pesce più grande", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text("${c.nome} · $nomeSpecie", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    listOfNotNull(
                        if (r.stimato) "circa ${Peso.testo(r.kg)} (stima da ${Formati.numero(c.lunghezzaCm ?: 0.0)} cm)"
                        else "${Formati.peso(r.kg)} kg",
                        Formati.giornoBreve(c.dataOra),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun CartaCattura(
    c: CatturaGruppo,
    vm: GruppoViewModel,
    reazioni: Map<String, String> = emptyMap(),
    commenti: Int = 0,
    nuovi: Boolean = false,
    /** Cattura nuova di un altro: pallino blu dopo il titolo. */
    nuova: Boolean = false,
    /** Il colore del bordo quando ci si arriva con "Vai". */
    evidenziata: Color? = null,
    onApri: () -> Unit,
) {
    val specie = vm.specie(c.specieId)
    val nomeSpecie = specie?.nome ?: c.specieLibera ?: "Specie da schedare"
    val bordo by androidx.compose.animation.animateColorAsState(
        evidenziata ?: Color.Transparent, androidx.compose.animation.core.tween(600), label = "evidenzia",
    )
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.border(3.dp, bordo, MaterialTheme.shapes.large),
    ) {
        Column {
            FotoCatturaGruppo(
                c, nomeSpecie,
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(c.urlAvatar, c.nome, MaterialTheme.colorScheme.secondaryContainer, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${c.nome} · ${if (c.numero > 1) "${c.numero} × " else ""}$nomeSpecie",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (nuova) PallinoNovita(PALLINO_BLU, Modifier.padding(start = 6.dp).semantics { contentDescription = "cattura nuova" })
                    }
                    val dettagli = listOfNotNull(
                        Formati.giornoBreve(c.dataOra) + " " + Formati.ora(c.dataOra),
                        c.lunghezzaCm?.let { Formati.numero(it) + " cm" },
                        c.pesoKg?.let { Formati.peso(it) + " kg" },
                        when {
                            c.rilasciati <= 0 -> null
                            c.rilasciati >= c.numero -> "rilasciat${if (c.numero > 1) "i" else "o"}"
                            else -> "${c.rilasciati} rilasciati"
                        },
                    )
                    Text(dettagli.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (c.lat != null) {
                    Icon(Icons.Outlined.Place, "Posizione condivisa", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val riassunto = riassuntoReazioni(reazioni)
            if (riassunto.isNotEmpty() || commenti > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    riassunto.forEach { (e, n) ->
                        Text(
                            "$e $n",
                            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (commenti > 0) {
                        Text("💬 $commenti", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (nuovi) PallinoNovita(PALLINO_ROSSO, Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/** Le reazioni di una cattura raggruppate: emoji e quante, dalla più usata. */
internal fun riassuntoReazioni(r: Map<String, String>): List<Pair<String, Int>> =
    r.values.groupingBy { it }.eachCount().toList()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { REAZIONI.indexOf(it.first) })

/** "‹ Novembre 2026 ›": indietro fin quando si vuole, avanti fino al periodo in corso. */
@Composable
private fun Navigatore(sel: Selezione, onSposta: (Int) -> Unit, prima: Color? = null, dopo: Color? = null) {
    val ultimo = sel.inCorso()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSposta(-1) }) {
            Box {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, if (sel is Selezione.Mese) "Mese prima" else "Anno prima")
                prima?.let { PallinoNovita(it, Modifier.align(Alignment.TopEnd)) }
            }
        }
        Text(sel.titolo, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        IconButton(onClick = { onSposta(1) }, enabled = !ultimo) {
            Box {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, if (sel is Selezione.Mese) "Mese dopo" else "Anno dopo")
                if (!ultimo) dopo?.let { PallinoNovita(it, Modifier.align(Alignment.TopEnd)) }
            }
        }
    }
}

@Composable
private fun PallinoNovita(colore: Color, modifier: Modifier = Modifier) =
    Box(modifier.size(8.dp).clip(CircleShape).background(colore))

/** "Novità su una cattura di novembre 2026 · Vai" (o in blu "Cattura nuova di…"): porta al periodo giusto e alla cattura. */
@Composable
private fun AvvisoNovita(c: CatturaGruppo, altre: Int, vm: GruppoViewModel, blu: Boolean, onVai: () -> Unit) {
    val d = java.time.Instant.ofEpochMilli(c.dataOra).atZone(Formati.zona()).toLocalDate()
    val specie = vm.specie(c.specieId)?.nome ?: c.specieLibera ?: "Specie da schedare"
    Card(onClick = onVai, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PallinoNovita(if (blu) PALLINO_BLU else PALLINO_ROSSO)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    (if (blu) "Cattura nuova di " else "Novità su una cattura di ") + "${MESI[d.monthValue - 1].lowercase()} ${d.year}",
                    style = MaterialTheme.typography.titleSmall,
                )
                val resto = when { altre == 1 -> " · e un'altra"; altre > 1 -> " · e altre $altre"; else -> "" }
                Text(
                    "${c.nome} · $specie$resto",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text("Vai", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** La carta in classifica che apre il riepilogo del mese (o dell'anno). */
@Composable
private fun CartaRiepilogo(sel: Selezione, posti: List<PostoClassifica>, io: String?, specie: Int, onApri: () -> Unit) {
    val me = posti.firstOrNull { it.profiloId == io }
    val pos = posizioneIn(posti, io)
    val nome = if (sel is Selezione.Mese) MESI[sel.mese - 1] else sel.titolo
    val oro = Color(0xFFE2B33C)
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(oro.copy(alpha = 0.35f), MaterialTheme.colorScheme.surfaceContainerLow)))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🏆", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Il tuo $nome è pronto", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (me != null && me.totale > 0) "$pos° posto · ${me.totale} ${if (me.totale == 1) "pesce" else "pesci"} · $specie specie"
                    else "Guarda com'è andata al gruppo",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("Tocca per vederlo e condividerlo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, null)
        }
    }
}

@Composable
private fun SezioneNumeri(n: Numeri) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val tessere = listOf(
            Triple("${n.pesci}", if (n.pesci == 1) "pesce" else "pesci", Icons.Outlined.Phishing),
            Triple("${n.catture}", if (n.catture == 1) "cattura" else "catture", Icons.Outlined.CalendarMonth),
            Triple("${n.specie}", "specie", Icons.Outlined.SetMeal),
            Triple("${n.attivi} su ${n.membri}", "pescatori attivi", Icons.Outlined.Groups),
        )
        tessere.chunked(2).forEach { riga ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                riga.forEach { (v, t, ic) ->
                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(ic, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (n.pesci > 0 && n.rilasciati > 0) {
            Text(
                if (n.rilasciati == 1) "1 pesce rilasciato" else "${n.rilasciati} pesci rilasciati",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(n.titoloBarre, style = MaterialTheme.typography.titleSmall)
                val max = maxOf(1, n.barre.maxOfOrNull { it.valore } ?: 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    n.barre.forEach { b ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (b.valore > 0) "${b.valore}" else "", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(maxOf(if (b.valore > 0) 4f else 2f, b.valore * 100f / max).dp)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (b.valore > 0) 1f else 0.25f)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(b.etichetta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Specie più prese", style = MaterialTheme.typography.titleSmall)
                if (n.specieTop.isEmpty()) Text("Ancora nessun pesce in questo periodo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val max = maxOf(1, n.specieTop.maxOfOrNull { it.valore } ?: 0)
                n.specieTop.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.etichetta, Modifier.width(110.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                            Box(Modifier.fillMaxWidth(b.valore.toFloat() / max).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                        }
                        Text("${b.valore}", Modifier.width(32.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun InvitaAmici(g: Gruppo, onInvita: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sei solo in classifica", style = MaterialTheme.typography.titleSmall)
            Text("Manda agli amici il codice ${g.codiceInvito}: lo scrivono nell'app e sono dentro.")
            FilledTonalButton(onClick = onInvita) {
                Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Invita")
            }
        }
    }
}

@Composable
private fun Invito(g: Gruppo, onChiudi: () -> Unit) {
    val contesto = LocalContext.current
    val appunti = LocalClipboardManager.current
    val messaggio = "Entra nel gruppo \"${g.nome}\" su Hook Gang: apri la scheda Classifica e scrivi il codice ${g.codiceInvito}"
    AlertDialog(
        onDismissRequest = onChiudi,
        icon = { Icon(Icons.Outlined.PersonAdd, null) },
        title = { Text("Invita amici") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("Codice del gruppo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Row(Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            g.codiceInvito,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 6.sp,
                        )
                        IconButton(onClick = { appunti.setText(AnnotatedString(g.codiceInvito)) }) {
                            Icon(Icons.Outlined.ContentCopy, "Copia")
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Chi ha il codice entra nel gruppo e vede classifica, catture e foto condivise.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, messaggio)
                }
                contesto.startActivity(Intent.createChooser(intent, "Invita con…"))
            }) {
                Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Condividi")
            }
        },
        dismissButton = { TextButton(onClick = onChiudi) { Text("Chiudi") } },
    )
}

@Composable
private fun ConfermaUscita(onConferma: () -> Unit, onAnnulla: () -> Unit) {
    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text("Uscire dall'account?") },
        text = { Text("Il diario resta sul telefono. Per rientrare ti servirà un nuovo codice via email.") },
        confirmButton = { TextButton(onClick = onConferma) { Text("Esci") } },
        dismissButton = { TextButton(onClick = onAnnulla) { Text("Annulla") } },
    )
}

// ---------------------------------------------------------------------------------- pezzi comuni

@Composable
private fun Centro(contenuto: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { contenuto() }
}

@Composable
private fun Pagina(
    icona: ImageVector,
    titolo: String,
    testo: String,
    errore: String?,
    contenuto: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp).padding(bottom = spazioBarra()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)
                .align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icona, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(titolo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            testo,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        errore?.let { Avviso(it) }
        contenuto()
    }
}

@Composable
private fun Riquadro(titolo: String, icona: ImageVector, contenuto: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icona, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(titolo, style = MaterialTheme.typography.titleMedium)
            }
            contenuto()
        }
    }
}

@Composable
private fun Bottone(testo: String, occupato: Boolean, abilitato: Boolean, tonale: Boolean = false, onClick: () -> Unit) {
    val contenuto: @Composable () -> Unit = {
        if (occupato) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(testo)
    }
    val m = Modifier.fillMaxWidth().height(48.dp)
    if (tonale) FilledTonalButton(onClick = onClick, enabled = abilitato && !occupato, modifier = m) { contenuto() }
    else Button(onClick = onClick, enabled = abilitato && !occupato, modifier = m) { contenuto() }
}

@Composable
private fun Avviso(testo: String) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(testo, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun Iniziale(nome: String, colore: Color, dimensione: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(dimensione).clip(CircleShape).background(colore), contentAlignment = Alignment.Center) {
        Text(
            nome.trim().firstOrNull()?.uppercase() ?: "?",
            style = if (dimensione > 40.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1B1F27),
        )
    }
}
