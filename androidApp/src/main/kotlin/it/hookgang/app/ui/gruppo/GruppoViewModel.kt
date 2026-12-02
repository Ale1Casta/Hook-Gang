package it.hookgang.app.ui.gruppo

import kotlinx.coroutines.flow.drop
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.diario.Peso
import it.hookgang.app.ui.Formati
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.ErroreServer
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.Periodo
import it.hookgang.shared.gruppo.PostoClassifica
import it.hookgang.shared.gruppo.StatoGruppo
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Accesso: prima l'email, poi il codice arrivato per email. */
data class AccessoUi(
    val email: String = "",
    val codiceInviato: Boolean = false,
    val codice: String = "",
)

data class ClassificaUi(
    val periodo: Periodo = Periodo.Mese,
    val posti: Map<Periodo, List<PostoClassifica>> = emptyMap(),
    val bacheca: List<CatturaGruppo> = emptyList(),
    /** Catture di un pesce solo con peso o misura, per il record del pesce più grande. */
    val pesate: List<CatturaGruppo> = emptyList(),
    val caricamento: Boolean = false,
    val caricata: Boolean = false,
    val errore: String? = null,
)

class GruppoViewModel(
    private val gruppo: GruppoRepository,
    private val catalogo: CatalogoRepository,
) : ViewModel() {

    val stato: StateFlow<StatoGruppo> = gruppo.stato
    val io: String? get() = gruppo.server.sessione.value?.utenteId

    private val _accesso = MutableStateFlow(AccessoUi())
    val accesso = _accesso.asStateFlow()

    private val _classifica = MutableStateFlow(ClassificaUi())
    val classifica = _classifica.asStateFlow()

    /** Operazione in corso (bottone con la rotellina) e ultimo errore da mostrare. */
    private val _occupato = MutableStateFlow(false)
    val occupato = _occupato.asStateFlow()
    private val _errore = MutableStateFlow<String?>(null)
    val errore = _errore.asStateFlow()

    private var caricamento: Job? = null

    init {
        viewModelScope.launch { catalogo.caricaLocale() }
        viewModelScope.launch {
            if (gruppo.stato.value !is StatoGruppo.Ospite) gruppo.aggiorna()
        }
        // Entrati in un gruppo: si carica la classifica.
        viewModelScope.launch {
            gruppo.stato.map { (it as? StatoGruppo.NelGruppo)?.gruppo?.id }.distinctUntilChanged().collect { id ->
                if (id != null) aggiornaClassifica() else _classifica.value = ClassificaUi()
            }
        }
        // Una cattura salvata, modificata o cancellata è arrivata al server: classifica e bacheca si ricaricano.
        viewModelScope.launch {
            gruppo.invii.drop(1).collect {
                if (gruppo.stato.value is StatoGruppo.NelGruppo) aggiornaClassifica()
            }
        }
    }

    fun specie(id: String?): Specie? = id?.let(catalogo::specie)

    fun cambiaEmail(v: String) = _accesso.update { it.copy(email = v.trim()) }
    fun cambiaCodice(v: String) = _accesso.update { it.copy(codice = v.filter(Char::isDigit).take(10)) }
    fun tornaAllEmail() = _accesso.update { it.copy(codiceInviato = false, codice = "") }
    fun chiudiErrore() { _errore.value = null }

    fun inviaCodice() = esegui {
        gruppo.inviaCodice(_accesso.value.email)
        _accesso.update { it.copy(codiceInviato = true, codice = "") }
    }

    fun entra() = esegui {
        val a = _accesso.value
        gruppo.entra(a.email, a.codice)
        _accesso.value = AccessoUi(email = a.email)
    }

    fun salvaNome(nome: String) = esegui { gruppo.salvaNome(nome) }

    fun creaGruppo(nome: String) = esegui { gruppo.creaGruppo(nome) }

    fun entraNelGruppo(codice: String) = esegui { gruppo.entraNelGruppo(codice) }

    fun riprova() = esegui { gruppo.aggiorna() }

    fun esci() = esegui { gruppo.esci() }

    /** Il pesce più grande del periodo (peso vero o stimato dalla misura). */
    fun record(ui: ClassificaUi): Peso.Record? {
        val zona = Formati.zona()
        val oggi = java.time.LocalDate.now(zona)
        val inizio = when (ui.periodo) {
            Periodo.Mese -> oggi.withDayOfMonth(1)
            Periodo.Anno -> oggi.withDayOfYear(1)
            Periodo.Sempre -> null
        }?.atStartOfDay(zona)?.toInstant()?.toEpochMilli()
        return Peso.piuGrande(ui.pesate, catalogo::specie, inizio)
    }

    fun scegliPeriodo(p: Periodo) = _classifica.update { it.copy(periodo = p) }

    /** Rilegge classifica (tutti e tre i periodi) e bacheca; prima manda le catture in attesa. */
    fun aggiornaClassifica() {
        caricamento?.cancel()
        caricamento = viewModelScope.launch {
            _classifica.update { it.copy(caricamento = true, errore = null) }
            try {
                runCatching { gruppo.sincronizza() }
                val posti = Periodo.entries.map { p -> p to async { gruppo.classifica(p) } }
                val bacheca = async { gruppo.bacheca() }
                val pesate = async { runCatching { gruppo.catturePesate() }.getOrDefault(emptyList()) }
                _classifica.update {
                    it.copy(
                        posti = posti.associate { (p, d) -> p to d.await() },
                        bacheca = bacheca.await(),
                        pesate = pesate.await(),
                        caricamento = false,
                        caricata = true,
                    )
                }
            } catch (e: ErroreServer) {
                _classifica.update { it.copy(caricamento = false, errore = e.message) }
            }
        }
    }

    private fun esegui(azione: suspend () -> Unit) {
        if (_occupato.value) return
        viewModelScope.launch {
            _occupato.value = true
            _errore.value = null
            try {
                azione()
            } catch (e: ErroreServer) {
                _errore.value = e.message
            } catch (e: IllegalArgumentException) {
                _errore.value = "Controlla i dati inseriti"
            } finally {
                _occupato.value = false
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                GruppoViewModel(app.gruppo, app.catalogo)
            }
        }
    }
}
