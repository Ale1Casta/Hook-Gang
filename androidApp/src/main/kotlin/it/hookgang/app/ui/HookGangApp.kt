package it.hookgang.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import it.hookgang.app.ui.catalogo.CatalogoScreen
import it.hookgang.app.ui.catalogo.SchedaSpecieScreen
import it.hookgang.app.ui.segnaposto.SegnapostoScreen

/** Le quattro schede della barra in basso. Ogni scheda è un grafo con la sua pila di schermate. */
enum class Scheda(val grafo: String, val home: String, val titolo: String, val icona: ImageVector) {
    Meteo("meteo", "meteo/home", "Meteo", Icons.Outlined.WbSunny),
    Diario("diario", "diario/home", "Diario", Icons.AutoMirrored.Outlined.MenuBook),
    Catalogo("catalogo", "catalogo/elenco", "Catalogo", Icons.Outlined.Phishing),
    Classifica("classifica", "classifica/home", "Classifica", Icons.Outlined.EmojiEvents),
}

private object Rotte {
    val METEO = Scheda.Meteo.home
    val DIARIO = Scheda.Diario.home
    val CATALOGO = Scheda.Catalogo.home
    const val SPECIE = "catalogo/specie/{id}"
    fun specie(id: String) = "catalogo/specie/$id"
    val CLASSIFICA = Scheda.Classifica.home
}

@Composable
fun HookGangApp() {
    val nav = rememberNavController()
    val voceCorrente by nav.currentBackStackEntryAsState()
    val destinazione = voceCorrente?.destination

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                Scheda.entries.forEach { scheda ->
                    val selezionata = destinazione?.hierarchy?.any { it.route == scheda.grafo } == true
                    NavigationBarItem(
                        selected = selezionata,
                        onClick = {
                            if (selezionata) {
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
                        icon = { Icon(scheda.icona, contentDescription = null) },
                        label = { Text(scheda.titolo) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            // In questa fase l'app si apre sul Catalogo, l'unica scheda già funzionante.
            startDestination = Scheda.Catalogo.grafo,
            modifier = Modifier.padding(padding),
        ) {
            navigation(startDestination = Rotte.METEO, route = Scheda.Meteo.grafo) {
                composable(Rotte.METEO) {
                    SegnapostoScreen(
                        titolo = "Meteo e mare",
                        icona = Scheda.Meteo.icona,
                        testo = "Vento, onde, marea, pressione e temperatura dell'acqua da Open-Meteo, " +
                            "con il pulsante \"Apri in Windy\".",
                        fase = "Fase 4",
                    )
                }
            }
            navigation(startDestination = Rotte.DIARIO, route = Scheda.Diario.grafo) {
                composable(Rotte.DIARIO) {
                    SegnapostoScreen(
                        titolo = "Diario",
                        icona = Scheda.Diario.icona,
                        testo = "Nuova cattura in tre tocchi, con foto, GPS e meteo allegato. " +
                            "Funziona anche senza rete.",
                        fase = "Fase 3",
                    )
                }
            }
            navigation(startDestination = Rotte.CATALOGO, route = Scheda.Catalogo.grafo) {
                composable(Rotte.CATALOGO) {
                    CatalogoScreen(onApriSpecie = { id -> nav.navigate(Rotte.specie(id)) })
                }
                composable(
                    Rotte.SPECIE,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { voce ->
                    SchedaSpecieScreen(
                        idSpecie = voce.arguments?.getString("id").orEmpty(),
                        onIndietro = { nav.popBackStack() },
                    )
                }
            }
            navigation(startDestination = Rotte.CLASSIFICA, route = Scheda.Classifica.grafo) {
                composable(Rotte.CLASSIFICA) {
                    SegnapostoScreen(
                        titolo = "Classifica",
                        icona = Scheda.Classifica.icona,
                        testo = "Catture del gruppo per questo mese, quest'anno e da sempre, " +
                            "con la bacheca delle ultime foto condivise.",
                        fase = "Fase 6",
                    )
                }
            }
        }
    }
}
