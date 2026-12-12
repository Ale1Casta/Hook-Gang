package it.hookgang.app.ui.gruppo

import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import it.hookgang.app.ui.tema.spazioBarra
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.LocationOff
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.catalogo.Etichetta
import it.hookgang.app.ui.diario.CondizioniCattura
import it.hookgang.app.ui.mappa.AnteprimaPunto
import it.hookgang.shared.diario.Peso
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.gruppo.CatturaGruppo

/** Una cattura di un compagno di gruppo, con tutto quello che ha scelto di condividere. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DettaglioCatturaGruppoScreen(
    c: CatturaGruppo?,
    specieDi: (String?) -> Specie?,
    onIndietro: () -> Unit,
    onApriSpecie: (String) -> Unit,
    onApriMappa: (lat: Double, lon: Double, titolo: String) -> Unit,
) {
    // Aperta: se era una cattura nuova di un altro, il pallino blu si spegne.
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as it.hookgang.app.HookGangApplication
    androidx.compose.runtime.LaunchedEffect(c?.id) { c?.id?.let { app.copiaGruppo.segnaViste(listOf(it)) } }
    val specie = specieDi(c?.specieId)
    val nome = if (c?.senzaCatture == true) "Uscita senza catture" else specie?.nome ?: c?.specieLibera ?: "Cattura"

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(nome) },
            navigationIcon = {
                IconButton(onClick = onIndietro) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Indietro") }
            },
        )
        if (c == null) {
            Text("Cattura non più disponibile.", Modifier.padding(16.dp))
            return@Column
        }
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp + spazioBarra())) {
            var fotoIntera by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            FotoCatturaGruppo(
                c, "Foto della cattura",
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClickLabel = "Ingrandisci la foto") { fotoIntera = true },
            )
            if (fotoIntera) {
                it.hookgang.app.ui.VisoreFoto(onChiudi = { fotoIntera = false }) { modifier, caricata ->
                    FotoCatturaGruppo(c, "Foto della cattura", modifier, ContentScale.Fit, onCaricata = caricata)
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(nome, style = MaterialTheme.typography.headlineMedium)
                        specie?.scientifico?.let {
                            Text(
                                it, style = MaterialTheme.typography.titleMedium, fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (!c.senzaCatture) {
                        Text("× ${c.numero}", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (c.rilasciati > 0) Etichetta(
                    if (c.rilasciati >= c.numero) "Rilasciati" else "${c.rilasciati} rilasciati",
                    evidenza = false, stagione = true,
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        val righe = buildList {
                            add("Pescatore" to c.nome)
                            add("Data" to "${Formati.giornoLungo(c.dataOra)}, ${Formati.ora(c.dataOra)}")
                            c.lunghezzaCm?.let { add("Lunghezza" to "${Formati.numero(it)} cm") }
                            (c.pesoKg?.let { "${Formati.peso(it)} kg" } ?: Peso.stimaTesto(specie, c.lunghezzaCm, c.numero))
                                ?.let { add((if (c.numero > 1) "Peso totale" else "Peso") to it) }
                            c.tecnica?.let { add("Tecnica" to it) }
                            c.esca?.let { add("Esca" to it) }
                        }
                        righe.forEachIndexed { i, (etichetta, valore) ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 10.dp))
                            Text(etichetta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(valore, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                if (c.lat != null && c.lon != null) {
                    AnteprimaPunto(c.lat!!, c.lon!!, onApri = { onApriMappa(c.lat!!, c.lon!!, "$nome · ${c.nome}") })
                    CondizioniCattura(c.meteoJson, haPosizione = true, dataOra = c.dataOra, spiegaSeManca = false)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocationOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.padding(4.dp))
                        Text(
                            "${c.nome} non ha condiviso la posizione di questa cattura.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                specie?.let { s ->
                    OutlinedButton(onClick = { onApriSpecie(s.id) }) { Text("Scheda specie") }
                }
                if (!c.senzaCatture) CommentiCattura(c.id, c.profiloId)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
