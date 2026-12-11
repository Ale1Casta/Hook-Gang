package it.hookgang.app.ui.catalogo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import it.hookgang.app.ui.tema.spazioBarra
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.diario.pesoTipicoTesto
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchedaSpecieScreen(
    idSpecie: String,
    onIndietro: () -> Unit,
    /** Sezione in fondo alla scheda (le catture del diario per questa specie). */
    sezioneFinale: @Composable (Specie) -> Unit = {},
    /** Apre un'altra scheda (dalle specie di "Da non confondere con"). */
    onApriSpecie: (String) -> Unit = {},
    vm: CatalogoViewModel = viewModel(factory = CatalogoViewModel.Factory),
) {
    // Si osserva lo stato così la scheda si aggiorna se arriva un catalogo nuovo.
    val ui by vm.ui.collectAsStateWithLifecycle()
    val specie = remember(ui.versione, idSpecie) { vm.specie(idSpecie) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(specie?.nome ?: "Specie") },
            navigationIcon = {
                IconButton(onClick = onIndietro) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Indietro")
                }
            },
        )
        if (specie == null) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Questa specie non è nel catalogo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            ContenutoScheda(specie, vm.urlFoto(specie), sezioneFinale) {
                Confusione(specie, vm.tutte(), vm::urlFoto, onApriSpecie)
            }
        }
    }
}

@Composable
private fun ContenutoScheda(
    specie: Specie,
    urlFoto: String?,
    sezioneFinale: @Composable (Specie) -> Unit,
    confusione: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp + spazioBarra()),
    ) {
        FotoSpecie(
            specie = specie,
            urlRete = urlFoto,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.padding(top = 16.dp)) {
                Text(specie.nome, style = MaterialTheme.typography.headlineMedium)
                if (specie.scientifico.isNotBlank()) {
                    Text(
                        specie.scientifico,
                        style = MaterialTheme.typography.titleMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (specie.altriNomi.isNotEmpty()) {
                    Text(
                        "Detta anche: " + specie.altriNomi.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                specie.descrizione?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (specie.protetta || specie.regole != null) {
                Avviso(
                    titolo = if (specie.protetta) "Specie protetta" else "Regole",
                    testo = specie.regole ?: "Non si può tenere: va liberata subito.",
                    contenitore = MaterialTheme.colorScheme.errorContainer,
                    colore = MaterialTheme.colorScheme.onErrorContainer,
                    icona = Icons.Outlined.Gavel,
                )
            }
            specie.attenzione?.let {
                Avviso(
                    titolo = "Attenzione",
                    testo = it,
                    contenitore = MaterialTheme.colorScheme.tertiaryContainer,
                    colore = MaterialTheme.colorScheme.onTertiaryContainer,
                    icona = Icons.Outlined.Warning,
                )
            }

            Riquadro {
                Row(Modifier.fillMaxWidth()) {
                    Dato("Misura minima", specie.misuraMinimaTesto, Modifier.weight(1f), evidenza = specie.misuraMinimaCm != null || specie.protetta)
                    Dato("Taglia comune", specie.tagliaComuneTesto ?: "—", Modifier.weight(1f))
                }
                specie.pesoTipicoTesto?.let {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    Dato("Peso tipico", it)
                }
                specie.habitat?.let {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    Dato("Habitat", it)
                }
                specie.riproduzione?.let {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    Dato("Riproduzione", it)
                }
            }

            if (specie.mesiMigliori.isNotEmpty() || specie.periodo != null) {
                Sezione("Periodo migliore") {
                    if (specie.mesiMigliori.isNotEmpty()) {
                        StrisciaMesi(specie.mesiMigliori, LocalDate.now().monthValue)
                    }
                    specie.periodo?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }

            if (specie.riconoscimento.isNotEmpty()) {
                Sezione("Come riconoscerla") { ElencoPuntato(specie.riconoscimento) }
            }
            if (specie.confusione.isNotEmpty()) {
                Sezione("Da non confondere con") { confusione() }
            }
            if (specie.tecniche.isNotEmpty() || specie.consigli.isNotEmpty()) {
                Sezione("Tecniche di pesca") {
                    if (specie.tecniche.isNotEmpty()) Pillole(specie.tecniche)
                    if (specie.consigli.isNotEmpty()) ElencoPuntato(specie.consigli)
                }
            }
            if (specie.esche.isNotEmpty()) {
                Sezione("Esche") { Pillole(specie.esche) }
            }
            specie.cucina?.let {
                Sezione("In cucina") { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            sezioneFinale(specie)
        }
    }
}

/** "Da non confondere con": le specie che sono nel catalogo si aprono toccandole. */
@Composable
private fun Confusione(specie: Specie, tutte: List<Specie>, urlFoto: (Specie) -> String?, onApri: (String) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        specie.confusione.forEachIndexed { i, voce ->
            if (i > 0) HorizontalDivider()
            val altra = specieCitata(voce, tutte, specie.id)
            val due = voce.indexOf(':')
            val testo = buildAnnotatedString {
                if (due > 0) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(voce.substring(0, due)) }
                    append(voce.substring(due))
                } else append(voce)
            }
            Row(
                Modifier.fillMaxWidth()
                    .let { m -> if (altra != null) m.clickable { onApri(altra.id) } else m }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = if (altra != null) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (altra != null) {
                    FotoSpecie(
                        specie = altra,
                        urlRete = urlFoto(altra),
                        modifier = Modifier.size(width = 56.dp, height = 40.dp).clip(RoundedCornerShape(8.dp)),
                    )
                } else {
                    Text("•", color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(testo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (altra != null) Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * La specie del catalogo di cui parla una voce di "Da non confondere con": il nome prima dei due punti
 * ("Occhiata: ...", "Ombrina e corvina: ...") o il nome scientifico tra parentesi; un nome generico di
 * una parola ("Sarago", "Pagello") vale se nel catalogo c'è una sola specie che comincia così.
 */
internal fun specieCitata(voce: String, tutte: List<Specie>, esclusa: String): Specie? {
    val testa = voce.substringBefore(':').lowercase()
    val parti = testa.replace(Regex("""\([^)]*\)"""), "").split(Regex(""",| e """)).map { it.trim() }
    val altre = tutte.filter { it.id != esclusa }
    altre.firstOrNull { s -> s.nome.lowercase() in parti || (s.scientifico.isNotBlank() && s.scientifico.lowercase() in testa) }?.let { return it }
    for (p in parti.filter { it.isNotEmpty() && ' ' !in it }) {
        val simili = altre.filter { it.nome.lowercase().startsWith("$p ") }
        if (simili.size == 1) return simili[0]
    }
    return null
}

@Composable
private fun Sezione(titolo: String, contenuto: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(titolo, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        contenuto()
    }
}

@Composable
private fun Avviso(titolo: String, testo: String, contenitore: Color, colore: Color, icona: ImageVector) {
    Card(colors = CardDefaults.cardColors(containerColor = contenitore), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp)) {
            Icon(icona, null, tint = colore, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(titolo, style = MaterialTheme.typography.titleSmall, color = colore)
                Spacer(Modifier.height(2.dp))
                Text(testo, style = MaterialTheme.typography.bodyMedium, color = colore)
            }
        }
    }
}

@Composable
private fun Riquadro(contenuto: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) { contenuto() }
    }
}

@Composable
private fun Dato(etichetta: String, valore: String, modifier: Modifier = Modifier, evidenza: Boolean = false) {
    Column(modifier) {
        Text(etichetta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(
            valore,
            style = MaterialTheme.typography.bodyLarge,
            color = if (evidenza) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
