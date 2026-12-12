package it.hookgang.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import it.hookgang.app.ui.diario.CattureGruppoSpecieViewModel
import it.hookgang.app.ui.diario.CattureGruppoSpecie
import it.hookgang.app.ui.catalogo.MappaCatalogoViewModel
import it.hookgang.app.ui.catalogo.DaSchedareScreen
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import it.hookgang.app.ui.tema.LocalSpazioBarra
import it.hookgang.app.ui.tema.ALTEZZA_BARRA
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import it.hookgang.app.ui.catalogo.CatalogoScreen
import it.hookgang.app.ui.catalogo.SchedaSpecieScreen
import it.hookgang.app.ui.diario.CattureSpecie
import it.hookgang.app.ui.diario.FotoGruppoSpecie
import it.hookgang.app.ui.diario.DettaglioCatturaScreen
import it.hookgang.app.ui.diario.DiarioScreen
import it.hookgang.app.ui.diario.FormCatturaScreen
import it.hookgang.app.ui.diario.FormCatturaViewModel
import it.hookgang.app.ui.diario.PosizioneCatturaScreen
import it.hookgang.app.ui.meteo.MeteoScreen
import it.hookgang.app.ui.meteo.MeteoViewModel
import it.hookgang.app.ui.meteo.SceltaLuogoScreen
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import it.hookgang.app.ui.gruppo.ClassificaScreen
import it.hookgang.app.ui.tema.BarraPillola
import it.hookgang.app.ui.tema.SfondoVetro
import it.hookgang.app.ui.tema.VoceBarra
import it.hookgang.app.ui.tema.PALLINO_BLU
import it.hookgang.app.ui.tema.PALLINO_ROSSO
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.repeatOnLifecycle
import it.hookgang.app.ui.gruppo.DettaglioCatturaGruppoScreen
import it.hookgang.app.ui.gruppo.GruppoViewModel
import it.hookgang.app.ui.mappa.Coordinate
import it.hookgang.app.ui.profilo.ProfiloScreen
import it.hookgang.app.ui.profilo.ProfiloViewModel
import it.hookgang.shared.gruppo.Periodo
import it.hookgang.shared.gruppo.StatoGruppo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.hookgang.app.ui.mappa.MappaPuntoScreen

/** Le quattro schede della barra in basso. Ogni scheda è un grafo con la sua pila di schermate. */
enum class Scheda(val grafo: String, val home: String, val titolo: String, val icona: ImageVector) {
    Meteo("meteo", "meteo/home", "Meteo", Icons.Outlined.WbSunny),
    Diario("diario", "diario/home", "Diario", Icons.AutoMirrored.Outlined.MenuBook),
    Catalogo("catalogo", "catalogo/elenco", "Catalogo", Icons.Outlined.Phishing),
    Classifica("classifica", "classifica/home", "Classifica", Icons.Outlined.EmojiEvents),
}

/**
 * Rotte delle schermate che si aprono da più schede (scheda specie, cattura, modifica).
 * Ognuna esiste in ogni scheda con il prefisso della scheda, così "Indietro" resta nella scheda giusta.
 */
private object Rotte {
    const val NUOVA_CATTURA = "diario/nuova"
    const val SCELTA_LUOGO = "meteo/luogo"
    fun specie(prefisso: String, id: String) = "$prefisso/specie/$id"
    fun cattura(prefisso: String, id: Long) = "$prefisso/cattura/$id"
    fun modifica(prefisso: String, id: Long) = "$prefisso/modifica/$id"
    /** Schermate a tutto schermo, senza barra in basso. */
    fun eModulo(rotta: String?) = rotta != null &&
        (rotta == NUOVA_CATTURA || rotta == SCELTA_LUOGO || "/modifica/" in rotta || "/mappa" in rotta || "/posizione" in rotta)
}

