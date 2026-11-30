package it.hookgang.shared.diario

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Le catture salvate con la versione 1 dell'app devono restare dopo l'aggiornamento.
 * Crea un database identico a quello della v1 (dallo schema esportato) e lo apre con la versione attuale.
 */
class MigrazioneTest {

    private fun sqlVersione(versione: Int): List<String> {
        val schema = Json.parseToJsonElement(
            File("schemas/it.hookgang.shared.diario.DiarioDatabase/$versione.json").readText()
        ).jsonObject["database"]!!.jsonObject
        val hash = schema["identityHash"]!!.jsonPrimitive.content
        val tabelle = schema["entities"]!!.jsonArray.flatMap { e ->
            val o = e.jsonObject
            val nome = o["tableName"]!!.jsonPrimitive.content
            listOf(o["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", nome)) +
                (o["indices"]?.jsonArray?.map { it.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", nome) }
                    ?: emptyList())
        }
        return tabelle + schema["setupQueries"]!!.jsonArray.map { it.jsonPrimitive.content } +
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$hash')" +
            "PRAGMA user_version = $versione"
    }

    @Test
    fun daVersione1AVersioneAttualeLeCattureRestano() = runTest {
        val file = File.createTempFile("diario-v1", ".db").apply { delete(); deleteOnExit() }

        BundledSQLiteDriver().open(file.absolutePath).use { db ->
            sqlVersione(1).forEach { db.execSQL(it) }
            db.execSQL(
                """INSERT INTO catture (uuid, specieId, specieLibera, numero, dataOra, rilasciati,
                   fotoCondivisa, posizioneCondivisa, creata, modificata, luogo)
                   VALUES ('u1', 'spicara-maena', NULL, 3, 1000, 0, 0, 0, 1, 1, 'Diga Barcola')"""
            )
        }

        val nuovo = Room.databaseBuilder<DiarioDatabase>(name = file.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        try {
            val catture = nuovo.catture().tutte().first()
            assertEquals(1, catture.size)
            assertEquals(3, catture[0].numero)
            assertEquals("Diga Barcola", catture[0].luogo)
            assertTrue(nuovo.spot().tutti().first().isEmpty(), "la tabella spot esiste ed è vuota")
        } finally {
            nuovo.close()
        }
    }
}
