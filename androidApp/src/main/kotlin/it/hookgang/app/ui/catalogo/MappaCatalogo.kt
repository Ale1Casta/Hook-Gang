package it.hookgang.app.ui.catalogo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.app.dati.PosizioneTelefono
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.meteo.iconaSegnaposto
import it.hookgang.app.ui.meteo.rememberMappa
import it.hookgang.app.ui.tema.Card
import it.hookgang.app.ui.tema.LocalVetro
import it.hookgang.app.ui.tema.SelettorePillola
import it.hookgang.app.ui.tema.spazioBarra
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.diario.DiarioRepository
import it.hookgang.shared.diario.Spot
import it.hookgang.shared.diario.SpotDao
import it.hookgang.shared.diario.eliminaOvunque
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.ErroreServer
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.StatoGruppo
import it.hookgang.shared.mappa.FiltriMappa
import it.hookgang.shared.mappa.Luogo
import it.hookgang.shared.mappa.MappaLuoghi
import it.hookgang.shared.mappa.PeriodoMappa
import it.hookgang.shared.mappa.PuntoMappa
import it.hookgang.shared.mappa.SpotMappa
import it.hookgang.shared.mappa.TipoPunto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.Marker
import java.time.LocalDate

/** Colori dei segnaposto, uguali nella web app. */
object ColoriMappa {
    val CATTURA = Color(0xFF2E7D74)
    val VUOTA = Color(0xFF7A8A86)
    val PRIVATA = Color(0xFF2F6FB5)
    val SPOT = Color(0xFFB5542A)
    fun di(tipo: TipoPunto?) = when (tipo) {
        TipoPunto.CATTURA -> CATTURA
        TipoPunto.VUOTA -> VUOTA
        TipoPunto.PRIVATA -> PRIVATA
        null -> SPOT
    }
}

data class MappaUi(
    val filtri: FiltriMappa = FiltriMappa(),
    val luoghi: List<Luogo> = emptyList(),
    /** La propria posizione all'apertura, se il GPS la dà. */
    val centro: GeoPoint? = null,
    val gpsCercato: Boolean = false,
    val errore: String? = null,
)

/**
 * La mappa del Catalogo: le posizioni condivise del gruppo, le proprie (anche private) e gli spot,
 * raggruppate per posto e filtrate dalla tendina.
 */