@Composable
fun HookGangApp() {
    val nav = rememberNavController()
    val voceCorrente by nav.currentBackStackEntryAsState()
    val destinazione = voceCorrente?.destination

    // Nel modulo della cattura e sulle mappe a tutto schermo la barra si nasconde.
    val conBarra = !Rotte.eModulo(destinazione?.route)
    // Pallini delle novità (commenti, reazioni alle proprie catture): sulla Classifica se ce n'è una
    // qualsiasi, sul Diario se è su una propria cattura. Pallino blu sulla Classifica per le catture
    // nuove degli altri (il rosso ha la precedenza). Ad app aperta si ricontrolla ogni 30 secondi.
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as it.hookgang.app.HookGangApplication
    val commentiNuovi by app.commenti.nuovi.collectAsStateWithLifecycle()
    val novitaMie by app.commenti.nuoviMiei.collectAsStateWithLifecycle()
    val copiaGruppo by app.copiaGruppo.stato.collectAsStateWithLifecycle()
    val catturaNuove = copiaGruppo?.nuove.orEmpty().isNotEmpty()
    val statoGruppo by app.gruppo.stato.collectAsStateWithLifecycle()
    val ciclo = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(ciclo, statoGruppo is StatoGruppo.NelGruppo) {
        if (statoGruppo !is StatoGruppo.NelGruppo) return@LaunchedEffect
        ciclo.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                kotlinx.coroutines.coroutineScope {
                    launch { app.commenti.aggiorna() }
                    // Senza novita.sql sul server ogni controllo riscaricherebbe tutte le catture: allora si
                    // aggiornano solo aprendo la Classifica, come prima.
                    if (app.copiaGruppo.serverHaNovita) launch { runCatching { app.copiaGruppo.sincronizza() } }
                }
                kotlinx.coroutines.delay(it.hookgang.app.dati.StatoCommenti.CONTROLLO_MS)
            }
        }
    }
    val spazio = if (conBarra) ALTEZZA_BARRA + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    SfondoVetro {
    CompositionLocalProvider(LocalSpazioBarra provides spazio) {
    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            startDestination = Scheda.Diario.grafo,
            modifier = Modifier.fillMaxSize(),
        ) {
            navigation(startDestination = Scheda.Meteo.home, route = Scheda.Meteo.grafo) {
                composable(Scheda.Meteo.home) {
                    MeteoScreen(
                        vm = viewModel(factory = MeteoViewModel.Factory),
                        onScegliLuogo = { nav.navigate(Rotte.SCELTA_LUOGO) },
                    )
                }
                composable(Rotte.SCELTA_LUOGO) {
                    // Stesso ViewModel della schermata Meteo: il luogo scelto arriva direttamente lì.
                    val voceMeteo = remember(it) { nav.getBackStackEntry(Scheda.Meteo.home) }
                    SceltaLuogoScreen(
                        vm = viewModel(viewModelStoreOwner = voceMeteo, factory = MeteoViewModel.Factory),
                        onIndietro = { nav.popBackStack() },
                    )
                }
            }

            navigation(startDestination = Scheda.Diario.home, route = Scheda.Diario.grafo) {
                composable(Scheda.Diario.home) {
                    DiarioScreen(
                        onNuovaCattura = { nav.navigate(Rotte.NUOVA_CATTURA) },
                        onApriCattura = { nav.navigate(Rotte.cattura("diario", it)) },
                        onApriSpecie = { nav.navigate(Rotte.specie("diario", it)) },
                    )
                }
                composable(Rotte.NUOVA_CATTURA) {
                    FormCatturaScreen(
                        onChiudi = { nav.popBackStack() },
                        onSalvata = { nav.popBackStack(Scheda.Diario.home, inclusive = false) },
                        onScegliSullaMappa = { nav.navigate("diario/posizione") },
                    )
                }
                schermateComuni("diario", nav)
            }

            navigation(startDestination = Scheda.Catalogo.home, route = Scheda.Catalogo.grafo) {
                composable(Scheda.Catalogo.home) {
                    CatalogoScreen(
                        onApriSpecie = { id -> nav.navigate(Rotte.specie("catalogo", id)) },
                        onDaSchedare = { nav.navigate("catalogo/da-schedare") },
                        onApriMia = { id -> nav.navigate(Rotte.cattura("catalogo", id)) },
                        onApriDelGruppo = { id -> nav.navigate("catalogo/gruppo/$id") },
                    )
                }
                composable("catalogo/gruppo/{id}") { voce ->
                    // Stesso ViewModel della mappa: la cattura è già tra le posizioni caricate.
                    val voceCatalogo = remember(voce) { nav.getBackStackEntry(Scheda.Catalogo.home) }
                    val vmMappa: MappaCatalogoViewModel = viewModel(viewModelStoreOwner = voceCatalogo, factory = MappaCatalogoViewModel.Factory)
                    DettaglioCatturaGruppoScreen(
                        c = vmMappa.remota(voce.arguments?.getString("id").orEmpty()),
                        specieDi = vmMappa::specie,
                        onIndietro = { nav.popBackStack() },
                        onApriSpecie = { nav.navigate(Rotte.specie("catalogo", it)) },
                        onApriMappa = { lat, lon, titolo -> nav.navigate(Coordinate.rotta("catalogo", lat, lon, titolo)) },
                    )
                }
                composable("catalogo/da-schedare") {
                    DaSchedareScreen(onIndietro = { nav.popBackStack() })
                }
                schermateComuni("catalogo", nav)
            }

            navigation(startDestination = Scheda.Classifica.home, route = Scheda.Classifica.grafo) {
                composable(Scheda.Classifica.home) {
                    ClassificaScreen(
                        vm = viewModel(factory = GruppoViewModel.Factory),
                        onApriCattura = { nav.navigate("classifica/gruppo/$it") },
                        onApriProfilo = { nav.navigate("classifica/profilo/$it") },
                    )
                }
                composable("classifica/gruppo/{id}") { voce ->
                    // Stesso ViewModel della classifica: la cattura è già nella bacheca caricata.
                    val voceClassifica = remember(voce) { nav.getBackStackEntry(Scheda.Classifica.home) }
                    val vmGruppo: GruppoViewModel = viewModel(viewModelStoreOwner = voceClassifica, factory = GruppoViewModel.Factory)
                    val bacheca by vmGruppo.classifica.collectAsStateWithLifecycle()
                    val id = voce.arguments?.getString("id").orEmpty()
                    DettaglioCatturaGruppoScreen(
                        c = bacheca.catture.firstOrNull { it.id == id },
                        specieDi = vmGruppo::specie,
                        onIndietro = { nav.popBackStack() },
                        onApriSpecie = { nav.navigate(Rotte.specie("classifica", it)) },
                        onApriMappa = { lat, lon, titolo -> nav.navigate(Coordinate.rotta("classifica", lat, lon, titolo)) },
                    )
                }
                composable("classifica/profilo/{id}") { voce ->
                    val id = voce.arguments?.getString("id").orEmpty()
                    val voceClassifica = remember(voce) { nav.getBackStackEntry(Scheda.Classifica.home) }
                    val vmGruppo: GruppoViewModel = viewModel(viewModelStoreOwner = voceClassifica, factory = GruppoViewModel.Factory)
                    val stato by vmGruppo.stato.collectAsStateWithLifecycle()
                    val classifica by vmGruppo.classifica.collectAsStateWithLifecycle()
                    val vm: ProfiloViewModel = viewModel(key = "profilo-$id", factory = ProfiloViewModel.factory(id))
                    val nel = stato as? StatoGruppo.NelGruppo
                    val posto = classifica.membri.firstOrNull { it.profiloId == id }
                    ProfiloScreen(
                        vm = vm,
                        nome = if (vm.mio) nel?.nome.orEmpty() else posto?.nome ?: "?",
                        urlAvatar = if (vm.mio) nel?.urlAvatar else posto?.urlAvatar,
                        nomeGruppo = nel?.gruppo?.nome,
                        onIndietro = { nav.popBackStack() },
                        onApriCattura = { v ->
                            v.locale?.let { nav.navigate(Rotte.cattura("classifica", it.id)) }
                            v.remota?.let { nav.navigate("classifica/profilo/$id/cattura/${it.id}") }
                        },
                    )
                }
                composable("classifica/profilo/{pid}/cattura/{id}") { voce ->
                    val pid = voce.arguments?.getString("pid").orEmpty()
                    val id = voce.arguments?.getString("id").orEmpty()
                    val voceProfilo = remember(voce) { nav.previousBackStackEntry ?: voce }
                    val vm: ProfiloViewModel = viewModel(
                        viewModelStoreOwner = voceProfilo, key = "profilo-$pid", factory = ProfiloViewModel.factory(pid),
                    )
                    val ui by vm.ui.collectAsStateWithLifecycle()
                    DettaglioCatturaGruppoScreen(
                        c = ui.voci.firstNotNullOfOrNull { v -> v.remota?.takeIf { it.id == id } },
                        specieDi = vm::specie,
                        onIndietro = { nav.popBackStack() },
                        onApriSpecie = { nav.navigate(Rotte.specie("classifica", it)) },
                        onApriMappa = { lat, lon, titolo -> nav.navigate(Coordinate.rotta("classifica", lat, lon, titolo)) },
                    )
                }
                schermateComuni("classifica", nav)
            }
        }

        // La barra galleggia sopra la pagina: niente fascia di sfondo sotto.
        if (conBarra) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                    val attiva = Scheda.entries.indexOfFirst { scheda ->
                        destinazione?.hierarchy?.any { it.route == scheda.grafo } == true
                    }
                    BarraPillola(
                        voci = Scheda.entries.map { VoceBarra(
                                it.titolo, it.icona,
                                pallino = when {
                                    it == Scheda.Classifica && commentiNuovi.isNotEmpty() -> PALLINO_ROSSO
                                    it == Scheda.Classifica && catturaNuove -> PALLINO_BLU
                                    it == Scheda.Diario && novitaMie.isNotEmpty() -> PALLINO_ROSSO
                                    else -> null
                                },
                            )
                        },
                        selezionata = attiva,
                        onSeleziona = { i ->
                            val scheda = Scheda.entries[i]
                            if (i == attiva) {
                                // Tocco sulla scheda già aperta: torna alla prima schermata della scheda.
                                nav.popBackStack(scheda.home, inclusive = false)
                            } else {
                                nav.navigate(scheda.grafo) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                    )
            }
        }
        AvvisoAggiornamento()
    }
    }
    }
}

