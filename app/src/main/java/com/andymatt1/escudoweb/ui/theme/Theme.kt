package com.andymatt1.escudoweb.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta EscudoWeb: azul profundo + verde esmeralda (protección)
val BgDeep = Color(0xFF060B1C)
val BgSurface = Color(0xFF0D1530)
val BgCard = Color(0xFF111C3D)
val ShieldGreen = Color(0xFF22D3A6)
val ShieldGreenDim = Color(0xFF12876C)
val AccentCyan = Color(0xFF38BDF8)
val DangerRed = Color(0xFFFF5C7A)
val TextPrimary = Color(0xFFE8F3FF)
val TextSecondary = Color(0xFF8FA6C9)

private val EscudoColors = darkColorScheme(
    primary = ShieldGreen,
    onPrimary = Color(0xFF031018),
    secondary = AccentCyan,
    onSecondary = Color(0xFF031018),
    tertiary = DangerRed,
    background = BgDeep,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgCard,
    onSurfaceVariant = TextSecondary,
    outline = Color(0xFF25355F),
    error = DangerRed
)

private val EscudoTypography = Typography()

@Composable
fun EscudoWebTheme(content: @Composable () -> Unit) {
    // Siempre oscuro: la app es un panel de control tipo escudo.
    MaterialTheme(
        colorScheme = EscudoColors,
        typography = EscudoTypography,
        content = content
    )
}
