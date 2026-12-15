package com.frc.multimedia.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ColorDarkOnCeleste = androidx.compose.ui.graphics.Color(0xFF05202E)
private val ColorOutline = androidx.compose.ui.graphics.Color(0xFF2C4B5E)

private val DarkColors = darkColorScheme(
    primary = Celeste,
    onPrimary = ColorDarkOnCeleste,
    primaryContainer = CelesteSuave,
    onPrimaryContainer = Texto,
    secondary = CelesteLight,
    onSecondary = ColorDarkOnCeleste,
    secondaryContainer = SuperficieAlta,
    onSecondaryContainer = Texto,
    tertiary = CelesteDark,
    onTertiary = Blanco,
    background = Fondo,
    onBackground = Texto,
    surface = Superficie,
    onSurface = Texto,
    surfaceVariant = SuperficieAlta,
    onSurfaceVariant = TextoSecundario,
    outline = ColorOutline,
    error = RojoError,
    onError = Negro
)

@Composable
fun AdoroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = AdoroTypography,
        content = content
    )
}
