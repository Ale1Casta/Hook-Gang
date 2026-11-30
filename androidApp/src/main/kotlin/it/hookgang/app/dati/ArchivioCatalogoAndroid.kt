package it.hookgang.app.dati

import android.content.Context
import it.hookgang.shared.catalogo.CatalogoArchivio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Cache di un file scaricato da GitHub nella memoria interna dell'app (non serve nessun permesso)
 * e copia inclusa negli asset, generata in fase di build dalla cartella del repository.
 * Usato per catalogo/specie.json e config/indice.json.
 */
class ArchivioCatalogoAndroid(
    context: Context,
    private val cartella: String = "catalogo",
    private val nomeFile: String = "specie.json",
) : CatalogoArchivio {
    private val appContext = context.applicationContext
    private val fileCache = File(appContext.filesDir, "$cartella/$nomeFile")

    override suspend fun leggiCache(): String? = withContext(Dispatchers.IO) {
        if (fileCache.isFile) fileCache.readText() else null
    }

    override suspend fun scriviCache(json: String) = withContext(Dispatchers.IO) {
        fileCache.parentFile?.mkdirs()
        // Scrittura su file temporaneo e poi rinomina: un'interruzione non lascia un file a metà.
        val tmp = File(fileCache.parentFile, "$nomeFile.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(fileCache)) {
            fileCache.delete()
            tmp.renameTo(fileCache)
        }
        Unit
    }

    override suspend fun leggiIncluso(): String? = withContext(Dispatchers.IO) {
        try {
            appContext.assets.open("$cartella/$nomeFile").bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            null
        }
    }

    companion object {
        /** Indirizzo per Coil di una foto inclusa negli asset, per esempio "img/menola.jpg". */
        fun urlFotoInclusa(foto: String) = "file:///android_asset/catalogo/$foto"
    }
}
