package it.hookgang.app.ui.gruppo

import it.hookgang.app.ui.Formati
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.Periodo
import it.hookgang.shared.gruppo.PostoClassifica
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

// Classifica, frecce e numeri di un periodo qualsiasi (un mese, un anno o sempre), calcolati dalle
// catture del gruppo. Stesse regole della vista classifica_gruppo e di web/src/dati/statistiche.ts.

val MESI = listOf("Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno", "Luglio", "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre")

/** Il periodo scelto: un mese preciso (1–12), un anno preciso o sempre. */
sealed interface Selezione {
    val periodo: Periodo

    data class Mese(val anno: Int, val mese: Int) : Selezione { override val periodo get() = Periodo.Mese }
    data class Anno(val anno: Int) : Selezione { override val periodo get() = Periodo.Anno }
    data object Sempre : Selezione { override val periodo get() = Periodo.Sempre }

    val titolo: String
        get() = when (this) {
            is Mese -> "${MESI[mese - 1]} $anno"
            is Anno -> "$anno"
            Sempre -> "Sempre"
        }

    /** Inizio (compreso) e fine (esclusa) in millisecondi, ora locale. */
    val intervallo: LongRange
        get() {
            val z = Formati.zona()
            fun ms(d: LocalDate) = d.atStartOfDay(z).toInstant().toEpochMilli()
            return when (this) {
                is Mese -> ms(LocalDate.of(anno, mese, 1)) until ms(LocalDate.of(anno, mese, 1).plusMonths(1))
                is Anno -> ms(LocalDate.of(anno, 1, 1)) until ms(LocalDate.of(anno + 1, 1, 1))
                Sempre -> Long.MIN_VALUE until Long.MAX_VALUE
            }
        }

    /** Il mese o l'anno prima (-1) o dopo (+1). */
    fun sposta(passo: Int): Selezione = when (this) {
        is Mese -> LocalDate.of(anno, mese, 1).plusMonths(passo.toLong()).let { Mese(it.year, it.monthValue) }
        is Anno -> Anno(anno + passo)
        Sempre -> this
    }

    /** Il periodo è finito: si può fare il riepilogo. */
    fun concluso(adesso: Long = System.currentTimeMillis()) = this != Sempre && intervallo.last < adesso

    /** Il periodo contiene adesso: non si va avanti. */
    fun inCorso(adesso: Long = System.currentTimeMillis()) = adesso in intervallo

    fun contiene(c: CatturaGruppo) = c.dataOra in intervallo

    companion object {
        fun attuale(p: Periodo): Selezione {
            val oggi = LocalDate.now(Formati.zona())
            return when (p) {
                Periodo.Mese -> Mese(oggi.year, oggi.monthValue)
                Periodo.Anno -> Anno(oggi.year)
                Periodo.Sempre -> Sempre
            }
        }
    }
}

private val confronto = Collator.getInstance(Locale.ITALIAN)

/**
 * Classifica del periodo: tutti i membri, anche chi non ha preso niente. Pesci (rilasciati compresi),
 * poi chi ha preso l'ultimo pesce più di recente, poi il nome. [senza]: cattura da non contare.
 */
fun classificaDi(membri: List<PostoClassifica>, catture: List<CatturaGruppo>, s: Selezione, senza: String? = null): List<PostoClassifica> {
    val conti = membri.associate { it.profiloId to IntArray(2) }
    val ultime = mutableMapOf<String, Long>()
    for (c in catture) {
        val m = conti[c.profiloId] ?: continue
        if (c.id == senza || !s.contiene(c)) continue
        m[0] += c.numero
        if (c.numero > 0) {
            m[1]++
            ultime[c.profiloId] = maxOf(ultime[c.profiloId] ?: Long.MIN_VALUE, c.dataOra)
        }
    }
    return membri.map { p ->
        val m = conti.getValue(p.profiloId)
        p.copy(totale = m[0], catture = m[1], ultimaCattura = ultime[p.profiloId]?.let { Instant.ofEpochMilli(it).toString() })
    }.sortedWith(
        compareByDescending<PostoClassifica> { it.totale }
            .thenByDescending { ultime[it.profiloId] ?: Long.MIN_VALUE }
            .thenComparator { a, b -> confronto.compare(a.nome, b.nome) },
    )
}

