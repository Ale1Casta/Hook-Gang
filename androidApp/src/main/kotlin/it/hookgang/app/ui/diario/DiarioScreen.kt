package it.hookgang.app.ui.diario

import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.vector.ImageVector
import it.hookgang.app.HookGangApplication
import it.hookgang.app.dati.Uscita
import it.hookgang.shared.diario.Cattura
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import it.hookgang.app.ui.tema.SelettorePillola
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Surface
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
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
    val appNovita = LocalContext.current.applicationContext as HookGangApplication
    // Le proprie catture con commenti o reazioni nuovi: pallino rosso nell'elenco.
    val novita by appNovita.commenti.nuoviMiei.collectAsStateWithLifecycle()
    var scheda by rememberSaveable { mutableIntStateOf(0) }
    var tendina by rememberSaveable { mutableStateOf(false) }
    var foglio by rememberSaveable { mutableStateOf<String?>(null) }
    val contesto = LocalContext.current
    val app = contesto.applicationContext as HookGangApplication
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
    // Uscita lasciata aperta da ore: si chiede se era finita.
    LaunchedEffect(ui.caricato, ui.uscita?.id) { if (ui.caricato && vm.daChiedereFine()) foglio = "fine" }
    LaunchedEffect(Unit) { vm.sincronizzaUscite() }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Diario", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    if (ui.tutte.isNotEmpty()) {
                        IconButton(onClick = { esporta.launch("hook-gang-diario-${LocalDate.now()}.csv") }) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = "Esporta in CSV")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                SelettorePillola(
                    voci = listOf("Catture", "Per specie", "Condizioni"),
                    selezionata = scheda,
                    onSeleziona = { scheda = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                when {
                    !ui.caricato -> Unit
                    ui.tutte.isEmpty() -> DiarioVuoto()
                    else -> LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = (if (ui.uscita != null) 150.dp else 96.dp) + spazioBarra(),
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        ui.avviso?.let { testo ->
                            item(key = "avviso") { AvvisoRecord(testo, vm::chiudiAvviso) }
                        }
                        item(key = "ricerca") {
                            Column {
                                RicercaDiario(ui.ricerca, vm::cerca, ui.filtri.quanti, tendina) { tendina = !tendina }
                                if (tendina) TendinaDiario(ui, vm::filtri) { tendina = false }
                                else FiltriScelti(ui, vm::filtri)
                            }
                        }
                        if (ui.filtrato && ui.catture.isEmpty()) item(key = "nessuna") {
                            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Nessuna cattura con questi filtri.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                FilledTonalButton(onClick = { vm.filtri(FiltriDiario()); vm.cerca("") }) { Text("Togli i filtri") }
                            }
                        }
                        when (scheda) {
                            0 -> elencoCatture(ui.catture, ui.uscite, novita, onApriCattura)
                            1 -> elencoPerSpecie(ui, onApriSpecie)
                            else -> if (ui.catture.isNotEmpty()) item(key = "condizioni") { CondizioniDiario(ui.catture) }
                        }
                    }
                }
            }
            val sotto = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = spazioBarra() + 12.dp)
            val uscita = ui.uscita
            if (uscita != null) {
                BarraUscita(uscita, ui.tutte.map { it.cattura }, onCattura = onNuovaCattura, onFine = { foglio = "fine" }, modifier = sotto)
            } else if (ui.caricato) {
                BottoniDiario(onPesca = { foglio = "inizio" }, onNuovaCattura = onNuovaCattura, modifier = sotto.fillMaxWidth())
            }
        }
    }

    if (foglio == "inizio") {
        val spot by app.spot.tutti().collectAsStateWithLifecycle(emptyList())
        val recenti by app.diario.luoghiRecenti(4).collectAsStateWithLifecycle(emptyList())
        InizioUscitaDialog(
            catture = ui.tutte.map { it.cattura }, spot = spot, luoghiRecenti = recenti, gps = app.posizione,
            onInizia = { vm.iniziaUscita(it); foglio = null }, onChiudi = { foglio = null },
        )
    }
    val uscita = ui.uscita
    if (foglio == "fine" && uscita != null) {
        FineUscitaDialog(uscita, ui.tutte, onRiprendi = { foglio = null }, onChiudi = { vm.chiudiUscita(it); foglio = null })
    }
}

