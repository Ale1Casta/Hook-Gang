package it.hookgang.app.ui.diario

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.hookgang.app.dati.PosizioneTelefono
import it.hookgang.app.dati.Uscita
import it.hookgang.app.ui.Formati
import it.hookgang.shared.diario.Cattura
import it.hookgang.shared.diario.Spot
import kotlinx.coroutines.delay

/** Dopo tante ore senza "Fine uscita" si chiede se era finita. */
const val USCITA_DIMENTICATA_MS = 12 * 3600_000L

private val TECNICHE = listOf("Spinning", "Bolognese", "Surfcasting", "Bolentino", "Light rockfishing")
private val ESCHE = listOf("Coreano", "Gamberetto", "Calamaro", "Sarda", "Artificiale")

/** Le catture (con pesci) registrate durante l'uscita. */
fun cattureUscita(u: Uscita, catture: List<Cattura>, fine: Long = Long.MAX_VALUE): List<Cattura> =
    catture.filter { !it.senzaCatture && it.dataOra >= u.inizio - 60_000 && it.dataOra <= fine }

/** Fine di un'uscita dimenticata: l'ultima cattura, o tre ore dopo l'inizio. */
fun fineProbabile(u: Uscita, catture: List<Cattura>): Long =
    (cattureUscita(u, catture, u.inizio + USCITA_DIMENTICATA_MS).map { it.dataOra } + (u.inizio + 3 * 3600_000L)).max()

fun durata(ms: Long): String {
    val min = (ms / 60_000).coerceAtLeast(0)
    if (min < 60) return "$min min"
    return if (min % 60 == 0L) "${min / 60} h" else "${min / 60} h ${min % 60}"
}

/** In basso, al posto dei bottoni, mentre si è a pesca. */
@Composable
fun BarraUscita(u: Uscita, catture: List<Cattura>, onCattura: () -> Unit, onFine: () -> Unit, modifier: Modifier = Modifier) {
    var adesso by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); adesso = System.currentTimeMillis() } }
    val dimenticata = adesso - u.inizio > USCITA_DIMENTICATA_MS
    val pesci = cattureUscita(u, catture, if (dimenticata) fineProbabile(u, catture) else Long.MAX_VALUE).sumOf { it.numero }
    val giorni = Formati.data(adesso).toEpochDay() - Formati.data(u.inizio).toEpochDay()
    val quanto = when {
        !dimenticata -> durata(adesso - u.inizio)
        giorni <= 1 -> "aperta da ieri"
        else -> "aperta da $giorni giorni"
    }
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PallinoVivo()
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Text(
                        "Uscita in corso" + if (u.luogo.isNotBlank()) " · ${u.luogo}" else "",
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf("dalle ${Formati.ora(u.inizio)}", quanto, u.tecnica, Formati.pesci(pesci)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onCattura, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Cattura", modifier = Modifier.padding(start = 6.dp))
                }
                FilledTonalButton(onClick = onFine, modifier = Modifier.weight(1f)) { Text("Fine uscita") }
            }
        }
    }
}

@Composable
private fun PallinoVivo() {
    val t = rememberInfiniteTransition(label = "vivo")
    val alone by t.animateFloat(1f, 2.2f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "alone")
    val alfa by t.animateFloat(0.5f, 0f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "alfa")
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(12.dp).scale(alone).graphicsLayer { alpha = alfa }
                .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        )
        Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

