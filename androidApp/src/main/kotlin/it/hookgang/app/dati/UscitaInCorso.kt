package it.hookgang.app.dati

import android.content.Context
import androidx.core.content.edit
import it.hookgang.shared.gruppo.UsciteRepository
import it.hookgang.shared.gruppo.UscitaServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Un'uscita di "Sono a pesca": [fine] null finché è in corso. */
data class Uscita(
    val id: String = UUID.randomUUID().toString(),
    val inizio: Long,
    val fine: Long? = null,
    val luogo: String,
    val lat: Double?,
    val lon: Double?,
    val tecnica: String,
    val esca: String,
    val modificata: Long = System.currentTimeMillis(),
    /** Da mandare al server. */
    val daInviare: Boolean = true,
)

/**
 * Le uscite stanno sul server (tabella uscite, solo proprie), così si vedono anche sulla web app
 * e cambiando telefono; qui ce n'è una copia per quando manca la rete.
 * Qui passa anche l'avviso "Nuovo record personale" da mostrare tornando al diario.
 */
class UscitaInCorso(
    context: Context,
    private val server: UsciteRepository,
) {
    private val prefs = context.getSharedPreferences("uscite", Context.MODE_PRIVATE)
    private val blocco = Mutex()

    private val _uscite = MutableStateFlow(leggi())
    /** Tutte le uscite, chiuse e in corso, dalla più recente. */
    val uscite: StateFlow<List<Uscita>> = _uscite.asStateFlow()

    private val _uscita = MutableStateFlow(aperta(_uscite.value))
    /** L'uscita in corso più recente. */
    val uscita: StateFlow<Uscita?> = _uscita.asStateFlow()

    /** Messaggio del record battuto con l'ultima cattura salvata. */
    val avviso = MutableStateFlow<String?>(null)

    /** Per non chiedere più volte se l'uscita dimenticata era finita. */
    var chiestaFine: String? = null

    private fun aperta(l: List<Uscita>) = l.filter { it.fine == null }.maxByOrNull { it.inizio }

    private fun leggi(): List<Uscita> = runCatching {
        val a = JSONArray(prefs.getString("elenco", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Uscita(
                id = o.getString("id"),
                inizio = o.getLong("inizio"),
                fine = if (o.isNull("fine")) null else o.getLong("fine"),
                luogo = o.optString("luogo"),
                lat = if (o.isNull("lat")) null else o.getDouble("lat"),
                lon = if (o.isNull("lon")) null else o.getDouble("lon"),
                tecnica = o.optString("tecnica"),
                esca = o.optString("esca"),
                modificata = o.getLong("modificata"),
                daInviare = o.optBoolean("daInviare"),
            )
        }
    }.getOrDefault(emptyList())

    private fun scrivi(l: List<Uscita>) {
        val ordinate = l.sortedByDescending { it.inizio }.take(1000)
        val a = JSONArray()
        ordinate.forEach { u ->
            a.put(
                JSONObject()
                    .put("id", u.id).put("inizio", u.inizio).put("fine", u.fine ?: JSONObject.NULL)
                    .put("luogo", u.luogo).put("lat", u.lat ?: JSONObject.NULL).put("lon", u.lon ?: JSONObject.NULL)
                    .put("tecnica", u.tecnica).put("esca", u.esca).put("modificata", u.modificata).put("daInviare", u.daInviare),
            )
        }
        prefs.edit { putString("elenco", a.toString()) }
        _uscite.value = ordinate
        _uscita.value = aperta(ordinate)
    }

    /** Nuova uscita o modifica (fine, tecnica, esca): si salva qui; poi va mandata con [sincronizza]. */
    fun salva(u: Uscita) = synchronized(this) {
        scrivi(_uscite.value.filter { it.id != u.id } + u.copy(modificata = System.currentTimeMillis(), daInviare = true))
    }

    /** Unisce le uscite del server e quelle di qui (vince la modifica più recente) e manda quelle nuove. */
    suspend fun sincronizza() = blocco.withLock {
        runCatching {
            val sulServer = server.uscite()
            synchronized(this) {
                val qui = _uscite.value.associateBy { it.id }.toMutableMap()
                sulServer.forEach { s ->
                    val locale = qui[s.id]
                    if (locale == null || (!locale.daInviare && s.modificata >= locale.modificata) || s.modificata > locale.modificata) {
                        qui[s.id] = Uscita(
                            s.id, s.inizio, s.fine, s.luogo.orEmpty(), s.lat, s.lon, s.tecnica.orEmpty(), s.esca.orEmpty(),
                            s.modificata, daInviare = false,
                        )
                    }
                }
                scrivi(qui.values.toList())
            }
            val daMandare = _uscite.value.filter { it.daInviare }
            server.inviaUscite(daMandare.map { UscitaServer(it.id, it.inizio, it.fine, it.luogo, it.lat, it.lon, it.tecnica, it.esca, it.modificata) })
            synchronized(this) {
                val inviate = daMandare.associate { it.id to it.modificata }
                scrivi(_uscite.value.map { if (inviate[it.id] == it.modificata) it.copy(daInviare = false) else it })
            }
        }
    }
}
