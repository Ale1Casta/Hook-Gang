package it.hookgang.shared.gruppo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Reazioni e commenti visibili nel gruppo, con una copia sul telefono: dal server si chiedono solo
 * quelli nuovi o cambiati dall'ultimo controllo e quelli cancellati (tabella "cancellate",
 * supabase/novita.sql). La prima volta, dopo un mese o se il server non ha novita.sql si rilegge tutto.
 */
@OptIn(ExperimentalTime::class)
class CopiaInterazioni(
    private val social: SocialRepository,
    private val archivio: ArchivioCopie,
    private val scope: CoroutineScope,
    private val adesso: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    @Serializable
    internal data class Reazione(val emoji: String, val quando: Long)

    @Serializable
    internal data class Commento(val profiloId: String, val quando: Long)

    @Serializable
    internal data class Copia(
        val v: Int = VERSIONE,
        val utente: String,
        val gruppo: String,
        /** cattura → persona → reazione */
        val reazioni: Map<String, Map<String, Reazione>> = emptyMap(),
        /** cattura → id del commento → commento */
        val commenti: Map<String, Map<String, Commento>> = emptyMap(),
        val mie: Set<String> = emptySet(),
        /** Le ore (del server) più recenti viste per reazioni, commenti e cancellazioni. */
        val cursoreReazioni: Long? = null,
        val cursoreCommenti: Long? = null,
        val cursoreCancellate: Long? = null,
        val sincronizzata: Long = 0,
    )

    private var copia: Copia? = null
    private var serverConNovita = true
    private val blocco = Mutex()
    private var giro: Deferred<Interazioni?>? = null
    private var inCoda: Deferred<Interazioni?>? = null

    private fun chiave(utente: String, gruppo: String) = "interazioni-$utente-$gruppo"

    /** Solo la copia salvata, senza sentire il server. */
    suspend fun caricaLocale(): Interazioni? {
        val (utente, g) = chi() ?: return null
        return blocco.withLock { leggiSalvata(utente, g) }?.let(::interazioniDa)
    }

    private fun chi(): Pair<String, String>? {
        val gruppo = social.gruppo
        val utente = gruppo.server.sessione.value?.utenteId ?: return null
        val g = (gruppo.stato.value as? StatoGruppo.NelGruppo)?.gruppo?.id ?: return null
        return utente to g
    }

    private suspend fun leggiSalvata(utente: String, g: String): Copia? {
        if (copia?.utente == utente && copia?.gruppo == g) return copia
        copia = archivio.leggi(chiave(utente, g))
            ?.let { runCatching { CopiaGruppo.formato.decodeFromString(Copia.serializer(), it) }.getOrNull() }
            ?.takeIf { it.v == VERSIONE && it.utente == utente && it.gruppo == g }
        return copia
    }

    /**
     * Chiede al server le novità e restituisce tutte le interazioni (null senza gruppo). Un giro alla
     * volta: se ce n'è già uno, se ne fa un altro appena finisce (per esempio subito dopo una reazione).
     */
    suspend fun aggiorna(): Interazioni? {
        val d = blocco.withLock {
            val attuale = giro
            if (attuale == null || attuale.isCompleted) {
                scope.async { esegui() }.also { giro = it }
            } else {
                // Uno solo in coda, per tutti quelli che aspettano.
                inCoda ?: scope.async {
                    runCatching { attuale.await() }
                    blocco.withLock { giro = inCoda; inCoda = null }
                    esegui()
                }.also { inCoda = it }
            }
        }
        return d.await()
    }

    private suspend fun esegui(): Interazioni? {
        val (utente, g) = chi() ?: return null
        return allinea(utente, g)?.let(::interazioniDa)
    }

    private suspend fun allinea(utente: String, g: String): Copia? {
        val ora = adesso()
        val prima = blocco.withLock { leggiSalvata(utente, g) }
        val tutto = prima == null || !serverConNovita || ora - prima.sincronizzata > CopiaGruppo.TROPPO_VECCHIA_MS
        var c = if (tutto) Copia(utente = utente, gruppo = g, sincronizzata = ora) else prima!!
        fun dal(t: Long?) = if (tutto) null else t?.let { it - CopiaGruppo.MARGINE_MS }
        // Cancellazioni: servono solo se non si sta rileggendo tutto (o se si deve scoprire se il server le ha).
        val tolte = if (tutto && !serverConNovita) emptyList() else try {
            social.gruppo.cancellate(g, c.cursoreCancellate?.let { it - CopiaGruppo.MARGINE_MS }, soloCatture = false)
        } catch (e: ErroreServer) {
            if (!e.mancaSulServer) throw e
            serverConNovita = false
            emptyList()
        }
        val reazioni = social.reazioniDal(dal(c.cursoreReazioni))
        val commenti = social.commentiDal(dal(c.cursoreCommenti))

        val r = c.reazioni.mapValues { it.value.toMutableMap() }.toMutableMap()
        val k = c.commenti.mapValues { it.value.toMutableMap() }.toMutableMap()
        val mie = c.mie.toMutableSet()
        var cursoreX = c.cursoreCancellate
        for (t in tolte) {
            when (t.tabella) {
                "catture" -> { r.remove(t.catturaId); k.remove(t.catturaId); mie.remove(t.catturaId) }
                "commenti" -> k[t.catturaId]?.remove(t.chiave)
                "reazioni" -> r[t.catturaId]?.remove(t.chiave.substringAfter('/'))
            }
            cursoreX = maxOf(cursoreX ?: 0L, t.quando)
        }
        var cursoreR = c.cursoreReazioni
        for (y in reazioni) {
            r.getOrPut(y.catturaId) { mutableMapOf() }[y.profiloId] = Reazione(y.emoji, y.creata)
            if (y.mia) mie += y.catturaId
            cursoreR = maxOf(cursoreR ?: 0L, y.creata)
        }
        var cursoreC = c.cursoreCommenti
        for (y in commenti) {
            k.getOrPut(y.catturaId) { mutableMapOf() }[y.id] = Commento(y.profiloId, y.creato)
            if (y.mia) mie += y.catturaId
            cursoreC = maxOf(cursoreC ?: 0L, y.creato)
        }
        // Dopo una lettura completa le cancellazioni si cercano da lì in avanti.
        if (cursoreX == null) cursoreX = maxOf(cursoreR ?: 0L, cursoreC ?: 0L).takeIf { it > 0 }
        val cambiata = tutto || reazioni.isNotEmpty() || commenti.isNotEmpty() || tolte.isNotEmpty()
        val salvare = cambiata || ora - c.sincronizzata > CopiaGruppo.GIORNO_MS
        c = c.copy(
            reazioni = r.filterValues { it.isNotEmpty() },
            commenti = k.filterValues { it.isNotEmpty() },
            mie = mie,
            cursoreReazioni = cursoreR,
            cursoreCommenti = cursoreC,
            cursoreCancellate = cursoreX,
            sincronizzata = ora,
        )
        blocco.withLock {
            if (chi() != utente to g) return null
            copia = c
        }
        if (salvare) runCatching { archivio.scrivi(chiave(utente, g), CopiaGruppo.formato.encodeToString(Copia.serializer(), c)) }
        return c
    }

    private fun interazioniDa(c: Copia) = Interazioni(
        reazioni = c.reazioni.mapValues { (_, l) -> l.mapValues { it.value.emoji } },
        commenti = c.commenti.mapValues { (_, l) -> l.values.map { MetaCommento(it.profiloId, it.quando) }.sortedBy { it.creato } },
        quandoReazioni = c.reazioni.mapValues { (_, l) -> l.map { (p, x) -> MetaReazione(p, x.quando) } },
        mie = c.mie,
    )

    /** Uscendo dall'account: via la copia in memoria (i file li cancella [CopiaGruppo.dimentica]). */
    suspend fun dimentica() {
        blocco.withLock { copia = null }
    }

    private companion object {
        const val VERSIONE = 1
    }
}
