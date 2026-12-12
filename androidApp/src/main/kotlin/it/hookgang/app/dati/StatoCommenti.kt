package it.hookgang.app.dati

import android.content.Context
import it.hookgang.shared.gruppo.CopiaInterazioni
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.Interazioni
import it.hookgang.shared.gruppo.LettureCondivise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Reazioni e commenti del gruppo, per tutta l'app, e quali catture hanno novità: commenti degli altri
 * (su qualsiasi cattura) e reazioni degli altri (solo sulle proprie catture). Accendono il pallino
 * sulle schede Classifica e Diario e sulle catture. Quando si è aperta l'ultima volta ogni cattura
 * lo ricorda il telefono, e il server per gli altri dispositivi ([LettureCondivise]). Ad app aperta si
 * ricontrolla ogni [CONTROLLO_MS], chiedendo al server solo le novità ([CopiaInterazioni]).
 */
class StatoCommenti(
    context: Context,
    private val gruppo: GruppoRepository,
    private val copia: CopiaInterazioni,
    private val letture: LettureCondivise,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("commenti-visti", Context.MODE_PRIVATE)

    /** Al primo avvio i commenti già scritti non contano come nuovi. */
    private val base: Long = prefs.getLong(BASE, 0L).takeIf { it > 0 }
        ?: System.currentTimeMillis().also { prefs.edit().putLong(BASE, it).apply() }

    private val _interazioni = MutableStateFlow<Interazioni?>(null)
    /** null finché non si è letto niente, o se sul server mancano le tabelle (commenti.sql non eseguito). */
    val interazioni: StateFlow<Interazioni?> = _interazioni.asStateFlow()

    private val visti = MutableStateFlow(
        prefs.all.filterKeys { it.startsWith(VISTO) }.mapNotNull { (k, v) -> (v as? Long)?.let { k.removePrefix(VISTO) to it } }.toMap(),
    )

    /** Le catture con novità dall'ultima volta che le si è aperte (qui o su un altro dispositivo). */
    val nuovi: StateFlow<Set<String>> = combine(_interazioni, visti, letture.aperte) { i, v, altrove ->
        val io = gruppo.server.sessione.value?.utenteId
        fun visto(id: String) = maxOf(base, v[id] ?: 0L, altrove[id] ?: 0L)
        val commenti = i?.commenti.orEmpty().filter { (id, l) -> l.any { it.profiloId != io && it.creato > visto(id) } }.keys
        val reazioni = i?.quandoReazioni.orEmpty().filter { (id, l) ->
            id in i!!.mie && l.any { it.profiloId != io && it.creata > visto(id) }
        }.keys
        commenti + reazioni
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** Le novità sulle proprie catture: il pallino sulla scheda Diario. */
    val nuoviMiei: StateFlow<Set<String>> = combine(nuovi, _interazioni) { n, i -> n.filter { it in i?.mie.orEmpty() }.toSet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** Reazioni e commenti nuovi, e le catture viste sugli altri dispositivi. */
    suspend fun aggiorna() {
        kotlinx.coroutines.coroutineScope {
            launch { letture.aggiorna() }
            runCatching { copia.aggiorna() }.onSuccess { i -> if (i != null) _interazioni.value = i }
        }
    }

    /** La copia salvata sul telefono, senza aspettare il server. */
    suspend fun caricaLocale() {
        if (_interazioni.value == null) runCatching { copia.caricaLocale() }.getOrNull()?.let { _interazioni.value = it }
    }

    /** Uscendo dall'account. */
    suspend fun dimentica() {
        copia.dimentica()
        _interazioni.value = null
    }

    /** Da quando i commenti di questa cattura contano come nuovi. */
    fun vistoIl(catturaId: String): Long = maxOf(base, visti.value[catturaId] ?: 0L, letture.aperte.value[catturaId] ?: 0L)

    /**
     * Aperta la cattura: i suoi commenti non sono più nuovi, anche sugli altri dispositivi.
     * [letti]: i commenti appena letti dal server, che le interazioni in memoria potrebbero non avere ancora.
     */
    fun segnaVisti(catturaId: String, letti: List<it.hookgang.shared.gruppo.Commento> = emptyList()) {
        val ora = System.currentTimeMillis()
        prefs.edit().putLong(VISTO + catturaId, ora).apply()
        visti.update { it + (catturaId to ora) }
        val io = gruppo.server.sessione.value?.utenteId ?: return
        val i = _interazioni.value
        val ultimo = listOfNotNull(
            letti.filter { it.profiloId != io }.maxOfOrNull { it.creato },
            i?.commenti?.get(catturaId)?.filter { it.profiloId != io }?.maxOfOrNull { it.creato },
            i?.quandoReazioni?.get(catturaId)?.filter { it.profiloId != io }?.maxOfOrNull { it.creata },
        ).maxOrNull() ?: return
        scope.launch { letture.aperta(catturaId, ultimo) }
    }

    /** Dopo una reazione o un commento: si aggiorna subito quello che si vede, senza aspettare il server. */
    fun cambiaReazione(catturaId: String, io: String, emoji: String?) {
        _interazioni.update { i ->
            i ?: return@update null
            val r = i.reazioni[catturaId].orEmpty().let { if (emoji == null) it - io else it + (io to emoji) }
            i.copy(reazioni = i.reazioni + (catturaId to r))
        }
    }

    fun cambiaCommenti(catturaId: String, commenti: List<it.hookgang.shared.gruppo.MetaCommento>) {
        _interazioni.update { i -> i?.copy(commenti = i.commenti + (catturaId to commenti)) }
    }

    companion object {
        const val CONTROLLO_MS = 30_000L
        private const val BASE = "base"
        private const val VISTO = "v:"
    }
}
