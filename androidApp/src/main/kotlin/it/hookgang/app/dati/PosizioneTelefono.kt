package it.hookgang.app.dati

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class Posizione(val lat: Double, val lon: Double, val precisioneM: Float?)

/** Posizione GPS attuale del telefono. */
class PosizioneTelefono(context: Context) {
    private val appContext = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(appContext)

    fun haPermesso(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Chiede una posizione fresca (fino a 20 secondi, sugli scogli il GPS può essere lento);
     * se non arriva usa l'ultima nota. null se non c'è permesso o posizione.
     */
    @SuppressLint("MissingPermission")
    suspend fun attuale(): Posizione? {
        if (!haPermesso()) return null
        return try {
            val token = CancellationTokenSource()
            val fresca = withTimeoutOrNull(20_000) {
                try {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token).await()
                } finally {
                    token.cancel()
                }
            }
            (fresca ?: client.lastLocation.await())?.inPosizione()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Per il meteo basta l'ultima posizione nota, se c'è: è immediata. */
    @SuppressLint("MissingPermission")
    suspend fun approssimata(): Posizione? {
        if (!haPermesso()) return null
        val ultima = try {
            client.lastLocation.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return ultima?.inPosizione() ?: attuale()
    }

    private fun Location.inPosizione() =
        Posizione(latitude, longitude, if (hasAccuracy()) accuracy else null)
}
