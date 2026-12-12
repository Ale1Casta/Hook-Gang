package it.hookgang.shared.gruppo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Catture già viste, uguali su app e web app (tabella "letture", supabase/letture.sql).
 *
 * Ogni dispositivo ricorda da sé quali catture ha visto e aperto ([CopiaGruppo] per il pallino blu,
 * il telefono per il rosso); qui si aggiunge quello che si è fatto sugli altri: una riga per cattura
 * vista, con l'ultima volta che la si è aperta (ora del server). Così aprire una cattura sulla web app
 * spegne il pallino anche qui, e viceversa. Al server si chiedono solo le righe cambiate dall'ultimo
 * controllo. Senza letture.sql sul server non succede niente: ogni dispositivo fa da sé, come prima.
 */
@OptIn(ExperimentalTime::class)
class LettureCondivise(
    private val social: SocialRepository,
    private val archivio: ArchivioCopie,
    private val adesso: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    @Serializable
    internal data class Copia(
        val v: Int = VERSIONE,
        val utente: String,
        /** La "aggiornata" più recente letta dal server (ms). */
        val cursore: Long? = null,
        /** cattura → ultima apertura (ora del server, ms); 0 se è stata solo vista. */
        val aperte: Map<String, Long> = emptyMap(),
    )

    private var copia: Copia? = null
    /** false se il server non ha ancora letture.sql. */
    private var serverConLetture = true
    /** Aperture già mandate: fino a quale commento o reazione degli altri (ora del server) coprono. */
    private val mandate = mutableMapOf<String, Long>()
    private val blocco = Mutex()

    private val _aperte = MutableStateFlow<Map<String, Long>>(emptyMap())
    /**
     * Le catture viste su qualsiasi dispositivo (niente pallino blu), con l'ultima volta che sono state
     * aperte (ora del server, 0 se mai): commenti e reazioni fino a lì sono letti.
     */
    val aperte: StateFlow<Map<String, Long>> = _aperte.asStateFlow()

    private fun io() = social.gruppo.server.sessione.value?.utenteId

    private fun chiave(utente: String) = "letture-$utente"

    /** Solo la copia salvata, senza sentire il server. */
    suspend fun caricaLocale() {
        val u = io() ?: return
        blocco.withLock { leggiSalvata(u) }
    }

    private suspend fun leggiSalvata(u: String) {
        if (copia?.utente == u) return
        val salvata = archivio.leggi(chiave(u))
            ?.let { runCatching { CopiaGruppo.formato.decodeFromString(Copia.serializer(), it) }.getOrNull() }
            ?.takeIf { it.v == VERSIONE && it.utente == u }
        copia = salvata ?: Copia(utente = u)
        mandate.clear()
        _aperte.value = copia!!.aperte
    }

    /** Chiede al server le righe cambiate dall'ultimo controllo. Senza rete non cambia niente. */
    suspend fun aggiorna() {
        if (!serverConLetture) return
        val u = io() ?: return
        val c = blocco.withLock { leggiSalvata(u); copia } ?: return
        val righe = try {
            social.lettureDal(u, c.cursore?.let { it - CopiaGruppo.MARGINE_MS })
        } catch (e: ErroreServer) {
            if (e.mancaSulServer) serverConLetture = false
            return
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        if (righe.isEmpty()) return
        val nuova = blocco.withLock {
            // Usciti dall'account nel frattempo: queste righe non servono più.
            val ora = copia?.takeIf { it.utente == u } ?: return
            val aperte = ora.aperte.toMutableMap()
            var cursore = ora.cursore
            for (r in righe) {
                aperte[r.catturaId] = maxOf(aperte[r.catturaId] ?: 0L, r.aperta ?: 0L)
                cursore = maxOf(cursore ?: 0L, r.aggiornata)
            }
            ora.copy(cursore = cursore, aperte = aperte).also {
                copia = it
                _aperte.value = it.aperte
            }
        }
        runCatching { archivio.scrivi(chiave(u), CopiaGruppo.formato.encodeToString(Copia.serializer(), nuova)) }
    }

    /** Catture nuove viste qui (mostrate in Classifica › Catture o aperte): lo sanno anche gli altri dispositivi. */
    suspend fun viste(ids: Collection<String>) {
        val u = io() ?: return
        val daMandare = ids.filter { it !in _aperte.value }
        if (!serverConLetture || daMandare.isEmpty()) return
        try {
            social.segnaViste(u, daMandare)
        } catch (e: ErroreServer) {
            if (e.mancaSulServer) serverConLetture = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Senza rete: qui resta vista lo stesso, gli altri dispositivi non lo sapranno.
        }
    }

    /**
     * Aperta una cattura qui: si dice al server fin dove si è letto, ma solo se ci sono commenti o
     * reazioni degli altri ([ultimo]: il più recente, ora del server) dopo l'ultima apertura che conosce.
     */
    suspend fun aperta(catturaId: String, ultimo: Long) {
        val u = io() ?: return
        val daMandare = blocco.withLock {
            val gia = maxOf(_aperte.value[catturaId] ?: 0L, mandate[catturaId] ?: 0L)
            (serverConLetture && ultimo > gia).also { if (it) mandate[catturaId] = ultimo }
        }
        if (!daMandare) return
        try {
            social.segnaAperta(u, catturaId, adesso())
        } catch (e: Exception) {
            blocco.withLock { mandate.remove(catturaId) }
            if (e is CancellationException) throw e
            if ((e as? ErroreServer)?.mancaSulServer == true) serverConLetture = false
        }
    }

    /** Uscendo dall'account (la copia sul telefono la toglie [CopiaGruppo.dimentica]). */
    suspend fun dimentica() {
        blocco.withLock {
            copia = null
            mandate.clear()
            _aperte.value = emptyMap()
        }
    }

    companion object {
        private const val VERSIONE = 1
    }
}