/** Come disegnare i due bottoni del diario: margini, icona, spazio e testo. */
private data class FormaBottoni(
    val inizio: Dp, val fine: Dp, val icona: Dp, val spazio: Dp,
    val stile: TextStyle, val pesca: String?, val cattura: String?,
)

/**
 * "Sono a pesca" e "Nuova cattura" affiancati. Si adattano allo spazio che c'è davvero (schermo
 * e testo ingrandito): prima si stringono i margini, poi il testo, poi le scritte diventano
 * "A pesca" e "Cattura" e, se non basta ancora, restano solo le icone.
 */
@Composable
private fun BottoniDiario(onPesca: () -> Unit, onNuovaCattura: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val misura = rememberTextMeasurer()
        val densita = LocalDensity.current
        val grande = MaterialTheme.typography.labelLarge
        val piccolo = MaterialTheme.typography.labelMedium
        val forme = listOf(
            FormaBottoni(16.dp, 20.dp, 24.dp, 12.dp, grande, "Sono a pesca", "Nuova cattura"),
            FormaBottoni(12.dp, 16.dp, 22.dp, 8.dp, grande, "Sono a pesca", "Nuova cattura"),
            FormaBottoni(10.dp, 12.dp, 20.dp, 6.dp, piccolo, "Sono a pesca", "Nuova cattura"),
            FormaBottoni(10.dp, 12.dp, 20.dp, 6.dp, piccolo, "A pesca", "Cattura"),
        )
        fun larghezza(f: FormaBottoni, testo: String) =
            f.inizio + f.icona + f.spazio + f.fine + with(densita) { misura.measure(testo, f.stile).size.width.toDp() }
        val forma = forme.firstOrNull { f ->
            larghezza(f, f.pesca!!) + larghezza(f, f.cattura!!) + 10.dp <= maxWidth
        } ?: FormaBottoni(0.dp, 0.dp, 24.dp, 0.dp, grande, null, null)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BottoneDiario(forma, forma.pesca, "Sono a pesca", Icons.Outlined.Phishing, onPesca)
            BottoneDiario(forma, forma.cattura, "Nuova cattura", Icons.Outlined.Add, onNuovaCattura)
        }
    }
}

