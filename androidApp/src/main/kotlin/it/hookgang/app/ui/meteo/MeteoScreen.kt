package it.hookgang.app.ui.meteo

import it.hookgang.app.ui.tema.spazioBarra
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.ui.unit.sp
import it.hookgang.shared.meteo.Tempo
import it.hookgang.shared.meteo.Costa
import it.hookgang.shared.meteo.Episodio
import it.hookgang.shared.meteo.Precedenti
import it.hookgang.shared.meteo.episodioForte
import it.hookgang.shared.meteo.precedenti
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import it.hookgang.shared.meteo.MeteoRepository
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import it.hookgang.app.ui.tema.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.hookgang.app.ui.Formati
import it.hookgang.shared.astro.Astro
import it.hookgang.shared.astro.TipoAstro
import it.hookgang.shared.indice.IndiceAttivita
import it.hookgang.shared.indice.Motivo
import it.hookgang.shared.indice.VoceIndice
import it.hookgang.shared.meteo.EventoMarea
import it.hookgang.shared.meteo.OraMeteo
import it.hookgang.shared.meteo.PrevisioneMeteo
import it.hookgang.shared.meteo.TipoMarea
import org.osmdroid.util.GeoPoint
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Un giorno della previsione con le sue ore e il suo indice. */
private class Giorno(val data: LocalDate, val ore: List<OraMeteo>, val indice: List<VoceIndice>) {
    val massimo: Int = indice.maxOfOrNull { it.valore } ?: 0
    val migliori = IndiceAttivita.momentiMigliori(indice)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeteoScreen(vm: MeteoViewModel, onScegliLuogo: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val permesso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) vm.permessoConcesso()
    }
    var chiestoUnaVolta by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.problema) {
        if (ui.problema == Problema.SENZA_PERMESSO && !chiestoUnaVolta) {
            chiestoUnaVolta = true
            permesso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    // Mentre un dito è sulla mappa la pagina non scorre.
    var mappaToccata by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Meteo", style = MaterialTheme.typography.headlineMedium) },
            actions = {
                if (ui.caricamento) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = vm::aggiorna) { Icon(Icons.Outlined.Refresh, contentDescription = "Aggiorna") }
                }
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = !mappaToccata)
                .padding(bottom = 24.dp + spazioBarra()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MappaLuogo(
                ui, vm, onScegliLuogo,
                onPosizioneAttuale = {
                    if (vm.haPermessoPosizione()) vm.scegli(LuogoScelto.Attuale)
                    else permesso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                },
                onToccoMappa = { toccata -> mappaToccata = toccata },
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            val p = ui.previsione
            when {
                ui.problema == Problema.SENZA_PERMESSO -> Avviso(
                    "Per il meteo della posizione attuale serve il permesso di posizione. " +
                        "In alternativa scegli un luogo sulla mappa o uno spot salvato.",
                    pulsante = "Consenti posizione",
                ) { permesso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
                ui.problema == Problema.SENZA_POSIZIONE -> Avviso(
                    "Non riesco a trovare la posizione. Controlla che il GPS sia acceso.",
                    pulsante = "Riprova",
                ) { vm.carica() }
                p == null && ui.caricamento -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                p == null -> Avviso(ui.errore ?: "Meteo non disponibile", pulsante = "Riprova") { vm.aggiorna() }
                else -> Pianificazione(ui, p)
            }
        }
    }
}