/** Posizione con gli ex aequo allo stesso posto (0 se non c'è). */
fun posizioneIn(posti: List<PostoClassifica>, id: String?): Int {
    val p = posti.firstOrNull { it.profiloId == id } ?: return 0
    return 1 + posti.count { it.totale > p.totale }
}

/**
 * Chi è salito (+1) o sceso (-1) con l'ultima cattura registrata nel periodo; gli altri 0.
 * Si confronta la classifica di adesso con quella di prima di quella cattura.
 */
fun movimenti(membri: List<PostoClassifica>, catture: List<CatturaGruppo>, s: Selezione): Map<String, Int> {
    val ids = membri.map { it.profiloId }.toSet()
    val ultima = catture.filter { it.numero > 0 && s.contiene(it) && it.profiloId in ids }.maxByOrNull { it.creata }
        ?: return emptyMap()
    val ora = classificaDi(membri, catture, s)
    val prima = classificaDi(membri, catture, s, ultima.id)
    return ora.associate { p -> p.profiloId to Integer.signum(posizioneIn(prima, p.profiloId) - posizioneIn(ora, p.profiloId)) }
}

data class Barra(val etichetta: String, val valore: Int)

data class Numeri(
    val pesci: Int,
    val catture: Int,
    val specie: Int,
    val attivi: Int,
    val membri: Int,
    val rilasciati: Int,
    /** Pesci per settimana del mese, per mese dell'anno, o per anno. */
    val barre: List<Barra>,
    val titoloBarre: String,
    /** Le specie più prese, per numero di pesci. */
    val specieTop: List<Barra>,
)

private fun chiaveSpecie(c: CatturaGruppo) = c.specieId ?: "?" + (c.specieLibera ?: "").trim().lowercase()

fun numeri(membri: List<PostoClassifica>, catture: List<CatturaGruppo>, s: Selezione, nomeSpecie: (CatturaGruppo) -> String): Numeri {
    val ids = membri.map { it.profiloId }.toSet()
    val z = Formati.zona()
    val lista = catture.filter { it.numero > 0 && it.profiloId in ids && s.contiene(it) }
    fun giorno(c: CatturaGruppo) = Instant.ofEpochMilli(c.dataOra).atZone(z).toLocalDate()
    val (barre, titolo) = when (s) {
        is Selezione.Mese -> {
            val giorni = LocalDate.of(s.anno, s.mese, 1).lengthOfMonth()
            listOf(1 to 7, 8 to 14, 15 to 21, 22 to 28, 29 to giorni).filter { it.first <= giorni }.map { (da, a) ->
                Barra(if (da == a) "$da" else "$da–$a", lista.filter { giorno(it).dayOfMonth in da..a }.sumOf { it.numero })
            } to "Pesci per settimana"
        }
        is Selezione.Anno -> MESI.mapIndexed { i, m ->
            Barra(m.take(1), lista.filter { giorno(it).monthValue == i + 1 }.sumOf { it.numero })
        } to "Pesci per mese"
        Selezione.Sempre -> {
            val anni = lista.map { giorno(it).year }
            val oggi = LocalDate.now(z).year
            val primo = anni.minOrNull() ?: oggi
            (primo..maxOf(primo, oggi)).map { a -> Barra("$a", lista.filter { giorno(it).year == a }.sumOf { it.numero }) } to "Pesci per anno"
        }
    }
    val perSpecie = lista.groupBy(::chiaveSpecie).map { (_, l) -> Barra(nomeSpecie(l.first()), l.sumOf { it.numero }) }
    return Numeri(
        pesci = lista.sumOf { it.numero },
        catture = lista.size,
        specie = perSpecie.size,
        attivi = lista.map { it.profiloId }.distinct().size,
        membri = membri.size,
        rilasciati = lista.sumOf { minOf(it.rilasciati, it.numero) },
        barre = barre,
        titoloBarre = titolo,
        specieTop = perSpecie.sortedWith(compareByDescending<Barra> { it.valore }.thenComparator { a, b -> confronto.compare(a.etichetta, b.etichetta) }).take(5),
    )
}

/** Le specie diverse prese da una persona nel periodo. */
fun specieDi(catture: List<CatturaGruppo>, profilo: String?, s: Selezione) =
    catture.filter { it.numero > 0 && it.profiloId == profilo && s.contiene(it) }.map(::chiaveSpecie).distinct().size
