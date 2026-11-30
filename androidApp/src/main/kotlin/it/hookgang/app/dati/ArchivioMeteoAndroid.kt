package it.hookgang.app.dati

import android.content.Context
import it.hookgang.shared.meteo.MeteoArchivio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Ultima previsione scaricata, per mostrarla anche senza rete. */
class ArchivioMeteoAndroid(context: Context) : MeteoArchivio {
    private val file = File(context.applicationContext.filesDir, "meteo/ultima.json")

    override suspend fun leggi(): String? = withContext(Dispatchers.IO) {
        if (file.isFile) file.readText() else null
    }

    override suspend fun scrivi(json: String) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "ultima.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
        Unit
    }
}
