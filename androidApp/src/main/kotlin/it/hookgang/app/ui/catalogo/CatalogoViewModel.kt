package it.hookgang.app.ui.catalogo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.catalogo.OrigineCatalogo
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.catalogo.StatoAggiornamento
import it.hookgang.shared.catalogo.cerca
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CatalogoUi(
    val ricerca: String = "",
    val risultati: List<Specie> = emptyList(),
    val totale: Int = 0,
    val versione: Int? = null,
    val origine: OrigineCatalogo = OrigineCatalogo.NESSUNA,
    val aggiornamento: StatoAggiornamento = StatoAggiornamento.MaiControllato,
    val caricato: Boolean = false,
)

class CatalogoViewModel(private val repo: CatalogoRepository) : ViewModel() {
    private val ricerca = MutableStateFlow("")

    val ui: StateFlow<CatalogoUi> = combine(repo.stato, ricerca) { stato, testo ->
        val tutte = stato.catalogo?.specie.orEmpty()
        CatalogoUi(
            ricerca = testo,
            risultati = tutte.cerca(testo),
            totale = tutte.size,
            versione = stato.catalogo?.versione,
            origine = stato.origine,
            aggiornamento = stato.aggiornamento,
            caricato = stato.catalogo != null || stato.origine != OrigineCatalogo.NESSUNA,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogoUi())

    init {
        viewModelScope.launch { repo.caricaLocale() }
    }

    fun cerca(testo: String) {
        ricerca.value = testo
    }

    fun aggiorna() {
        viewModelScope.launch { repo.aggiorna() }
    }

    fun specie(id: String): Specie? = repo.specie(id)

    fun urlFoto(specie: Specie): String? = repo.urlFoto(specie)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                CatalogoViewModel((this[APPLICATION_KEY] as HookGangApplication).catalogo)
            }
        }
    }
}
