package it.hookgang.app.ui.diario

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.hookgang.app.ui.meteo.MappaScelta
import it.hookgang.app.ui.meteo.Scelta
import org.osmdroid.util.GeoPoint

/** Mappa grande per dire dove si è pescato, quando non si è più lì (cattura registrata dopo). */
@Composable
fun PosizioneCatturaScreen(vm: FormCatturaViewModel, onIndietro: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val iniziale = remember {
        val b = ui.bozza
        if (b.lat != null && b.lon != null) {
            val spot = ui.spot.firstOrNull { it.lat == b.lat && it.lon == b.lon }
            Scelta(GeoPoint(b.lat!!, b.lon!!), spot?.nome ?: ui.nomePosizione, spot = spot, attuale = ui.origine == OriginePosizione.GPS)
        } else null
    }
    MappaScelta(
        iniziale = iniziale,
        spot = ui.spot,
        vicinoLat = ui.bozza.lat,
        vicinoLon = ui.bozza.lon,
        suggerimento = "Tocca la mappa dove hai pescato",
        testoConferma = "Usa questo punto",
        testoSalvaConferma = "Salva e usa",
        onSalvaSpot = { nome, q ->
            vm.salvaSpotEUsa(nome, q.punto.latitude, q.punto.longitude)
            onIndietro()
        },
        onConferma = { q ->
            when {
                q.spot != null -> vm.usaSpot(q.spot)
                q.attuale -> vm.rilevaPosizione()
                else -> vm.usaPunto(q.punto.latitude, q.punto.longitude, q.nome, daSpot = false)
            }
            onIndietro()
        },
        onIndietro = onIndietro,
    )
}
