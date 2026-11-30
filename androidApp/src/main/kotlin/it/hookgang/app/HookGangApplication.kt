package it.hookgang.app

import android.app.Application
import it.hookgang.app.dati.ArchivioCatalogoAndroid
import it.hookgang.app.dati.ArchivioMeteoAndroid
import it.hookgang.app.dati.FotoCatture
import it.hookgang.app.dati.PosizioneTelefono
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.diario.DiarioRepository
import it.hookgang.shared.diario.SpotDao
import it.hookgang.shared.diario.creaDiarioDatabase
import it.hookgang.shared.meteo.MeteoRepository
import it.hookgang.shared.meteo.OpenMeteoClient
import it.hookgang.shared.meteo.RicercaLuoghi
import it.hookgang.shared.indice.PesiRepository
import org.osmdroid.config.Configuration
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class HookGangApplication : Application() {

    /** Scope che vive quanto l'app: per i lavori che non devono fermarsi cambiando schermata. */
    val scopeApp = CoroutineScope(SupervisorJob())

    lateinit var catalogo: CatalogoRepository
        private set
    lateinit var diario: DiarioRepository
        private set
    lateinit var spot: SpotDao
        private set
    lateinit var meteo: MeteoRepository
        private set
    lateinit var pesi: PesiRepository
        private set
    lateinit var ricercaLuoghi: RicercaLuoghi
        private set
    lateinit var foto: FotoCatture
        private set
    lateinit var posizione: PosizioneTelefono
        private set

    private var lavoroMeteoCatture: Job? = null
    private val meteoDaRifare = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        catalogo = CatalogoRepository(
            urlBase = BuildConfig.CATALOGO_URL,
            archivio = ArchivioCatalogoAndroid(this),
        )
        val db = creaDiarioDatabase(this)
        diario = DiarioRepository(db.catture())
        spot = db.spot()
        pesi = PesiRepository(
            url = BuildConfig.CONFIG_URL + "indice.json",
            archivio = ArchivioCatalogoAndroid(this, cartella = "config", nomeFile = "indice.json"),
        )
        meteo = MeteoRepository(
            OpenMeteoClient(), ArchivioMeteoAndroid(this),
            adesso = System::currentTimeMillis,
            pesi = { pesi.pesi.value },
        )
        ricercaLuoghi = RicercaLuoghi()
        foto = FotoCatture(this)
        posizione = PosizioneTelefono(this)

        // All'avvio: catalogo aggiornato da GitHub e meteo per le catture rimaste senza.
        scopeApp.launch { catalogo.aggiorna() }
        scopeApp.launch { pesi.aggiorna() }
        // Mappa OpenStreetMap: identificazione richiesta dai server delle mappe, cache nella memoria dell'app.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
        allegaMeteoAlleCatture()
        foto.pulisciScatti()
    }

    /** Scarica in background il meteo delle catture che non lo hanno ancora. */
    fun allegaMeteoAlleCatture() {
        // Se un giro è già in corso, ne fa un altro subito dopo (la cattura appena salvata potrebbe mancare).
        meteoDaRifare.set(true)
        if (lavoroMeteoCatture?.isActive == true) return
        lavoroMeteoCatture = scopeApp.launch {
            while (meteoDaRifare.getAndSet(false)) {
                runCatching { meteo.allegaMancanti(diario) }
            }
        }
    }
}
