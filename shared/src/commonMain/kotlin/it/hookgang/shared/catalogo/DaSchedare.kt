package it.hookgang.shared.catalogo

/** Nome usato per "Non so la specie": la cattura ha la foto obbligatoria e condivisa, per riconoscerla. */
const val SPECIE_SCONOSCIUTA = "Specie sconosciuta"

/** Nome scritto a mano ridotto all'essenziale, per confrontarlo con nomi e nomi alternativi del catalogo. */
fun normalizzaNome(nome: String): String = nome.trim().lowercase().split(Regex("\\s+")).joinToString(" ")

/**
 * La specie del catalogo a cui collegare una cattura "da schedare": quella che la elenca tra le catture
 * riconosciute dalla foto, oppure quella con lo stesso nome (o un nome alternativo).
 */
fun Catalogo.specieDaSchedare(uuid: String, nomeLibero: String?): Specie? {
    specie.firstOrNull { uuid in it.catture }?.let { return it }
    if (nomeLibero.isNullOrBlank() || nomeLibero == SPECIE_SCONOSCIUTA) return null
    val n = normalizzaNome(nomeLibero)
    return specie.firstOrNull { s -> normalizzaNome(s.nome) == n || s.alias.any { normalizzaNome(it) == n } }
}

/**
 * Le catture del gruppo con una specie non ancora in catalogo, raggruppate per nome.
 * Ogni "Specie sconosciuta" fa gruppo a sé: ognuna è un pesce diverso da riconoscere dalla foto.
 */
object DaSchedare {
    /** Una cattura da schedare: quanto basta per l'elenco e per il testo da mandare. */
    data class Cattura(
        val uuid: String,
        val nome: String?,
        val persona: String,
        val numero: Int,
        val dataOra: Long,
        val urlFoto: String?,
    )

    data class Voce(val nome: String, val sconosciuta: Boolean, val catture: List<Cattura>) {
        val persone: List<String> get() = catture.map { it.persona }.distinct()
        val ultima: Long get() = catture.maxOf { it.dataOra }
        val conFoto: List<Cattura> get() = catture.filter { it.urlFoto != null }
    }

    fun raggruppa(catture: List<Cattura>): List<Voce> {
        val (sconosciute, conNome) = catture.partition { it.nome.isNullOrBlank() || it.nome == SPECIE_SCONOSCIUTA }
        val perNome = conNome.groupBy { normalizzaNome(it.nome!!) }.values.map { l ->
            // Il nome scritto più spesso, con le maiuscole di chi l'ha scritto.
            val nome = l.groupingBy { it.nome!!.trim() }.eachCount().maxByOrNull { it.value }!!.key
            Voce(nome, sconosciuta = false, catture = l.sortedByDescending { it.dataOra })
        }
        val singole = sconosciute.map { Voce(SPECIE_SCONOSCIUTA, sconosciuta = true, catture = listOf(it)) }
        return (perNome + singole).sortedByDescending { it.ultima }
    }

    /**
     * Il testo da mandare per aggiornare il catalogo: per ogni voce il nome, chi l'ha presa, quando,
     * gli identificativi delle catture (per collegarle alla scheda nuova) e i nomi delle foto allegate.
     * @param nomeFoto nome del file allegato per quella cattura, null se non ha foto
     */
    fun testo(voci: List<Voce>, gruppo: String, oggi: String, data: (Long) -> String, nomeFoto: (Cattura) -> String?): String =
        buildString {
            appendLine("Hook Gang · specie da schedare")
            appendLine("Gruppo: $gruppo · $oggi")
            appendLine()
            voci.forEachIndexed { i, v ->
                val pesci = v.catture.sumOf { it.numero }
                appendLine(
                    "${i + 1}. ${if (v.sconosciuta) "Specie sconosciuta (da riconoscere dalla foto)" else "\"${v.nome}\""}" +
                        " · ${v.catture.size} ${if (v.catture.size == 1) "cattura" else "catture"}, " +
                        "${if (pesci == 1) "1 pesce" else "$pesci pesci"} · ${v.persone.joinToString(", ")} · ultima ${data(v.ultima)}"
                )
                appendLine("   catture: ${v.catture.joinToString(", ") { it.uuid }}")
                val foto = v.catture.mapNotNull(nomeFoto)
                appendLine("   foto: ${if (foto.isEmpty()) "nessuna" else foto.joinToString(", ")}")
            }
        }
}
