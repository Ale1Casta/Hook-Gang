package it.hookgang.app.ui.meteo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.ui.unit.sp
import it.hookgang.shared.meteo.Tempo
import it.hookgang.shared.meteo.Costa
import it.hookgang.shared.meteo.Episodio
import it.hookgang.shared.meteo.Precedenti
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Button
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.hookgang.app.ui.Formati
import it.hookgang.shared.meteo.OraMeteo
import it.hookgang.shared.meteo.PrevisioneMeteo
import it.hookgang.shared.meteo.TipoMarea
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Il riepilogo dell'ora scelta e gli avvisi del Meteo.

@Composable
internal fun Riepilogo(p: PrevisioneMeteo, o: OraMeteo, adesso: Boolean) {
    val ms = o.t * 1000
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (adesso) "Adesso" else "${Formati.giornoLungo(ms)}, ${Formati.ora(ms)}",
                style = MaterialTheme.typography.labelLarge,
            )
            // Tipo di tempo: riga sempre presente (anche senza dato) perché la scheda non cambi altezza.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Tempo.emoji(o.codiceTempo, o.diGiorno ?: true) ?: "—",
                    fontSize = 30.sp,
                    modifier = Modifier.width(36.dp),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(Tempo.descrizione(o.codiceTempo) ?: "—", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        pioggiaTesto(o) ?: "Pioggia: —",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Navigation,
                    contentDescription = null,
                    // La freccia indica dove va il vento: direzione di provenienza + 180°.
                    modifier = Modifier.size(36.dp).rotate(((o.direzioneVento ?: 0) + 180f) % 360f),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(o.ventoKn?.let { "%.0f nodi".format(it) } ?: "—", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        listOfNotNull(
                            o.direzioneVento?.let { nomeVento(it) },
                            o.raffiche?.let { "raffiche %.0f".format(it) },
                        ).joinToString(" · ").ifEmpty { "—" },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Vicino alla costa: il vento arriva da terra o dal mare? Riga sempre presente.
                    if (Costa.sullaCosta(p.mare)) {
                        Text(
                            Costa.tipo(p.mare, o.direzioneVento)?.testo ?: "—",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row {
                Valore("Onde", o.onde?.let { "%.1f m".format(Locale.ITALIAN, it) + (o.periodoOnde?.let { s -> " · %.0f s".format(s) } ?: "") }, Modifier.weight(1f))
                Valore("Acqua", o.tempAcqua?.let { "%.1f °C".format(Locale.ITALIAN, it) }, Modifier.weight(1f))
            }
            Row {
                val tendenza = p.tendenzaPressione(o.t)
                Valore(
                    "Pressione",
                    o.pressione?.let {
                        "%.0f hPa".format(it) + (tendenza?.let { d -> " (%s%.1f in 3 h)".format(Locale.ITALIAN, if (d >= 0) "+" else "", d) } ?: "")
                    },
                    Modifier.weight(1f),
                )
                Valore("Aria", o.tempAria?.let { "%.0f °C".format(it) }, Modifier.weight(1f))
            }
            // Con il mare la riga della marea c'è sempre (anche senza dato): la scheda non cambia altezza
            // mentre si scorre sui grafici, e la pagina sotto non salta su e giù.
            if (p.haMare) {
                Valore(
                    "Marea",
                    p.statoMarea(o.t)?.let { m ->
                        "${if (m.crescente) "Crescente" else "Calante"}: ${if (m.prossima.tipo == TipoMarea.ALTA) "alta" else "bassa"} " +
                            "alle ${Formati.ora(m.prossima.t * 1000)}"
                    },
                )
            }
        }
    }
}

@Composable
private fun Valore(etichetta: String, valore: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(etichetta, style = MaterialTheme.typography.labelMedium)
        Text(valore ?: "—", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Avviso(testo: String, pulsante: String?, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Air, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(testo, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            if (pulsante != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onClick) { Text(pulsante) }
            }
        }
    }
}

/** Direzione di provenienza del vento in otto settori, con il nome tradizionale. */
fun nomeVento(gradi: Int): String {
    val nomi = listOf(
        "N · Tramontana", "NE · Grecale", "E · Levante", "SE · Scirocco",
        "S · Ostro", "SO · Libeccio", "O · Ponente", "NO · Maestrale",
    )
    return nomi[(((gradi % 360) + 360 + 22) % 360) / 45]
}

@Composable
internal fun AvvisoForte(e: Episodio, oggi: LocalDate, modifier: Modifier = Modifier) {
    val forte = e.mareAgitato || (e.ventoMax ?: 0.0) >= 28.0
    val fondo = if (forte) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
    val testo = if (forte) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
    val fine = quando(e.a + 3600, oggi)
    val giornoDa = quando(e.da, oggi).substringBefore(" alle ")
    val giornoA = fine.substringBefore(" alle ")
    val periodo = when {
        e.inCorso && e.oltre -> "In corso, per tutti i giorni della previsione"
        e.inCorso -> "In corso, fino a $fine"
        e.oltre -> "Da ${quando(e.da, oggi)} in poi"
        giornoDa == giornoA -> "${giornoDa.replaceFirstChar { it.uppercase() }} dalle ${quando(e.da, oggi).substringAfter(" alle ")} alle ${fine.substringAfter(" alle ")}"
        else -> "Da ${quando(e.da, oggi)} a $fine"
    }
    val valori = listOfNotNull(
        e.ondeMax?.let { "onde fino a %.1f m".format(Locale.ITALIAN, it) },
        e.ventoMax?.let { "vento fino a %.0f kn".format(it) + (e.raffiche?.let { r -> " (raffiche %.0f)".format(r) } ?: "") },
    ).joinToString(" · ").replaceFirstChar { it.uppercase() }
    Card(colors = CardDefaults.cardColors(containerColor = fondo), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp)) {
            Icon(Icons.Outlined.Warning, null, tint = testo, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(e.titolo, style = MaterialTheme.typography.titleSmall, color = testo)
                Text(periodo, style = MaterialTheme.typography.bodyMedium, color = testo)
                Text(valori, style = MaterialTheme.typography.bodySmall, color = testo)
            }
        }
    }
}

