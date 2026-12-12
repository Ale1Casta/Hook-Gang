package it.hookgang.app.ui.gruppo

import it.hookgang.app.ui.tema.spazioBarra
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.hookgang.shared.gruppo.Gruppo

// Accesso con il codice via email, nome, gruppo e invito, e i pezzi comuni di queste schermate.

// ---------------------------------------------------------------------------------- accesso

@Composable
internal fun Accesso(vm: GruppoViewModel, occupato: Boolean, errore: String?) {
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
internal fun SceltaNome(vm: GruppoViewModel, occupato: Boolean, errore: String?) {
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
internal fun SceltaGruppo(nome: String, vm: GruppoViewModel, occupato: Boolean, errore: String?) {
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

@Composable
internal fun InvitaAmici(g: Gruppo, onInvita: () -> Unit) {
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
internal fun Invito(g: Gruppo, onChiudi: () -> Unit) {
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
internal fun ConfermaUscita(onConferma: () -> Unit, onAnnulla: () -> Unit) {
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
internal fun Centro(contenuto: @Composable () -> Unit) {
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
internal fun Avviso(testo: String) {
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
