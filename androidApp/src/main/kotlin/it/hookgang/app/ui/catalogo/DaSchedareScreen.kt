package it.hookgang.app.ui.catalogo

import it.hookgang.shared.catalogo.CatalogoRepository
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import it.hookgang.app.HookGangApplication
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.tema.Card
import it.hookgang.app.ui.tema.spazioBarra
import it.hookgang.shared.catalogo.DaSchedare
import it.hookgang.shared.gruppo.ErroreServer
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.StatoGruppo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

data class DaSchedareUi(
    val caricamento: Boolean = true,
    val nelGruppo: Boolean = false,
    /** Solo chi cura il catalogo vede l'elenco e lo manda. */
    val curatore: Boolean = false,
    val errore: String? = null,
    val voci: List<DaSchedare.Voce> = emptyList(),
    val invioInCorso: Boolean = false,
)

/** Specie non ancora in catalogo nelle catture del gruppo: elenco e invio per aggiornare il catalogo. */
class DaSchedareViewModel(
    private val gruppo: GruppoRepository,
    private val catalogo: CatalogoRepository,
    private val classifica: it.hookgang.shared.gruppo.ClassificaRepository,
    private val copia: it.hookgang.shared.gruppo.CopiaGruppo,
) : ViewModel() {
    private val _ui = MutableStateFlow(DaSchedareUi())
    val ui = _ui.asStateFlow()

    init {
        // Si ricarica entrando nel gruppo e a ogni cattura mandata al server.
        viewModelScope.launch {
            gruppo.stato.map { it is StatoGruppo.NelGruppo }.distinctUntilChanged().collect { carica() }
        }
        viewModelScope.launch { gruppo.invii.collect { if (gruppo.stato.value is StatoGruppo.NelGruppo) carica() } }
        // Catalogo nuovo: le voci che ora ha si collegano e spariscono.
        viewModelScope.launch {
            catalogo.stato.map { it.catalogo?.versione }.distinctUntilChanged().collect {
                if (it != null && gruppo.stato.value is StatoGruppo.NelGruppo) carica()
            }
        }
    }

    fun carica() {
        viewModelScope.launch {
            val nel = gruppo.stato.value is StatoGruppo.NelGruppo
            _ui.update { it.copy(nelGruppo = nel, errore = null, caricamento = it.voci.isEmpty() && nel) }
            if (!nel) return@launch _ui.update { it.copy(caricamento = false, voci = emptyList()) }
            if (!classifica.curoIlCatalogo()) return@launch _ui.update { it.copy(caricamento = false, curatore = false, voci = emptyList()) }
            _ui.update { it.copy(curatore = true) }
            try {
                // Quelle che il catalogo ora riconosce si collegano subito alla scheda, per tutto il gruppo.
                catalogo.caricaLocale()
                val tutte = classifica.daSchedare(copia.catture())
                val collegate = catalogo.stato.value.catalogo?.let { classifica.collegaDaSchedare(it, tutte) }.orEmpty()
                val voci = DaSchedare.raggruppa(tutte.filter { it.uuid !in collegate })
                _ui.update { it.copy(caricamento = false, voci = voci) }
            } catch (e: ErroreServer) {
                _ui.update { it.copy(caricamento = false, errore = e.message) }
            }
        }
    }

    /**
     * Scrive nel file scelto (Download, Drive…) un unico ZIP con l'elenco (specie-da-schedare.txt:
     * nomi, persone, identificativi delle catture) e le foto numerate come nel testo.
     * Restituisce quante foto ci sono dentro, o null se il file non si è potuto scrivere.
     */
    suspend fun salvaZip(uri: Uri, resolver: ContentResolver): Int? = withContext(Dispatchers.IO) {
        _ui.update { it.copy(invioInCorso = true) }
        try {
            val voci = _ui.value.voci
            val foto = mutableListOf<Pair<String, ByteArray>>()
            val nomi = mutableMapOf<String, String>()
            voci.forEachIndexed { i, v ->
                v.conFoto.forEachIndexed { j, c ->
                    runCatching {
                        val nome = "${i + 1}-${j + 1}.jpg"
                        foto += nome to URL(c.urlFoto).readBytes()
                        nomi[c.uuid] = nome
                    }
                }
            }
            val nomeGruppo = (gruppo.stato.value as? StatoGruppo.NelGruppo)?.gruppo?.nome.orEmpty()
            val testo = DaSchedare.testo(
                voci, nomeGruppo, Formati.giornoNumerico(System.currentTimeMillis()), Formati::giornoNumerico,
            ) { nomi[it.uuid] }
            runCatching {
                val uscita = resolver.openOutputStream(uri, "wt") ?: return@withContext null
                ZipOutputStream(uscita).use { zip ->
                    zip.putNextEntry(ZipEntry("specie-da-schedare.txt"))
                    zip.write(testo.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    foto.forEach { (nome, byte) ->
                        zip.putNextEntry(ZipEntry(nome))
                        zip.write(byte)
                        zip.closeEntry()
                    }
                }
                foto.size
            }.getOrNull()
        } finally {
            _ui.update { it.copy(invioInCorso = false) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                DaSchedareViewModel(app.gruppo, app.catalogo, app.classifica, app.copiaGruppo)
            }
        }
    }
}

/** Scheda in cima al catalogo: quante specie aspettano una scheda. Non si vede se non ce ne sono. */
@Composable
fun AvvisoDaSchedare(onApri: () -> Unit, modifier: Modifier = Modifier, vm: DaSchedareViewModel = viewModel(factory = DaSchedareViewModel.Factory)) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val n = ui.voci.size
    if (n == 0) return
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (n == 1) "1 specie da schedare" else "$n specie da schedare",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text("Catture del gruppo senza scheda nel catalogo", style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaSchedareScreen(onIndietro: () -> Unit, vm: DaSchedareViewModel = viewModel(factory = DaSchedareViewModel.Factory)) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val contesto = LocalContext.current
    val scope = rememberCoroutineScope()
    // Si sceglie dove salvare lo ZIP (Download, Drive…).
    val salva = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val n = vm.salvaZip(uri, contesto.contentResolver)
            Toast.makeText(
                contesto,
                if (n == null) "Non riesco a scrivere il file" else "Salvato: l'elenco e ${if (n == 1) "1 foto" else "$n foto"}",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Da schedare") },
                navigationIcon = {
                    IconButton(onClick = onIndietro) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Indietro") }
                },
            )
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp + spazioBarra()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    Text(
                        "Specie scritte a mano o sconosciute nelle catture del gruppo. Scaricale (elenco e foto in un file ZIP) per aggiornare il catalogo: " +
                            "quando arrivano le schede nuove, le catture si collegano da sole.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    ui.caricamento -> item {
                        Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
                    }
                    !ui.nelGruppo -> item { Text("Entra nel gruppo dalla Classifica per vedere le specie da schedare.") }
                    !ui.curatore -> item { Text("L'elenco delle specie da schedare lo vede solo chi cura il catalogo.") }
                    ui.errore != null -> item { Text("${ui.errore}", color = MaterialTheme.colorScheme.error) }
                    ui.voci.isEmpty() -> item { Text("Nessuna specie da schedare: tutte le catture hanno la loro scheda.") }
                    else -> items(ui.voci, key = { it.catture.first().uuid }) { VoceDaSchedare(it) }
                }
            }
        }

        if (ui.voci.isNotEmpty()) {
            Button(
                onClick = { salva.launch("hook-gang-da-schedare-${java.time.LocalDate.now()}.zip") },
                enabled = !ui.invioInCorso,
                shape = CircleShape,
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 2.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = spazioBarra() + 8.dp)
                    .height(56.dp),
            ) {
                if (ui.invioInCorso) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Scarica per il catalogo")
            }
        }
    }
}

@Composable
private fun VoceDaSchedare(v: DaSchedare.Voce) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text(v.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val pesci = v.catture.sumOf { it.numero }
                Text(
                    listOf(
                        if (v.catture.size == 1) "1 cattura" else "${v.catture.size} catture",
                        Formati.pesci(pesci),
                        v.persone.joinToString(", "),
                        "ultima ${Formati.giornoBreve(v.ultima)}",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (v.conFoto.isEmpty()) {
                if (v.sconosciuta) {
                    Text("Senza foto: non si può riconoscere.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(v.conFoto, key = { it.uuid }) { c ->
                        Box(
                            Modifier
                                .size(if (v.sconosciuta) 160.dp else 96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Phishing, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                            AsyncImage(model = c.urlFoto, contentDescription = v.nome, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}
