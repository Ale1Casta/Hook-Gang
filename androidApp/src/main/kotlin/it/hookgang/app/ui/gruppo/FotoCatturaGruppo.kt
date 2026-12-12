package it.hookgang.app.ui.gruppo

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import it.hookgang.app.HookGangApplication
import it.hookgang.shared.gruppo.CatturaGruppo

/**
 * La foto condivisa di una cattura del gruppo. Il link si chiede al server solo quando la foto si
 * mostra (insieme alle altre che compaiono nello stesso momento) e vale 50 minuti; finché non c'è
 * resta lo sfondo di [modifier]. [software]: per le immagini da salvare o condividere come foto.
 * [onCaricata]: appena arrivata, con le sue dimensioni.
 */
@Composable
fun FotoCatturaGruppo(
    c: CatturaGruppo,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    software: Boolean = false,
    onCaricata: ((androidx.compose.ui.geometry.Size) -> Unit)? = null,
) {
    if (c.fotoPath == null) return
    val contesto = LocalContext.current
    val classifica = (contesto.applicationContext as HookGangApplication).classifica
    val chiave = "${c.fotoPath}#${c.aggiornata}"
    var url by remember(chiave) { mutableStateOf(classifica.linkInMemoria(c)) }
    LaunchedEffect(chiave) { if (url == null) url = classifica.linkFoto(c) }
    val richiesta = remember(url, chiave, software) {
        url?.let {
            ImageRequest.Builder(contesto).data(it).apply {
                // Il link cambia ogni ora, la foto no: la si ritrova nella cache dell'app con la sua chiave
                // (che cambia se la cattura viene modificata; senza novita.sql si usa il link).
                if (c.aggiornata > 0) memoryCacheKey(chiave).diskCacheKey(chiave)
                if (software) allowHardware(false)
            }.build()
        }
    }
    if (richiesta != null) {
        AsyncImage(
            model = richiesta, contentDescription = contentDescription, contentScale = contentScale, modifier = modifier,
            onSuccess = { onCaricata?.invoke(it.painter.intrinsicSize) },
        )
    } else {
        Box(modifier)
    }
}
