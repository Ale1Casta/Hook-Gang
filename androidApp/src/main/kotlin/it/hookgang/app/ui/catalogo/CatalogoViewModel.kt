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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import it.hookgang.shared.diario.DiarioRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Filtri rapidi dell'elenco: si combinano tra loro. */
enum class Filtro(val titolo: String) {
    Stagione("In stagione"), Presa("Già presa"), MaiPresa("Mai presa"), Minima("Con misura minima"),
}

data class Filtri(val attivi: Set<Filtro> = emptySet(), val tecnica: String? = null) {
    val vuoti: Boolean get() = attivi.isEmpty() && tecnica == null
}

data class CatalogoUi(
    val ricerca: String = "",
    val filtri: Filtri = Filtri(),
    /** Le tecniche del catalogo, dalla più usata. */
    val tecniche: List<String> = emptyList(),
    /** Specie trovate con la ricerca, prima dei filtri (per distinguere "nessun risultato" da "filtri troppo stretti"). */
    val cercate: Int = 0,
    val risultati: List<Specie> = emptyList(),
    val totale: Int = 0,
    val versione: Int? = null,
    val origine: OrigineCatalogo = OrigineCatalogo.NESSUNA,
    val aggiornamento: StatoAggiornamento = StatoAggiornamento.MaiControllato,
    val caricato: Boolean = false,
)

class CatalogoViewModel(private val repo: CatalogoRepository, diario: DiarioRepository) : ViewModel() {
    private val ricerca = MutableStateFlow("")
    private val filtri = MutableStateFlow(Filtri())

    /** Le specie che ho nel diario con almeno un pesce. */
    private val prese = diario.catture().map { l -> l.filter { it.numero > 0 }.mapNotNull { it.specieId }.toSet() }

    val ui: StateFlow<CatalogoUi> = combine(repo.stato, ricerca, filtri, prese) { stato, testo, f, mie ->
        val tutte = stato.catalogo?.specie.orEmpty()
        val cercate = tutte.cerca(testo)
        val mese = LocalDate.now().monthValue
        CatalogoUi(
            ricerca = testo,
            filtri = f,
            tecniche = tutte.flatMap { it.tecniche }.groupingBy { it }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key },
            cercate = cercate.size,
            risultati = cercate.filter { s ->
                (Filtro.Stagione !in f.attivi || mese in s.mesiMigliori) &&
                    (Filtro.Minima !in f.attivi || s.misuraMinimaCm != null || s.protetta) &&
                    (Filtro.Presa !in f.attivi || s.id in mie) &&
                    (Filtro.MaiPresa !in f.attivi || s.id !in mie) &&
                    // "Bolentino" comprende anche "Bolentino leggero".
                    (f.tecnica == null || s.tecniche.any { it == f.tecnica || it.startsWith(f.tecnica + " ") })
            },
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

    fun tocca(x: Filtro) = filtri.update { f ->
        val opposto = when (x) { Filtro.Presa -> Filtro.MaiPresa; Filtro.MaiPresa -> Filtro.Presa; else -> null }
        f.copy(attivi = if (x in f.attivi) f.attivi - x else f.attivi - setOfNotNull(opposto) + x)
    }

    fun tecnica(t: String?) = filtri.update { it.copy(tecnica = t) }

    fun togliFiltri() { filtri.value = Filtri() }

    /** Tutte le specie del catalogo (per riconoscere quelle citate in "Da non confondere con"). */
    fun tutte(): List<Specie> = repo.stato.value.catalogo?.specie.orEmpty()

    fun aggiorna() {
        viewModelScope.launch { repo.aggiorna() }
    }

    fun specie(id: String): Specie? = repo.specie(id)

    fun urlFoto(specie: Specie): String? = repo.urlFoto(specie)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                CatalogoViewModel(app.catalogo, app.diario)
            }
        }
    }
}
