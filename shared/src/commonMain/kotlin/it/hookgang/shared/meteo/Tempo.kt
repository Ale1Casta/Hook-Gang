package it.hookgang.shared.meteo

/**
 * Tipo di tempo dai codici WMO di Open-Meteo: descrizione in italiano ed emoji.
 * La web app ha la stessa tabella in web/src/dati/tempo.ts.
 */
object Tempo {
    fun descrizione(codice: Int?): String? = when (codice) {
        null -> null
        0 -> "Sereno"
        1 -> "Poco nuvoloso"
        2 -> "Parzialmente nuvoloso"
        3 -> "Coperto"
        45, 48 -> "Nebbia"
        51, 53 -> "Pioviggine"
        55 -> "Pioviggine fitta"
        56, 57 -> "Pioviggine gelata"
        61 -> "Pioggia debole"
        63 -> "Pioggia"
        65 -> "Pioggia forte"
        66, 67 -> "Pioggia gelata"
        71 -> "Neve debole"
        73 -> "Neve"
        75 -> "Neve forte"
        77 -> "Nevischio"
        80 -> "Rovesci deboli"
        81 -> "Rovesci"
        82 -> "Rovesci violenti"
        85, 86 -> "Rovesci di neve"
        95 -> "Temporale"
        96, 99 -> "Temporale con grandine"
        else -> null
    }

    fun emoji(codice: Int?, diGiorno: Boolean = true): String? = when (codice) {
        null -> null
        0 -> if (diGiorno) "☀️" else "🌙"
        1 -> if (diGiorno) "🌤️" else "🌙"
        2 -> if (diGiorno) "⛅" else "☁️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 56, 57, 80, 81 -> if (diGiorno) "🌦️" else "🌧️"
        61, 63, 65, 66, 67, 82 -> "🌧️"
        71, 73, 75, 77, 85, 86 -> "🌨️"
        95, 96, 99 -> "⛈️"
        else -> null
    }

    /** Gravità per riassumere una giornata: conta il momento peggiore, come fa Open-Meteo. */
    private fun gravita(codice: Int): Int = when (codice) {
        in 95..99 -> 90
        in 71..86 -> if (codice in 80..82) 60 + codice - 80 else 70
        in 61..67 -> 50 + codice - 61
        in 51..57 -> 40
        45, 48 -> 30
        else -> codice // 0–3
    }

    /** Codice che riassume le ore di luce della giornata (dalle 7 alle 20): il tempo peggiore. */
    fun delGiorno(ore: List<OraMeteo>, ora: (OraMeteo) -> Int): Int? =
        ore.filter { ora(it) in 7..20 }.ifEmpty { ore }.mapNotNull { it.codiceTempo }.maxByOrNull(::gravita)
}
