package it.hookgang.app.ui.diario

import it.hookgang.shared.catalogo.SPECIE_SCONOSCIUTA
import it.hookgang.shared.diario.senzaCatture
import it.hookgang.shared.diario.Spot
import it.hookgang.app.dati.UscitaInCorso
import it.hookgang.shared.diario.AnalisiDiario
import it.hookgang.shared.diario.SpotDao

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.app.dati.FotoCatture
import it.hookgang.app.dati.PosizioneTelefono
import it.hookgang.app.ui.Formati
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.catalogo.cerca
import it.hookgang.shared.diario.BozzaCattura
import it.hookgang.shared.diario.DiarioRepository
import it.hookgang.shared.diario.avvisoSottoMisura
import it.hookgang.shared.diario.avvisoProtetta
import it.hookgang.shared.diario.Cattura
import it.hookgang.shared.diario.Peso
import it.hookgang.shared.diario.pesoStimatoKg
import it.hookgang.shared.diario.errore
import it.hookgang.shared.diario.inBozza
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class StatoPosizione { SENZA_PERMESSO, IN_CORSO, TROVATA, NON_DISPONIBILE, RIMOSSA }

/** Da dove viene la posizione della cattura. */
enum class OriginePosizione { GPS, SPOT, MAPPA }

data class FormUi(
    val caricato: Boolean = false,
    val modifica: Boolean = false,
    val bozza: BozzaCattura = BozzaCattura(dataOra = System.currentTimeMillis()),
    val specie: Specie? = null,
    val tutteSpecie: List<Specie> = emptyList(),
    val ricercaSpecie: String = "",
    val lunghezzaTesto: String = "",
    val pesoTesto: String = "",
    /** Le altre catture del diario: servono a sapere quanto pesce si è già tenuto nell'uscita. */
    val diario: List<Cattura> = emptyList(),
    val posizione: StatoPosizione = StatoPosizione.NON_DISPONIBILE,
    /** null per una cattura già salvata: non si sa più da dove venisse. */
    val origine: OriginePosizione? = null,
    /** Nome dello spot o del posto cercato sulla mappa. */
    val nomePosizione: String? = null,
    val spot: List<Spot> = emptyList(),
    val luoghiRecenti: List<String> = emptyList(),
    val fotoInCaricamento: Boolean = false,
    val erroreFoto: Boolean = false,
    val salvataggio: Boolean = false,
    val salvataId: Long? = null,
) {
    val suggerimenti: List<Specie> get() = tutteSpecie.cerca(ricercaSpecie)
    val haSpecie: Boolean get() = specie != null || !bozza.specieLibera.isNullOrBlank()
    val senzaCatture: Boolean get() = bozza.senzaCatture
    /** "Non so la specie": serve la foto, che il gruppo vedrà per riconoscerla. */
    val sconosciuta: Boolean get() = !senzaCatture && bozza.specieId == null && bozza.specieLibera == SPECIE_SCONOSCIUTA
    val mancaFoto: Boolean get() = sconosciuta && bozza.fotoPath == null
    val puoSalvare: Boolean get() = caricato && !salvataggio && !fotoInCaricamento && bozza.errore() == null && !mancaFoto
    val avvisoMisura: String? get() = avvisoSottoMisura(specie, bozza.lunghezzaCm)
    val avvisoProtetta: String? get() = if (senzaCatture) null else avvisoProtetta(specie, bozza.rilasciati)
    /** "circa 0,35 kg" stimati dalla misura, se il peso non è stato scritto. */
    val stimaPeso: String? get() {
        if (bozza.pesoKg != null) return null
        val kg = bozza.lunghezzaCm?.let { specie?.pesoStimatoKg(it) } ?: return null
        return if (bozza.numero > 1) "Stima dalla misura: almeno ${Peso.testo(kg * bozza.numero)} in tutto"
        else "Stima dalla misura: circa ${Peso.testo(kg)}"
    }
    /** Avviso se con questa cattura il pesce tenuto nell'uscita supera i 5 kg. */
    val avvisoLimite: String? get() {
        if (senzaCatture) return null
        val zona = Formati.zona()
        val voci = diario.filter { it.id != bozza.id }.map {
            Peso.Voce(it.dataOra, it.numero, it.rilasciati, it.pesoKg, it.lunghezzaCm, tutteSpecie.firstOrNull { s -> s.id == it.specieId })
        } + Peso.Voce(bozza.dataOra, bozza.numero, bozza.rilasciati, bozza.pesoKg, bozza.lunghezzaCm, specie, corrente = true)
        return Peso.avvisoLimite(voci) { Instant.ofEpochMilli(it).atZone(zona).toLocalDate().toEpochDay() }
    }
    /** Cattura di qualche ora fa con la posizione del GPS: forse non si è più dove si è pescato. */
    val forseAltrove: Boolean get() = !modifica && origine == OriginePosizione.GPS &&
        System.currentTimeMillis() - bozza.dataOra > 3 * 3600_000L
}

