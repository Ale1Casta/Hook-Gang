package it.hookgang.app.dati

import android.content.Context
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.Interazioni
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Reazioni e commenti del gruppo, per tutta l'app, e quali commenti sono nuovi: il pallino sulla
 * scheda Classifica e sulle catture. Quando si è aperta l'ultima volta ogni cattura lo ricorda il telefono.
 */
class StatoCommenti(context: Context, private val gruppo: GruppoRepository, scope: CoroutineScope) {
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

    /** Le catture con commenti di altri scritti dopo l'ultima volta che le si è aperte. */
    val nuovi: StateFlow<Set<String>> = combine(_interazioni, visti) { i, v ->
        val io = gruppo.server.sessione.value?.utenteId
        i?.commenti.orEmpty().filter { (id, l) ->
            val visto = maxOf(base, v[id] ?: 0L)
            l.any { it.profiloId != io && it.creato > visto }
        }.keys
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    suspend fun aggiorna() {
        runCatching { gruppo.interazioni() }.onSuccess { _interazioni.value = it }
    }

    /** Da quando i commenti di questa cattura contano come nuovi. */
    fun vistoIl(catturaId: String): Long = maxOf(base, visti.value[catturaId] ?: 0L)

    /** Aperta la cattura: i suoi commenti non sono più nuovi. */
    fun segnaVisti(catturaId: String) {
        val ora = System.currentTimeMillis()
        prefs.edit().putLong(VISTO + catturaId, ora).apply()
        visti.update { it + (catturaId to ora) }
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

    private companion object {
        const val BASE = "base"
        const val VISTO = "v:"
    }
}
