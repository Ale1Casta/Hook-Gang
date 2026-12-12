package it.hookgang.app

import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import android.app.Application
import it.hookgang.app.dati.ArchivioCatalogoAndroid
import it.hookgang.app.dati.ArchivioMeteoAndroid
import it.hookgang.app.dati.ArchivioSessioneAndroid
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
import it.hookgang.shared.gruppo.ClassificaRepository
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.SincronizzazioneDiario
import it.hookgang.shared.gruppo.SocialRepository
import it.hookgang.shared.gruppo.UsciteRepository
import it.hookgang.shared.gruppo.StatoGruppo
import it.hookgang.shared.gruppo.Supabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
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
    /** Accesso, profilo e gruppo. */
    lateinit var gruppo: GruppoRepository
        private set
    /** Copia di sicurezza del diario sul server. */
    lateinit var sincronizzazione: SincronizzazioneDiario
        private set
    /** Classifica, catture del gruppo e loro foto, specie da schedare. */
    lateinit var classifica: ClassificaRepository
        private set
    /** Reazioni e commenti. */
    lateinit var social: SocialRepository
        private set
    /** Le catture viste e aperte su qualsiasi dispositivo (app o web app). */
    lateinit var letture: it.hookgang.shared.gruppo.LettureCondivise
        private set
    /** Le catture del gruppo, con una copia sul telefono e il pallino blu delle catture nuove. */
    lateinit var copiaGruppo: it.hookgang.shared.gruppo.CopiaGruppo
        private set
    /** Reazioni e commenti del gruppo, con il pallino dei commenti nuovi. */
    lateinit var commenti: it.hookgang.app.dati.StatoCommenti
        private set
    /** "Sono a pesca": l'uscita in corso su questo telefono. */
    lateinit var uscita: it.hookgang.app.dati.UscitaInCorso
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
        diario = DiarioRepository(db.catture(), db.eliminazioni())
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
        gruppo = GruppoRepository(
            server = Supabase(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, ArchivioSessioneAndroid(this)),
            // Gruppo nuovo: tutte le catture del diario vanno mandate lì.
            dopoNuovoGruppo = { db.catture().reimpostaInvii() },
        )
        sincronizzazione = SincronizzazioneDiario(
            gruppo,
            catture = db.catture(),
            eliminazioni = db.eliminazioni(),
            leggiFoto = { percorso ->
                withContext(Dispatchers.IO) { File(percorso).takeIf { it.isFile }?.readBytes() }
            },
            spot = db.spot(),
            salvaFoto = foto::salva,
            eliminaFotoLocale = foto::elimina,
        )
        classifica = ClassificaRepository(gruppo)
        social = SocialRepository(gruppo)

        val copie = it.hookgang.app.dati.ArchivioCopieAndroid(this)
        letture = it.hookgang.shared.gruppo.LettureCondivise(social, copie)
        copiaGruppo = it.hookgang.shared.gruppo.CopiaGruppo(classifica, copie, scopeApp, letture = letture)
        commenti = it.hookgang.app.dati.StatoCommenti(
            this, gruppo, it.hookgang.shared.gruppo.CopiaInterazioni(social, copie, scopeApp), letture, scopeApp,
        )
        // Fuori dall'account: via le copie del gruppo da memoria e telefono. Entrati in un gruppo: si mostra
        // subito la copia salvata (anche senza rete), poi si chiedono le novità.
        gruppo.stato
            .map { s -> if (s is StatoGruppo.Ospite) "" else (s as? StatoGruppo.NelGruppo)?.gruppo?.id }
            .distinctUntilChanged()
            .onEach { id ->
                when (id) {
                    "" -> { letture.dimentica(); copiaGruppo.dimentica(); commenti.dimentica() }
                    null -> Unit
                    else -> { letture.caricaLocale(); copiaGruppo.caricaLocale(); commenti.caricaLocale() }
                }
            }
            .launchIn(scopeApp)
        uscita = it.hookgang.app.dati.UscitaInCorso(this, UsciteRepository(gruppo))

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
        // Catture "da schedare" che il catalogo ora conosce: si collegano da sole alla scheda.
        combine(catalogo.stato.map { it.catalogo }.filterNotNull(), diario.catture()) { c, _ -> c }
            .debounce(1_000)
            .onEach { runCatching { diario.ricollega(it) } }
            .launchIn(scopeApp)
        avviaInvioAlGruppo()
    }

    /**
     * Manda al gruppo le catture: all'avvio, appena si entra in un gruppo e, con 3 secondi di calma,
     * a ogni cambio del diario (nuova cattura, modifica, eliminazione, meteo allegato).
     * Senza rete non succede niente: ci riprova al cambio successivo o al prossimo avvio.
     */
    @OptIn(FlowPreview::class)
    private fun avviaInvioAlGruppo() {
        scopeApp.launch { gruppo.aggiorna() }
        gruppo.stato
            .map { (it as? StatoGruppo.NelGruppo)?.gruppo?.id }
            .distinctUntilChanged()
            .onEach { if (it != null) inviaAlGruppo() }
            .launchIn(scopeApp)
        merge(diario.catture().drop(1), spot.tutti().drop(1))
            .debounce(3_000)
            .onEach { inviaAlGruppo() }
            .launchIn(scopeApp)
    }

    fun inviaAlGruppo() {
        scopeApp.launch { runCatching { sincronizzazione.sincronizza() } }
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