/** "Sono a pesca": dove si è e come si pesca. Tecnica ed esca come l'ultima volta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InizioUscitaDialog(
    catture: List<Cattura>,
    spot: List<Spot>,
    luoghiRecenti: List<String>,
    gps: PosizioneTelefono,
    onInizia: (Uscita) -> Unit,
    onChiudi: () -> Unit,
) {
    val ultime = remember(catture) { catture.sortedByDescending { it.dataOra } }
    var luogo by rememberSaveable { mutableStateOf("") }
    var tecnica by rememberSaveable { mutableStateOf(ultime.firstNotNullOfOrNull { it.tecnica?.takeIf(String::isNotBlank) }.orEmpty()) }
    var esca by rememberSaveable { mutableStateOf(ultime.firstNotNullOfOrNull { it.esca?.takeIf(String::isNotBlank) }.orEmpty()) }
    var punto by remember { mutableStateOf<Triple<Double, Double, Boolean>?>(null) }
    var cerca by remember { mutableStateOf(gps.haPermesso()) }
    LaunchedEffect(Unit) {
        if (gps.haPermesso()) {
            val p = gps.attuale()
            if (p != null && punto == null) punto = Triple(p.lat, p.lon, false)
            cerca = false
        }
    }
    val posti = (spot.map { it.nome } + luoghiRecenti).distinct().take(8)

    AlertDialog(
        onDismissRequest = onChiudi,
        title = { Text("Sono a pesca") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Le catture di questa uscita si compilano da sole con posto, tecnica ed esca. Alla fine vedi il riassunto.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (punto?.third == true) Icons.Outlined.Bookmark else Icons.Outlined.MyLocation, contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (punto != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                    Text(
                        when {
                            punto?.third == true -> "Posizione dello spot"
                            punto != null -> "Posizione trovata col GPS"
                            cerca -> "Cerco la posizione…"
                            else -> "Posizione non disponibile: la chiederà ogni cattura"
                        },
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp),
                    )
                }
                OutlinedTextField(
                    value = luogo, onValueChange = { luogo = it }, singleLine = true,
                    label = { Text("Posto") }, placeholder = { Text("Es. Diga Barcola") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (posti.isNotEmpty()) Scelte(posti, luogo) { nome ->
                    luogo = nome
                    spot.firstOrNull { it.nome == nome && nome.isNotEmpty() }?.let { punto = Triple(it.lat, it.lon, true) }
                }
                Text("Tecnica", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Scelte(TECNICHE, tecnica) { tecnica = it }
                Text("Esca", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Scelte(ESCHE, esca) { esca = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                onInizia(Uscita(inizio = System.currentTimeMillis(), luogo = luogo.trim(), lat = punto?.first, lon = punto?.second, tecnica = tecnica, esca = esca))
            }) {
                Icon(Icons.Outlined.Phishing, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Inizia", modifier = Modifier.padding(start = 6.dp))
            }
        },
        dismissButton = { TextButton(onClick = onChiudi) { Text("Annulla") } },
    )
}

/** Scelta singola a pillole: toccando quella scelta la si toglie. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scelte(voci: List<String>, scelta: String, onScegli: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(scelta).filter { it.isNotBlank() } + voci).distinct().forEach { v ->
            FilterChip(
                selected = v == scelta, onClick = { onScegli(if (v == scelta) "" else v) }, label = { Text(v) },
                shape = RoundedCornerShape(50), colors = coloriFiltro(),
            )
        }
    }
}

/** Riassunto a fine uscita. Senza pesci, "Chiudi uscita" registra l'uscita senza catture. */
@Composable
fun FineUscitaDialog(u: Uscita, voci: List<VoceCattura>, onRiprendi: () -> Unit, onChiudi: (Long) -> Unit) {
    val catture = voci.map { it.cattura }
    val dimenticata = System.currentTimeMillis() - u.inizio > USCITA_DIMENTICATA_MS
    val fine = if (dimenticata) fineProbabile(u, catture) else System.currentTimeMillis()
    val lista = cattureUscita(u, catture, fine).sortedBy { it.dataOra }
    val pesci = lista.sumOf { it.numero }
    val specie = lista.map { it.specieId ?: it.specieLibera }.distinct().size
    val oggi = Formati.data(u.inizio) == Formati.data(System.currentTimeMillis())
    val nomi = voci.associate { it.cattura.id to it.nome }

    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (dimenticata) "L'uscita era finita?" else "Uscita finita") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dimenticata) Text(
                    "Avevi iniziato un'uscita e non l'hai chiusa: la chiudo " +
                        if (lista.isNotEmpty()) "all'ora dell'ultima cattura." else "tre ore dopo l'inizio.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    listOf(
                        u.luogo,
                        (if (oggi) "" else Formati.giornoBreve(u.inizio) + " ") + "${Formati.ora(u.inizio)}–${Formati.ora(fine)}",
                        durata(fine - u.inizio),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Numero(pesci, if (pesci == 1) "pesce" else "pesci", Modifier.weight(1f))
                    Numero(specie, "specie", Modifier.weight(1f))
                }
                if (lista.isNotEmpty()) Text(
                    lista.joinToString(" · ") { c ->
                        nomi[c.id].orEmpty() + (if (c.numero > 1) " ×${c.numero}" else "") +
                            (c.lunghezzaCm?.let { " ${Formati.numero(it)} cm" } ?: "")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                ) else Text(
                    "Nessun pesce questa volta: registro l'uscita senza catture, così conta nelle statistiche e nelle condizioni.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { Button(onClick = { onChiudi(fine) }) { Text("Chiudi uscita") } },
        dismissButton = { TextButton(onClick = onRiprendi) { Text(if (dimenticata) "È ancora aperta" else "Riprendi") } },
    )
}

@Composable
private fun Numero(n: Int, testo: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$n", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(testo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = TextAlign.Center)
    }
}