/** Coordinate del luogo scelto: quelle salvate, o quelle trovate dal GPS. */
internal fun coordinateLuogo(ui: MeteoUi): Pair<Double, Double>? = when (val l = ui.luogo) {
    is LuogoScelto.DiSpot -> l.spot.lat to l.spot.lon
    is LuogoScelto.Punto -> l.lat to l.lon
    LuogoScelto.Attuale -> ui.lat?.let { la -> ui.lon?.let { lo -> la to lo } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pianificazione(ui: MeteoUi, p: PrevisioneMeteo) {
    val zona = Formati.zona()
    val oggi = LocalDate.now(zona)
    val adessoSec = System.currentTimeMillis() / 1000

    val giorni = remember(p, ui.indice) {
        val indicePerOra = ui.indice.associateBy { it.t }
        p.ore.groupBy { Instant.ofEpochSecond(it.t).atZone(zona).toLocalDate() }
            .filterKeys { !it.isBefore(oggi.minusDays(MeteoRepository.GIORNI_MOSTRATI_PRIMA.toLong())) }
            .toSortedMap()
            .map { (data, ore) -> Giorno(data, ore, ore.mapNotNull { indicePerOra[it.t] }) }
            .filter { it.ore.size >= 12 }
            .let { lista -> lista.filter { it.data.isBefore(oggi) } + lista.filter { !it.data.isBefore(oggi) }.take(7) }
    }
    // Si parte da oggi: i giorni passati sono a sinistra, da scorrere.
    val indiceOggi = giorni.indexOfFirst { it.data == oggi }.coerceAtLeast(0)
    // Solo giorni passati: la previsione salvata non serve più per pianificare.
    if (giorni.none { !it.data.isBefore(oggi) }) {
        Avviso("La previsione salvata è scaduta. Collegati a internet per aggiornarla.", pulsante = null) {}
        return
    }

    var giornoScelto by rememberSaveable(p.lat, p.lon) { mutableIntStateOf(indiceOggi) }
    val giorno = giorni[giornoScelto.coerceIn(0, giorni.lastIndex)]
    // Ora iniziale: adesso se è oggi, altrimenti l'inizio del momento migliore.
    var oraScelta by remember(giorno.data, p) {
        mutableIntStateOf(
            if (giorno.data == oggi) giorno.ore.indexOfLast { it.t <= adessoSec }.coerceAtLeast(0)
            else giorno.migliori.maxByOrNull { it.picco }?.let { m -> giorno.ore.indexOfFirst { it.t == m.da } }?.coerceAtLeast(0) ?: 6
        )
    }
    val sel = oraScelta.coerceIn(0, giorno.ore.lastIndex)
    val o = giorno.ore[sel]

    if (ui.vecchia || ui.errore != null) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.width(6.dp))
            Text(
                "Offline · dati delle ${Formati.ora(p.scaricata)} del ${Formati.giornoNumerico(p.scaricata)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // Mare mosso o vento forte in arrivo (o in corso): dipende da adesso, non dal giorno scelto.
    remember(p, adessoSec / 3600) { p.episodioForte(adessoSec) }?.let { e ->
        AvvisoForte(e, oggi, Modifier.padding(horizontal = 16.dp))
    }

    // Giorni con il loro indice massimo.
    val filaGiorni = remember(p.lat, p.lon) { LazyListState(firstVisibleItemIndex = indiceOggi) }
    LazyRow(state = filaGiorni, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(giorni) { i, g ->
            SchedaGiorno(g, oggi, scelto = i == giornoScelto) { giornoScelto = i }
        }
    }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MomentiMigliori(giorno) { finestra ->
            oraScelta = giorno.ore.indexOfFirst { it.t == finestra.da }.coerceAtLeast(0)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val v = giorno.indice.getOrNull(sel)
            Row {
                Text("Indice di attività", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    v?.let { "${Formati.ora(it.t * 1000)} · ${it.valore}/100" } ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            GraficoIndice(giorno.indice, sel) { oraScelta = it }
            // Il testo dei motivi cambia lunghezza da un'ora all'altra: lo spazio è quello del più lungo
            // della giornata (gli altri ci sono ma invisibili), così trascinando sui grafici qui sotto la
            // pagina non salta su e giù.
            val testiMotivi = giorno.indice.map { voce ->
                voce.motivi.joinToString(" · ") { it.testo }.replaceFirstChar { it.uppercase() }
            }
            if (testiMotivi.any { it.isNotEmpty() }) {
                Box {
                    testiMotivi.forEachIndexed { i, t ->
                        Text(
                            t,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.alpha(if (i == sel) 1f else 0f),
                        )
                    }
                }
            }
        }

        // Pioggia e mare dei giorni prima: oggi fino ad adesso, gli altri giorni fino alla mezzanotte.
        val finePrecedenti = if (giorno.data == oggi) adessoSec else giorno.ore.first().t
        remember(p, giorno.data, finePrecedenti / 3600) { p.precedenti(finePrecedenti) }?.let {
            GiorniPrima(it, oggi = giorno.data == oggi)
        }

        Riepilogo(p, o, adesso = giorno.data == oggi && o.t <= adessoSec && adessoSec - o.t < 3600)

        SoleELuna(giorno.ore.first().t * 1000, p.lat, p.lon, o.t * 1000)

        val maree = p.maree.filter { m -> giorno.ore.first().t <= m.t && m.t < giorno.ore.last().t + 3600 }
        if (maree.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Maree", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    maree.forEach { m ->
                        AssistChip(
                            onClick = { oraScelta = giorno.ore.indexOfLast { it.t <= m.t }.coerceAtLeast(0) },
                            label = { Text("${if (m.tipo == TipoMarea.ALTA) "Alta" else "Bassa"} ${Formati.ora(m.t * 1000)} (${segno(m.livello)} m)") },
                        )
                    }
                }
            }
        }

        Grafici(giorno.ore, maree, p.haMare, sel) { oraScelta = it }

        Text(
            "L'indice segue la teoria solunare: il valore del giorno dipende dalla fase lunare (alto vicino a luna nuova " +
                "e piena, basso ai quarti), le ore migliori sono quelle con luna al transito o al sorgere e tramonto, alba, " +
                "tramonto e cambio di marea; pressione in calo, onde e vento tolgono punti. Non è una legge scientifica: " +
                "è un aiuto per scegliere giorno e ora. I pesi si regolano nel file config/indice.json del progetto.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Dati meteo e mare Open-Meteo. Il livello del mare include marea e pressione su una griglia di circa 8 km: " +
                "va bene per scegliere l'ora, non per la navigazione." +
                if (!p.haMare) " Qui non ci sono dati marini (punto sulla terraferma): scegli un punto in mare vicino alla costa." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SchedaGiorno(g: Giorno, oggi: LocalDate, scelto: Boolean, onClick: () -> Unit) {
    val nome = when (g.data) {
        oggi -> "Oggi"
        oggi.minusDays(1) -> "Ieri"
        oggi.plusDays(1) -> "Domani"
        else -> DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN).format(g.data).replaceFirstChar { it.titlecase(Locale.ITALIAN) }
    }
    // Tutte le caselle larghe uguali, qualunque sia il nome del giorno.
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (scelto) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.width(78.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(nome, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(coloreIndice(g.massimo)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${g.massimo}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = testoIndice(g.massimo))
            }
            val vento = g.ore.mapNotNull { it.ventoKn }.maxOrNull()
            val zona = Formati.zona()
            val tempo = Tempo.delGiorno(g.ore) { Instant.ofEpochSecond(it.t).atZone(zona).hour }
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(Tempo.emoji(tempo), vento?.let { "%.0f kn".format(it) }).joinToString(" "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MomentiMigliori(g: Giorno, onScegli: (it.hookgang.shared.indice.Finestra) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text("Momenti migliori · ${Formati.giornoLungo(g.ore.first().t * 1000)}", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Attività del giorno: ${IndiceAttivita.livello(g.massimo)} (${g.massimo}/100)",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (g.migliori.isEmpty()) {
                Text("Giornata debole: nessuna fascia sopra la media.", style = MaterialTheme.typography.bodyMedium)
            }
            g.migliori.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onScegli(f) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(coloreIndice(f.picco)),
                        contentAlignment = Alignment.Center,
                    ) { Text("${f.picco}", fontWeight = FontWeight.Bold, color = testoIndice(f.picco)) }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "${Formati.ora(f.da * 1000)} – ${Formati.ora(f.a * 1000)}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val positivi = f.motivi.filter { it !in MALUS }
                        val negativi = f.motivi.filter { it in MALUS }
                        if (positivi.isNotEmpty()) {
                            Text(positivi.joinToString(", ") { it.testo }.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                        }
                        if (negativi.isNotEmpty()) {
                            Text(
                                "Attenzione: " + negativi.joinToString(", ") { it.testo },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val MALUS = setOf(Motivo.PRESSIONE_IN_CALO, Motivo.MARE_MOSSO, Motivo.VENTO_FORTE)

@Composable
private fun Grafici(ore: List<OraMeteo>, maree: List<EventoMarea>, haMare: Boolean, sel: Int, onSel: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    GraficoOrario(
        "Vento (nodi)", ore, { it.ventoKn }, { "%.0f kn".format(it) }, c.primary, sel, onSel,
        secondario = { it.raffiche }, etichettaSecondario = "raffiche", daZero = true,
    )
    GraficoOrario(
        "Probabilità di pioggia", ore, { o -> o.probPioggia?.toDouble() }, { "%.0f%%".format(it) }, c.primary, sel, onSel,
        daZero = true,
    )
    if (haMare) {
        GraficoOrario("Onde (m)", ore, { it.onde }, { "%.1f m".format(Locale.ITALIAN, it) }, c.secondary, sel, onSel, daZero = true)
        val segni = maree.map { m ->
            Segno(ore.indexOfLast { it.t <= m.t }.coerceAtLeast(0), if (m.tipo == TipoMarea.ALTA) "A" else "B")
        }
        GraficoOrario(
            "Marea (livello del mare)", ore, { it.livelloMare }, { "${segno(it)} m" }, c.tertiary, sel, onSel,
            segni = segni,
            formatoAsse = { v -> if (v == 0.0) "0 m" else "%+.1f m".format(Locale.ITALIAN, v) },
        )
    }
    GraficoOrario("Pressione (hPa)", ore, { it.pressione }, { "%.0f hPa".format(it) }, c.onSurfaceVariant, sel, onSel)
    if (haMare) {
        GraficoOrario("Temperatura dell'acqua", ore, { it.tempAcqua }, { "%.1f °C".format(Locale.ITALIAN, it) }, c.secondary, sel, onSel)
    }
    GraficoOrario("Temperatura dell'aria", ore, { it.tempAria }, { "%.0f °C".format(it) }, c.tertiary, sel, onSel)
}

@Composable
private fun Riepilogo(p: PrevisioneMeteo, o: OraMeteo, adesso: Boolean) {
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
private fun Avviso(testo: String, pulsante: String?, onClick: () -> Unit) {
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
private fun AvvisoForte(e: Episodio, oggi: LocalDate, modifier: Modifier = Modifier) {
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
private fun GiorniPrima(c: Precedenti, oggi: Boolean) {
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

private fun segno(v: Double) = "%s%.2f".format(Locale.ITALIAN, if (v > 0) "+" else "", v)
