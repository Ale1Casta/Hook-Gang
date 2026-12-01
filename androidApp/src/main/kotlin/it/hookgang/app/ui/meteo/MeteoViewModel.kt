package it.hookgang.app.ui.meteo

import it.hookgang.shared.diario.eliminaOvunque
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
import it.hookgang.shared.indice.IndiceAttivita
import it.hookgang.shared.indice.PesiIndice
import it.hookgang.shared.indice.VoceIndice
import it.hookgang.shared.meteo.MeteoRepository
import it.hookgang.shared.meteo.PrevisioneMeteo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Problema { SENZA_PERMESSO, SENZA_POSIZIONE }

/** Il posto di cui si guarda il meteo. */
sealed interface LuogoScelto {
    val nome: String

    data object Attuale : LuogoScelto {
        override val nome = "Posizione attuale"
    }

    data class DiSpot(val spot: Spot) : LuogoScelto {
        override val nome get() = spot.nome
    }

    /** Un punto scelto sulla mappa o con la ricerca, non salvato. */
    data class Punto(override val nome: String, val lat: Double, val lon: Double) : LuogoScelto
}

data class MeteoUi(
    val spot: List<Spot> = emptyList(),
    val luogo: LuogoScelto = LuogoScelto.Attuale,
    val lat: Double? = null,
    val lon: Double? = null,
    val caricamento: Boolean = true,
    val previsione: PrevisioneMeteo? = null,
    val indice: List<VoceIndice> = emptyList(),
    val vecchia: Boolean = false,
    val errore: String? = null,
    val problema: Problema? = null,
)

class MeteoViewModel(
    private val meteo: MeteoRepository,
    private val spotDao: SpotDao,
    private val gps: PosizioneTelefono,
    private val pesi: StateFlow<PesiIndice>,
    /** Ricorda il luogo scelto tra un'apertura e l'altra. */
    private val preferenze: SharedPreferences,
) : ViewModel() {

    private val _ui = MutableStateFlow(MeteoUi())
    val ui: StateFlow<MeteoUi> = _ui.asStateFlow()
    private var lavoro: Job? = null

    init {
        viewModelScope.launch {
            _ui.update { it.copy(luogo = luogoSalvato()) }
            carica()
            spotDao.tutti().collect { lista -> _ui.update { it.copy(spot = lista) } }
        }
        viewModelScope.launch {
            // Se arrivano pesi nuovi da GitHub, l'indice si ricalcola.
            pesi.collect { ricalcolaIndice() }
        }
    }

    private suspend fun luogoSalvato(): LuogoScelto = when (preferenze.getString(CHIAVE_TIPO, null)) {
        "spot" -> spotDao.leggi(preferenze.getLong(CHIAVE_SPOT, 0L))?.let { LuogoScelto.DiSpot(it) } ?: LuogoScelto.Attuale
        "punto" -> LuogoScelto.Punto(
            preferenze.getString(CHIAVE_NOME, null) ?: "Punto sulla mappa",
            preferenze.getFloat(CHIAVE_LAT, 0f).toDouble(),
            preferenze.getFloat(CHIAVE_LON, 0f).toDouble(),
        )
        // La versione 0.4 salvava solo l'id dello spot.
        null -> preferenze.getLong(CHIAVE_SPOT, 0L).takeIf { it != 0L }
            ?.let { spotDao.leggi(it) }?.let { LuogoScelto.DiSpot(it) } ?: LuogoScelto.Attuale
        else -> LuogoScelto.Attuale
    }

    private fun ricorda(luogo: LuogoScelto) {
        preferenze.edit().apply {
            when (luogo) {
                LuogoScelto.Attuale -> putString(CHIAVE_TIPO, "attuale")
                is LuogoScelto.DiSpot -> putString(CHIAVE_TIPO, "spot").putLong(CHIAVE_SPOT, luogo.spot.id)
                is LuogoScelto.Punto -> putString(CHIAVE_TIPO, "punto").putString(CHIAVE_NOME, luogo.nome)
                    .putFloat(CHIAVE_LAT, luogo.lat.toFloat()).putFloat(CHIAVE_LON, luogo.lon.toFloat())
            }
        }.apply()
    }

    fun scegli(luogo: LuogoScelto) {
        ricorda(luogo)
        _ui.update { it.copy(luogo = luogo, previsione = null, indice = emptyList()) }
        carica()
    }

    fun scegli(spot: Spot?) = scegli(spot?.let { LuogoScelto.DiSpot(it) } ?: LuogoScelto.Attuale)

    fun aggiorna() = carica(forza = true)

    /** Il permesso arriva quando si chiede il meteo della posizione attuale. */
    fun permessoConcesso() = scegli(LuogoScelto.Attuale)

    fun haPermessoPosizione() = gps.haPermesso()

    fun carica(forza: Boolean = false) {
        lavoro?.cancel()
        _ui.update { it.copy(caricamento = true, errore = null, problema = null) }
        lavoro = viewModelScope.launch {
            val (lat, lon) = when (val l = _ui.value.luogo) {
                is LuogoScelto.DiSpot -> l.spot.lat to l.spot.lon
                is LuogoScelto.Punto -> l.lat to l.lon
                LuogoScelto.Attuale -> {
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
            }
            val esito = meteo.previsione(lat, lon, forza)
            val indice = esito.previsione?.let { calcolaIndice(it) }.orEmpty()
            _ui.update {
                it.copy(
                    lat = lat,
                    lon = lon,
                    caricamento = false,
                    previsione = esito.previsione,
                    indice = indice,
                    vecchia = esito.vecchia,
                    errore = esito.errore,
                )
            }
        }
    }

    private suspend fun calcolaIndice(p: PrevisioneMeteo) =
        withContext(Dispatchers.Default) { IndiceAttivita.calcola(p, pesi.value) }

    private suspend fun ricalcolaIndice() {
        val p = _ui.value.previsione ?: return
        val indice = calcolaIndice(p)
        _ui.update { if (it.previsione == p) it.copy(indice = indice) else it }
    }

    /** Salva un punto come nuovo spot e lo sceglie. Senza coordinate usa quelle mostrate. */
    fun salvaSpot(nome: String, lat: Double? = null, lon: Double? = null) {
        val la = lat ?: _ui.value.lat ?: return
        val lo = lon ?: _ui.value.lon ?: return
        if (nome.isBlank()) return
        viewModelScope.launch {
            val id = spotDao.inserisci(Spot(nome = nome.trim(), lat = la, lon = lo, creato = System.currentTimeMillis()))
            spotDao.leggi(id)?.let { scegli(LuogoScelto.DiSpot(it)) }
        }
    }

    fun eliminaSpot(spot: Spot) {
        viewModelScope.launch {
            spotDao.eliminaOvunque(spot)
            val l = _ui.value.luogo
            if (l is LuogoScelto.DiSpot && l.spot.id == spot.id) scegli(LuogoScelto.Attuale)
        }
    }

    companion object {
        private const val CHIAVE_TIPO = "luogo_tipo"
        private const val CHIAVE_SPOT = "spot_scelto"
        private const val CHIAVE_NOME = "punto_nome"
        private const val CHIAVE_LAT = "punto_lat"
        private const val CHIAVE_LON = "punto_lon"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                MeteoViewModel(
                    app.meteo, app.spot, app.posizione, app.pesi.pesi,
                    app.getSharedPreferences("meteo", Context.MODE_PRIVATE),
                )
            }
        }
    }
}
