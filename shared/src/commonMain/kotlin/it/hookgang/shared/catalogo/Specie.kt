package it.hookgang.shared.catalogo

import kotlinx.serialization.Serializable

/** Contenuto di catalogo/specie.json. */
@Serializable
data class Catalogo(
    val versione: Int,
    val specie: List<Specie> = emptyList(),
)

/** Coefficienti della relazione lunghezza-peso: peso (g) = a × L(cm)^b. */
@Serializable
data class PesoLunghezza(val a: Double, val b: Double)

/** Contenuto di catalogo/versione.json: serve a sapere se scaricare il catalogo senza scaricarlo tutto. */
@Serializable
data class VersioneCatalogo(val versione: Int)

/**
 * Una scheda del catalogo. I campi oltre a id e nome sono facoltativi,
 * così una scheda nuova o incompleta non blocca la lettura del file.
 */
@Serializable
data class Specie(
    val id: String,
    val nome: String,
    val scientifico: String = "",
    /** Percorso relativo alla cartella catalogo/, per esempio "img/menola.jpg". */
    val foto: String? = null,
    val descrizione: String? = null,
    val riconoscimento: List<String> = emptyList(),
    val confusione: List<String> = emptyList(),
    /** Taglia comune [min, max] in cm. */
    val tagliaComuneCm: List<Int> = emptyList(),
    val tagliaMaxCm: Int? = null,
    /**
     * Relazione lunghezza-peso di FishBase: peso (g) = a × lunghezza totale (cm) ^ b.
     * Serve a stimare il peso dalla misura e il peso tipico della specie.
     */
    val pesoLunghezza: PesoLunghezza? = null,
    /** null = nessuna misura minima di legge. */
    val misuraMinimaCm: Int? = null,
    /** Specie protetta: non si può tenere, va liberata. */
    val protetta: Boolean = false,
    /** Regole speciali oltre la misura minima (protezione, limiti di numero, fermi), a parole. */
    val regole: String? = null,
    /** Pericoli quando la si maneggia o la si mangia (spine, veleno, denti) e cosa fare. */
    val attenzione: String? = null,
    val habitat: String? = null,
    /** Descrizione a parole del periodo migliore. */
    val periodo: String? = null,
    /** Mesi migliori, 1 = gennaio. */
    val mesiMigliori: List<Int> = emptyList(),
    val riproduzione: String? = null,
    val tecniche: List<String> = emptyList(),
    val consigli: List<String> = emptyList(),
    val esche: List<String> = emptyList(),
    val cucina: String? = null,
    /** Altri nomi con cui la si scrive nel diario ("sarago", "sarago maggiore"): le catture così si collegano da sole. */
    val alias: List<String> = emptyList(),
    /** Identificativi delle catture "da schedare" riconosciute dalla foto come questa specie. */
    val catture: List<String> = emptyList(),
) {
    val tagliaComuneTesto: String?
        get() = when {
            tagliaComuneCm.size >= 2 -> "${tagliaComuneCm[0]}–${tagliaComuneCm[1]} cm" +
                (tagliaMaxCm?.let { " (max ~$it cm)" } ?: "")
            tagliaComuneCm.size == 1 -> "${tagliaComuneCm[0]} cm"
            else -> tagliaMaxCm?.let { "max ~$it cm" }
        }

    /** Nomi alternativi da mostrare: senza i plurali (tordi, branzini) e i doppioni del nome. */
    val altriNomi: List<String>
        get() {
            fun radice(t: String) = t.lowercase().trim().split(' ').filter { it.isNotEmpty() }.joinToString(" ") { it.dropLast(1) }
            val visti = mutableSetOf(radice(nome))
            return alias.filter { visti.add(radice(it)) }
        }

    val misuraMinimaTesto: String
        get() = if (protetta) "Protetta: si libera" else misuraMinimaCm?.let { "$it cm" } ?: "Nessuna"
}
