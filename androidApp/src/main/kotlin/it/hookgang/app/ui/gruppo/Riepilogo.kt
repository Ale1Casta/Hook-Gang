package it.hookgang.app.ui.gruppo

import android.content.ContentValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.tema.LocalVetro
import it.hookgang.shared.diario.Peso
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.PostoClassifica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * Il riepilogo personale del mese (o dell'anno), a tutto schermo: la carta si salva come immagine
 * per condividerla o tenerla in galleria. Chiara o scura come il tema dell'app, con l'onda in fondo.
 */
@Composable
fun RiepilogoDialog(
    sel: Selezione,
    gruppo: String,
    io: String?,
    membri: List<PostoClassifica>,
    catture: List<CatturaGruppo>,
    vm: GruppoViewModel,
    onChiudi: () -> Unit,
) {
    val contesto = LocalContext.current
    val scope = rememberCoroutineScope()
    val livello = rememberGraphicsLayer()
    var occupato by remember { mutableStateOf(false) }
    val nomeFile = "hook-gang-${sel.titolo.lowercase().replace(' ', '-')}.png"

    fun immagine(azione: suspend (Bitmap) -> Unit) {
        if (occupato) return
        occupato = true
        scope.launch {
            runCatching {
                // Sempre 1080 × 1920, qualunque sia la densità dello schermo.
                val b = livello.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                azione(Bitmap.createScaledBitmap(b, 1080, 1920, true))
            }
                .onFailure { Toast.makeText(contesto, "Non sono riuscito a preparare l'immagine", Toast.LENGTH_SHORT).show() }
            occupato = false
        }
    }

    Dialog(onDismissRequest = onChiudi, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // La storia 9:16 si disegna sempre a 360 × 640 dp e si rimpicciolisce per stare nello schermo.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val scala = minOf(maxWidth / LARGHEZZA, maxHeight / ALTEZZA)
                    Box(Modifier.size(LARGHEZZA * scala, ALTEZZA * scala)) {
                        Box(
                            Modifier.requiredSize(LARGHEZZA, ALTEZZA)
                                .graphicsLayer { scaleX = scala; scaleY = scala }
                                .drawWithContent {
                                    livello.record { this@drawWithContent.drawContent() }
                                    drawLayer(livello)
                                },
                        ) {
                            CartaImmagine(sel, gruppo, io, membri, catture, vm)
                        }
                        IconButton(
                            onClick = onChiudi,
                            colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White),
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        ) { Icon(Icons.Outlined.Close, "Chiudi") }
                    }
                }
                Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { immagine { condividi(contesto, it, nomeFile, sel.titolo) } },
                        enabled = !occupato, modifier = Modifier.weight(1f),
                    ) { Icon(Icons.Outlined.Share, null); Spacer(Modifier.width(8.dp)); Text("Condividi") }
                    // Salvare in galleria senza permessi si può da Android 10 in su; prima resta "Condividi".
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        FilledTonalButton(
                            onClick = { immagine { salvaInGalleria(contesto, it, nomeFile) } },
                            enabled = !occupato, modifier = Modifier.weight(1f),
                        ) { Icon(Icons.Outlined.Download, null); Spacer(Modifier.width(8.dp)); Text("Salva") }
                    }
                }
            }
        }
    }
}

private suspend fun condividi(contesto: Context, bitmap: Bitmap, nome: String, titolo: String) {
    val file = withContext(Dispatchers.IO) {
        val cartella = File(contesto.cacheDir, "condividi").apply { mkdirs() }
        cartella.listFiles()?.forEach { it.delete() }
        File(cartella, nome).also { f -> f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(contesto, "${contesto.packageName}.foto", file)
    val invio = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    contesto.startActivity(Intent.createChooser(invio, "Hook Gang · $titolo"))
}

private suspend fun salvaInGalleria(contesto: Context, bitmap: Bitmap, nome: String) {
    withContext(Dispatchers.IO) {
        val valori = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, nome)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Hook Gang")
        }
        val r = contesto.contentResolver
        val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valori) ?: error("galleria")
        r.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("galleria")
    }
    Toast.makeText(contesto, "Salvata in Immagini › Hook Gang", Toast.LENGTH_SHORT).show()
}

private val LARGHEZZA = 360.dp
private val ALTEZZA = 640.dp

private val ORO = Color(0xFFE2B33C)
private val ARGENTO = Color(0xFFA9B4C2)
private val BRONZO = Color(0xFFC98A55)
private val VERDE = Color(0xFF2E7D74)