/** "oggi alle 15", "domani alle 9", "sabato alle 9". */
private fun quando(tSec: Long, oggi: LocalDate): String {
    val t = Instant.ofEpochSecond(tSec).atZone(Formati.zona())
    val giorno = when (t.toLocalDate()) {
        oggi -> "oggi"
        oggi.plusDays(1) -> "domani"
        else -> DateTimeFormatter.ofPattern("EEEE d", Locale.ITALIAN).format(t)
    }
    return "$giorno alle ${t.hour}"
}

@Composable
internal fun GiorniPrima(c: Precedenti, oggi: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (oggi) "Ultimi 3 giorni" else "Nei 3 giorni prima", style = MaterialTheme.typography.titleSmall)
            Text(
                listOfNotNull(
                    c.pioggiaMm?.let { if (it < 0.5) "niente pioggia" else "pioggia %.0f mm".format(it) },
                    c.ondeMax?.let { "onde fino a %.1f m".format(Locale.ITALIAN, it) },
                    c.ventoMax?.let { "vento fino a %.0f kn".format(it) },
                ).joinToString(" · ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (c.torbida) "Acqua probabilmente torbida sottocosta: meglio esche visibili o odorose"
                else "Acqua probabilmente limpida",
                style = MaterialTheme.typography.bodySmall,
                color = if (c.torbida) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Pioggia 40% · 0,5 mm", o null se Open-Meteo non ha il dato. */
private fun pioggiaTesto(o: OraMeteo): String? {
    if (o.probPioggia == null && o.pioggiaMm == null) return null
    return "Pioggia " + listOfNotNull(
        o.probPioggia?.let { "$it%" },
        o.pioggiaMm?.takeIf { it > 0 }?.let { "%.1f mm".format(Locale.ITALIAN, it) },
    ).joinToString(" · ")
}

internal fun segno(v: Double) = "%s%.2f".format(Locale.ITALIAN, if (v > 0) "+" else "", v)
