package it.hookgang.app.ui.catalogo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Piccola etichetta colorata (misura minima, "in stagione"…). */
@Composable
fun Etichetta(testo: String, evidenza: Boolean, stagione: Boolean = false) {
    val (sfondo, colore) = when {
        evidenza -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        stagione -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        testo,
        style = MaterialTheme.typography.labelSmall,
        color = colore,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(sfondo)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Gruppo di "pillole" che vanno a capo (tecniche, esche). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pillole(voci: List<String>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        voci.forEach { voce ->
            Text(
                voce,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

private val INIZIALI_MESI = listOf("G", "F", "M", "A", "M", "G", "L", "A", "S", "O", "N", "D")
private val NOMI_MESI = listOf(
    "gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno",
    "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre",
)

/** Striscia dei 12 mesi: pieni quelli migliori, bordato il mese in corso. */
@Composable
fun StrisciaMesi(mesiMigliori: List<Int>, meseCorrente: Int) {
    val descrizione = "Mesi migliori: " + mesiMigliori.sorted().joinToString(", ") { NOMI_MESI[it - 1] }
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = descrizione },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        INIZIALI_MESI.forEachIndexed { i, iniziale ->
            val mese = i + 1
            val buono = mese in mesiMigliori
            val corrente = mese == meseCorrente
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (buono) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .then(
                        if (corrente) Modifier.border(2.dp, MaterialTheme.colorScheme.tertiary, RoundedCornerShape(6.dp))
                        else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    iniziale,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (corrente) FontWeight.Bold else FontWeight.Normal,
                    color = if (buono) MaterialTheme.colorScheme.onSecondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Elenco puntato semplice. */
@Composable
fun ElencoPuntato(voci: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        voci.forEach { voce ->
            Row {
                Text("•", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(8.dp))
                Text(voce, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