class FormCatturaViewModel(
    savedState: SavedStateHandle,
    private val diario: DiarioRepository,
    private val catalogo: CatalogoRepository,
    private val foto: FotoCatture,
    private val gps: PosizioneTelefono,
    private val spotDao: SpotDao,
    /** Chiamata dopo il salvataggio: scarica in background il meteo da allegare. */
    private val dopoSalvataggio: () -> Unit = {},
    /** "Sono a pesca": le catture nuove partono con posto, tecnica ed esca dell'uscita. */
    private val uscite: UscitaInCorso? = null,
) : ViewModel() {

    private val idModifica: Long = savedState.get<String>("id")?.toLongOrNull() ?: 0L
    private val _ui = MutableStateFlow(FormUi(modifica = idModifica != 0L))
    val ui: StateFlow<FormUi> = _ui.asStateFlow()

    /** Foto originale della cattura modificata e foto create in questa schermata. */
    private var fotoOriginale: String? = null
    private val fotoNuove = mutableSetOf<String>()
    private var scattoInCorso: Uri? = null
    private var lavoroGps: Job? = null

    init {
        viewModelScope.launch {
            catalogo.caricaLocale()
            catalogo.stato.collect { s ->
                val specie = s.catalogo?.specie.orEmpty()
                _ui.update { u ->
                    u.copy(
                        tutteSpecie = specie,
                        specie = u.bozza.specieId?.let { id -> specie.firstOrNull { it.id == id } } ?: u.specie,
                    )
                }
            }
        }
        viewModelScope.launch {
            diario.luoghiRecenti().collect { l -> _ui.update { it.copy(luoghiRecenti = l) } }
        }
        viewModelScope.launch {
            spotDao.tutti().collect { l -> _ui.update { it.copy(spot = l) } }
        }
        viewModelScope.launch {
            diario.catture().collect { l -> _ui.update { it.copy(diario = l) } }
        }
        viewModelScope.launch {
            if (idModifica != 0L) {
                val c = diario.leggi(idModifica)
                if (c != null) {
                    fotoOriginale = c.fotoPath
                    _ui.update { u ->
                        u.copy(
                            bozza = c.inBozza(),
                            specie = c.specieId?.let { id -> u.tutteSpecie.firstOrNull { it.id == id } },
                            lunghezzaTesto = c.lunghezzaCm?.let(Formati::numero).orEmpty(),
                            pesoTesto = c.pesoKg?.let(Formati::peso).orEmpty(),
                            posizione = when {
                                c.haPosizione -> StatoPosizione.TROVATA
                                gps.haPermesso() -> StatoPosizione.RIMOSSA
                                else -> StatoPosizione.SENZA_PERMESSO
                            },
                        )
                    }
                }
                _ui.update { it.copy(caricato = true) }
            } else {
                val u = uscite?.uscita?.value
                _ui.update {
                    it.copy(
                        caricato = true,
                        bozza = it.bozza.copy(
                            dataOra = System.currentTimeMillis(),
                            luogo = u?.luogo?.ifBlank { null }, tecnica = u?.tecnica?.ifBlank { null }, esca = u?.esca?.ifBlank { null },
                            lat = u?.lat, lon = u?.lon,
                        ),
                        posizione = if (gps.haPermesso()) StatoPosizione.IN_CORSO else StatoPosizione.SENZA_PERMESSO,
                    )
                }
                if (gps.haPermesso()) rilevaPosizione()
            }
        }
    }

    // --- Specie ---

    fun cercaSpecie(testo: String) = _ui.update { it.copy(ricercaSpecie = testo) }

    fun scegliSpecie(specie: Specie) = _ui.update {
        it.copy(specie = specie, ricercaSpecie = "", bozza = it.bozza.copy(specieId = specie.id, specieLibera = null))
    }

    fun usaSpecieLibera() = _ui.update {
        val nome = it.ricercaSpecie.trim().replaceFirstChar { c -> c.titlecase() }
        if (nome.isEmpty()) it
        else it.copy(specie = null, ricercaSpecie = "", bozza = it.bozza.copy(specieId = null, specieLibera = nome))
    }

    fun nonSoLaSpecie() = _ui.update {
        it.copy(
            specie = null,
            ricercaSpecie = "",
            bozza = it.bozza.copy(specieId = null, specieLibera = SPECIE_SCONOSCIUTA, fotoCondivisa = it.bozza.fotoPath != null),
        )
    }

    fun cambiaSpecie() = _ui.update {
        it.copy(
            specie = null,
            ricercaSpecie = it.bozza.specieLibera.orEmpty().takeUnless { n -> n == SPECIE_SCONOSCIUTA }.orEmpty(),
            bozza = it.bozza.copy(specieId = null, specieLibera = null),
        )
    }

    /** Passa da cattura a uscita senza catture (e ritorno). Senza catture non servono specie, misura né foto. */
    fun senzaCatture(si: Boolean) {
        if (si == _ui.value.senzaCatture) return
        if (si) rimuoviFoto()
        _ui.update {
            if (si) it.copy(
                specie = null,
                ricercaSpecie = "",
                lunghezzaTesto = "",
                pesoTesto = "",
                bozza = it.bozza.copy(numero = 0, specieId = null, specieLibera = null, lunghezzaCm = null, pesoKg = null, rilasciati = false),
            )
            else it.copy(bozza = it.bozza.copy(numero = 1))
        }
    }

    // --- Numero, data, ora ---

    fun numero(delta: Int) = _ui.update {
        it.copy(bozza = it.bozza.copy(numero = (it.bozza.numero + delta).coerceIn(1, 999)))
    }

    fun impostaData(giorno: LocalDate) = _ui.update {
        val zona = Formati.zona()
        val ora = Instant.ofEpochMilli(it.bozza.dataOra).atZone(zona).toLocalTime()
        it.copy(bozza = it.bozza.copy(dataOra = giorno.atTime(ora).atZone(zona).toInstant().toEpochMilli()))
    }

    fun impostaOra(ore: Int, minuti: Int) = _ui.update {
        val zona = Formati.zona()
        val giorno = Formati.data(it.bozza.dataOra)
        it.copy(bozza = it.bozza.copy(dataOra = giorno.atTime(LocalTime.of(ore, minuti)).atZone(zona).toInstant().toEpochMilli()))
    }

    // --- Posizione ---

    fun permessoPosizione(concesso: Boolean) {
        if (concesso) rilevaPosizione() else _ui.update { it.copy(posizione = StatoPosizione.SENZA_PERMESSO) }
    }

    /**
     * Posizione scelta a mano: uno spot salvato o un punto sulla mappa, per le catture registrate dopo.
     * Se il campo Luogo è vuoto (o aveva il nome scelto prima), prende il nome del posto.
     */
    fun usaPunto(lat: Double, lon: Double, nome: String?, daSpot: Boolean) {
        lavoroGps?.cancel()
        _ui.update {
            val luogo = it.bozza.luogo
            val nuovoLuogo = if (nome != null && (luogo.isNullOrBlank() || luogo == it.nomePosizione)) nome else luogo
            it.copy(
                posizione = StatoPosizione.TROVATA,
                origine = if (daSpot) OriginePosizione.SPOT else OriginePosizione.MAPPA,
                nomePosizione = nome,
                bozza = it.bozza.copy(lat = lat, lon = lon, precisioneM = null, luogo = nuovoLuogo),
            )
        }
    }

    fun usaSpot(spot: Spot) = usaPunto(spot.lat, spot.lon, spot.nome, daSpot = true)

    /** Salva il punto scelto sulla mappa come nuovo spot e lo usa per la cattura. */
    fun salvaSpotEUsa(nome: String, lat: Double, lon: Double) {
        if (nome.isBlank()) return
        viewModelScope.launch {
            spotDao.inserisci(Spot(nome = nome.trim(), lat = lat, lon = lon, creato = System.currentTimeMillis()))
        }
        usaPunto(lat, lon, nome.trim(), daSpot = true)
    }

    fun rilevaPosizione() {
        lavoroGps?.cancel()
        if (!gps.haPermesso()) {
            _ui.update { it.copy(posizione = StatoPosizione.SENZA_PERMESSO) }
            return
        }
        _ui.update { it.copy(posizione = StatoPosizione.IN_CORSO) }
        lavoroGps = viewModelScope.launch {
            val p = gps.attuale()
            _ui.update {
                if (p == null) it.copy(posizione = if (it.bozza.lat != null) StatoPosizione.TROVATA else StatoPosizione.NON_DISPONIBILE)
                else it.copy(
                    posizione = StatoPosizione.TROVATA,
                    origine = OriginePosizione.GPS,
                    nomePosizione = null,
                    bozza = it.bozza.copy(lat = p.lat, lon = p.lon, precisioneM = p.precisioneM),
                )
            }
        }
    }

    fun rimuoviPosizione() {
        lavoroGps?.cancel()
        _ui.update {
            it.copy(
                posizione = StatoPosizione.RIMOSSA,
                bozza = it.bozza.copy(lat = null, lon = null, precisioneM = null, posizioneCondivisa = false),
            )
        }
    }

    // --- Foto ---

    fun nuovoScatto(): Uri = foto.nuovoScatto().second.also { scattoInCorso = it }

    fun scattoTerminato(riuscito: Boolean) {
        val uri = scattoInCorso ?: return
        scattoInCorso = null
        if (riuscito) importaFoto(uri)
    }

    fun importaFoto(uri: Uri) {
        _ui.update { it.copy(fotoInCaricamento = true, erroreFoto = false) }
        viewModelScope.launch {
            val percorso = foto.importa(uri)
            if (percorso == null) {
                _ui.update { it.copy(fotoInCaricamento = false, erroreFoto = true) }
                return@launch
            }
            fotoNuove += percorso
            val precedente = _ui.value.bozza.fotoPath
            _ui.update {
                it.copy(
                    fotoInCaricamento = false,
                    // Specie sconosciuta: la foto si condivide d'ufficio.
                    bozza = it.bozza.copy(fotoPath = percorso, fotoCondivisa = it.bozza.fotoCondivisa || it.sconosciuta),
                )
            }
            scartaSeNuova(precedente)
        }
    }

    fun rimuoviFoto() {
        val precedente = _ui.value.bozza.fotoPath
        _ui.update { it.copy(bozza = it.bozza.copy(fotoPath = null, fotoCondivisa = false)) }
        scartaSeNuova(precedente)
    }

    private fun scartaSeNuova(percorso: String?) {
        if (percorso != null && percorso in fotoNuove) {
            fotoNuove -= percorso
            foto.elimina(percorso)
        }
    }

    // --- Altri campi ---

    fun modifica(trasforma: (BozzaCattura) -> BozzaCattura) = _ui.update { it.copy(bozza = trasforma(it.bozza)) }

    fun lunghezza(testo: String) {
        val pulito = testo.filter { it.isDigit() || it == ',' || it == '.' }.take(6)
        _ui.update {
            it.copy(
                lunghezzaTesto = pulito,
                bozza = it.bozza.copy(lunghezzaCm = pulito.replace(',', '.').toDoubleOrNull()?.takeIf { v -> v > 0 }),
            )
        }
    }

    fun peso(testo: String) {
        val pulito = testo.filter { it.isDigit() || it == ',' || it == '.' }.take(6)
        _ui.update {
            it.copy(
                pesoTesto = pulito,
                bozza = it.bozza.copy(pesoKg = pulito.replace(',', '.').toDoubleOrNull()?.takeIf { v -> v > 0 }),
            )
        }
    }

    // --- Salvataggio ---

    fun salva() {
        val stato = _ui.value
        if (!stato.puoSalvare) return
        _ui.update { it.copy(salvataggio = true) }
        val record = nuovoRecord(stato)
        viewModelScope.launch {
            val id = diario.salva(stato.bozza)
            if (record != null) uscite?.avviso?.value = record
            // L'uscita in corso si tiene tecnica ed esca dell'ultima cattura (si cambia esca a metà).
            val u = uscite?.uscita?.value
            if (u != null && !stato.modifica) {
                val nuova = u.copy(tecnica = stato.bozza.tecnica?.trim()?.ifBlank { null } ?: u.tecnica, esca = stato.bozza.esca?.trim()?.ifBlank { null } ?: u.esca)
                if (nuova != u) uscite.salva(nuova)
            }
            val finale = stato.bozza.fotoPath
            if (fotoOriginale != null && fotoOriginale != finale) foto.elimina(fotoOriginale)
            fotoNuove.remove(finale)
            fotoNuove.forEach(foto::elimina)
            fotoNuove.clear()
            dopoSalvataggio()
            _ui.update { it.copy(salvataggio = false, salvataId = id) }
        }
    }

    /** Batte il proprio record della specie? (Solo se c'era già una misura con cui confrontarla.) */
    private fun nuovoRecord(stato: FormUi): String? {
        val b = stato.bozza
        if (b.senzaCatture || !stato.haSpecie) return null
        val chiave = b.specieId ?: (b.specieLibera ?: "?").trim().lowercase()
        val prima = AnalisiDiario.record(stato.diario, chiave, esclusa = b.id.takeIf { it != 0L })
        val kg = b.pesoKg
        val cm = b.lunghezzaCm
        val pesoPrima = prima.pesoKg
        val cmPrima = prima.lunghezzaCm
        val peso = b.numero == 1 && kg != null && pesoPrima != null && kg > pesoPrima
        val lung = cm != null && cmPrima != null && cm > cmPrima
        if (!peso && !lung) return null
        val nome = stato.specie?.nome?.lowercase() ?: b.specieLibera?.trim()
        val misure = listOfNotNull(
            b.lunghezzaCm?.takeIf { lung }?.let { "${Formati.numero(it)} cm" },
            b.pesoKg?.takeIf { peso }?.let { "${Formati.peso(it)} kg" },
        ).joinToString(" e ")
        return "Nuovo record personale di $nome: $misure!"
    }

    override fun onCleared() {
        // Uscita senza salvare: le foto scattate qui non servono più.
        fotoNuove.forEach(foto::elimina)
        fotoNuove.clear()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                FormCatturaViewModel(
                    createSavedStateHandle(), app.diario, app.catalogo, app.foto, app.posizione, app.spot,
                    dopoSalvataggio = app::allegaMeteoAlleCatture,
                    uscite = app.uscita,
                )
            }
        }
    }
}
