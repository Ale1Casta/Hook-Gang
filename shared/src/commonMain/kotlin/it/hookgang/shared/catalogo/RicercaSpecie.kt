package it.hookgang.shared.catalogo

/**
 * Filtra le specie per nome comune, nome scientifico, tecnica o esca.
 * Ignora maiuscole e accenti; più parole devono comparire tutte.
 * I risultati che corrispondono nel nome vengono prima.
 */
fun List<Specie>.cerca(testo: String): List<Specie> {
    val parole = normalizza(testo).split(' ').filter { it.isNotBlank() }
    if (parole.isEmpty()) return sortedBy { normalizza(it.nome) }

    return mapNotNull { specie ->
        val nome = normalizza(specie.nome + " " + specie.scientifico)
        val resto = normalizza(
            (specie.tecniche + specie.esche + specie.confusione).joinToString(" ")
        )
        val tutto = "$nome $resto"
        if (parole.all { it in tutto }) {
            val punteggio = if (parole.all { it in nome }) 0 else 1
            punteggio to specie
        } else {
            null
        }
    }
        .sortedWith(compareBy({ it.first }, { normalizza(it.second.nome) }))
        .map { it.second }
}

internal fun normalizza(s: String): String {
    val sb = StringBuilder(s.length)
    for (c in s.lowercase()) {
        sb.append(
            when (c) {
                'à', 'á', 'â', 'ä' -> 'a'
                'è', 'é', 'ê', 'ë' -> 'e'
                'ì', 'í', 'î', 'ï' -> 'i'
                'ò', 'ó', 'ô', 'ö' -> 'o'
                'ù', 'ú', 'û', 'ü' -> 'u'
                '\'', '’', '-', '(', ')', ',', '.' -> ' '
                else -> c
            }
        )
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}
