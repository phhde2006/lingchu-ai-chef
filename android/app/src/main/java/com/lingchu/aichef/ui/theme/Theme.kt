package com.lingchu.aichef.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("曜石暗色"),
    LIGHT("纯净浅色")
}

@Immutable
data class LingChuDesignTokens(
    val isDark: Boolean,
    val canvas: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val subtleSurface: Color,
    val dockSurface: Color,
    val borderHairline: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentSoftBg: Color,
    val emerald: Color,
    val emeraldSoftBg: Color,
    val amber: Color,
    val amberSoftBg: Color,
    val danger: Color,
    val dangerSoftBg: Color,
    val primaryGradient: Brush,
    val heroCardGradient: Brush,
    val glowPrimary: Color,
    val glowSecondary: Color
)

private val DarkDesignTokens = LingChuDesignTokens(
    isDark = true,
    canvas = Color(0xFF09090B),           // Zinc-950
    cardSurface = Color(0xFF121216),      // Sleek dark Bento surface
    cardElevated = Color(0xFF1A1A20),     // Elevated Bento surface
    subtleSurface = Color(0xFF1F1F26),    // Zinc-850 input/chip fill
    dockSurface = Color(0xEB15151A),      // Translucent floating dock
    borderHairline = Color(0x1FFFFFFF),   // White 12% crisp 1dp border
    borderStrong = Color(0x38FFFFFF),     // White 22% active border
    textPrimary = Color(0xFFFAFAFA),      // Zinc-50
    textSecondary = Color(0xFFA1A1AA),    // Zinc-400
    textMuted = Color(0xFF71717A),        // Zinc-500
    accentPrimary = Color(0xFFFB923C),    // Warm Culinary Orange-400
    accentSecondary = Color(0xFFF97316),  // Orange-500
    accentSoftBg = Color(0x29F97316),
    emerald = Color(0xFF34D399),          // Emerald-400
    emeraldSoftBg = Color(0x2410B981),
    amber = Color(0xFFFBBF24),            // Amber-400
    amberSoftBg = Color(0x24F59E0B),
    danger = Color(0xFFF87171),           // Red-400
    dangerSoftBg = Color(0x26EF4444),
    primaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFFF97316), Color(0xFFEA580C))
    ),
    heroCardGradient = Brush.linearGradient(
        listOf(Color(0xFF261710), Color(0xFF141418))
    ),
    glowPrimary = Color(0x28F97316),
    glowSecondary = Color(0x1A10B981)
)

private val LightDesignTokens = LingChuDesignTokens(
    isDark = false,
    canvas = Color(0xFFF7F7FA),           // Crisp Alabaster Zinc-50
    cardSurface = Color(0xFFFFFFFF),      // Pure crisp white Bento card
    cardElevated = Color(0xFFFFFFFF),
    subtleSurface = Color(0xFFF1F1F5),    // Zinc-100 input/chip fill
    dockSurface = Color(0xF2FFFFFF),      // Translucent white floating dock
    borderHairline = Color(0xFFE4E4E9),   // Zinc-200 1dp hairline border
    borderStrong = Color(0xFFD1D1DB),     // Zinc-300 border
    textPrimary = Color(0xFF09090B),      // Zinc-950
    textSecondary = Color(0xFF52525B),    // Zinc-600
    textMuted = Color(0xFF71717A),        // Zinc-500
    accentPrimary = Color(0xFFEA580C),    // Rich Culinary Orange-600
    accentSecondary = Color(0xFFF97316),  // Orange-500
    accentSoftBg = Color(0xFFFFF1E8),
    emerald = Color(0xFF059669),          // Emerald-600
    emeraldSoftBg = Color(0xFFECFDF5),
    amber = Color(0xFFD97706),            // Amber-600
    amberSoftBg = Color(0xFFFFFBEB),
    danger = Color(0xFFDC2626),           // Red-600
    dangerSoftBg = Color(0xFFFEF2F2),
    primaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFFF97316), Color(0xFFEA580C))
    ),
    heroCardGradient = Brush.linearGradient(
        listOf(Color(0xFFFFF5EE), Color(0xFFFFFFFF))
    ),
    glowPrimary = Color(0x1EF97316),
    glowSecondary = Color(0x1410B981)
)

val LocalLingChuTokens = staticCompositionLocalOf { DarkDesignTokens }

object LingChuDesign {
    val tokens: LingChuDesignTokens
        @Composable get() = LocalLingChuTokens.current
}

private val LightColors = lightColorScheme(
    primary = Color(0xFFEA580C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF431407),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF7F7FA),
    onBackground = Color(0xFF09090B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF09090B),
    surfaceVariant = Color(0xFFF1F1F5),
    onSurfaceVariant = Color(0xFF52525B),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEF2F2),
    onErrorContainer = Color(0xFF7F1D1D),
    outline = Color(0xFFE4E4E9)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFB923C),
    onPrimary = Color(0xFF2B0E02),
    primaryContainer = Color(0xFF431407),
    onPrimaryContainer = Color(0xFFFFEDD5),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF022C22),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFFFBBF24),
    tertiaryContainer = Color(0xFF451A03),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF09090B),
    onBackground = Color(0xFFFAFAFA),
    surface = Color(0xFF121216),
    onSurface = Color(0xFFFAFAFA),
    surfaceVariant = Color(0xFF1F1F26),
    onSurfaceVariant = Color(0xFFA1A1AA),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF3B1214),
    onErrorContainer = Color(0xFFFECACA),
    outline = Color(0x28FFFFFF)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun LingChuTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    val tokens = if (useDark) DarkDesignTokens else LightDesignTokens

    CompositionLocalProvider(LocalLingChuTokens provides tokens) {
        MaterialTheme(
            colorScheme = if (useDark) DarkColors else LightColors,
            typography = AppTypography,
            content = content
        )
    }
}
