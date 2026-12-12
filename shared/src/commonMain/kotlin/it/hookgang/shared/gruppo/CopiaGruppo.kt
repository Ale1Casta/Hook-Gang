package it.hookgang.shared.gruppo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Dove si salvano le copie dei dati del gruppo sul telefono (un testo per chiave). */
interface ArchivioCopie {
    suspend fun leggi(chiave: String): String?
    suspend fun scrivi(chiave: String, testo: String)
    /** Uscendo dall'account: via tutte le copie. */
    suspend fun svuota()
}

/** Le catture del gruppo in memoria, per chi le mostra. */
data class CattureDelGruppo(
    val utente: String,
    val gruppo: String,
    /** Dalla più recente; anche le proprie e le uscite senza pesci. */
    val catture: List<CatturaGruppo>,
    /** Catture nuove degli altri, non ancora viste: il pallino blu. */
    val nuove: Set<String>,
) {
    private val perId by lazy { catture.associateBy { it.id } }
    fun cattura(id: String): CatturaGruppo? = perId[id]
}

/**
 * Le catture del gruppo, con una copia sul telefono.
 *
 * All'apertura si mostra subito la copia salvata; dal server si chiede solo quello che è cambiato
 * dall'ultima volta ("aggiornata" dopo l'ultimo controllo) e quello che è stato cancellato (tabella
 * "cancellate"), supabase/novita.sql. La prima volta, dopo un mese senza aprire l'app o se il server
 * non ha ancora novita.sql, si scarica tutto come prima.
 *
 * Qui si decide anche il pallino blu delle catture nuove degli altri: nuova = arrivata al server dopo
 * l'ultima volta che si sono guardate le catture, e non ancora vista (qui o su un altro dispositivo,
 * [letture]).
 */
