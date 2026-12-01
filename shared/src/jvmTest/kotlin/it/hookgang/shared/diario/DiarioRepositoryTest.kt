package it.hookgang.shared.diario

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import it.hookgang.shared.catalogo.Catalogo
import it.hookgang.shared.catalogo.SPECIE_SCONOSCIUTA
import it.hookgang.shared.catalogo.Specie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiarioRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder<DiarioDatabase>()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private var orologio = 1_000L
    private var contatore = 0
    private val repo = DiarioRepository(db.catture(), adesso = { orologio }, nuovoUuid = { "uuid-${++contatore}" })

    @AfterTest fun chiudi() = db.close()

    @Test
    fun salvaELeggeInOrdineDiData() = runTest {
        repo.salva(BozzaCattura(specieId = "spicara-maena", numero = 3, dataOra = 100))
        repo.salva(BozzaCattura(specieLibera = "  Sugarello ", numero = 1, dataOra = 200, luogo = "  "))
        val catture = repo.catture().first()
        assertEquals(listOf(200L, 100L), catture.map { it.dataOra })
        assertEquals("Sugarello", catture[0].specieLibera)
        assertNull(catture[0].luogo, "i campi vuoti diventano null")
    }

    @Test
    fun modificaMantieneUuidEDataDiCreazione() = runTest {
        val id = repo.salva(BozzaCattura(specieId = "spicara-maena", numero = 1, dataOra = 100))
        orologio = 5_000
        repo.salva(repo.leggi(id)!!.inBozza().copy(numero = 4, note = "corrette"))
        val c = repo.leggi(id)!!
        assertEquals(4, c.numero)
        assertEquals("uuid-1", c.uuid)
        assertEquals(1_000, c.creata)
        assertEquals(5_000, c.modificata)
        assertEquals(1, repo.catture().first().size)
    }

    @Test
    fun conSpecieDelCatalogoIlNomeLiberoVieneIgnorato() = runTest {
        val id = repo.salva(BozzaCattura(specieId = "spicara-maena", specieLibera = "menola", dataOra = 1))
        assertNull(repo.leggi(id)!!.specieLibera)
    }

    @Test
    fun bozzaNonValidaRifiutata() = runTest {
        assertEquals(ErroreBozza.SpecieMancante, BozzaCattura(specieLibera = " ", dataOra = 1).errore())
        assertEquals(ErroreBozza.NumeroNonValido, BozzaCattura(specieId = "x", numero = -1, dataOra = 1).errore())
        assertFailsWith<IllegalArgumentException> { repo.salva(BozzaCattura(dataOra = 1)) }
    }

    @Test
    fun uscitaSenzaCattureSiSalvaSenzaSpecieENonEntraNelRiepilogo() = runTest {
        repo.salva(BozzaCattura(specieId = "spicara-maena", numero = 2, dataOra = 100))
        val id = repo.salva(
            BozzaCattura(specieId = "x", numero = 0, lunghezzaCm = 12.0, rilasciati = true, luogo = "Diga", dataOra = 200)
        )
        val vuota = repo.leggi(id)!!
        assertTrue(vuota.senzaCatture)
        assertEquals(null, vuota.specieId)
        assertEquals(null, vuota.lunghezzaCm)
        assertEquals(false, vuota.rilasciati)
        assertEquals("Diga", vuota.luogo)
        assertEquals(listOf(2), repo.riepilogoPerSpecie().first().map { it.pesci })
    }

    @Test
    fun riepilogoSommaIPesciPerSpecie() = runTest {
        repo.salva(BozzaCattura(specieId = "spicara-maena", numero = 3, dataOra = 100))
        repo.salva(BozzaCattura(specieId = "spicara-maena", numero = 2, dataOra = 300))
        repo.salva(BozzaCattura(specieId = "lithognathus-mormyrus", numero = 1, dataOra = 200))
        repo.salva(BozzaCattura(specieLibera = "Sugarello", numero = 1, dataOra = 50))
        repo.salva(BozzaCattura(specieLibera = "sugarello ", numero = 2, dataOra = 60))

        val r = repo.riepilogoPerSpecie().first()
        val menola = r.first { it.specieId == "spicara-maena" }
        assertEquals(2, menola.catture)
        assertEquals(5, menola.pesci)
        assertEquals(300, menola.ultima)
        val sugarello = r.first { it.specieId == null }
        assertEquals(3, sugarello.pesci, "nomi liberi uguali a meno di maiuscole e spazi vanno insieme")
        assertEquals(3, r.size)
        assertEquals("spicara-maena", r.first().specieId, "ordinato per numero di pesci")
    }

    @Test
    fun leCattureDaSchedareSiColleganoAlCatalogoNuovo() = runTest {
        repo.salva(BozzaCattura(specieLibera = "sarago  Maggiore", numero = 2, dataOra = 10))
        val sconosciuta = repo.salva(BozzaCattura(specieLibera = SPECIE_SCONOSCIUTA, numero = 1, dataOra = 20, fotoPath = "/f.jpg"))
        repo.salva(BozzaCattura(specieLibera = "Pesce strano", numero = 1, dataOra = 30))
        assertTrue(repo.leggi(sconosciuta)!!.fotoCondivisa, "la foto di una specie sconosciuta si condivide d'ufficio")
        val uuidSconosciuta = repo.leggi(sconosciuta)!!.uuid
        orologio = 5_000

        val catalogo = Catalogo(
            versione = 2,
            specie = listOf(
                Specie("diplodus-sargus", "Sarago maggiore", alias = listOf("sarago")),
                Specie("sparus-aurata", "Orata", catture = listOf(uuidSconosciuta)),
            ),
        )
        assertEquals(2, repo.ricollega(catalogo))
        val perData = repo.catture().first().associateBy { it.dataOra }
        assertEquals("diplodus-sargus", perData[10]!!.specieId)
        assertNull(perData[10]!!.specieLibera)
        assertEquals("sparus-aurata", perData[20]!!.specieId)
        assertEquals(5_000, perData[20]!!.modificata, "cambiata: va rimandata al server")
        assertNull(perData[30]!!.specieId, "nome che il catalogo non conosce: resta da schedare")
        assertEquals(0, repo.ricollega(catalogo))
    }

    @Test
    fun luoghiRecentiSenzaDoppioniDalPiuRecente() = runTest {
        repo.salva(BozzaCattura(specieId = "x", dataOra = 1, luogo = "Diga Barcola"))
        repo.salva(BozzaCattura(specieId = "x", dataOra = 2, luogo = "Molo Audace"))
        repo.salva(BozzaCattura(specieId = "x", dataOra = 3, luogo = "Diga Barcola"))
        repo.salva(BozzaCattura(specieId = "x", dataOra = 4))
        assertEquals(listOf("Diga Barcola", "Molo Audace"), repo.luoghiRecenti().first())
    }

    @Test
    fun meteoAllegatoESpostatoDopoUnaModifica() = runTest {
        val id = repo.salva(BozzaCattura(specieId = "x", dataOra = 1_000, lat = 45.6, lon = 13.7))
        repo.salva(BozzaCattura(specieId = "x", dataOra = 1_000))
        assertEquals(listOf(id), repo.senzaMeteo(0).map { it.id }, "solo quelle con posizione")
        repo.allegaMeteo(id, "{}")
        assertTrue(repo.senzaMeteo(0).isEmpty())

        repo.salva(repo.leggi(id)!!.inBozza().copy(note = "solo una nota"))
        assertEquals("{}", repo.leggi(id)!!.meteoJson, "una nota non cambia il meteo")
        repo.salva(repo.leggi(id)!!.inBozza().copy(dataOra = 9_000))
        assertNull(repo.leggi(id)!!.meteoJson, "cambiando l'ora il meteo va riscaricato")
    }

    @Test
    fun spotSalvatiInOrdineAlfabetico() = runTest {
        val spot = db.spot()
        spot.inserisci(Spot(nome = "molo Audace", lat = 45.65, lon = 13.76, creato = 1))
        spot.inserisci(Spot(nome = "Diga Barcola", lat = 45.68, lon = 13.73, creato = 2))
        assertEquals(listOf("Diga Barcola", "molo Audace"), spot.tutti().first().map { it.nome })
    }

    @Test
    fun eliminaCattura() = runTest {
        val id = repo.salva(BozzaCattura(specieId = "x", dataOra = 1))
        repo.elimina(assertNotNull(repo.leggi(id)))
        assertTrue(repo.catture().first().isEmpty())
    }

    @Test
    fun avvisoSottoMisura() {
        val fragolino = Specie("pagellus-erythrinus", "Pagello fragolino", misuraMinimaCm = 15)
        val menola = Specie("spicara-maena", "Menola")
        assertNotNull(avvisoSottoMisura(fragolino, 13.5))
        assertNull(avvisoSottoMisura(fragolino, 15.0))
        assertNull(avvisoSottoMisura(fragolino, null))
        assertNull(avvisoSottoMisura(menola, 5.0), "nessuna minima, nessun avviso")
    }
}
