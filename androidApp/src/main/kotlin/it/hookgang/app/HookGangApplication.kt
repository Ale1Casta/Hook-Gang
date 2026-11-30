package it.hookgang.app

import android.app.Application
import it.hookgang.app.dati.ArchivioCatalogoAndroid
import it.hookgang.shared.catalogo.CatalogoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HookGangApplication : Application() {

    /** Scope che vive quanto l'app: per i lavori che non devono fermarsi cambiando schermata. */
    val scopeApp = CoroutineScope(SupervisorJob())

    lateinit var catalogo: CatalogoRepository
        private set

    override fun onCreate() {
        super.onCreate()
        catalogo = CatalogoRepository(
            urlBase = BuildConfig.CATALOGO_URL,
            archivio = ArchivioCatalogoAndroid(this),
        )
        // All'avvio: carica la copia locale e controlla su GitHub se c'è una versione nuova.
        scopeApp.launch { catalogo.aggiorna() }
    }
}
