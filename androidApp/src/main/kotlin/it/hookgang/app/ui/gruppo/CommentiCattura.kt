package it.hookgang.app.ui.gruppo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.hookgang.app.HookGangApplication
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.profilo.Avatar
import it.hookgang.shared.gruppo.Commento
import it.hookgang.shared.gruppo.MetaCommento
import it.hookgang.shared.gruppo.REAZIONI
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle

/**
 * Sotto una cattura del gruppo: reazione veloce (una a testa) e commenti. Aprirla toglie il pallino
 * dei commenti nuovi. Senza le tabelle sul server (commenti.sql non eseguito) non compare niente.
 * [autore]: chi ha fatto la cattura (null = la propria, dal diario).
 */
@Composable
fun CommentiCattura(catturaId: String, autore: String?) {
    val app = LocalContext.current.applicationContext as HookGangApplication
    val repo = app.gruppo
    val social = app.social
    val stato = app.commenti
    val io = repo.server.sessione.value?.utenteId ?: return
    val diChi = autore ?: io
    var reazioni by remember(catturaId) { mutableStateOf<Map<String, String>?>(null) }
    var commenti by remember(catturaId) { mutableStateOf<List<Commento>?>(null) }
    var assente by remember(catturaId) { mutableStateOf(false) }
    var testo by remember(catturaId) { mutableStateOf("") }
    var occupato by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    var daEliminare by remember { mutableStateOf<Commento?>(null) }
    val visto = remember(catturaId) { stato.vistoIl(catturaId) }
    val scope = rememberCoroutineScope()
    val ciclo = androidx.lifecycle.compose.LocalLifecycleOwner.current

    // Con la cattura aperta i commenti e le reazioni degli altri arrivano da soli (ogni 30 secondi).
    LaunchedEffect(catturaId) {
        ciclo.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            var primo = true
            while (true) {
                runCatching {
                    val r = social.reazioniDi(catturaId)
                    val c = social.commentiDi(catturaId)
                    reazioni = r
                    commenti = c
                    stato.segnaVisti(catturaId, c)
                }.onFailure { if (primo) assente = true }
                primo = false
                kotlinx.coroutines.delay(it.hookgang.app.dati.StatoCommenti.CONTROLLO_MS)
            }
        }
    }
    if (assente || reazioni == null) return

    val mia = reazioni?.get(io)
    val conti = reazioni.orEmpty().values.groupingBy { it }.eachCount()

    fun aggiornaMeta() = commenti?.let { l -> stato.cambiaCommenti(catturaId, l.map { MetaCommento(it.profiloId, it.creato) }) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(6.dp),
        ) {
            REAZIONI.forEach { e ->
                val scelta = mia == e
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (scelta) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable {
                            val nuova = if (scelta) null else e
                            val prima = reazioni
                            reazioni = reazioni.orEmpty().let { if (nuova == null) it - io else it + (io to nuova) }
                            stato.cambiaReazione(catturaId, io, nuova)
                            scope.launch {
                                runCatching { social.reagisci(catturaId, nuova) }.onFailure {
                                    reazioni = prima
                                    stato.cambiaReazione(catturaId, io, prima?.get(io))
                                    errore = it.message
                                }
                            }
                        }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(e, fontSize = 24.sp)
                    Text(
                        conti[e]?.toString() ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (scelta) FontWeight.Bold else FontWeight.Normal,
                        color = if (scelta) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val l = commenti.orEmpty()
        Text(if (l.isEmpty()) "Commenti" else "Commenti (${l.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        errore?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (l.isEmpty()) Text("Ancora nessun commento: scrivi il primo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        l.forEach { c ->
            val nuovo = c.profiloId != io && c.creato > visto
            Row(verticalAlignment = Alignment.Top) {
                Avatar(c.urlAvatar, c.nome, MaterialTheme.colorScheme.secondaryContainer, 34.dp, chiave = c.avatarPath)
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.weight(1f).height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    if (nuovo) Box(Modifier.width(3.dp).fillMaxHeight().background(Color(0xFFE5484D)))
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (c.profiloId == io) "Tu" else c.nome, style = MaterialTheme.typography.labelLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${Formati.giornoBreve(c.creato)} ${Formati.ora(c.creato)}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (c.profiloId == io || diChi == io) {
                                IconButton(onClick = { daEliminare = c }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Outlined.DeleteOutline, "Elimina commento", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Text(c.testo, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = testo,
                onValueChange = { testo = it.take(500) },
                placeholder = { Text("Scrivi un commento…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 5,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                enabled = testo.isNotBlank() && !occupato,
                onClick = {
                    occupato = true
                    errore = null
                    scope.launch {
                        runCatching {
                            social.scriviCommento(catturaId, testo)
                            testo = ""
                            val c = social.commentiDi(catturaId)
                            commenti = c
                            stato.segnaVisti(catturaId, c)
                            aggiornaMeta()
                        }.onFailure { errore = it.message }
                        occupato = false
                    }
                },
            ) { Icon(Icons.AutoMirrored.Outlined.Send, "Invia") }
        }
    }

    daEliminare?.let { c ->
        AlertDialog(
            onDismissRequest = { daEliminare = null },
            title = { Text("Eliminare il commento?") },
            confirmButton = {
                TextButton(onClick = {
                    daEliminare = null
                    scope.launch {
                        runCatching { social.eliminaCommento(c.id) }
                            .onSuccess { commenti = commenti?.filter { it.id != c.id }; aggiornaMeta() }
                            .onFailure { errore = it.message }
                    }
                }) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { daEliminare = null }) { Text("Annulla") } },
        )
    }
}
