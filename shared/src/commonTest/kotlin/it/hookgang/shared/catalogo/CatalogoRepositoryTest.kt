package it.hookgang.shared.catalogo

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class CatalogoRepositoryTest {

    private class ArchivioFinto(
        var cache: String? = null,
        val incluso: String? = null,
    ) : CatalogoArchivio {
        override suspend fun leggiCache() = cache
        override suspend fun scriviCache(json: String) { cache = json }
        override suspend fun leggiIncluso() = incluso
    }

    private fun catalogo(versione: Int, vararg nomi: String) =
        """{"versione":$versione,"specie":[${nomi.joinToString(",") { """{"id":"$it","nome":"$it"}""" }}]}"""

    private fun repo(archivio: CatalogoArchivio, versioneRemota: Int, specieRemote: String, richieste: MutableList<String>) =
        CatalogoRepository(
            urlBase = "https://esempio/catalogo/",
            archivio = archivio,
            http = HttpClient(MockEngine { req ->
                richieste += req.url.encodedPath
                when {
                    req.url.encodedPath.endsWith("versione.json") -> respond("""{"versione":$versioneRemota}""")
                    req.url.encodedPath.endsWith("specie.json") -> respond(specieRemote)
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }),
        )

    @Test
    fun senzaReteUsaLaCopiaInclusa() = runTest {
        val r = CatalogoRepository(
            "https://esempio/catalogo/",
            ArchivioFinto(incluso = catalogo(1, "menola")),
            HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }),
        )
        val esito = r.aggiorna()
        assertIs<StatoAggiornamento.Errore>(esito)
        assertEquals(OrigineCatalogo.INCLUSO, r.stato.value.origine)
        assertEquals(1, r.stato.value.catalogo?.specie?.size)
    }

    @Test
    fun stessaVersioneNonScaricaIlCatalogo() = runTest {
        val richieste = mutableListOf<String>()
        val r = repo(ArchivioFinto(incluso = catalogo(2, "menola")), 2, catalogo(2, "x"), richieste)
        assertIs<StatoAggiornamento.GiaAggiornato>(r.aggiorna())
        assertEquals(listOf("/catalogo/versione.json"), richieste)
    }

    @Test
    fun versioneNuovaScaricaESalvaInCache() = runTest {
        val richieste = mutableListOf<String>()
        val archivio = ArchivioFinto(incluso = catalogo(1, "menola"))
        val r = repo(archivio, 2, catalogo(2, "menola", "tanuta"), richieste)
        val esito = r.aggiorna()
        assertEquals(StatoAggiornamento.Aggiornato(1, 2), esito)
        assertEquals(OrigineCatalogo.RETE, r.stato.value.origine)
        assertEquals(2, r.stato.value.catalogo?.specie?.size)
        assertEquals(catalogo(2, "menola", "tanuta"), archivio.cache)
    }

    @Test
    fun cachePiuNuovaVinceSullaCopiaInclusa() = runTest {
        val r = repo(
            ArchivioFinto(cache = catalogo(3, "a", "b", "c"), incluso = catalogo(1, "a")),
            3, "", mutableListOf(),
        )
        r.caricaLocale()
        assertEquals(OrigineCatalogo.CACHE, r.stato.value.origine)
        assertEquals(3, r.stato.value.catalogo?.versione)
    }

    @Test
    fun fileRemotoRottoNonSovrascriveLaCache() = runTest {
        val archivio = ArchivioFinto(cache = catalogo(1, "menola"))
        val r = repo(archivio, 2, "{ non è json", mutableListOf())
        assertIs<StatoAggiornamento.Errore>(r.aggiorna())
        assertEquals(catalogo(1, "menola"), archivio.cache)
        assertEquals(1, r.stato.value.catalogo?.versione)
    }

    @Test
    fun urlFotoUnisceBaseEPercorso() {
        val r = CatalogoRepository("https://esempio/catalogo/", ArchivioFinto())
        assertEquals("https://esempio/catalogo/img/menola.jpg", r.urlFoto(Specie("m", "Menola", foto = "img/menola.jpg")))
        assertNull(r.urlFoto(Specie("x", "X")))
    }
}
