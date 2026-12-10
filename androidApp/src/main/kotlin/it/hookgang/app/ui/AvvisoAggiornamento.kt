package it.hookgang.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.LaunchedEffect
import it.hookgang.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Versione più recente pubblicata in download/versione-app.json, con l'indirizzo del suo APK.
 * L'APK ha un nome diverso per ogni versione (HookGang-<codice>.apk): con il nome fisso GitHub
 * poteva servire per qualche minuto quello vecchio dalla cache, e si reinstallava la versione precedente.
 */
private data class UltimaVersione(val codice: Int, val nome: String, val apk: String)

private suspend fun leggiUltimaVersione(): UltimaVersione? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(BuildConfig.VERSIONE_APP_URL + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.useCaches = false
        try {
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val percorso = j.optString("apk")
            val apk = if (percorso.isNotBlank()) BuildConfig.VERSIONE_APP_URL.substringBefore("download/") + percorso else BuildConfig.APK_URL
            UltimaVersione(j.getInt("versionCode"), j.optString("versionName"), apk)
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

/**
 * Ogni volta che l'app torna in primo piano controlla su GitHub se c'è un APK più nuovo e,
 * se sì, mostra un avviso con il bottone per scaricarlo. "Più tardi" lo nasconde fino al
 * prossimo avvio dell'app.
 */
@Composable
fun AvvisoAggiornamento() {
    var nuova by remember { mutableStateOf<UltimaVersione?>(null) }
    var rimandato by remember { mutableStateOf(false) }
    val ciclo = LocalLifecycleOwner.current
    LaunchedEffect(ciclo) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (!rimandato) leggiUltimaVersione()?.let { if (it.codice > BuildConfig.VERSION_CODE) nuova = it }
        }
    }
    val v = nuova ?: return
    if (rimandato) return
    val contesto = LocalContext.current
    AlertDialog(
        onDismissRequest = { rimandato = true },
        title = { Text("Aggiornamento disponibile") },
        text = {
            Text(
                "È uscita la versione ${v.nome} di Hook Gang (tu hai la ${BuildConfig.VERSION_NAME}). " +
                    "Scarica il nuovo APK e installalo sopra quello attuale: catture e impostazioni restano.",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                contesto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(v.apk)))
            }) { Text("Scarica") }
        },
        dismissButton = { TextButton(onClick = { rimandato = true }) { Text("Più tardi") } },
    )
}
