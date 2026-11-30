package it.hookgang.app

import android.app.Application
import it.hookgang.app.dati.ArchivioCatalogoAndroid
import it.hookgang.app.dati.FotoCatture
import it.hookgang.app.dati.PosizioneTelefono
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.diario.DiarioRepository
import it.hookgang.shared.diario.creaDiarioDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HookGangApplication : Application() {

    /** Scope che vive quanto l'app: per i lavori che non devono fermarsi cambiando schermata. */
    val scopeApp = CoroutineScope(SupervisorJob())

    lateinit var catalogo: CatalogoRepository
        private set
    lateinit var diario: DiarioRepository
        private set
    lateinit var foto: FotoCatture
        private set
    lateinit var posizione: PosizioneTelefono
        private set

    override fun onCreate() {
        super.onCreate()
        catalogo = CatalogoRepository(
            urlBase = BuildConfig.CATALOGO_URL,
            archivio = ArchivioCatalogoAndroid(this),
        )
        diario = DiarioRepository(creaDiarioDatabase(this).catture())
        foto = FotoCatture(this)
        posizione = PosizioneTelefono(this)

        // All'avvio: carica la copia locale e controlla su GitHub se c'è una versione nuova.
        scopeApp.launch { catalogo.aggiorna() }
        foto.pulisciScatti()
    }
}