@OptIn(ExperimentalTime::class)
class CopiaGruppo(
    private val classifica: ClassificaRepository,
    private val archivio: ArchivioCopie,
    private val scope: CoroutineScope,
    private val letture: LettureCondivise? = null,
    private val adesso: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    @Serializable
    internal data class Copia(
        val v: Int = VERSIONE,
        val utente: String,
        val gruppo: String,
        val catture: Map<String, CatturaDelGruppo> = emptyMap(),
        val profili: Map<String, ProfiloCopia> = emptyMap(),
        /** Le "aggiornata" e "quando" più recenti viste (ora del server, ms). */
        val cursore: Long? = null,
        val cursoreCancellate: Long? = null,
        /** Ultimo controllo riuscito (ora del telefono). */
        val sincronizzata: Long = 0,
        /** Pallino blu: le catture arrivate fino a [base] sono già viste, dopo solo quelle in [viste]. */
        val base: Long = 0,
        val viste: Set<String> = emptySet(),
    )

    private var copia: Copia? = null
    private var urlAvatar: Map<String, String> = emptyMap()
    private var profiliLetti = 0L
    /** false se il server non ha ancora novita.sql: si scarica tutto ogni volta, come prima. */
    private var serverConNovita = true

    /** Il server ha novita.sql (finché non si scopre il contrario). */
    val serverHaNovita: Boolean get() = serverConNovita

    private val _stato = MutableStateFlow<CattureDelGruppo?>(null)
    /** null finché non c'è niente (né copia salvata né risposta del server). */
    val stato: StateFlow<CattureDelGruppo?> = _stato.asStateFlow()

    private val blocco = Mutex()
    private var inCorso: Pair<String, Deferred<CattureDelGruppo?>>? = null

    init {
        // Cambiate le catture viste sugli altri dispositivi: si ricalcolano le nuove.
        letture?.aperte?.let { f -> scope.launch { f.collect { blocco.withLock { ricostruisci() } } } }
    }

    private fun chiave(utente: String, gruppo: String) = "catture-$utente-$gruppo"

    private fun chi(): Pair<String, String>? {
        val gruppo = classifica.gruppo
        val utente = gruppo.server.sessione.value?.utenteId ?: return null
        val g = (gruppo.stato.value as? StatoGruppo.NelGruppo)?.gruppo?.id ?: return null
        return utente to g
    }

    /**
     * Allinea la copia con il server e restituisce tutte le catture del gruppo. Più chiamate insieme
     * fanno un solo giro. Senza gruppo: null. Senza rete: [ErroreServer] (la copia resta quella di prima).
     */
    suspend fun sincronizza(): CattureDelGruppo? {
        val (utente, g) = chi() ?: return null
        val k = chiave(utente, g)
        val giro = blocco.withLock {
            inCorso?.takeIf { it.first == k && it.second.isActive }?.second
                ?: scope.async { allinea(utente, g) }.also { inCorso = k to it }
        }
        return giro.await()
    }

    /**
     * Le catture del gruppo dopo aver chiesto le novità; senza rete quelle della copia (se non c'è
     * neanche quella, l'errore). Senza gruppo: nessuna.
     */
    suspend fun catture(): List<CatturaGruppo> = try {
        sincronizza()?.catture.orEmpty()
    } catch (e: ErroreServer) {
        _stato.value?.takeIf { chi() == it.utente to it.gruppo }?.catture ?: throw e
    }

    /** Solo la copia salvata, senza sentire il server (per mostrare subito qualcosa). */
    suspend fun caricaLocale(): CattureDelGruppo? {
        val (utente, g) = chi() ?: return null
        blocco.withLock { leggiSalvata(utente, g) }
        return _stato.value
    }

    private suspend fun leggiSalvata(utente: String, g: String) {
        if (copia?.utente == utente && copia?.gruppo == g) return
        copia = archivio.leggi(chiave(utente, g))
            ?.let { runCatching { formato.decodeFromString(Copia.serializer(), it) }.getOrNull() }
            ?.takeIf { it.v == VERSIONE && it.utente == utente && it.gruppo == g }
        profiliLetti = 0
        ricostruisci()
    }

    private suspend fun allinea(utente: String, g: String): CattureDelGruppo? {
        // La copia salvata si mostra subito, prima di sentire il server.
        blocco.withLock { leggiSalvata(utente, g) }
        val ora = adesso()
        val prima = copia
        var cambiata: Boolean
        var c: Copia
        if (prima == null || !serverConNovita || ora - prima.sincronizzata > TROPPO_VECCHIA_MS) {
            c = scaricaTutto(utente, g, prima, ora)
            cambiata = true
        } else {
            try {
                val (nuova, diversa) = scaricaNovita(prima)
                c = nuova
                cambiata = diversa
            } catch (e: ErroreServer) {
                if (!e.mancaSulServer) throw e
                serverConNovita = false
                c = scaricaTutto(utente, g, prima, ora)
                cambiata = true
            }
        }
        aggiornaProfili(c, ora)?.let { c = it; cambiata = true }
        val percorsi = c.profili.values.mapNotNull { it.avatarPath }.distinct()
        urlAvatar = runCatching { classifica.gruppo.linkAvatar(percorsi) }.getOrDefault(urlAvatar)
        // Si salva quando cambia qualcosa (e almeno una volta al giorno, per l'ora dell'ultimo controllo).
        val salvare = cambiata || ora - (prima?.sincronizzata ?: 0L) > GIORNO_MS
        c = c.copy(sincronizzata = ora)
        // Intanto qualcuno può aver segnato delle catture come viste: si tiene il loro pallino spento.
        blocco.withLock {
            // Usciti dall'account o cambiato gruppo nel frattempo: questo giro non conta più.
            if (chi() != utente to g) return null
            copia?.takeIf { it.utente == utente && it.gruppo == g }?.let { c = c.copy(base = maxOf(c.base, it.base), viste = c.viste + it.viste) }
            copia = c
            ricostruisci()
        }
        if (salvare) salva(c)
        return _stato.value
    }

    private suspend fun scaricaTutto(utente: String, g: String, prima: Copia?, ora: Long): Copia {
        val righe = try {
            classifica.righeCatture(g, dal = null, conNovita = serverConNovita)
        } catch (e: ErroreServer) {
            if (!e.mancaSulServer || !serverConNovita) throw e
            serverConNovita = false
            classifica.righeCatture(g, dal = null, conNovita = false)
        }
        val catture = righe.associateBy { it.id }
        val cursore = if (serverConNovita) catture.values.maxOfOrNull { it.aggiornata } else null
        return Copia(
            utente = utente,
            gruppo = g,
            catture = catture,
            profili = prima?.profili.orEmpty(),
            cursore = cursore,
            cursoreCancellate = cursore,
            sincronizzata = ora,
            // La prima volta niente pallini: quello che c'è già è già visto.
            base = prima?.base ?: (catture.values.maxOfOrNull { it.arrivata } ?: 0L),
            viste = prima?.viste.orEmpty(),
        )
    }

    /** Solo il cambiato e il cancellato dall'ultimo controllo; true se è cambiato qualcosa. */
    private suspend fun scaricaNovita(c: Copia): Pair<Copia, Boolean> {
        fun dal(t: Long?) = t?.let { it - MARGINE_MS }
        val tolte = classifica.gruppo.cancellate(c.gruppo, dal(c.cursoreCancellate ?: c.cursore), soloCatture = true)
        val righe = classifica.righeCatture(c.gruppo, dal(c.cursore), conNovita = true)
        val catture = c.catture.toMutableMap()
        var cambiata = false
        var cursore = c.cursore
        var cursoreCancellate = c.cursoreCancellate
        // Prima le cancellazioni, poi le righe: una cattura che c'è adesso nella risposta c'è davvero.
        for (t in tolte) {
            if (catture.remove(t.chiave) != null) cambiata = true
            cursoreCancellate = maxOf(cursoreCancellate ?: 0L, t.quando)
        }
        for (x in righe) {
            val vecchia = catture[x.id]
            if (vecchia == null || vecchia.aggiornata != x.aggiornata) cambiata = true
            catture[x.id] = x
            cursore = maxOf(cursore ?: 0L, x.aggiornata)
        }
        return c.copy(catture = catture, cursore = cursore, cursoreCancellate = cursoreCancellate ?: cursore) to cambiata
    }

    /** Nomi e foto profilo degli autori: i nuovi subito, tutti ogni 10 minuti. null se non è cambiato niente. */
    private suspend fun aggiornaProfili(c: Copia, ora: Long): Copia? {
        val ids = c.catture.values.map { it.profiloId }.distinct()
        val tutti = ora - profiliLetti > PROFILI_MS
        val daLeggere = if (tutti) ids else ids.filter { it !in c.profili }
        if (daLeggere.isEmpty()) return null
        val letti = runCatching { classifica.profili(daLeggere) }.getOrNull() ?: return null
        if (tutti) profiliLetti = ora
        val profili = c.profili + letti
        return if (profili == c.profili) null else c.copy(profili = profili)
    }

    private fun ricostruisci() {
        val c = copia
        if (c == null) {
            _stato.value = null
            return
        }
        val elenco = c.catture.values
            .map { r ->
                val p = c.profili[r.profiloId]
                r.conAutore(p?.nome ?: "?", p?.avatarPath?.let(urlAvatar::get))
            }
            .sortedWith(compareByDescending<CatturaGruppo> { it.dataOra }.thenByDescending { it.id })
        val altrove = letture?.aperte?.value.orEmpty()
        val nuove = c.catture.values.filter { nuovaPer(c, it) && it.id !in c.viste && it.id !in altrove }.map { it.id }.toSet()
        _stato.value = CattureDelGruppo(c.utente, c.gruppo, elenco, nuove)
    }

    private suspend fun salva(c: Copia) {
        runCatching { archivio.scrivi(chiave(c.utente, c.gruppo), formato.encodeToString(Copia.serializer(), c)) }
    }

    // ------------------------------------------------------------------ pallino blu

    /**
     * Catture viste (mostrate in Classifica › Catture o aperte): il pallino blu si spegne. Le viste in fila
     * dalla base in poi spostano la base, così l'elenco delle viste resta corto.
     */
    suspend fun segnaViste(ids: Collection<String>) {
        val altrove = letture?.aperte?.value.orEmpty()
        val (salvata, daSegnare) = blocco.withLock {
            val c = copia ?: return
            val nuove = _stato.value?.nuove.orEmpty()
            val daSegnare = ids.filter { it in nuove }
            if (daSegnare.isEmpty()) return
            val viste = c.viste + daSegnare
            val dopo = c.catture.values.filter { it.arrivata > c.base }.sortedBy { it.arrivata }
            var base = c.base
            for (i in dopo.indices) {
                val x = dopo[i]
                if (nuovaPer(c, x) && x.id !in viste && x.id !in altrove) break
                // Due catture arrivate nello stesso istante: la base si sposta solo se sono viste tutte e due.
                if (i + 1 < dopo.size && dopo[i + 1].arrivata == x.arrivata) continue
                base = x.arrivata
            }
            val nuova = c.copy(base = base, viste = viste.filter { (c.catture[it]?.arrivata ?: 0L) > base }.toSet())
            copia = nuova
            ricostruisci()
            nuova to daSegnare
        }
        salva(salvata)
        letture?.viste(daSegnare)
    }

    /** Uscendo dall'account: via la copia, dalla memoria e dal telefono. */
    suspend fun dimentica() {
        blocco.withLock {
            copia = null
            inCorso = null
            urlAvatar = emptyMap()
            ricostruisci()
        }
        runCatching { archivio.svuota() }
    }

    companion object {
        private const val VERSIONE = 1
        /** Si richiede un po' di passato in più: una cattura salvata mentre si leggeva non va persa. */
        const val MARGINE_MS = 2 * 60_000L
        /** Il server tiene le cancellazioni per 60 giorni: dopo 30 senza controlli si riscarica tutto. */
        const val TROPPO_VECCHIA_MS = 30 * 86_400_000L
        internal const val GIORNO_MS = 86_400_000L
        private const val PROFILI_MS = 10 * 60_000L

        internal val formato = Json { ignoreUnknownKeys = true; explicitNulls = false }

        /** Di un altro, con dei pesci, arrivata dopo la base: può essere nuova (se non è già stata vista). */
        private fun nuovaPer(c: Copia, x: CatturaDelGruppo) = x.profiloId != c.utente && x.numero > 0 && x.arrivata > c.base
    }
}
