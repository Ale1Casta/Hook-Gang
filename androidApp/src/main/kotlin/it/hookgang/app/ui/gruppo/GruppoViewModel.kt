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
import it.hookgang.shared.gruppo.CopiaGruppo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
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

enum class Sezione(val titolo: String) { Classifica("Classifica"), Catture("Catture"), Numeri("Numeri") }

data class ClassificaUi(
    val sezione: Sezione = Sezione.Classifica,
    val selezione: Selezione = Selezione.attuale(Periodo.Mese),
    /** Tutti i membri del gruppo (con nome e foto); i conti di ogni periodo si fanno dalle catture. */
    val membri: List<PostoClassifica> = emptyList(),
    /** Tutte le catture del gruppo, anche le uscite senza pesci. */
    val catture: List<CatturaGruppo> = emptyList(),
    val caricamento: Boolean = false,
    val caricata: Boolean = false,
    val errore: String? = null,
)

class GruppoViewModel(
    private val gruppo: GruppoRepository,
    private val catalogo: CatalogoRepository,
    val commenti: it.hookgang.app.dati.StatoCommenti,
    private val copia: CopiaGruppo,
    private val sincronizzazione: it.hookgang.shared.gruppo.SincronizzazioneDiario,
    private val classificaServer: it.hookgang.shared.gruppo.ClassificaRepository,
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

    /** Le catture nuove degli altri, non ancora viste: il pallino blu. */
    val nuove: StateFlow<Set<String>> = copia.stato.map { it?.nuove.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Mostrate in Catture o aperte: non sono più nuove. */
    fun segnaViste(ids: Collection<String>) {
        viewModelScope.launch { copia.segnaViste(ids) }
    }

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
        // La copia delle catture sul telefono: si mostra subito e si aggiorna quando arrivano le novità.
        viewModelScope.launch {
            copia.stato.collect { c ->
                val id = (gruppo.stato.value as? StatoGruppo.NelGruppo)?.gruppo?.id
                if (c != null && c.gruppo == id) _classifica.update { it.copy(catture = c.catture) }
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

    /** Il pesce più grande del periodo (peso vero o stimato dalla misura), di tutti o di una persona. */
    fun record(ui: ClassificaUi, s: Selezione = ui.selezione, profilo: String? = null): Peso.Record? =
        Peso.piuGrande(ui.catture.filter { s.contiene(it) && (profilo == null || it.profiloId == profilo) }, catalogo::specie, null)

    fun nomeSpecie(c: CatturaGruppo): String = specie(c.specieId)?.nome ?: c.specieLibera ?: "Specie da schedare"

    fun cattura(id: String): CatturaGruppo? = _classifica.value.catture.firstOrNull { it.id == id }

    fun scegliSezione(s: Sezione) = _classifica.update { it.copy(sezione = s) }
    fun scegliPeriodo(p: Periodo) = _classifica.update { it.copy(selezione = Selezione.attuale(p)) }
    fun sposta(passo: Int) = _classifica.update { it.copy(selezione = it.selezione.sposta(passo)) }
    /** Dalla riga "Novità su una cattura di…": il periodo di quella cattura, nella sezione Catture. */
    fun vaiAlPeriodo(s: Selezione) = _classifica.update { it.copy(selezione = s, sezione = Sezione.Catture) }

    /** Rilegge i membri e chiede le novità di catture, reazioni e commenti; prima manda le catture in attesa. */
    fun aggiornaClassifica() {
        caricamento?.cancel()
        caricamento = viewModelScope.launch {
            _classifica.update { it.copy(caricamento = true, errore = null) }
            try {
                runCatching { sincronizzazione.sincronizza() }
                val membri = async { classificaServer.classifica(Periodo.Sempre) }
                val catture = async { copia.sincronizza() }
                launch { commenti.aggiorna() }
                val m = membri.await()
                val c = catture.await()
                _classifica.update {
                    it.copy(membri = m, catture = c?.catture ?: it.catture, caricamento = false, caricata = true)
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
                GruppoViewModel(app.gruppo, app.catalogo, app.commenti, app.copiaGruppo, app.sincronizzazione, app.classifica)
            }
        }
    }
}
