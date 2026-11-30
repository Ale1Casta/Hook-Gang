package it.hookgang.app.ui.catalogo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import it.hookgang.app.dati.ArchivioCatalogoAndroid
import it.hookgang.shared.catalogo.Specie

/**
 * Foto di una specie: prima quella su GitHub (Coil la tiene nella sua cache su disco,
 * quindi dopo la prima volta si vede anche offline), poi la copia inclusa nell'app.
 */
@Composable
fun FotoSpecie(
    specie: Specie,
    urlRete: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val foto = specie.foto
    if (foto == null) {
        Segnaposto(modifier)
        return
    }
    SubcomposeAsyncImage(
        model = urlRete ?: ArchivioCatalogoAndroid.urlFotoInclusa(foto),
        contentDescription = specie.nome,
        contentScale = contentScale,
        modifier = modifier,
        loading = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh)) },
        error = {
            AsyncImage(
                model = ArchivioCatalogoAndroid.urlFotoInclusa(foto),
                contentDescription = specie.nome,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
                error = null,
            )
        },
    )
}

@Composable
private fun Segnaposto(modifier: Modifier) {
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Phishing, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}