class MappaCatalogoViewModel(
    private val diario: DiarioRepository,
    private val spotDao: SpotDao,
    private val gruppo: GruppoRepository,
    private val catalogo: CatalogoRepository,
    private val gps: PosizioneTelefono,
    private val copia: it.hookgang.shared.gruppo.CopiaGruppo,
) : ViewModel() {
    private val filtri = MutableStateFlow(FiltriMappa())
    private val remoti = MutableStateFlow<List<CatturaGruppo>>(emptyList())
    private val stato = MutableStateFlow(MappaUi())

    private val punti = combine(diario.catture(), remoti, catalogo.stato, gruppo.stato) { catture, altrui, _, s ->
        val mioNome = (s as? StatoGruppo.NelGruppo)?.nome ?: "Tu"
        val miei = catture.filter { it.haPosizione }.map { c ->
            PuntoMappa(
                id = c.uuid, lat = c.lat!!, lon = c.lon!!,
                tipo = when {
                    !c.posizioneCondivisa -> TipoPunto.PRIVATA
                    c.senzaCatture -> TipoPunto.VUOTA
                    else -> TipoPunto.CATTURA
                },
                mio = true, dataOra = c.dataOra, numero = c.numero,
                titolo = titolo(c.numero, c.specieId, c.specieLibera), persona = mioNome, idLocale = c.id,
            )
        }
        miei + altrui.filter { it.lat != null && it.lon != null }.map { c ->
            PuntoMappa(
                id = c.id, lat = c.lat!!, lon = c.lon!!,
                tipo = if (c.senzaCatture) TipoPunto.VUOTA else TipoPunto.CATTURA,
                mio = false, dataOra = c.dataOra, numero = c.numero,
                titolo = titolo(c.numero, c.specieId, c.specieLibera), persona = c.nome,
            )
        }
    }

    val ui: StateFlow<MappaUi> = combine(punti, spotDao.tutti(), filtri, stato) { p, spot, f, s ->
        val da = when (f.periodo) {
            PeriodoMappa.SEMPRE -> null
            PeriodoMappa.ANNO -> LocalDate.now(Formati.zona()).withDayOfYear(1)
            PeriodoMappa.MESE -> LocalDate.now(Formati.zona()).withDayOfMonth(1)
        }?.atStartOfDay(Formati.zona())?.toInstant()?.toEpochMilli()
        val spotMappa = if (f.spot) spot.map { SpotMappa(it.id, it.nome, it.lat, it.lon) } else emptyList()
        s.copy(filtri = f, luoghi = MappaLuoghi.raggruppa(MappaLuoghi.filtra(p, f, da), spotMappa))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MappaUi())

    init {
        viewModelScope.launch { catalogo.caricaLocale() }
        viewModelScope.launch {
            gruppo.stato.map { it is StatoGruppo.NelGruppo }.distinctUntilChanged().collect { if (it) caricaGruppo() }
        }
        viewModelScope.launch { gruppo.invii.collect { if (gruppo.stato.value is StatoGruppo.NelGruppo) caricaGruppo() } }
        viewModelScope.launch {
            val p = if (gps.haPermesso()) gps.attuale() ?: gps.approssimata() else null
            stato.update { it.copy(centro = p?.let { GeoPoint(it.lat, it.lon) }, gpsCercato = true) }
        }
    }

    private fun titolo(numero: Int, specieId: String?, libera: String?) = when {
        numero == 0 -> "Uscita senza catture"
        else -> specieId?.let(catalogo::specie)?.nome ?: libera ?: "Specie da schedare"
    }

    private fun caricaGruppo() {
        viewModelScope.launch {
            try {
                // Dalla copia delle catture del gruppo: quelle degli altri con la posizione condivisa.
                val io = gruppo.server.sessione.value?.utenteId
                remoti.value = copia.catture().filter { it.profiloId != io && it.lat != null && it.lon != null }
                stato.update { it.copy(errore = null) }
            } catch (e: ErroreServer) {
                stato.update { it.copy(errore = e.message) }
            }
        }
    }

    /** La cattura di un compagno, per aprirne il dettaglio. */
    fun remota(id: String): CatturaGruppo? = remoti.value.firstOrNull { it.id == id }

    fun specie(id: String?) = id?.let(catalogo::specie)

    fun cambiaFiltri(trasforma: (FiltriMappa) -> FiltriMappa) = filtri.update(trasforma)

    fun nuovoSpot(nome: String, lat: Double, lon: Double) {
        if (nome.isBlank()) return
        viewModelScope.launch { spotDao.inserisci(Spot(nome = nome.trim(), lat = lat, lon = lon, creato = System.currentTimeMillis())) }
    }

    fun rinominaSpot(id: Long, nome: String) {
        if (nome.isBlank()) return
        viewModelScope.launch {
            spotDao.leggi(id)?.let { spotDao.aggiorna(it.copy(nome = nome.trim(), modificato = System.currentTimeMillis())) }
        }
    }

    fun eliminaSpot(id: Long) {
        viewModelScope.launch { spotDao.leggi(id)?.let { spotDao.eliminaOvunque(it) } }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                MappaCatalogoViewModel(app.diario, app.spot, app.gruppo, app.catalogo, app.posizione, app.copiaGruppo)
            }
        }
    }
}

