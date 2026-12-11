package it.hookgang.app.ui.diario

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.tema.Card
import it.hookgang.shared.diario.AnalisiDiario
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun coloriFiltro(): SelectableChipColors = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
)

/** Barra di ricerca con il bottone dei filtri e del calendario, come nel catalogo. */
@Composable
fun RicercaDiario(ricerca: String, onRicerca: (String) -> Unit, quanti: Int, aperta: Boolean, onApri: () -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = ricerca,
        onValueChange = onRicerca,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Cerca specie, posto, esca, note") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ricerca.isNotEmpty()) IconButton(onClick = { onRicerca("") }) { Icon(Icons.Outlined.Close, "Cancella ricerca") }
                IconButton(
                    onClick = { onApri(); focus.clearFocus() },
                    colors = if (aperta) IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) else IconButtonDefaults.iconButtonColors(),
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    BadgedBox(badge = {
                        if (quanti > 0) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("$quanti") }
                    }) { Icon(Icons.Outlined.Tune, contentDescription = "Filtri e calendario") }
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
    )
}

private enum class Lista { SPECIE, LUOGHI, TECNICHE, ESCHE }

/** Tendina: periodo, calendario dei giorni di pesca, specie, posti, tecniche ed esche. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TendinaDiario(ui: DiarioUi, onFiltri: (FiltriDiario) -> Unit, onChiudi: () -> Unit) {
    val f = ui.filtri
    val conPesci = ui.tutte.filter { !it.cattura.senzaCatture }
    val nomiSpecie = conPesci.associate { AnalisiDiario.chiaveSpecie(it.cattura) to it.nome }
    val liste = listOf(
        Triple(Lista.SPECIE, "Specie", conPesci.piuUsate { AnalisiDiario.chiaveSpecie(it.cattura) }),
        Triple(Lista.LUOGHI, "Posto", ui.tutte.piuUsate { it.cattura.luogo }),
        Triple(Lista.TECNICHE, "Tecnica", ui.tutte.piuUsate { it.cattura.tecnica }),
        Triple(Lista.ESCHE, "Esca", ui.tutte.piuUsate { it.cattura.esca }),
    )
    fun scelte(l: Lista) = when (l) { Lista.SPECIE -> f.specie; Lista.LUOGHI -> f.luoghi; Lista.TECNICHE -> f.tecniche; Lista.ESCHE -> f.esche }
    fun tocca(l: Lista, v: String) {
        val s = scelte(l).let { if (v in it) it - v else it + v }
        onFiltri(when (l) { Lista.SPECIE -> f.copy(specie = s); Lista.LUOGHI -> f.copy(luoghi = s); Lista.TECNICHE -> f.copy(tecniche = s); Lista.ESCHE -> f.copy(esche = s) })
    }
    val etichetta = @Composable { t: String -> Text(t, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            etichetta("Periodo")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Periodo.entries.forEach { p ->
                    val attivo = f.giorno == null && f.periodo == p
                    FilterChip(
                        selected = attivo, onClick = { onFiltri(f.copy(giorno = null, periodo = if (attivo) null else p)) },
                        label = { Text(p.titolo) }, shape = RoundedCornerShape(50), colors = coloriFiltro(),
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Calendario(ui.base, f.giorno) { g -> onFiltri(f.copy(giorno = g, periodo = if (g == null) f.periodo else null)) }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            liste.filter { it.third.isNotEmpty() }.forEach { (l, titolo, voci) ->
                etichetta(titolo)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    voci.forEach { v ->
                        FilterChip(
                            selected = v in scelte(l), onClick = { tocca(l, v) },
                            label = { Text(if (l == Lista.SPECIE) nomiSpecie[v] ?: v else v) },
                            shape = RoundedCornerShape(50), colors = coloriFiltro(),
                        )
                    }
                }
            }
            if (ui.tutte.any { it.cattura.fotoPath != null }) FilterChip(
                selected = f.foto, onClick = { onFiltri(f.copy(foto = !f.foto)) }, label = { Text("Solo con foto") },
                shape = RoundedCornerShape(50), colors = coloriFiltro(),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (f.quanti > 0) TextButton(onClick = { onFiltri(FiltriDiario()) }, modifier = Modifier.weight(1f)) { Text("Togli i filtri") }
                Button(onClick = onChiudi, modifier = Modifier.weight(1f)) {
                    Text(if (ui.catture.size == 1) "Mostra 1 voce" else "Mostra ${ui.catture.size} voci")
                }
            }
        }
    }
}

/** A tendina chiusa: i filtri scelti, ognuno con la ✕ per toglierlo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiltriScelti(ui: DiarioUi, onFiltri: (FiltriDiario) -> Unit) {
    val f = ui.filtri
    val nomiSpecie = ui.tutte.filter { !it.cattura.senzaCatture }.associate { AnalisiDiario.chiaveSpecie(it.cattura) to it.nome }
    val voci = buildList {
        when {
            f.giorno != null -> add(f.giorno.format(DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)) to f.copy(giorno = null))
            f.periodo != null -> add(f.periodo.titolo to f.copy(periodo = null))
        }
        f.specie.forEach { add((nomiSpecie[it] ?: it) to f.copy(specie = f.specie - it)) }
        f.luoghi.forEach { add(it to f.copy(luoghi = f.luoghi - it)) }
        f.tecniche.forEach { add(it to f.copy(tecniche = f.tecniche - it)) }
        f.esche.forEach { add(it to f.copy(esche = f.esche - it)) }
        if (f.foto) add("Solo con foto" to f.copy(foto = false))
    }
    if (voci.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        voci.forEach { (testo, senza) ->
            FilterChip(
                selected = true, onClick = { onFiltri(senza) }, label = { Text(testo) },
                trailingIcon = { Icon(Icons.Outlined.Close, "Togli $testo", Modifier.size(16.dp)) },
                shape = RoundedCornerShape(50), colors = coloriFiltro(),
            )
        }
    }
}

/** Il mese a griglia: più verde = più pesci, tratteggio = uscita a vuoto. Toccando un giorno si vedono le sue catture. */
@Composable
private fun Calendario(voci: List<VoceCattura>, giorno: LocalDate?, onGiorno: (LocalDate?) -> Unit) {
    var mese by rememberSaveable { mutableStateOf((giorno ?: LocalDate.now()).withDayOfMonth(1).toEpochDay()) }
    val ym = YearMonth.from(LocalDate.ofEpochDay(mese))
    val pesciDelGiorno = voci.filter { YearMonth.from(Formati.data(it.cattura.dataOra)) == ym }
        .groupBy { Formati.data(it.cattura.dataOra) }.mapValues { (_, l) -> l.sumOf { it.cattura.numero } }
    val aVuoto = pesciDelGiorno.count { it.value == 0 }
    val oggi = LocalDate.now()
    val verde = MaterialTheme.colorScheme.primary
    val titolo = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALIAN).replaceFirstChar { it.titlecase() } + " ${ym.year}"

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { mese = ym.minusMonths(1).atDay(1).toEpochDay() }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Mese prima")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(titolo, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (pesciDelGiorno.isEmpty()) "Nessuna uscita"
                    else listOf(
                        if (pesciDelGiorno.size == 1) "1 uscita" else "${pesciDelGiorno.size} uscite",
                        Formati.pesci(pesciDelGiorno.values.sum()),
                        if (aVuoto > 0) "$aVuoto a vuoto" else "",
                    ).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val avanti = ym.plusMonths(1).atDay(1) <= oggi
            IconButton(onClick = { mese = ym.plusMonths(1).atDay(1).toEpochDay() }, enabled = avanti) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Mese dopo", tint = if (avanti) MaterialTheme.colorScheme.onSurface else Color.Transparent)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("L", "M", "M", "G", "V", "S", "D").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val vuoti = ym.atDay(1).dayOfWeek.value - 1
        val celle = List(vuoti) { null } + (1..ym.lengthOfMonth()).map { ym.atDay(it) }
        celle.chunked(7).forEach { settimana ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (settimana + List(7 - settimana.size) { null }).forEach { g ->
                    Box(Modifier.weight(1f).height(36.dp), contentAlignment = Alignment.Center) {
                        if (g != null) {
                            val p = pesciDelGiorno[g]
                            val scelto = g == giorno
                            val sfondo = when {
                                p == null || p == 0 -> Color.Transparent
                                p <= 2 -> verde.copy(alpha = 0.35f)
                                p <= 5 -> verde.copy(alpha = 0.65f)
                                else -> verde
                            }
                            var m = Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(sfondo)
                            if (p == 0) m = m.border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))
                            if (scelto) m = m.border(BorderStroke(2.5.dp, MaterialTheme.colorScheme.tertiary), RoundedCornerShape(10.dp))
                            if (p != null) m = m.clickable { onGiorno(if (scelto) null else g) }
                            Box(m, contentAlignment = Alignment.Center) {
                                Text(
                                    "${g.dayOfMonth}",
                                    fontWeight = if (g == oggi || scelto) FontWeight.ExtraBold else FontWeight.Normal,
                                    color = when {
                                        p != null && p > 5 -> MaterialTheme.colorScheme.onPrimary
                                        p == null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Più verde = più pesci · bordo = a vuoto · tocca un giorno",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

/** Con quali condizioni si pesca meglio: pesci per uscita (giorno di pesca), uscite a vuoto comprese. */
@Composable
fun CondizioniDiario(voci: List<VoceCattura>) {
    val c = AnalisiDiario.condizioni(
        voci.map { it.cattura },
        giornoDi = { Formati.data(it).toEpochDay() },
        oraDi = { java.time.Instant.ofEpochMilli(it).atZone(Formati.zona()).hour },
    )
    if (c.conMeteo == 0) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Ancora nessun meteo", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Il meteo si salva da solo con le catture che hanno la posizione. Dopo qualche uscita qui vedi con quale mare, vento e luna prendi di più.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            (if (c.uscite == 1) "1 uscita" else "${c.uscite} uscite") + (if (c.aVuoto > 0) " (${c.aVuoto} a vuoto)" else "") +
                ", ${c.conMeteo} con il meteo · pesci per uscita",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (c.conMeteo < 5) Text(
            "Con poche uscite i numeri dicono ancora poco: diventano affidabili man mano che registri, anche le uscite a vuoto.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(10.dp),
        )
        c.sezioni.forEach { s ->
            val max = s.voci.maxOf { it.valore }
            // La migliore si evidenzia solo se ha almeno due uscite dietro.
            val migliore = s.voci.firstOrNull { it.valore == max && (s.quota || it.uscite >= 2) }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        Text(s.titolo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (s.quota) Text("quota dei pesci", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    s.voci.forEach { v ->
                        val top = v == migliore
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                v.etichetta, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(118.dp),
                                fontWeight = if (top) FontWeight.Bold else FontWeight.Normal,
                            )
                            LinearProgressIndicator(
                                progress = { if (max > 0) (v.valore / max).toFloat().coerceAtLeast(0.04f) else 0f },
                                modifier = Modifier.weight(1f).height(10.dp),
                                color = if (top) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                            Text(
                                if (s.quota) "${Math.round(v.valore * 100)}%" else String.format(Locale.ITALIAN, "%.1f", v.valore),
                                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End,
                                fontWeight = if (top) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.width(44.dp),
                            )
                        }
                    }
                    if (!s.quota) Text(
                        s.voci.joinToString(" · ") { "${it.etichetta.lowercase()} " + if (it.uscite == 1) "1 uscita" else "${it.uscite} uscite" },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
