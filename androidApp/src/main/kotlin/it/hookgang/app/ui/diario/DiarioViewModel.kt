package it.hookgang.app.ui.diario

import it.hookgang.shared.catalogo.SPECIE_SCONOSCIUTA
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
import it.hookgang.app.dati.Uscita
import it.hookgang.app.dati.UscitaInCorso
import it.hookgang.shared.diario.AnalisiDiario
import it.hookgang.shared.diario.BozzaCattura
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
        cattura.specieLibera == SPECIE_SCONOSCIUTA && specie == null -> SPECIE_SCONOSCIUTA
        else -> specie?.nome ?: cattura.specieLibera ?: "Specie sconosciuta"
    }
    val daSchedare: Boolean get() = specie == null && !cattura.senzaCatture
}

/** Una specie nella vista "Per specie": totali (con i filtri) e record personale (su tutto il diario). */
data class VoceSpecie(
    val chiave: String,
    val nome: String,
    val specie: Specie?,
    val pesci: Int,
    val uscite: Int,
    val ultima: Long,
    val record: AnalisiDiario.Record,
)

enum class Periodo(val titolo: String) { MESE("Questo mese"), TRE("Ultimi 3 mesi"), ANNO("Quest'anno") }

data class FiltriDiario(
    val periodo: Periodo? = null,
    /** Giorno scelto nel calendario (vince sul periodo). */
    val giorno: LocalDate? = null,
    val specie: Set<String> = emptySet(),
    val luoghi: Set<String> = emptySet(),
    val tecniche: Set<String> = emptySet(),
    val esche: Set<String> = emptySet(),
    val foto: Boolean = false,
) {
    val quanti: Int get() = (if (periodo != null || giorno != null) 1 else 0) + specie.size + luoghi.size + tecniche.size + esche.size + (if (foto) 1 else 0)
}

data class DiarioUi(
    val caricato: Boolean = false,
    /** Tutto il diario. */
    val tutte: List<VoceCattura> = emptyList(),
    /** Con ricerca e filtri. */
    val catture: List<VoceCattura> = emptyList(),
    /** Con i filtri tranne periodo e giorno: colorano il calendario. */
    val base: List<VoceCattura> = emptyList(),
    val ricerca: String = "",
    val filtri: FiltriDiario = FiltriDiario(),
    val uscita: Uscita? = null,
    val avviso: String? = null,
    /** Uscite chiuse e quella in corso, per il riquadro delle loro catture. */
    val uscite: List<Uscita> = emptyList(),
) {
    val filtrato: Boolean get() = filtri.quanti > 0 || ricerca.isNotBlank()

    val perSpecie: List<VoceSpecie> get() {
        val giornoDi = { ms: Long -> Formati.data(ms).toEpochDay() }
        val tutteCatture = tutte.map { it.cattura }
        return catture.filter { !it.cattura.senzaCatture }.groupBy { AnalisiDiario.chiaveSpecie(it.cattura) }.map { (k, l) ->
            VoceSpecie(
                chiave = k, nome = l.first().nome, specie = l.first().specie,
                pesci = l.sumOf { it.cattura.numero }, uscite = l.map { giornoDi(it.cattura.dataOra) }.distinct().size,
                ultima = l.maxOf { it.cattura.dataOra }, record = AnalisiDiario.record(tutteCatture, k),
            )
        }.sortedWith(compareByDescending<VoceSpecie> { it.pesci }.thenByDescending { it.ultima })
    }
}

/** Le voci più usate di un filtro, per prime. */
fun List<VoceCattura>.piuUsate(quante: Int = 10, valore: (VoceCattura) -> String?): List<String> =
    mapNotNull { valore(it)?.trim()?.takeIf(String::isNotEmpty) }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.take(quante).map { it.key }

private fun senzaDate(voci: List<VoceCattura>, f: FiltriDiario, ricerca: String): List<VoceCattura> {
    val t = ricerca.trim().lowercase()
    return voci.filter { v ->
        val c = v.cattura
        (f.specie.isEmpty() || (!c.senzaCatture && AnalisiDiario.chiaveSpecie(c) in f.specie)) &&
            (f.luoghi.isEmpty() || c.luogo?.trim() in f.luoghi) &&
            (f.tecniche.isEmpty() || c.tecnica?.trim() in f.tecniche) &&
            (f.esche.isEmpty() || c.esca?.trim() in f.esche) &&
            (!f.foto || c.fotoPath != null) &&
            (t.isEmpty() || listOf(v.nome, c.luogo, c.esca, c.tecnica, c.note).any { it?.lowercase()?.contains(t) == true })
    }
}

