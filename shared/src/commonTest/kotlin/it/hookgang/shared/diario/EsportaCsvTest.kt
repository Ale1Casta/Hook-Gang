package it.hookgang.shared.diario

import it.hookgang.shared.catalogo.Specie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EsportaCsvTest {
    private val menola = Specie("spicara-maena", "Menola", "Spicara maena")

    private fun cattura(id: Long, dataOra: Long, specieId: String? = "spicara-maena", libera: String? = null, note: String? = null) = Cattura(
        id = id, uuid = "u$id", specieId = specieId, specieLibera = libera, numero = 3, dataOra = dataOra,
        lat = 45.683412, lon = 13.756321, luogo = "Diga; Barcola", esca = "Coreano", note = note,
        lunghezzaCm = 14.5, rilasciati = true, fotoPath = "/foto/a.jpg", fotoCondivisa = true, posizioneCondivisa = true,
        meteoJson = """{"oraRiferimento":0,"ventoKn":12.4,"pressione":1027.6,"tendenzaPressione":-1.25,"mareaCrescente":false,"faseLunare":0.5,"indiceAttivita":56}""",
        creata = 1, modificata = 1,
    )

    private fun csv(vararg c: Cattura) =
        EsportaCsv.crea(c.toList(), { if (it == menola.id) menola else null }, { "d$it" }, { "o$it" })

    @Test
    fun unaRigaPerCatturaInOrdineDiData() {
        val righe = csv(cattura(2, 2000), cattura(1, 1000)).trimEnd().split("\r\n")
        assertEquals(3, righe.size)
        assertEquals(EsportaCsv.COLONNE.joinToString(";"), righe[0])
        assertTrue(righe[1].startsWith("d1000;o1000;Menola;Spicara maena;;3;sì;14,5;"))
        assertTrue(righe[2].startsWith("d2000;"))
    }

    @Test
    fun campiConPuntoEVirgolaTraVirgoletteENumeriAllaItaliana() {
        val r = csv(cattura(1, 1000)).trimEnd().split("\r\n")[1].split(";")
        // "Diga; Barcola" diventa "\"Diga" + " Barcola\"" dopo lo split ingenuo: controllo il testo grezzo.
        assertTrue(csv(cattura(1, 1000)).contains(";\"Diga; Barcola\";45,683412;13,756321;"))
        assertTrue(r.contains("12") && r.contains("1028") && r.contains("-1,3") && r.contains("calante") && r.contains("Luna piena") && r.contains("56"))
    }

    @Test
    fun specieDaSchedareENotaDiImportazioneTolta() {
        val r = csv(cattura(1, 1000, specieId = null, libera = "Sarago", note = DiarioRepository.SEGNO_IMPORT)).trimEnd().split("\r\n")[1]
        assertTrue(r.startsWith("d1000;o1000;Sarago;;sì;"))
        assertTrue(!r.contains(DiarioRepository.SEGNO_IMPORT))
    }

    @Test
    fun uscitaSenzaCatture() {
        val r = csv(cattura(1, 1000, specieId = null).copy(numero = 0, rilasciati = false)).trimEnd().split("\r\n")[1]
        assertTrue(r.startsWith("d1000;o1000;Nessuna cattura;;;0;;"))
    }

    @Test
    fun bozzaSenzaCattureValidaSenzaSpecie() {
        assertEquals(null, BozzaCattura(dataOra = 1, numero = 0).errore())
        assertEquals(ErroreBozza.SpecieMancante, BozzaCattura(dataOra = 1, numero = 1).errore())
        assertEquals(ErroreBozza.NumeroNonValido, BozzaCattura(dataOra = 1, numero = -1).errore())
    }

    @Test
    fun numeriSenzaZeriInutili() {
        assertEquals("3", EsportaCsv.numero(3.0, 1))
        assertEquals("14,5", EsportaCsv.numero(14.5, 1))
        assertEquals("-0,4", EsportaCsv.numero(-0.37, 1))
        assertEquals("0", EsportaCsv.numero(-0.01, 1))
        assertEquals("", EsportaCsv.numero(null, 1))
    }
}
