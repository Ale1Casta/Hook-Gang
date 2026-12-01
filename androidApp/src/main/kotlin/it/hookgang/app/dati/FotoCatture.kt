package it.hookgang.app.dati

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Foto delle catture: le comprime a circa 200 KB (lato lungo 1600 px)
 * e le salva nella memoria interna dell'app, cartella files/foto.
 */
class FotoCatture(context: Context) {
    private val appContext = context.applicationContext
    private val cartella = File(appContext.filesDir, "foto").apply { mkdirs() }
    private val cartellaScatti = File(appContext.cacheDir, "scatti").apply { mkdirs() }

    /** File temporaneo dove la fotocamera salva lo scatto, con il suo Uri per l'app fotocamera. */
    fun nuovoScatto(): Pair<File, Uri> {
        val file = File(cartellaScatti, "scatto-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.foto", file)
        return file to uri
    }

    /** Comprime l'immagine indicata e restituisce il percorso del nuovo file, o null se non leggibile. */
    suspend fun importa(sorgente: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val limiti = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sorgente)?.use { BitmapFactory.decodeStream(it, null, limiti) }
            if (limiti.outWidth <= 0 || limiti.outHeight <= 0) return@runCatching null

            var campione = 1
            while (max(limiti.outWidth, limiti.outHeight) / (campione * 2) >= LATO_MAX) campione *= 2
            val opzioni = BitmapFactory.Options().apply { inSampleSize = campione }
            var bitmap = resolver.openInputStream(sorgente)?.use { BitmapFactory.decodeStream(it, null, opzioni) }
                ?: return@runCatching null

            val rotazione = resolver.openInputStream(sorgente)?.use { ExifInterface(it).rotationDegrees } ?: 0
            bitmap = ridimensionaERuota(bitmap, rotazione)

            val dati = comprimi(bitmap)
            bitmap.recycle()
            val destinazione = File(cartella, "${UUID.randomUUID()}.jpg")
            destinazione.writeBytes(dati)
            destinazione.absolutePath
        }.getOrNull()
    }

    /** Foto profilo: ritaglio quadrato al centro, 512 x 512, JPEG. Null se l'immagine non si legge. */
    suspend fun avatar(sorgente: Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val limiti = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sorgente)?.use { BitmapFactory.decodeStream(it, null, limiti) }
            if (limiti.outWidth <= 0 || limiti.outHeight <= 0) return@runCatching null
            var campione = 1
            while (minOf(limiti.outWidth, limiti.outHeight) / (campione * 2) >= LATO_AVATAR) campione *= 2
            val bitmap = resolver.openInputStream(sorgente)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = campione })
            } ?: return@runCatching null
            val rotazione = resolver.openInputStream(sorgente)?.use { ExifInterface(it).rotationDegrees } ?: 0
            val lato = minOf(bitmap.width, bitmap.height)
            val scala = LATO_AVATAR.toFloat() / lato
            val matrice = Matrix().apply {
                postScale(scala, scala)
                postRotate(rotazione.toFloat())
            }
            val quadrata = Bitmap.createBitmap(
                bitmap, (bitmap.width - lato) / 2, (bitmap.height - lato) / 2, lato, lato, matrice, true,
            )
            val out = ByteArrayOutputStream()
            quadrata.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (quadrata != bitmap) quadrata.recycle()
            bitmap.recycle()
            out.toByteArray()
        }.getOrNull()
    }

    /** Salva una foto scaricata dal server (già compressa) e restituisce il percorso del file. */
    suspend fun salva(jpeg: ByteArray): String? = withContext(Dispatchers.IO) {
        runCatching {
            val destinazione = File(cartella, "${UUID.randomUUID()}.jpg")
            destinazione.writeBytes(jpeg)
            destinazione.absolutePath
        }.getOrNull()
    }

    fun elimina(percorso: String?) {
        if (percorso == null) return
        val file = File(percorso)
        // Si cancellano solo i file nella cartella delle foto dell'app.
        if (file.parentFile == cartella) file.delete()
    }

    /** Svuota gli scatti temporanei della fotocamera. */
    fun pulisciScatti() {
        cartellaScatti.listFiles()?.forEach { it.delete() }
    }

    private fun ridimensionaERuota(bitmap: Bitmap, gradi: Int): Bitmap {
        val lato = max(bitmap.width, bitmap.height)
        val scala = if (lato > LATO_MAX) LATO_MAX.toFloat() / lato else 1f
        if (scala == 1f && gradi == 0) return bitmap
        val matrice = Matrix().apply {
            postScale(scala, scala)
            postRotate(gradi.toFloat())
        }
        val nuova = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrice, true)
        if (nuova != bitmap) bitmap.recycle()
        return nuova
    }

    private fun comprimi(bitmap: Bitmap): ByteArray {
        var qualita = 85
        while (true) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, qualita, out)
            if (out.size() <= BYTE_OBIETTIVO || qualita <= 50) return out.toByteArray()
            qualita = (qualita - 10).coerceAtLeast(50)
        }
    }

    private companion object {
        const val LATO_MAX = 1600
        const val LATO_AVATAR = 512
        val BYTE_OBIETTIVO = (220 * 1024f).roundToInt()
    }
}
