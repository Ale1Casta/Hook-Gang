package it.hookgang.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import it.hookgang.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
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

/** Cartella nella cache dove si scarica l'APK; è condivisa con l'installatore tramite il FileProvider. */
private fun cartellaAggiornamento(ctx: Context) = File(ctx.cacheDir, "aggiornamento")

/** L'APK è davvero Hook Gang ed è proprio la versione attesa (non una vecchia rimasta in cache)? */
private fun apkGiusto(ctx: Context, file: File, codice: Int): Boolean {
    val info = runCatching { ctx.packageManager.getPackageArchiveInfo(file.path, 0) }.getOrNull() ?: return false
    return info.packageName == ctx.packageName && PackageInfoCompat.getLongVersionCode(info) == codice.toLong()
}

/**
 * Scarica l'APK nella cache dell'app mostrando l'avanzamento (percentuale, o null se il server non
 * dice quanto è grande). Se c'è già, controllato, non lo riscarica. Lancia un'eccezione con un
 * messaggio da mostrare se qualcosa va storto.
 */
private suspend fun scaricaApk(ctx: Context, v: UltimaVersione, avanzamento: (Int?) -> Unit): File =
    withContext(Dispatchers.IO) {
        val cartella = cartellaAggiornamento(ctx).apply { mkdirs() }
        val dest = File(cartella, "HookGang-${v.codice}.apk")
        if (dest.exists() && apkGiusto(ctx, dest, v.codice)) return@withContext dest
        cartella.listFiles()?.forEach { it.delete() }

        val parziale = File(cartella, "scaricando.tmp")
        val c = URL(v.apk).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.useCaches = false
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("Il server ha risposto ${c.responseCode}.")
            val totale = c.contentLengthLong
            var letti = 0L
            var ultimo: Int? = -1
            c.inputStream.use { input ->
                parziale.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        letti += n
                        val p = if (totale > 0) (letti * 100 / totale).toInt() else null
                        if (p != ultimo) {
                            ultimo = p
                            withContext(Dispatchers.Main) { avanzamento(p) }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            parziale.delete()
            if (e is CancellationException) throw e
            throw IllegalStateException("Scaricamento non riuscito: controlla la connessione e riprova.", e)
        } finally {
            c.disconnect()
        }
        if (!parziale.renameTo(dest)) throw IllegalStateException("Non riesco a salvare il file scaricato.")
        if (!apkGiusto(ctx, dest, v.codice)) {
            dest.delete()
            throw IllegalStateException(
                "Il file scaricato non è la versione ${v.nome}: GitHub sta ancora dando quella vecchia. Riprova tra qualche minuto.",
            )
        }
        dest
    }

private sealed interface Fase {
    data object Avviso : Fase
    data class Scarico(val percentuale: Int?) : Fase
    /** APK scaricato e controllato, pronto da passare all'installatore di Android. */
    data class Pronto(val file: File, val nota: String? = null) : Fase
    data class Errore(val messaggio: String) : Fase
}

/**
 * Ogni volta che l'app torna in primo piano controlla su GitHub se c'è un APK più nuovo e, se sì,
 * mostra un avviso. "Aggiorna" scarica l'APK dentro l'app (niente browser), controlla che sia la
 * versione giusta e apre una sola volta l'installatore di Android; finché è aperto non ne parte un
 * altro. "Più tardi" nasconde l'avviso fino al prossimo avvio dell'app.
 */
@Composable
fun AvvisoAggiornamento() {
    val contesto = LocalContext.current
    var nuova by remember { mutableStateOf<UltimaVersione?>(null) }
    var rimandato by remember { mutableStateOf(false) }
    var fase by remember { mutableStateOf<Fase>(Fase.Avviso) }
    var scaricamento by remember { mutableStateOf<Job?>(null) }
    var installatoreAperto by remember { mutableStateOf(false) }
    var aspettoPermesso by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val installatore = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { esito ->
        installatoreAperto = false
        val f = fase as? Fase.Pronto ?: return@rememberLauncherForActivityResult
        fase = when (esito.resultCode) {
            // Se l'installazione riesce Android chiude l'app: arrivare qui con OK è raro.
            Activity.RESULT_OK -> f.copy(nota = null)
            Activity.RESULT_CANCELED -> f.copy(nota = "Installazione annullata. Puoi riprovare quando vuoi.")
            else -> {
                val codice = esito.data?.getIntExtra("android.intent.extra.INSTALL_RESULT", 0) ?: 0
                f.copy(nota = "Android non è riuscito a installare l'aggiornamento (errore $codice). Riprova.")
            }
        }
    }

    fun puoInstallare() = contesto.packageManager.canRequestPackageInstalls()

    fun apriInstallatore(file: File) {
        if (installatoreAperto) return
        if (!puoInstallare()) {
            // La prima volta Android chiede di consentire a Hook Gang di installare app.
            aspettoPermesso = true
            contesto.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${contesto.packageName}")),
            )
            return
        }
        aspettoPermesso = false
        val uri = FileProvider.getUriForFile(contesto, "${contesto.packageName}.foto", file)
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        installatoreAperto = true
        runCatching { installatore.launch(intent) }.onFailure {
            installatoreAperto = false
            fase = Fase.Errore("Non riesco ad aprire l'installatore di Android.")
        }
    }

    fun scarica(v: UltimaVersione) {
        if (scaricamento?.isActive == true) return
        fase = Fase.Scarico(null)
        scaricamento = scope.launch {
            try {
                val file = scaricaApk(contesto, v) { fase = Fase.Scarico(it) }
                fase = Fase.Pronto(file)
                apriInstallatore(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fase = Fase.Errore(e.message ?: "Scaricamento non riuscito.")
            }
        }
    }

    val ciclo = LocalLifecycleOwner.current
    LaunchedEffect(ciclo) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Tornando dalle impostazioni col permesso appena dato, l'installazione parte da sola.
            val pronto = fase as? Fase.Pronto
            if (aspettoPermesso && pronto != null && puoInstallare()) apriInstallatore(pronto.file)
            if (rimandato) return@repeatOnLifecycle
            val ultima = leggiUltimaVersione() ?: return@repeatOnLifecycle
            if (ultima.codice > BuildConfig.VERSION_CODE) {
                if (ultima != nuova) {
                    nuova = ultima
                    fase = Fase.Avviso
                }
            } else {
                // Già aggiornata: via l'APK rimasto nella cache.
                withContext(Dispatchers.IO) { cartellaAggiornamento(contesto).deleteRecursively() }
            }
        }
    }

    val v = nuova ?: return
    if (rimandato) return
    val piuTardi = {
        scaricamento?.cancel()
        rimandato = true
    }

    when (val f = fase) {
        Fase.Avviso -> AlertDialog(
            onDismissRequest = piuTardi,
            title = { Text("Aggiornamento disponibile") },
            text = {
                Text(
                    "È uscita la versione ${v.nome} di Hook Gang (tu hai la ${BuildConfig.VERSION_NAME}). " +
                        "L'app la scarica e la installa sopra quella attuale: catture e impostazioni restano.",
                )
            },
            confirmButton = { TextButton(onClick = { scarica(v) }) { Text("Aggiorna") } },
            dismissButton = { TextButton(onClick = piuTardi) { Text("Più tardi") } },
        )

        is Fase.Scarico -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Scarico la versione ${v.nome}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val p = f.percentuale
                    if (p == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(progress = { p / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    Text(if (p == null) "Scaricamento in corso…" else "$p%")
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = piuTardi) { Text("Annulla") } },
        )

        is Fase.Pronto -> AlertDialog(
            onDismissRequest = piuTardi,
            title = { Text("Pronta da installare") },
            text = {
                Text(
                    f.nota ?: if (aspettoPermesso && !puoInstallare()) {
                        "Per installare l'aggiornamento Android chiede di consentire a Hook Gang di installare app: " +
                            "attiva \"Consenti da questa fonte\" e torna qui."
                    } else {
                        "La versione ${v.nome} è scaricata e controllata. Premi Installa e conferma nella schermata di Android."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { apriInstallatore(f.file) }, enabled = !installatoreAperto) { Text("Installa") }
            },
            dismissButton = { TextButton(onClick = piuTardi) { Text("Più tardi") } },
        )

        is Fase.Errore -> AlertDialog(
            onDismissRequest = piuTardi,
            title = { Text("Aggiornamento non riuscito") },
            text = { Text(f.messaggio) },
            confirmButton = { TextButton(onClick = { scarica(v) }) { Text("Riprova") } },
            dismissButton = { TextButton(onClick = piuTardi) { Text("Più tardi") } },
        )
    }
}
