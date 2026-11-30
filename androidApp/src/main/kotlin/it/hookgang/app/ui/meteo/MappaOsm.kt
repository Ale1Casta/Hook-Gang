package it.hookgang.app.ui.meteo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.PathParser
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker

/** Una mappa OpenStreetMap che segue il ciclo di vita della schermata. */
@Composable
fun rememberMappa(interattiva: Boolean, centro: GeoPoint?, zoom: Double): MapView {
    val contesto = LocalContext.current
    val mappa = remember {
        object : MapView(contesto) {
            // Dentro una pagina che scorre: chi tocca la mappa la sposta, non fa scorrere la pagina.
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(interattiva)
            // Le tessere OSM sono di 256 pixel: ingrandirle di tutta la densità dello schermo (x2,75)
            // le rende sfocate. Un ingrandimento a metà tiene il testo leggibile e l'immagine nitida.
            isTilesScaledToDpi = false
            tilesScaleFactor = (contesto.resources.displayMetrics.density / 2f).coerceAtLeast(1f)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isHorizontalMapRepetitionEnabled = false
            setScrollableAreaLimitLatitude(MapView.getTileSystem().maxLatitude, MapView.getTileSystem().minLatitude, 0)
            minZoomLevel = 3.0
            if (centro != null) {
                controller.setZoom(zoom)
                controller.setCenter(centro)
            } else {
                controller.setZoom(5.5)
                controller.setCenter(GeoPoint(42.0, 12.5))
            }
            overlays += CopyrightOverlay(contesto).apply { setTextSize(9) }
        }
    }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val osservatore = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_RESUME -> mappa.onResume()
                Lifecycle.Event.ON_PAUSE -> mappa.onPause()
                else -> Unit
            }
        }
        ciclo.addObserver(osservatore)
        onDispose {
            ciclo.removeObserver(osservatore)
            mappa.onDetach()
        }
    }
    return mappa
}

/** Segnaposto a goccia nel colore dato, con bordo e pallino bianchi. */
fun iconaSegnaposto(contesto: Context, colore: Int, dimensioneDp: Float = 40f): Drawable {
    val densita = contesto.resources.displayMetrics.density
    val lato = (dimensioneDp * densita).toInt()
    val bitmap = Bitmap.createBitmap(lato, lato, Bitmap.Config.ARGB_8888)
    val tela = Canvas(bitmap)
    // Forma "place" di Material (viewport 24x24), con un piccolo margine per il bordo.
    val goccia = PathParser.createPathFromPathData("M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7z")
    val scala = lato / 24f
    goccia.transform(Matrix().apply { setScale(scala, scala) })
    val ombra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x40000000
        style = Paint.Style.FILL
    }
    tela.save()
    tela.translate(0f, 1.2f * densita)
    tela.drawPath(goccia, ombra)
    tela.restore()
    tela.drawPath(goccia, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colore; style = Paint.Style.FILL })
    tela.drawPath(goccia, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * densita
    })
    tela.drawCircle(12f * scala, 9f * scala, 2.8f * scala, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    return BitmapDrawable(contesto.resources, bitmap)
}

/** Crea un segnaposto senza fumetto, con la punta sul punto. */
fun nuovoSegnaposto(mappa: MapView, icona: Drawable): Marker = Marker(mappa).apply {
    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
    this.icon = icona
    setInfoWindow(null)
    setOnMarkerClickListener { _, _ -> true }
}

/** Disegna gli spot salvati come segnaposto toccabili (sostituendo quelli disegnati prima). */
fun mostraSpot(mappa: MapView, spot: List<it.hookgang.shared.diario.Spot>, icona: Drawable, onTocco: (it.hookgang.shared.diario.Spot) -> Unit) {
    mappa.overlays.removeAll { it is Marker && it.id?.startsWith("spot-") == true }
    spot.forEach { s ->
        mappa.overlays += nuovoSegnaposto(mappa, icona).apply {
            id = "spot-${s.id}"
            position = GeoPoint(s.lat, s.lon)
            title = s.nome
            setOnMarkerClickListener { _, _ -> onTocco(s); true }
        }
    }
}
