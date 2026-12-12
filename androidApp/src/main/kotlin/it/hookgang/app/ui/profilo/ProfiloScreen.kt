package it.hookgang.app.ui.profilo

import androidx.compose.material.icons.outlined.DoNotDisturbOn
import it.hookgang.app.ui.tema.spazioBarra
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material3.AlertDialog
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import it.hookgang.app.ui.Formati
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Profilo di un pescatore: foto, nome, riassunto delle attività e calendario delle catture.
 * Il proprio si calcola su tutto il diario; quello di un compagno sulle catture arrivate al gruppo
 * (statistiche su tutte, calendario solo su quelle con foto o posizione condivise).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfiloScreen(
    vm: ProfiloViewModel,
    nome: String,
    urlAvatar: String?,
    nomeGruppo: String?,
    onIndietro: () -> Unit,
    onApriCattura: (VoceProfilo) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val errore by vm.errore.collectAsStateWithLifecycle()
    var modificaNome by remember { mutableStateOf(false) }
    val galleria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(vm::cambiaAvatar)
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (vm.mio) "Il tuo profilo" else "Profilo") },
            navigationIcon = { IconButton(onClick = onIndietro) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Indietro") } },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp + spazioBarra()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Testata: foto, nome, gruppo.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    Avatar(
                        url = urlAvatar, nome = nome, colore = MaterialTheme.colorScheme.primaryContainer, dimensione = 104.dp,
                        modifier = if (vm.mio) Modifier.clickable {
                            galleria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } else Modifier,
                    )
                    if (ui.avatarInCaricamento) {
                        Box(
                            Modifier.size(104.dp).clip(CircleShape).background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                    if (vm.mio) {
                        Surface(
                            onClick = { galleria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.BottomEnd).size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.PhotoCamera, "Cambia foto", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(nome, style = MaterialTheme.typography.headlineSmall)
                    if (vm.mio) IconButton(onClick = { modificaNome = true }) { Icon(Icons.Outlined.Edit, "Cambia nome", Modifier.size(20.dp)) }
                }
                nomeGruppo?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            errore?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), onClick = vm::chiudiErrore) {
                    Text(it, Modifier.padding(12.dp).fillMaxWidth(), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            ui.errore?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), onClick = vm::aggiorna) {
                    Text("$it · tocca per riprovare", Modifier.padding(12.dp).fillMaxWidth(), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }

            if (ui.caricamento) {
                Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }

            Riassunto(ui.statistiche, vm)

            Calendario(
                mese = ui.mese,
                pesci = ui.pesciPerGiorno,
                scelto = ui.giornoScelto,
                onPrecedente = vm::mesePrecedente,
                onSuccessivo = vm::meseSuccessivo,
                onGiorno = vm::scegliGiorno,
            )
            if (!vm.mio) {
                Text(
                    "Nel calendario ci sono solo le catture con foto o posizione condivise; i numeri qui sopra le contano tutte.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ui.giornoScelto?.let { g ->
                Text(Formati.giornoLungo(g.atStartOfDay(Formati.zona()).toInstant().toEpochMilli()), style = MaterialTheme.typography.titleMedium)
                val voci = ui.cattureDelGiorno
                if (voci.isEmpty()) {
                    Text("Nessuna cattura in questo giorno.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                voci.forEach { v -> RigaCattura(v, vm) { onApriCattura(v) } }
            }
        }
    }

    if (modificaNome) {
        var testo by remember { mutableStateOf(nome) }
        AlertDialog(
            onDismissRequest = { modificaNome = false },
            title = { Text("Il tuo nome") },
            text = {
                OutlinedTextField(value = testo, onValueChange = { testo = it.take(40) }, singleLine = true, label = { Text("Nome o soprannome") })
            },
            confirmButton = {
                TextButton(enabled = testo.isNotBlank(), onClick = { vm.cambiaNome(testo); modificaNome = false }) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { modificaNome = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun Riassunto(s: Statistiche, vm: ProfiloViewModel) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Numero(s.pesci, "pesci", Modifier.weight(1f))
                Numero(s.catture, "catture", Modifier.weight(1f))
                Numero(s.giorni, if (s.giorni == 1) "giorno" else "giorni", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth()) {
                Numero(s.rilasciati, "rilasciati", Modifier.weight(1f))
                Numero(s.specie, "specie", Modifier.weight(1f))
                Numero(
                    if (s.pesci == 0) 0 else (s.rilasciati * 100 / s.pesci), "% rilasci", Modifier.weight(1f),
                )
            }
            s.record?.let { (v, cm) ->
                Dettaglio("Il più lungo", "${nomeSpecie(v, vm)} · ${Formati.numero(cm)} cm")
            }
            s.preferita?.let { (v, n) ->
                Dettaglio("Specie più presa", "${nomeSpecie(v, vm)} · ${Formati.pesci(n)}")
            }
        }
    }
}

private fun nomeSpecie(v: VoceProfilo, vm: ProfiloViewModel) =
    if (v.senzaCatture) "Uscita senza catture" else vm.specie(v.specieId)?.nome ?: v.specieLibera ?: "Specie da schedare"

@Composable
private fun Numero(valore: Int, etichetta: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$valore", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(etichetta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Dettaglio(etichetta: String, valore: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(etichetta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(130.dp))
        Text(valore, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Calendario del mese: i giorni con catture hanno un cerchio, più pieno se i pesci sono di più;
 * quelli usciti senza catture solo il bordo.
 */
@Composable
private fun Calendario(
    mese: java.time.YearMonth,
    pesci: Map<LocalDate, Int>,
    scelto: LocalDate?,
    onPrecedente: () -> Unit,
    onSuccessivo: () -> Unit,
    onGiorno: (LocalDate) -> Unit,
) {
    val colori = MaterialTheme.colorScheme
    val oggi = LocalDate.now(Formati.zona())
    val massimo = (pesci.filterKeys { java.time.YearMonth.from(it) == mese }.values.maxOrNull() ?: 1).coerceAtLeast(1)
    val nelMese = pesci.filterKeys { java.time.YearMonth.from(it) == mese }
    Card(colors = CardDefaults.cardColors(containerColor = colori.surfaceContainerLow)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrecedente) { Icon(Icons.Outlined.ChevronLeft, "Mese prima") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        mese.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALIAN).replaceFirstChar { it.titlecase(Locale.ITALIAN) } + " ${mese.year}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val n = nelMese.size
                    Text(
                        when (n) { 0 -> "Nessuna uscita"; 1 -> "1 giorno di pesca"; else -> "$n giorni di pesca" },
                        style = MaterialTheme.typography.labelMedium, color = colori.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onSuccessivo) { Icon(Icons.Outlined.ChevronRight, "Mese dopo") }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { d ->
                    Text(
                        d.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.ITALIAN).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colori.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val primo = mese.atDay(1)
            val vuoti = primo.dayOfWeek.value - 1 // lunedì = 0
            val celle = vuoti + mese.lengthOfMonth()
            val righe = (celle + 6) / 7
            for (riga in 0 until righe) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val indice = riga * 7 + col - vuoti
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                            if (indice in 0 until mese.lengthOfMonth()) {
                                val giorno = primo.plusDays(indice.toLong())
                                val n = pesci[giorno] ?: 0
                                val uscita = giorno in pesci
                                val selezionato = giorno == scelto
                                val intensita = if (n > 0) 0.35f + 0.65f * (n.toFloat() / massimo) else 0f
                                Box(
                                    Modifier.fillMaxSize().clip(CircleShape)
                                        .background(if (n > 0) colori.primary.copy(alpha = intensita) else colori.surfaceContainerLow)
                                        .let {
                                            when {
                                                selezionato -> it.border(2.dp, colori.tertiary, CircleShape)
                                                uscita && n == 0 -> it.border(1.5.dp, colori.primary.copy(alpha = 0.6f), CircleShape)
                                                else -> it
                                            }
                                        }
                                        .let { if (uscita) it.clickable { onGiorno(giorno) } else it },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${giorno.dayOfMonth}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (giorno == oggi || uscita) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            n > 0 && intensita > 0.6f -> colori.onPrimary
                                            uscita -> colori.onSurface
                                            giorno == oggi -> colori.primary
                                            else -> colori.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RigaCattura(v: VoceProfilo, vm: ProfiloViewModel, onApri: () -> Unit) {
    val nome = nomeSpecie(v, vm)
    Card(onClick = onApri, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val remota = v.remota
                if (remota?.fotoPath != null) {
                    it.hookgang.app.ui.gruppo.FotoCatturaGruppo(remota, nome, Modifier.fillMaxSize())
                } else if (v.urlFoto != null) {
                    AsyncImage(model = v.urlFoto, contentDescription = nome, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(
                        if (v.senzaCatture) Icons.Outlined.DoNotDisturbOn else Icons.Outlined.Phishing,
                        null,
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (v.numero > 1) "${v.numero} × $nome" else nome, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(
                        Formati.ora(v.dataOra),
                        v.lunghezzaCm?.let { Formati.numero(it) + " cm" },
                        v.pesoKg?.let { Formati.peso(it) + " kg" },
                        if (v.rilasciati > 0) "rilasciat${if (v.rilasciati > 1) "i" else "o"}" else null,
                        v.locale?.luogo,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
