package com.lingchu.aichef.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Persimmon = Color(0xFFD95D39)
val PersimmonDark = Color(0xFFFF8A65)
val HerbGreen = Color(0xFF2E7D5B)
val HerbGreenLight = Color(0xFF81C784)
val WarmCream = Color(0xFFFDF8F4)
val WarmSurface = Color(0xFFF7EFE8)
val WarmDarkBg = Color(0xFF171412)
val WarmDarkSurface = Color(0xFF231E1B)

private val LightColors = lightColorScheme(
    primary = Persimmon,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD1),
    onPrimaryContainer = Color(0xFF3E0800),
    secondary = HerbGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4F0E2),
    onSecondaryContainer = Color(0xFF002114),
    background = WarmCream,
    onBackground = Color(0xFF201A18),
    surface = Color.White,
    onSurface = Color(0xFF201A18),
    surfaceVariant = WarmSurface,
    onSurfaceVariant = Color(0xFF53433E)
)

private val DarkColors = darkColorScheme(
    primary = PersimmonDark,
    onPrimary = Color(0xFF4A1200),
    primaryContainer = Color(0xFF70240C),
    onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = HerbGreenLight,
    onSecondary = Color(0xFF003823),
    secondaryContainer = Color(0xFF14523A),
    onSecondaryContainer = Color(0xFFD4F0E2),
    background = WarmDarkBg,
    onBackground = Color(0xFFEDE0DA),
    surface = WarmDarkSurface,
    onSurface = Color(0xFFEDE0DA),
    surfaceVariant = Color(0xFF322A26),
    onSurfaceVariant = Color(0xFFD8C2BA)
)

@Composable
fun LingChuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