/** Finestra con la mappa, grande quanto lo spazio tra il selettore e la barra in basso. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MappaCatalogo(
    vm: MappaCatalogoViewModel,
    onApriMia: (Long) -> Unit,
    onApriDelGruppo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val contesto = LocalContext.current
    val vetro = LocalVetro.current
    var scelto by rememberSaveable { mutableStateOf<String?>(null) }
    var filtriAperti by rememberSaveable { mutableStateOf(false) }
    var nuovoSpotIn by remember { mutableStateOf<GeoPoint?>(null) }
    var rinomina by remember { mutableStateOf<SpotMappa?>(null) }
    var elimina by remember { mutableStateOf<SpotMappa?>(null) }
    val mappa = rememberMappa(interattiva = true, centro = null, zoom = 13.0)
    val icone = remember { mutableMapOf<String, Drawable>() }
    val luoghi by rememberUpdatedState(ui.luoghi)
    val selezionato = ui.luoghi.firstOrNull { it.chiave == scelto }

    // Centrata sulla propria posizione; senza GPS su tutti i punti.
    var centrata by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.gpsCercato, ui.centro, ui.luoghi.isNotEmpty()) {
        if (centrata || !ui.gpsCercato) return@LaunchedEffect
        val c = ui.centro
        if (c != null) {
            mappa.controller.setZoom(13.0)
            mappa.controller.setCenter(c)
            centrata = true
        } else if (ui.luoghi.isNotEmpty()) {
            mappa.post { inquadra(mappa, ui.luoghi) }
            centrata = true
        }
    }

    fun ridisegna() = disegna(mappa, contesto, luoghi, icone, onLuogo = { scelto = it.chiave })

    DisposableEffect(mappa) {
        val ascolto = object : MapListener {
            override fun onScroll(event: ScrollEvent?) = false
            override fun onZoom(event: ZoomEvent?): Boolean { ridisegna(); return false }
        }
        mappa.addMapListener(ascolto)
        // Tocco sulla mappa: chiude la scheda; tocco lungo: nuovo spot lì.
        val eventi = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { scelto = null; return false }
            override fun longPressHelper(p: GeoPoint?): Boolean { nuovoSpotIn = p; return p != null }
        })
        mappa.overlays.add(0, eventi)
        onDispose {
            mappa.removeMapListener(ascolto)
            mappa.overlays.remove(eventi)
        }
    }
    LaunchedEffect(ui.luoghi) { mappa.post { ridisegna() } }

    Box(
        modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = spazioBarra() + 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, vetro.bordo, RoundedCornerShape(24.dp)),
    ) {
        AndroidView(factory = { mappa }, modifier = Modifier.fillMaxSize())

        ui.errore?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.align(Alignment.TopCenter).padding(10.dp)
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp)).padding(8.dp),
            )
        }

        if (selezionato != null) {
            SchedaLuogo(
                luogo = selezionato,
                onChiudi = { scelto = null },
                onApri = { p -> p.idLocale?.let(onApriMia) ?: onApriDelGruppo(p.id) },
                onRinomina = { rinomina = it },
                onElimina = { elimina = it },
                onSalvaSpot = { nuovoSpotIn = GeoPoint(selezionato.lat, selezionato.lon) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp),
            )
        } else {
            FloatingActionButton(
                onClick = { filtriAperti = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            ) { Icon(Icons.Outlined.Tune, contentDescription = "Cosa mostrare sulla mappa") }
        }
    }

    if (filtriAperti) {
        // Sfondo pieno: con i colori di vetro del tema la tendina sarebbe trasparente sopra la mappa.
        ModalBottomSheet(
            onDismissRequest = { filtriAperti = false },
            containerColor = vetro.fondo,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            TendinaFiltri(ui.filtri, vm::cambiaFiltri)
        }
    }

    nuovoSpotIn?.let { p ->
        DialogoNome(
            titolo = "Nuovo spot",
            iniziale = "",
            onConferma = { vm.nuovoSpot(it, p.latitude, p.longitude); nuovoSpotIn = null },
            onAnnulla = { nuovoSpotIn = null },
        )
    }
    rinomina?.let { s ->
        DialogoNome(
            titolo = "Rinomina spot",
            iniziale = s.nome,
            onConferma = { vm.rinominaSpot(s.id, it); rinomina = null },
            onAnnulla = { rinomina = null },
        )
    }
    elimina?.let { s ->
        AlertDialog(
            onDismissRequest = { elimina = null },
            title = { Text("Eliminare lo spot?") },
            text = { Text("\"${s.nome}\" sparisce dalla mappa e dagli spot. Le catture fatte lì restano.") },
            confirmButton = { TextButton(onClick = { vm.eliminaSpot(s.id); elimina = null; scelto = null }) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { elimina = null }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun DialogoNome(titolo: String, iniziale: String, onConferma: (String) -> Unit, onAnnulla: () -> Unit) {
    var testo by remember { mutableStateOf(iniziale) }
    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text(titolo) },
        text = {
            OutlinedTextField(value = testo, onValueChange = { testo = it.take(80) }, singleLine = true, label = { Text("Nome dello spot") })
        },
        confirmButton = { TextButton(enabled = testo.isNotBlank(), onClick = { onConferma(testo) }) { Text("Salva") } },
        dismissButton = { TextButton(onClick = onAnnulla) { Text("Annulla") } },
    )
}

@Composable
private fun Puntino(colore: Color) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(colore))
}

@Composable
private fun TendinaFiltri(f: FiltriMappa, cambia: ((FiltriMappa) -> FiltriMappa) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Cosa mostrare", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(4.dp))
        RigaFiltro(ColoriMappa.CATTURA, "Pubbliche con catture", "Posizioni condivise dal gruppo, anche le tue", f.conCatture) { v -> cambia { it.copy(conCatture = v) } }
        RigaFiltro(ColoriMappa.VUOTA, "Pubbliche senza catture", "Uscite a vuoto condivise", f.senzaCatture) { v -> cambia { it.copy(senzaCatture = v) } }
        RigaFiltro(ColoriMappa.PRIVATA, "Mie private", "Le tue catture con la posizione non condivisa", f.private) { v -> cambia { it.copy(private = v) } }
        RigaFiltro(ColoriMappa.SPOT, "Spot", "I tuoi posti salvati", f.spot) { v -> cambia { it.copy(spot = v) } }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        RigaFiltro(null, "Solo le mie", "Delle posizioni pubbliche, solo le tue", f.soloMie) { v -> cambia { it.copy(soloMie = v) } }
        Spacer(Modifier.size(8.dp))
        SelettorePillola(
            voci = PeriodoMappa.entries.map { it.titolo },
            selezionata = f.periodo.ordinal,
            onSeleziona = { i -> cambia { it.copy(periodo = PeriodoMappa.entries[i]) } },
        )
        Spacer(Modifier.size(8.dp))
        Text(
            "Tieni premuto sulla mappa per salvare uno spot. Le catture entro 50 m da uno spot finiscono nel suo segnaposto.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RigaFiltro(colore: Color?, titolo: String, descrizione: String, attivo: Boolean, onCambia: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onCambia(!attivo) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (colore != null) Puntino(colore) else Spacer(Modifier.size(12.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titolo, style = MaterialTheme.typography.bodyLarge)
            Text(descrizione, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = attivo, onCheckedChange = onCambia)
    }
}

/** La scheda in basso di un posto: il nome (o quante catture), l'elenco da aprire e le azioni sullo spot. */
@Composable
private fun SchedaLuogo(
    luogo: Luogo,
    onChiudi: () -> Unit,
    onApri: (PuntoMappa) -> Unit,
    onRinomina: (SpotMappa) -> Unit,
    onElimina: (SpotMappa) -> Unit,
    onSalvaSpot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = LocalVetro.current.fondo, contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Puntino(ColoriMappa.di(if (luogo.spot != null) null else luogo.tipo))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        luogo.spot?.nome ?: if (luogo.punti.size == 1) luogo.punti.first().titolo else "${luogo.punti.size} uscite qui",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val pesci = luogo.punti.sumOf { it.numero }
                    Text(
                        when {
                            luogo.punti.isEmpty() -> "Spot · nessuna cattura qui"
                            else -> listOfNotNull(
                                if (luogo.spot != null) "Spot" else null,
                                if (luogo.punti.size == 1) "1 uscita" else "${luogo.punti.size} uscite",
                                Formati.pesci(pesci),
                            ).joinToString(" · ")
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onChiudi) { Icon(Icons.Outlined.Close, contentDescription = "Chiudi") }
            }
            if (luogo.punti.isNotEmpty()) {
                LazyColumn(Modifier.heightIn(max = 200.dp).padding(end = 10.dp)) {
                    items(luogo.punti, key = { it.id }) { p ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onApri(p) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Puntino(ColoriMappa.di(p.tipo))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (p.numero > 1) "${p.numero} × ${p.titolo}" else p.titolo,
                                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${p.persona} · ${Formati.giornoBreve(p.dataOra)}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val s = luogo.spot
                if (s != null) {
                    TextButton(onClick = { onRinomina(s) }) { Text("Rinomina") }
                    TextButton(onClick = { onElimina(s) }) { Text("Elimina spot") }
                } else {
                    TextButton(onClick = onSalvaSpot) { Text("Salva come spot") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ segnaposto

/** Inquadra tutti i posti (quando il GPS non c'è). */
private fun inquadra(mappa: MapView, luoghi: List<Luogo>) {
    if (luoghi.size == 1) {
        mappa.controller.setZoom(14.0)
        mappa.controller.setCenter(GeoPoint(luoghi[0].lat, luoghi[0].lon))
        return
    }
    val box = BoundingBox.fromGeoPoints(luoghi.map { GeoPoint(it.lat, it.lon) })
    mappa.zoomToBoundingBox(box.increaseByScale(1.3f), false)
}

/**
 * Disegna i posti. A zoom basso i posti vicini sullo schermo (meno di 48 dp) diventano un cerchio
 * con il numero delle uscite: toccandolo la mappa si avvicina.
 */
private fun disegna(mappa: MapView, contesto: Context, luoghi: List<Luogo>, icone: MutableMap<String, Drawable>, onLuogo: (Luogo) -> Unit) {
    if (mappa.width == 0) return
    mappa.overlays.removeAll { it is Marker && it.id?.startsWith("luogo") == true }
    val soglia = 48 * contesto.resources.displayMetrics.density
    val proiezione = mappa.projection
    val gruppi = mutableListOf<Pair<Point, MutableList<Luogo>>>()
    for (l in luoghi) {
        val pt = proiezione.toPixels(GeoPoint(l.lat, l.lon), null)
        val g = gruppi.firstOrNull { (c, _) -> (c.x - pt.x) * (c.x - pt.x) + (c.y - pt.y) * (c.y - pt.y) < soglia * soglia }
        if (g != null) g.second += l else gruppi += pt to mutableListOf(l)
    }
    for ((_, g) in gruppi) {
        val marker = Marker(mappa).apply { setInfoWindow(null); id = "luogo" }
        if (g.size == 1) {
            val l = g.first()
            val n = l.punti.size
            marker.position = GeoPoint(l.lat, l.lon)
            if (l.spot != null) {
                marker.icon = icone.getOrPut("spot-$n") { iconaSpot(contesto, n) }
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            } else {
                val colore = ColoriMappa.di(l.tipo).toArgb()
                marker.icon = icone.getOrPut("p-$colore-$n") { iconaCerchio(contesto, colore, if (n > 1) "$n" else null, 26f) }
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            marker.setOnMarkerClickListener { _, _ -> onLuogo(l); true }
        } else {
            val tutti = g.flatMap { it.punti }
            val tipo = tutti.minOfOrNull { it.tipo.ordinal }?.let { TipoPunto.entries[it] }
            val colore = ColoriMappa.di(tipo).toArgb()
            val testo = "${tutti.size.coerceAtLeast(g.size)}"
            marker.position = GeoPoint(g.map { it.lat }.average(), g.map { it.lon }.average())
            marker.icon = icone.getOrPut("g-$colore-$testo") { iconaCerchio(contesto, colore, testo, 36f) }
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            marker.setOnMarkerClickListener { _, _ ->
                val box = BoundingBox.fromGeoPoints(g.map { GeoPoint(it.lat, it.lon) })
                if (box.latitudeSpan < 1e-5 && box.longitudeSpanWithDateLine < 1e-5) onLuogo(g.first())
                else mappa.zoomToBoundingBox(box.increaseByScale(1.6f), true)
                true
            }
        }
        mappa.overlays += marker
    }
    mappa.invalidate()
}

private fun iconaCerchio(contesto: Context, colore: Int, testo: String?, latoDp: Float): Drawable {
    val d = contesto.resources.displayMetrics.density
    val lato = (latoDp * d).toInt()
    val bmp = Bitmap.createBitmap(lato, lato, Bitmap.Config.ARGB_8888)
    val tela = Canvas(bmp)
    val r = lato / 2f
    tela.drawCircle(r, r + d, r - 2 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40000000 })
    tela.drawCircle(r, r, r - 2 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colore })
    tela.drawCircle(r, r, r - 2 * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2 * d
    })
    if (testo != null) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER
            textSize = (if (testo.length > 2) 11 else 13) * d * (latoDp / 30f).coerceAtMost(1.2f)
            isFakeBoldText = true
        }
        tela.drawText(testo, r, r - (p.descent() + p.ascent()) / 2, p)
    } else {
        tela.drawCircle(r, r, 3.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    }
    return BitmapDrawable(contesto.resources, bmp)
}

/** Segnaposto arancio dello spot, con il numero delle uscite fatte lì in un pallino. */
private fun iconaSpot(contesto: Context, n: Int): Drawable {
    val base = iconaSegnaposto(contesto, ColoriMappa.SPOT.toArgb(), 40f) as BitmapDrawable
    if (n == 0) return base
    val bmp = base.bitmap.copy(Bitmap.Config.ARGB_8888, true)
    val tela = Canvas(bmp)
    val d = contesto.resources.displayMetrics.density
    val r = 8.5f * d
    val cx = bmp.width - r
    val cy = r
    tela.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColoriMappa.CATTURA.toArgb() })
    tela.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.5f * d
    })
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 10 * d; isFakeBoldText = true
    }
    tela.drawText(if (n > 99) "99+" else "$n", cx, cy - (p.descent() + p.ascent()) / 2, p)
    return BitmapDrawable(contesto.resources, bmp)
}