private fun NavGraphBuilder.schermateComuni(prefisso: String, nav: NavHostController) {
    composable("$prefisso/specie/{id}") { voce ->
        SchedaSpecieScreen(
            idSpecie = voce.arguments?.getString("id").orEmpty(),
            onIndietro = { nav.popBackStack() },
            sezioneFinale = { specie ->
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    CattureSpecie(specie.id, onApriCattura = { nav.navigate(Rotte.cattura(prefisso, it)) })
                    CattureGruppoSpecie(specie.id, onApriCattura = { nav.navigate("$prefisso/specie/${specie.id}/gruppo/$it") })
                    FotoGruppoSpecie(
                        specie.id,
                        onApriMia = { nav.navigate(Rotte.cattura(prefisso, it)) },
                        onApriDelGruppo = { nav.navigate("$prefisso/specie/${specie.id}/gruppo/$it") },
                    )
                }
            },
            onApriSpecie = { nav.navigate(Rotte.specie(prefisso, it)) },
        )
    }
    composable("$prefisso/specie/{sid}/gruppo/{id}") { voce ->
        // Stesso ViewModel della tabella nella scheda specie: la cattura è già tra quelle caricate.
        val sid = voce.arguments?.getString("sid").orEmpty()
        val voceScheda = remember(voce) { nav.previousBackStackEntry ?: voce }
        val vm: CattureGruppoSpecieViewModel = viewModel(
            viewModelStoreOwner = voceScheda,
            key = CattureGruppoSpecieViewModel.chiave(sid),
            factory = CattureGruppoSpecieViewModel.factory(sid),
        )
        DettaglioCatturaGruppoScreen(
            c = vm.cattura(voce.arguments?.getString("id").orEmpty()),
            specieDi = vm::specie,
            onIndietro = { nav.popBackStack() },
            onApriSpecie = { nav.navigate(Rotte.specie(prefisso, it)) },
            onApriMappa = { lat, lon, titolo -> nav.navigate(Coordinate.rotta(prefisso, lat, lon, titolo)) },
        )
    }
    composable("$prefisso/cattura/{id}") { voce ->
        DettaglioCatturaScreen(
            idCattura = voce.arguments?.getString("id")?.toLongOrNull() ?: 0L,
            onIndietro = { nav.popBackStack() },
            onModifica = { nav.navigate(Rotte.modifica(prefisso, it)) },
            onApriSpecie = { nav.navigate(Rotte.specie(prefisso, it)) },
            onApriMappa = { lat, lon, titolo -> nav.navigate(Coordinate.rotta(prefisso, lat, lon, titolo)) },
        )
    }
    composable(
        "$prefisso/mappa?lat={lat}&lon={lon}&titolo={titolo}",
        arguments = listOf(
            navArgument("lat") { type = NavType.StringType; defaultValue = "0" },
            navArgument("lon") { type = NavType.StringType; defaultValue = "0" },
            navArgument("titolo") { type = NavType.StringType; defaultValue = "" },
        ),
    ) { voce ->
        val a = voce.arguments
        MappaPuntoScreen(
            lat = a?.getString("lat")?.toDoubleOrNull() ?: 0.0,
            lon = a?.getString("lon")?.toDoubleOrNull() ?: 0.0,
            titolo = a?.getString("titolo").orEmpty(),
            onIndietro = { nav.popBackStack() },
        )
    }
    composable("$prefisso/modifica/{id}") {
        // L'id arriva al ViewModel tramite SavedStateHandle.
        FormCatturaScreen(
            onChiudi = { nav.popBackStack() },
            onSalvata = { nav.popBackStack() },
            onScegliSullaMappa = { nav.navigate("$prefisso/posizione") },
        )
    }
    composable("$prefisso/posizione") { voce ->
        // Stesso ViewModel del modulo da cui si arriva: il punto scelto finisce direttamente lì.
        val voceModulo = remember(voce) { nav.previousBackStackEntry ?: voce }
        PosizioneCatturaScreen(
            vm = viewModel(viewModelStoreOwner = voceModulo, factory = FormCatturaViewModel.Factory),
            onIndietro = { nav.popBackStack() },
        )
    }
}
