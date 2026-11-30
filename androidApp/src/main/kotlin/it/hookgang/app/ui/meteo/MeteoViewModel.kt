package it.hookgang.app.ui.meteo

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.app.dati.PosizioneTelefono
import it.hookgang.shared.diario.Spot
import it.hookgang.shared.diario.SpotDao
import it.hookgang.shared.meteo.MeteoRepository
import it.hookgang.shared.meteo.PrevisioneMeteo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Problema { SENZA_PERMESSO, SENZA_POSIZIONE }

data class MeteoUi(
    val spot: List<Spot> = emptyList(),
    /** null = posizione attuale del telefono. */
    val spotScelto: Spot? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val caricamento: Boolean = true,
    val previsione: PrevisioneMeteo? = null,
    val vecchia: Boolean = false,
    val errore: String? = null,
    val problema: Problema? = null,
) {
    val nomeLuogo: String get() = spotScelto?.nome ?: "Posizione attuale"
}

class MeteoViewModel(
    private val meteo: MeteoRepository,
    private val spotDao: SpotDao,
    private val gps: PosizioneTelefono,
    /** Ricorda lo spot scelto tra un'apertura e l'altra. */
    private val preferenze: SharedPreferences,
) : ViewModel() {

    private val _ui = MutableStateFlow(MeteoUi())
    val ui: StateFlow<MeteoUi> = _ui.asStateFlow()
    private var lavoro: Job? = null

    init {
        viewModelScope.launch {
            val idScelto = preferenze.getLong(CHIAVE_SPOT, 0L)
            val iniziale = if (idScelto != 0L) spotDao.leggi(idScelto) else null
            _ui.update { it.copy(spotScelto = iniziale) }
            carica()
            spotDao.tutti().collect { lista -> _ui.update { it.copy(spot = lista) } }
        }
    }

    fun scegli(spot: Spot?) {
        preferenze.edit().putLong(CHIAVE_SPOT, spot?.id ?: 0L).apply()
        _ui.update { it.copy(spotScelto = spot, previsione = null) }
        carica()
    }

    fun aggiorna() = carica(forza = true)

    fun permessoConcesso() = carica()

    fun carica(forza: Boolean = false) {
        lavoro?.cancel()
        _ui.update { it.copy(caricamento = true, errore = null, problema = null) }
        lavoro = viewModelScope.launch {
            val scelto = _ui.value.spotScelto
            val (lat, lon) = if (scelto != null) {
                scelto.lat to scelto.lon
            } else {
                if (!gps.haPermesso()) {
                    _ui.update { it.copy(caricamento = false, problema = Problema.SENZA_PERMESSO) }
                    return@launch
                }
                val p = gps.approssimata()
                if (p == null) {
                    _ui.update { it.copy(caricamento = false, problema = Problema.SENZA_POSIZIONE) }
                    return@launch
                }
                p.lat to p.lon
            }
            val esito = meteo.previsione(lat, lon, forza)
            _ui.update {
                it.copy(
                    lat = lat,
                    lon = lon,
                    caricamento = false,
                    previsione = esito.previsione,
                    vecchia = esito.vecchia,
                    errore = esito.errore,
                )
            }
        }
    }

    /** Salva il punto mostrato come nuovo spot e lo sceglie. */
    fun salvaSpot(nome: String) {
        val u = _ui.value
        val lat = u.lat ?: return
        val lon = u.lon ?: return
        if (nome.isBlank()) return
        viewModelScope.launch {
            val id = spotDao.inserisci(Spot(nome = nome.trim(), lat = lat, lon = lon, creato = System.currentTimeMillis()))
            spotDao.leggi(id)?.let { nuovo ->
                preferenze.edit().putLong(CHIAVE_SPOT, id).apply()
                _ui.update { it.copy(spotScelto = nuovo) }
            }
        }
    }

    fun eliminaSpot(spot: Spot) {
        viewModelScope.launch {
            spotDao.elimina(spot)
            if (_ui.value.spotScelto?.id == spot.id) scegli(null)
        }
    }

    companion object {
        private const val CHIAVE_SPOT = "spot_scelto"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                MeteoViewModel(app.meteo, app.spot, app.posizione, app.getSharedPreferences("meteo", Context.MODE_PRIVATE))
            }
        }
    }
}
