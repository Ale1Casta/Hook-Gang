package it.hookgang.app.dati

import android.content.Context
import it.hookgang.shared.gruppo.ArchivioCopie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Le copie dei dati del gruppo (catture, reazioni e commenti) in file privati dell'app, uno per chiave.
 * Si scrive prima in un file temporaneo e poi lo si rinomina: un'app chiusa a metà non lascia file rotti.
 */
class ArchivioCopieAndroid(context: Context) : ArchivioCopie {
    private val cartella = File(context.applicationContext.filesDir, "copie-gruppo")

    private fun file(chiave: String) = File(cartella, chiave.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    override suspend fun leggi(chiave: String): String? = withContext(Dispatchers.IO) {
        file(chiave).takeIf { it.isFile }?.readText()
    }

    override suspend fun scrivi(chiave: String, testo: String) = withContext(Dispatchers.IO) {
        cartella.mkdirs()
        val f = file(chiave)
        val tmp = File(cartella, f.name + ".tmp")
        tmp.writeText(testo)
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
        Unit
    }

    override suspend fun svuota() = withContext(Dispatchers.IO) {
        cartella.deleteRecursively()
        Unit
    }
}
