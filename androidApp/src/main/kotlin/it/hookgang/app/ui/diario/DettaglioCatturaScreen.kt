package it.hookgang.app.ui.diario

import it.hookgang.app.ui.tema.spazioBarra
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.VisoreFoto
import androidx.compose.foundation.clickable
import it.hookgang.app.ui.catalogo.Etichetta
import it.hookgang.app.ui.meteo.nomeVento
import it.hookgang.shared.diario.Peso
import it.hookgang.shared.meteo.MeteoRepository
import it.hookgang.app.ui.mappa.AnteprimaPunto
import it.hookgang.shared.astro.Astro
import it.hookgang.shared.meteo.TipoMarea
import it.hookgang.shared.diario.avvisoSottoMisura
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DettaglioCatturaScreen(
    idCattura: Long,
    onIndietro: () -> Unit,
    onModifica: (Long) -> Unit,
    onApriSpecie: (String) -> Unit,
    onApriMappa: (lat: Double, lon: Double, titolo: String) -> Unit,
    vm: DiarioViewModel = viewModel(factory = DiarioViewModel.Factory),
) {
    val flusso = remember(idCattura) { vm.cattura(idCattura) }
    val voce by flusso.collectAsState(initial = null)
    var confermaElimina by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(voce?.nome ?: "Cattura") },
            navigationIcon = {
                IconButton(onClick = onIndietro) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Indietro") }
            },
            actions = {
                if (voce != null) {
                    IconButton(onClick = { onModifica(idCattura) }) { Icon(Icons.Outlined.Edit, contentDescription = "Modifica") }
                    IconButton(onClick = { confermaElimina = true }) { Icon(Icons.Outlined.Delete, contentDescription = "Elimina") }
                }
            },
        )
        val v = voce ?: return@Column
        val c = v.cattura

        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp + spazioBarra()),
        ) {
            c.fotoPath?.let {
                var fotoIntera by remember { mutableStateOf(false) }
                AsyncImage(
                    model = File(it),
                    contentDescription = "Foto della cattura",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                        .clickable(onClickLabel = "Ingrandisci la foto") { fotoIntera = true },
                )
                if (fotoIntera) {
                    VisoreFoto(onChiudi = { fotoIntera = false }) { modifier, caricata ->
                        AsyncImage(
                            model = File(it),
                            contentDescription = "Foto della cattura",
                            contentScale = ContentScale.Fit,
                            modifier = modifier,
                            onSuccess = { s -> caricata(s.painter.intrinsicSize) },
                        )
                    }
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.nome, style = MaterialTheme.typography.headlineMedium)
                        v.specie?.scientifico?.let {
                            Text(it, style = MaterialTheme.typography.titleMedium, fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (!c.senzaCatture) {
                        Text("× ${c.numero}", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (v.daSchedare) Etichetta("Da schedare", evidenza = false)
                    if (c.rilasciati) Etichetta("Rilasciati", evidenza = false, stagione = true)
                }

                avvisoSottoMisura(v.specie, c.lunghezzaCm)?.let { avviso ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.width(10.dp))
                            Text(avviso, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        val righe = buildList {
                            add("Data" to "${Formati.giornoLungo(c.dataOra)}, ${Formati.ora(c.dataOra)}")
                            c.luogo?.let { add("Luogo" to it) }
                            if (c.lat != null && c.lon != null) {
                                add("Posizione" to "%.5f, %.5f".format(Locale.ROOT, c.lat, c.lon) +
                                    (c.precisioneM?.let { " (±${it.toInt()} m)" } ?: ""))
                            }
                            c.lunghezzaCm?.let { add("Lunghezza" to "${Formati.numero(it)} cm") }
                            (c.pesoKg?.let { "${Formati.peso(it)} kg" } ?: Peso.stimaTesto(v.specie, c.lunghezzaCm, c.numero))
                                ?.let { add((if (c.numero > 1) "Peso totale" else "Peso") to it) }
                            c.tecnica?.let { add("Tecnica" to it) }
                            c.esca?.let { add("Esca" to it) }
                            c.note?.let { add("Note" to it) }
                            add("Condivisione" to listOfNotNull(
                                if (c.senzaCatture) null else if (c.fotoCondivisa) "foto condivisa" else "foto privata",
                                if (c.posizioneCondivisa) "posizione condivisa" else "posizione privata",
                            ).joinToString(", "))
                        }
                        righe.forEachIndexed { i, (etichetta, valore) ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp))
                            Text(etichetta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(valore, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                if (c.lat != null && c.lon != null) {
                    AnteprimaPunto(c.lat!!, c.lon!!, onApri = { onApriMappa(c.lat!!, c.lon!!, c.luogo ?: v.nome) })
                }

                CondizioniCattura(c.meteoJson, haPosizione = c.haPosizione, dataOra = c.dataOra)

                v.specie?.let { s ->
                    OutlinedButton(onClick = { onApriSpecie(s.id) }) { Text("Scheda specie") }
                }
                // Reazioni e commenti del gruppo, se la cattura è già arrivata al server.
                if (!c.senzaCatture && c.inviata != null) {
                    it.hookgang.app.ui.gruppo.CommentiCattura(c.uuid, autore = null)
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (confermaElimina) {
            AlertDialog(
                onDismissRequest = { confermaElimina = false },
                title = { Text(if (c.senzaCatture) "Eliminare l'uscita?" else "Eliminare la cattura?") },
                text = {
                    Text(
                        if (c.senzaCatture) "Uscita senza catture del ${Formati.giornoNumerico(c.dataOra)}. Non si può annullare."
                        else "${v.nome} × ${c.numero} del ${Formati.giornoNumerico(c.dataOra)}. Anche la foto verrà cancellata. Non si può annullare."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confermaElimina = false
                        vm.elimina(c)
                        onIndietro()
                    }) { Text("Elimina") }
                },
                dismissButton = { TextButton(onClick = { confermaElimina = false }) { Text("Annulla") } },
            )
        }
    }
}

@Composable
internal fun CondizioniCattura(meteoJson: String?, haPosizione: Boolean, dataOra: Long, spiegaSeManca: Boolean = true) {
    val m = MeteoRepository.decodifica(meteoJson)
    if (m == null) {
        if (!spiegaSeManca) return
        val testo = when {
            !haPosizione -> "Senza posizione il meteo non viene allegato."
            System.currentTimeMillis() - dataOra > 92L * 24 * 3600 * 1000 -> "Cattura troppo vecchia per il meteo (oltre 92 giorni)."
            else -> "Il meteo verrà allegato appena c'è connessione."
        }
        Text(testo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Condizioni al momento", style = MaterialTheme.typography.titleSmall)
            val it = Locale.ITALIAN
            val righe = listOfNotNull(
                m.ventoKn?.let { v ->
                    "Vento" to ("%.0f nodi".format(v) + (m.direzioneVento?.let { d -> " da " + nomeVento(d) } ?: "") +
                        (m.raffiche?.let { r -> ", raffiche %.0f".format(r) } ?: ""))
                },
                m.onde?.let { o -> "Onde" to ("%.1f m".format(it, o) + (m.periodoOnde?.let { p -> ", periodo %.0f s".format(p) } ?: "")) },
                m.pressione?.let { p ->
                    "Pressione" to ("%.0f hPa".format(p) + (m.tendenzaPressione?.let { d ->
                        " (%s%.1f in 3 h)".format(it, if (d >= 0) "+" else "", d)
                    } ?: ""))
                },
                m.tempAcqua?.let { t -> "Acqua" to "%.1f °C".format(it, t) },
                m.tempAria?.let { t -> "Aria" to "%.0f °C".format(t) },
                m.faseLunare?.let { f -> "Luna" to Astro.nomeFase(f) },
                m.indiceAttivita?.let { i -> "Indice" to "$i/100" },
                m.mareaCrescente?.let { cresc ->
                    "Marea" to ((if (cresc) "crescente" else "calante") + (m.prossimaMarea?.let { p ->
                        ", ${if (p.tipo == TipoMarea.ALTA) "alta" else "bassa"} alle ${Formati.ora(p.t * 1000)}"
                    } ?: ""))
                },
            )
            righe.forEach { (etichetta, valore) ->
                Row {
                    Text(etichetta, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
                    Text(valore, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Fonte: ${m.fonte}", style = MaterialTheme.typography.labelSmall)
        }
    }
}