@Composable
private fun BottoneDiario(forma: FormaBottoni, testo: String?, descrizione: String, icona: ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 2.dp,
        modifier = Modifier.semantics { contentDescription = descrizione },
    ) {
        if (testo == null) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { Icon(icona, contentDescription = null) }
        } else {
            Row(
                Modifier.height(56.dp).padding(start = forma.inizio, end = forma.fine),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icona, contentDescription = null, modifier = Modifier.size(forma.icona))
                Spacer(Modifier.width(forma.spazio))
                Text(testo, style = forma.stile, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun AvvisoRecord(testo: String, onChiudi: () -> Unit) {
    Card(
        onClick = onChiudi,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🏆", style = MaterialTheme.typography.headlineSmall)
            Text(testo, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            Icon(Icons.Outlined.Close, contentDescription = "Chiudi", modifier = Modifier.size(18.dp))
        }
    }
}

private fun LazyListScope.elencoCatture(catture: List<VoceCattura>, uscite: List<Uscita>, novita: Set<String>, onApri: (Long) -> Unit) {
    val perGiorno = catture.groupBy { Formati.data(it.cattura.dataOra) }
    fun uscitaDi(c: Cattura) =
        if (c.senzaCatture) null else uscite.firstOrNull { c.dataOra >= it.inizio - 60_000 && c.dataOra <= (it.fine ?: (it.inizio + USCITA_DIMENTICATA_MS)) }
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
        // Le catture fatte con "Sono a pesca" stanno insieme in un riquadro dell'uscita.
        val blocchi = mutableListOf<Pair<Uscita?, MutableList<VoceCattura>>>()
        voci.forEach { v ->
            val u = uscitaDi(v.cattura)
            val ultimo = blocchi.lastOrNull()
            if (u != null && ultimo?.first == u) ultimo.second += v else blocchi += u to mutableListOf(v)
        }
        blocchi.forEach { (u, l) ->
            if (u == null) items(l, key = { it.cattura.id }) { voce -> RigaCattura(voce, voce.cattura.uuid in novita) { onApri(voce.cattura.id) } }
            else item(key = "u-${u.id}-${l.first().cattura.id}") { RiquadroUscita(u, l, novita, onApri) }
        }
    }
}

@Composable
private fun RiquadroUscita(u: Uscita, voci: List<VoceCattura>, novita: Set<String>, onApri: (Long) -> Unit) {
    val verde = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(verde.copy(alpha = 0.08f))
            .border(1.5.dp, verde.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Phishing, contentDescription = null, tint = verde, modifier = Modifier.size(18.dp))
            Text(
                (if (u.fine == null) "Uscita in corso" else "Uscita") + if (u.luogo.isNotBlank()) " · ${u.luogo}" else "",
                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text(
                Formati.ora(u.inizio) + (u.fine?.let { "–${Formati.ora(it)}" } ?: "") + " · " + Formati.pesci(voci.sumOf { it.cattura.numero }),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        voci.forEach { voce -> RigaCattura(voce, voce.cattura.uuid in novita) { onApri(voce.cattura.id) } }
    }
}

@Composable
private fun RigaCattura(voce: VoceCattura, nuova: Boolean, onClick: () -> Unit) {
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        voce.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (nuova) Box(
                        Modifier.padding(start = 6.dp).size(8.dp).clip(CircleShape).background(Color(0xFFE5484D))
                            .semantics { contentDescription = "Commenti o reazioni nuovi" },
                    )
                }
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

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.elencoPerSpecie(ui: DiarioUi, onApriSpecie: (String) -> Unit) {
    val specie = ui.perSpecie
    if (specie.isEmpty()) return
    item(key = "totale") {
        val pesci = specie.sumOf { it.pesci }
        val uscite = ui.catture.map { Formati.data(it.cattura.dataOra) }.distinct().size
        Text(
            "${Formati.pesci(pesci)} in ${if (uscite == 1) "1 uscita" else "$uscite uscite"}, ${specie.size} specie",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    items(specie, key = { "s-" + it.chiave }) { voce ->
        val id = voce.specie?.id
        val record = listOfNotNull(voce.record.pesoKg?.let { "${Formati.peso(it)} kg" }, voce.record.lunghezzaCm?.let { "${Formati.numero(it)} cm" })
            .joinToString(" · ")
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = id != null) { id?.let(onApriSpecie) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(voce.nome, style = MaterialTheme.typography.titleMedium)
                        if (voce.specie == null) Etichetta("Da schedare", evidenza = false)
                        if (record.isNotEmpty()) Text(
                            "🏆 $record",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.tertiaryContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        "${if (voce.uscite == 1) "1 uscita" else "${voce.uscite} uscite"} · ultima ${Formati.giornoBreve(voce.ultima)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "${voce.pesci}",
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
private fun DiarioVuoto() {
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
            "Tocca \"Nuova cattura\": specie, numero e salva. Data, ora e posizione si compilano da sole. Quando arrivi al posto puoi toccare \"Sono a pesca\".",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Avevi già un diario? Fai l'accesso dalla Classifica: si recupera da solo, foto comprese.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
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
