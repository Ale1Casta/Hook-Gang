package it.hookgang.app.ui.diario

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import it.hookgang.app.ui.Formati
import java.io.File

/** Una foto della galleria: la propria (dal diario, file sul telefono) o di un compagno (condivisa). */
private class FotoGalleria(val chiave: String, val modello: Any, val chi: String, val dataOra: Long, val apri: () -> Unit)

/**
 * In fondo alla scheda specie: le foto delle catture di quella specie, le proprie e quelle che i
 * compagni hanno condiviso, dalla più recente. Se non ce n'è nessuna la sezione non compare.
 */
@Composable
fun FotoGruppoSpecie(
    specieId: String,
    onApriMia: (Long) -> Unit,
    onApriDelGruppo: (String) -> Unit,
    diario: DiarioViewModel = viewModel(factory = DiarioViewModel.Factory),
    gruppo: CattureGruppoSpecieViewModel = viewModel(
        key = CattureGruppoSpecieViewModel.chiave(specieId),
        factory = CattureGruppoSpecieViewModel.factory(specieId),
    ),
) {
    val flusso = remember(specieId) { diario.cattureDiSpecie(specieId) }
    val mie by flusso.collectAsState(initial = emptyList())
    val altre by gruppo.catture.collectAsStateWithLifecycle()
    val foto = remember(mie, altre) {
        (mie.filter { it.fotoPath != null && it.numero > 0 }.map { c ->
            FotoGalleria("m-${c.id}", File(c.fotoPath!!), "Tu", c.dataOra) { onApriMia(c.id) }
        } + altre.orEmpty().filter { it.fotoPath != null }.map { c ->
            FotoGalleria("g-${c.id}", c, c.nome, c.dataOra) { onApriDelGruppo(c.id) }
        }).sortedByDescending { it.dataOra }
    }
    if (foto.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Foto del gruppo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        foto.chunked(3).forEach { riga ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                riga.forEach { f ->
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(onClick = f.apri),
                    ) {
                        val m = f.modello
                        if (m is it.hookgang.shared.gruppo.CatturaGruppo) it.hookgang.app.ui.gruppo.FotoCatturaGruppo(m, null, Modifier.fillMaxSize())
                        else AsyncImage(model = m, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Text(
                            "${f.chi} · ${Formati.giornoBreve(f.dataOra)}",
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                                .padding(start = 7.dp, end = 7.dp, top = 14.dp, bottom = 5.dp),
                        )
                    }
                }
                // Riga incompleta: celle vuote per tenere le foto della stessa misura.
                repeat(3 - riga.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
