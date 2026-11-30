package it.hookgang.app.ui.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Chiaro = lightColorScheme(
    primary = Color(0xFF0B4F6C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC6E7F5),
    onPrimaryContainer = Color(0xFF002233),
    secondary = Color(0xFF2E7D74),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEDE7),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFFB5542A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBCC),
    onTertiaryContainer = Color(0xFF3A0B00),
    background = Color(0xFFF6FAFC),
    surface = Color(0xFFF6FAFC),
    surfaceContainer = Color(0xFFE8F0F4),
    surfaceContainerHigh = Color(0xFFE1EBF0),
)

private val Scuro = darkColorScheme(
    primary = Color(0xFF8DCDEA),
    onPrimary = Color(0xFF003549),
    primaryContainer = Color(0xFF0B4F6C),
    onPrimaryContainer = Color(0xFFC6E7F5),
    secondary = Color(0xFF8FD4C9),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF145149),
    onSecondaryContainer = Color(0xFFCDEDE7),
    tertiary = Color(0xFFFFB595),
    onTertiary = Color(0xFF5A1C00),
    tertiaryContainer = Color(0xFF7D2D0B),
    onTertiaryContainer = Color(0xFFFFDBCC),
    background = Color(0xFF0E1417),
    surface = Color(0xFF0E1417),
    surfaceContainer = Color(0xFF1A2226),
    surfaceContainerHigh = Color(0xFF242D31),
)

@Composable
fun TemaHookGang(scuro: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (scuro) Scuro else Chiaro, content = content)
}
