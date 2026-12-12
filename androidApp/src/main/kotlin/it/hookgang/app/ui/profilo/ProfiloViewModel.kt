package it.hookgang.app.ui.profilo

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.app.dati.FotoCatture
import it.hookgang.app.ui.Formati
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.diario.Cattura
import it.hookgang.shared.diario.DiarioRepository
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.ErroreServer
import it.hookgang.shared.gruppo.GruppoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** Una cattura nel profilo: dal diario (la propria) o dal server del gruppo (di un compagno). */
data class VoceProfilo(
    val specieId: String?,
    val specieLibera: String?,
    val numero: Int,
    val rilasciati: Int,
    val lunghezzaCm: Double?,
    val pesoKg: Double? = null,
    val dataOra: Long,
    /** Si vede nel calendario: le proprie sempre, quelle degli altri solo se condivise. */
    val visibile: Boolean,
    val urlFoto: Any?,
    val locale: Cattura? = null,
    val remota: CatturaGruppo? = null,
) {
    val giorno: LocalDate get() = Formati.data(dataOra)
    val chiaveSpecie: String get() = specieId ?: specieLibera?.trim()?.lowercase() ?: "?"
    val senzaCatture: Boolean get() = numero == 0
}

data class Statistiche(
    val catture: Int = 0,
    val pesci: Int = 0,
    val rilasciati: Int = 0,
    val giorni: Int = 0,
    val specie: Int = 0,
    /** Il pesce più lungo: specie e centimetri. */
    val record: Pair<VoceProfilo, Double>? = null,
    /** La specie con più pesci presi, e quanti. */
    val preferita: Pair<VoceProfilo, Int>? = null,
) {
    companion object {
        fun di(voci: List<VoceProfilo>): Statistiche {
            if (voci.isEmpty()) return Statistiche()
            // Le uscite senza catture contano solo nei giorni di pesca.
            val catture = voci.filter { !it.senzaCatture }
            val record = catture.filter { (it.lunghezzaCm ?: 0.0) > 0 }.maxByOrNull { it.lunghezzaCm!! }
            val perSpecie = catture.groupBy { it.chiaveSpecie }
            val preferita = perSpecie.maxByOrNull { (_, l) -> l.sumOf { it.numero } }
            return Statistiche(
                catture = catture.size,
                pesci = voci.sumOf { it.numero },
                rilasciati = voci.sumOf { it.rilasciati },
                giorni = voci.map { it.giorno }.distinct().size,
                specie = perSpecie.size,
                record = record?.let { it to it.lunghezzaCm!! },
                preferita = preferita?.let { (_, l) -> l.first() to l.sumOf { it.numero } },
            )
        }
    }
}

data class ProfiloUi(
    val caricamento: Boolean = true,
    val errore: String? = null,
    val voci: List<VoceProfilo> = emptyList(),
    val statistiche: Statistiche = Statistiche(),
    val mese: YearMonth = YearMonth.now(Formati.zona()),
    val giornoScelto: LocalDate? = null,
    val avatarInCaricamento: Boolean = false,
) {
    /** Pesci per giorno del calendario (solo catture visibili); 0 nei giorni usciti senza catture. */
    val pesciPerGiorno: Map<LocalDate, Int> get() =
        voci.filter { it.visibile }.groupBy { it.giorno }.mapValues { (_, l) -> l.sumOf { it.numero } }

    val cattureDelGiorno: List<VoceProfilo> get() =
        giornoScelto?.let { g -> voci.filter { it.visibile && it.giorno == g } }.orEmpty()
}