private fun conDate(voci: List<VoceCattura>, f: FiltriDiario): List<VoceCattura> {
    val oggi = LocalDate.now()
    val da: LocalDate? = f.giorno ?: when (f.periodo) {
        Periodo.MESE -> oggi.withDayOfMonth(1)
        Periodo.TRE -> oggi.withDayOfMonth(1).minusMonths(2)
        Periodo.ANNO -> oggi.withDayOfYear(1)
        null -> null
    }
    if (da == null) return voci
    return voci.filter {
        val g = Formati.data(it.cattura.dataOra)
        !g.isBefore(da) && (f.giorno == null || g == f.giorno)
    }
}

class DiarioViewModel(
    private val diario: DiarioRepository,
    private val catalogo: CatalogoRepository,
    private val foto: FotoCatture,
    /** Scope dell'app: l'eliminazione deve finire anche se la schermata si chiude subito. */
    private val scopeApp: CoroutineScope,
    private val uscite: UscitaInCorso,
    /** Dopo aver salvato un'uscita senza catture: scarica il meteo da allegare. */
    private val dopoSalvataggio: () -> Unit,
) : ViewModel() {

    private val specieById: Flow<Map<String, Specie>> =
        catalogo.stato.map { s -> s.catalogo?.specie.orEmpty().associateBy { it.id } }

    private val ricerca = MutableStateFlow("")
    private val filtri = MutableStateFlow(FiltriDiario())

    private val voci: Flow<List<VoceCattura>> = combine(diario.catture(), specieById) { catture, specie ->
        catture.map { voce(it, specie) }
    }

    val ui: StateFlow<DiarioUi> = combine(voci, ricerca, filtri, combine(uscite.uscita, uscite.avviso, ::Pair), uscite.uscite) { tutte, r, f, (u, a), el ->
        val base = senzaDate(tutte, f, r)
        DiarioUi(
            caricato = true, tutte = tutte, catture = conDate(base, f), base = base,
            ricerca = r, filtri = f, uscita = u, avviso = a, uscite = el,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiarioUi())

    fun cerca(testo: String) { ricerca.value = testo }
    fun filtri(f: FiltriDiario) { filtri.value = f }
    fun chiudiAvviso() { uscite.avviso.value = null }

    /** L'uscita dimenticata aperta da ore: va chiesto se era finita (una volta sola). */
    fun daChiedereFine(): Boolean {
        val u = uscite.uscita.value ?: return false
        if (uscite.chiestaFine == u.id || System.currentTimeMillis() - u.inizio <= USCITA_DIMENTICATA_MS) return false
        uscite.chiestaFine = u.id
        return true
    }

    fun iniziaUscita(u: Uscita) {
        uscite.salva(u)
        sincronizzaUscite()
    }

    /** Le uscite fatte sulla web app (o su un altro telefono) arrivano da sole. */
    fun sincronizzaUscite() {
        scopeApp.launch { uscite.sincronizza() }
    }

    /** Chiude l'uscita; senza pesci la registra come uscita senza catture (posto e meteo dell'inizio). */
    fun chiudiUscita(fine: Long) {
        val u = uscite.uscita.value ?: return
        val tutte = ui.value.tutte.map { it.cattura }
        uscite.salva(u.copy(fine = fine))
        sincronizzaUscite()
        if (cattureUscita(u, tutte, fine).isNotEmpty()) return
        scopeApp.launch {
            diario.salva(
                BozzaCattura(
                    numero = 0, dataOra = u.inizio, lat = u.lat, lon = u.lon,
                    luogo = u.luogo.ifBlank { null }, tecnica = u.tecnica.ifBlank { null }, esca = u.esca.ifBlank { null },
                ),
            )
            dopoSalvataggio()
        }
    }

    init {
        viewModelScope.launch { catalogo.caricaLocale() }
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

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                DiarioViewModel(app.diario, app.catalogo, app.foto, app.scopeApp, app.uscita, app::allegaMeteoAlleCatture)
            }
        }
    }
}
