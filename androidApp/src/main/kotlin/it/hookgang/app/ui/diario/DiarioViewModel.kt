package it.hookgang.app.ui.diario

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import it.hookgang.shared.diario.EsportaCsv
import android.net.Uri
import android.content.ContentResolver
import androidx.lifecycle.ViewModel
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
import it.hookgang.shared.diario.RiepilogoSpecie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** Cattura con il nome della specie già risolto dal catalogo. */
data class VoceCattura(val cattura: Cattura, val specie: Specie?, val urlFotoSpecie: String? = null) {
    val nome: String get() = when {
        cattura.senzaCatture -> "Uscita senza catture"
        else -> specie?.nome ?: cattura.specieLibera ?: "Specie sconosciuta"
    }
    val daSchedare: Boolean get() = specie == null && !cattura.senzaCatture
}

data class VoceRiepilogo(val riepilogo: RiepilogoSpecie, val specie: Specie?) {
    val nome: String get() = specie?.nome ?: riepilogo.specieLibera ?: riepilogo.specieId ?: "?"
}

data class DiarioUi(
    val caricato: Boolean = false,
    val catture: List<VoceCattura> = emptyList(),
    val riepilogo: List<VoceRiepilogo> = emptyList(),
    val diarioDocumentoImportato: Boolean = true,
) {
    val totalePesci: Int get() = catture.sumOf { it.cattura.numero }
    /** Catture vere, senza le uscite a vuoto. */
    val numeroCatture: Int get() = catture.count { !it.cattura.senzaCatture }
}

class DiarioViewModel(
    private val diario: DiarioRepository,
    private val catalogo: CatalogoRepository,
    private val foto: FotoCatture,
    /** Scope dell'app: l'eliminazione deve finire anche se la schermata si chiude subito. */
    private val scopeApp: CoroutineScope,
) : ViewModel() {

    private val importato = MutableStateFlow(true)

    private val specieById: Flow<Map<String, Specie>> =
        catalogo.stato.map { s -> s.catalogo?.specie.orEmpty().associateBy { it.id } }

    val ui: StateFlow<DiarioUi> = combine(
        diario.catture(), diario.riepilogoPerSpecie(), specieById, importato,
    ) { catture, riepilogo, specie, imp ->
        DiarioUi(
            caricato = true,
            catture = catture.map { voce(it, specie) },
            riepilogo = riepilogo.map { VoceRiepilogo(it, it.specieId?.let(specie::get)) },
            diarioDocumentoImportato = imp,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiarioUi())

    init {
        viewModelScope.launch {
            catalogo.caricaLocale()
            importato.value = diario.diarioDocumentoImportato()
        }
    }

    fun cattureDiSpecie(specieId: String): Flow<List<Cattura>> = diario.cattureDiSpecie(specieId)

    fun cattura(id: Long): Flow<VoceCattura?> =
        combine(diario.cattura(id), specieById) { c, specie ->
            c?.let { voce(it, specie) }
        }

    private fun voce(c: Cattura, specie: Map<String, Specie>): VoceCattura {
        val s = c.specieId?.let(specie::get)
        return VoceCattura(c, s, s?.let(catalogo::urlFoto))
    }

    fun elimina(cattura: Cattura) {
        scopeApp.launch {
            diario.elimina(cattura)
            foto.elimina(cattura.fotoPath)
        }
    }

    /**
     * Scrive tutto il diario in CSV nel file scelto (Download, Drive…).
     * Restituisce quante catture ha scritto, o null se il file non si è potuto scrivere.
     */
    suspend fun esportaCsv(uri: Uri, resolver: ContentResolver): Int? = withContext(Dispatchers.IO) {
        catalogo.caricaLocale()
        val catture = diario.catture().first()
        val testo = EsportaCsv.crea(catture, catalogo::specie, Formati::giornoNumerico, Formati::ora)
        runCatching {
            resolver.openOutputStream(uri, "wt")?.use { it.write((EsportaCsv.BOM + testo).toByteArray(Charsets.UTF_8)) }
                ?: return@withContext null
            catture.size
        }.getOrNull()
    }

    /** Importa le 4 catture del 24/11/2026 dal documento "Diario di pesca" (ora sconosciuta: 12:00). */
    fun importaDiarioDocumento() {
        viewModelScope.launch {
            val data = LocalDate.of(2026, 11, 24).atTime(LocalTime.NOON)
                .atZone(Formati.zona()).toInstant().toEpochMilli()
            diario.importaDiarioDocumento(data)
            importato.value = true
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                DiarioViewModel(app.diario, app.catalogo, app.foto, app.scopeApp)
            }
        }
    }
}