class ProfiloViewModel(
    val profiloId: String,
    private val gruppo: GruppoRepository,
    private val diario: DiarioRepository,
    private val catalogo: CatalogoRepository,
    private val foto: FotoCatture,
    private val copia: it.hookgang.shared.gruppo.CopiaGruppo,
) : ViewModel() {

    /** Il proprio profilo si fa con tutto il diario del telefono; quello degli altri con i dati del gruppo. */
    val mio: Boolean = profiloId == gruppo.server.sessione.value?.utenteId

    private val _ui = MutableStateFlow(ProfiloUi())
    val ui = _ui.asStateFlow()

    private val _errore = MutableStateFlow<String?>(null)
    val errore = _errore.asStateFlow()

    init {
        viewModelScope.launch { catalogo.caricaLocale() }
        if (mio) {
            viewModelScope.launch {
                diario.catture().collect { lista -> imposta(lista.map(::daDiario)) }
            }
        } else {
            aggiorna()
        }
    }

    fun specie(id: String?): Specie? = id?.let(catalogo::specie)

    fun aggiorna() {
        if (mio) return
        viewModelScope.launch {
            _ui.update { it.copy(caricamento = true, errore = null) }
            try {
                // Dalla copia delle catture del gruppo: solo le novità dal server.
                imposta(copia.catture().filter { it.profiloId == profiloId }.map(::daGruppo))
            } catch (e: ErroreServer) {
                _ui.update { it.copy(caricamento = false, errore = e.message) }
            }
        }
    }

    private fun imposta(voci: List<VoceProfilo>) = _ui.update { u ->
        // All'apertura il calendario va al mese dell'ultima cattura visibile.
        val primaVolta = u.caricamento && u.voci.isEmpty()
        val ultima = voci.firstOrNull { it.visibile }?.giorno
        u.copy(
            caricamento = false,
            voci = voci,
            statistiche = Statistiche.di(voci),
            mese = if (primaVolta && ultima != null) YearMonth.from(ultima) else u.mese,
            giornoScelto = if (primaVolta) ultima else u.giornoScelto,
        )
    }

    fun mesePrecedente() = _ui.update { it.copy(mese = it.mese.minusMonths(1)) }
    fun meseSuccessivo() = _ui.update { it.copy(mese = it.mese.plusMonths(1)) }
    fun scegliGiorno(g: LocalDate) = _ui.update { it.copy(giornoScelto = if (it.giornoScelto == g) null else g) }

    fun cambiaAvatar(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(avatarInCaricamento = true) }
            try {
                val jpeg = foto.avatar(uri)
                if (jpeg == null) _errore.value = "Non riesco a leggere l'immagine"
                else gruppo.cambiaAvatar(jpeg, System.currentTimeMillis())
            } catch (e: ErroreServer) {
                _errore.value = e.message
            } finally {
                _ui.update { it.copy(avatarInCaricamento = false) }
            }
        }
    }

    fun cambiaNome(nome: String) {
        viewModelScope.launch {
            try {
                gruppo.salvaNome(nome)
            } catch (e: ErroreServer) {
                _errore.value = e.message
            } catch (e: IllegalArgumentException) {
                _errore.value = "Il nome non può essere vuoto"
            }
        }
    }

    fun chiudiErrore() { _errore.value = null }

    private fun daDiario(c: Cattura) = VoceProfilo(
        specieId = c.specieId,
        specieLibera = c.specieLibera,
        numero = c.numero,
        rilasciati = if (c.rilasciati) c.numero else 0,
        lunghezzaCm = c.lunghezzaCm,
        pesoKg = c.pesoKg,
        dataOra = c.dataOra,
        visibile = true,
        urlFoto = c.fotoPath?.let { java.io.File(it) },
        locale = c,
    )

    private fun daGruppo(c: CatturaGruppo) = VoceProfilo(
        specieId = c.specieId,
        specieLibera = c.specieLibera,
        numero = c.numero,
        rilasciati = c.rilasciati,
        lunghezzaCm = c.lunghezzaCm,
        pesoKg = c.pesoKg,
        dataOra = c.dataOra,
        visibile = c.condivisa,
        // La foto la chiede FotoCatturaGruppo quando si mostra.
        urlFoto = null,
        remota = c,
    )

    companion object {
        fun factory(profiloId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                ProfiloViewModel(profiloId, app.gruppo, app.diario, app.catalogo, app.foto, app.copiaGruppo)
            }
        }
    }
}
