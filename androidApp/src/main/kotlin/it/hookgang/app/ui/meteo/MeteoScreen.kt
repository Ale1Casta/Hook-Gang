package it.hookgang.app.ui.meteo

import it.hookgang.app.ui.tema.spazioBarra
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.hookgang.shared.indice.IndiceAttivita
import it.hookgang.shared.indice.VoceIndice
import it.hookgang.shared.meteo.OraMeteo
import java.time.LocalDate

/** Un giorno della previsione con le sue ore e il suo indice. */
internal class Giorno(val data: LocalDate, val ore: List<OraMeteo>, val indice: List<VoceIndice>) {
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