private fun medaglia(pos: Int, totale: Int) = if (totale > 0) when (pos) { 1 -> ORO; 2 -> ARGENTO; 3 -> BRONZO; else -> null } else null

/** La carta vera e propria (quella che diventa l'immagine). */
@Composable
private fun CartaImmagine(
    sel: Selezione,
    gruppo: String,
    io: String?,
    membri: List<PostoClassifica>,
    catture: List<CatturaGruppo>,
    vm: GruppoViewModel,
) {
    // Lo sfondo dei colori Material è trasparente (sotto c'è il vetro): il tema giusto lo dà LocalVetro.
    val scuro = LocalVetro.current.scuro
    val fondoApp = LocalVetro.current.fondo
    val testo = if (scuro) Color(0xFFEAF6F3) else MaterialTheme.colorScheme.onBackground
    val tenue = if (scuro) Color(0xFFEAF6F3).copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
    val cella = if (scuro) Color.White.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val evidenza = if (scuro) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer
    val fondo = if (scuro) Brush.verticalGradient(listOf(Color(0xFF1F6F66), Color(0xFF0D3B37), Color(0xFF072623)))
    else Brush.verticalGradient(listOf(lerp(fondoApp, ORO, 0.22f), fondoApp, fondoApp))
    val ondaDietro = if (scuro) Color(0xFF1D5A53) else Color(0xFF8CC7BD)

    val posti = remember(membri, catture, sel) { classificaDi(membri, catture, sel) }
    val me = posti.firstOrNull { it.profiloId == io }
    val pos = posizioneIn(posti, io)
    val n = remember(membri, catture, sel) { numeri(membri, catture, sel, vm::nomeSpecie) }
    val specie = specieDi(catture, io, sel)
    val record = remember(catture, sel, io) { if (io == null) null else Peso.piuGrande(catture.filter { it.profiloId == io && sel.contiene(it) }, vm::specie, null) }
    // Il più grande di tutto il gruppo, con chi l'ha preso; se è il proprio basta una riga sola.
    val recordGruppo = remember(catture, sel) { Peso.piuGrande(catture.filter { sel.contiene(it) }, vm::specie, null) }
    val tuoAncheDelGruppo = record != null && recordGruppo?.cattura?.id == record.cattura.id
    val righeRecord = listOfNotNull(
        record?.let { Triple(it, if (tuoAncheDelGruppo) "Il pesce più grande del gruppo è tuo 🏆" else "Il tuo pesce più grande", null) },
        recordGruppo?.takeIf { !tuoAncheDelGruppo }?.let { Triple(it, "Il pesce più grande del gruppo", it.cattura.nome) },
    )
    val coloreMio = medaglia(pos, me?.totale ?: 0) ?: VERDE

    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(fondo)) {
        // Un blocco per riga: Storia divide tra i blocchi lo spazio che avanza.
        Storia(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 50.dp)) {
            // In alto a sinistra: a destra, sullo schermo, c'è il bottone per chiudere.
            Column(Modifier.padding(end = 56.dp)) {
                Text("HOOK GANG", color = testo, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text(gruppo, color = tenue, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (sel is Selezione.Anno) "IL TUO ANNO" else "IL TUO MESE", color = tenue, fontSize = 13.sp, letterSpacing = 1.3.sp)
                Text(sel.titolo, color = testo, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            }
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    // Alone del colore della medaglia, come sul podio.
                    Canvas(Modifier.requiredSize(112.dp)) {
                        drawCircle(Brush.radialGradient(listOf(coloreMio.copy(alpha = 0.7f), Color.Transparent)), radius = size.minDimension / 2)
                    }
                    FotoProfilo(me?.urlAvatar, me?.nome ?: "?", 80.dp, lerp(coloreMio, Color.White, 0.65f), coloreMio)
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    if (me != null && me.totale > 0) {
                        Text("$pos°", color = coloreMio, fontSize = 50.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 50.sp)
                        Text("posto su ${posti.size}", color = tenue, fontSize = 14.sp)
                    } else {
                        Text("Nessun pesce", color = testo, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("questa volta", color = tenue, fontSize = 14.sp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val pesci = me?.totale ?: 0
                val numCatture = me?.catture ?: 0
                listOf(
                    "$pesci" to if (pesci == 1) "pesce" else "pesci",
                    "$numCatture" to if (numCatture == 1) "cattura" else "catture",
                    "$specie" to "specie",
                ).forEach { (v, t) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(cella).padding(vertical = 11.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(v, color = testo, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text(t, color = tenue, fontSize = 12.sp)
                    }
                }
            }
            righeRecord.forEach { (r, etichetta, chi) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cella).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.cattura.fotoPath != null) {
                        FotoCatturaGruppo(r.cattura, null, Modifier.size(width = 76.dp, height = 50.dp).clip(RoundedCornerShape(10.dp)), software = true)
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = if (r.cattura.fotoPath == null) 6.dp else 0.dp)) {
                        Text(etichetta, color = tenue, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${vm.nomeSpecie(r.cattura)} · ${if (r.stimato) "circa ${Peso.testo(r.kg)}" else "${Formati.peso(r.kg)} kg"}",
                            color = testo, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOfNotNull(chi, r.cattura.lunghezzaCm?.let { "${Formati.numero(it)} cm" }, Formati.giornoBreve(r.cattura.dataOra)).joinToString(" · "),
                            color = tenue, fontSize = 12.sp, fontWeight = if (chi != null) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column {
                Text(
                    "Classifica di ${if (sel is Selezione.Mese) MESI[sel.mese - 1] else sel.titolo}",
                    color = testo, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp),
                )
                posti.forEach { p ->
                    val pp = posizioneIn(posti, p.profiloId)
                    val m = medaglia(pp, p.totale)
                    val mio = p.profiloId == io
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (mio) evidenza else Color.Transparent).padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("$pp", color = m ?: testo, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.width(18.dp))
                        Spacer(Modifier.width(8.dp))
                        FotoProfilo(p.urlAvatar, p.nome, 22.dp, m ?: cella, null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            p.nome + if (pp == 1 && p.totale > 0) " 👑" else "",
                            color = testo, fontSize = 14.sp, fontWeight = if (mio) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text("${p.totale}", color = testo, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(
                "Il gruppo: ${n.pesci} ${if (n.pesci == 1) "pesce" else "pesci"} · ${n.specie} specie · ${n.catture} ${if (n.catture == 1) "cattura" else "catture"}",
                color = tenue, fontSize = 12.sp, textAlign = TextAlign.Center,
            )
        }
        // Onde in fondo, come sotto il podio.
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(30.dp)) {
            fun onda(base: Float, ampiezza: Float, fase: Float, colore: Color) {
                val p = Path().apply {
                    moveTo(0f, size.height)
                    var x = 0f
                    while (x <= size.width) {
                        lineTo(x, base + sin(x / size.width * PI.toFloat() * 4 + fase) * ampiezza)
                        x += 4f
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(p, colore)
            }
            onda(size.height * 0.2f, 5.dp.toPx(), 0.8f, ondaDietro)
            onda(size.height * 0.5f, 5.dp.toPx(), 0f, VERDE)
        }
    }
}

/**
 * Mette i blocchi uno sotto l'altro, larghi quanto la storia: lo spazio che avanza va diviso tra
 * un blocco e l'altro; se non ci stanno (gruppo grande) si rimpiccioliscono tutti allo stesso modo.
 */
@Composable
private fun Storia(modifier: Modifier, minimo: Dp = 12.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { figli, c ->
        val w = c.maxWidth
        val h = c.maxHeight
        val misurati = figli.map { it.measure(Constraints(minWidth = w, maxWidth = w)) }
        val somma = misurati.sumOf { it.height }
        val n = misurati.size
        val min = minimo.toPx()
        val naturale = somma + min * (n - 1)
        val scala = if (naturale > h) h / naturale else 1f
        val tra = if (scala < 1f || n < 2) min else (h - somma).toFloat() / (n - 1)
        layout(w, h) {
            var y = 0f
            misurati.forEach { f ->
                f.placeWithLayer(0, y.roundToInt()) {
                    scaleX = scala
                    scaleY = scala
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                y += (f.height + tra) * scala
            }
        }
    }
}

/** Foto profilo (o iniziale) disegnabile nell'immagine: niente bitmap "hardware". */
@Composable
private fun FotoProfilo(url: String?, nome: String, lato: Dp, colore: Color, bordo: Color?) {
    Box(
        Modifier.size(lato).clip(CircleShape).background(colore)
            .let { if (bordo != null) it.border(2.5.dp, bordo, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) {
        Text(nome.trim().take(1).uppercase(), color = Color(0xFF14201D), fontWeight = FontWeight.SemiBold, fontSize = (lato.value * 0.42f).sp)
        if (url != null) ImmagineSoftware(url, Modifier.size(lato).clip(CircleShape))
    }
}

@Composable
private fun ImmagineSoftware(url: String, modifier: Modifier) {
    val contesto = LocalContext.current
    AsyncImage(
        model = remember(url) { ImageRequest.Builder(contesto).data(url).allowHardware(false).build() },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
