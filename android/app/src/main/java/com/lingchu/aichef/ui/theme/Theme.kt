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
    canvas = Color(0xFF141F1A),           // 松木暗夜底，与识材页完全统一
    cardSurface = Color(0xFF1A2821),      // 温润深松卡片
    cardElevated = Color(0xFF21332A),     // 轻抬升卡片
    subtleSurface = Color(0xFF263A30),    // 输入框/轻量胶囊底
    dockSurface = Color(0xFF141F1A),      // 统一贴底导航色
    borderHairline = Color(0xFF2E4337),   // 细边框
    borderStrong = Color(0xFF425D4E),     // 强调边框
    textPrimary = Color(0xFFF3F3E7),      // 柔米白主字
    textSecondary = Color(0xFFB4BDB1),    // 柔灰绿次字
    textMuted = Color(0xFF88968A),        // 弱化文字
    accentPrimary = Color(0xFF7FD4A3),    // 厨房嫩芽青绿
    accentSecondary = Color(0xFF227A4C),  // 按钮深翠绿
    accentSoftBg = Color(0xFF233A2E),
    emerald = Color(0xFF7FD4A3),          // 匹配/健康青绿
    emeraldSoftBg = Color(0xFF1E362B),
    amber = Color(0xFFFFBD85),            // 火候/缺料暖杏
    amberSoftBg = Color(0xFF3A2C1D),
    danger = Color(0xFFFFB6AC),           // 过敏原柔红
    dangerSoftBg = Color(0xFF3B2222),
    primaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFF227A4C), Color(0xFF185C38))
    ),
    heroCardGradient = Brush.linearGradient(
        listOf(Color(0xFF1E3228), Color(0xFF16241D))
    ),
    glowPrimary = Color(0x18227A4C),
    glowSecondary = Color(0x127FD4A3)
)

private val LightDesignTokens = LingChuDesignTokens(
    isDark = false,
    canvas = Color(0xFFFBF7EF),           // 暖米纸画布，全站与识材首页浑然一体
    cardSurface = Color(0xFFFFFFFF),      // 纯净白卡片
    cardElevated = Color(0xFFFDFBF6),     // 温润暖白卡片
    subtleSurface = Color(0xFFEFECE2),    // 柔和米灰底
    dockSurface = Color(0xFFFBF7EF),      // 统一贴底导航色
    borderHairline = Color(0xFFE3DDD1),   // 暖纸细线
    borderStrong = Color(0xFFD2C9B8),     // 暖纸强调线
    textPrimary = Color(0xFF182E23),      // 墨绿黑主字
    textSecondary = Color(0xFF5D6158),    // 温润灰次字
    textMuted = Color(0xFF7E7B71),        // 弱化文字
    accentPrimary = Color(0xFF185C38),    // 灵厨青绿主色
    accentSecondary = Color(0xFF1D6B42),  // 渐变高亮青绿
    accentSoftBg = Color(0xFFE6EFE5),
    emerald = Color(0xFF165F39),          // 厨房鲜绿
    emeraldSoftBg = Color(0xFFE6F2EA),
    amber = Color(0xFF9A4E16),            // 暖灶琥珀
    amberSoftBg = Color(0xFFFAF0E2),
    danger = Color(0xFFAB352D),           // 过敏原砖红
    dangerSoftBg = Color(0xFFFCEBE9),
    primaryGradient = Brush.horizontalGradient(
        listOf(Color(0xFF1D6B42), Color(0xFF144E2F))
    ),
    heroCardGradient = Brush.linearGradient(
        listOf(Color(0xFFF2F6EE), Color(0xFFFBF7EF))
    ),
    glowPrimary = Color(0x14185C38),
    glowSecondary = Color(0x109A4E16)
)

val LocalLingChuTokens = staticCompositionLocalOf { LightDesignTokens }

object LingChuDesign {
    val tokens: LingChuDesignTokens
        @Composable get() = LocalLingChuTokens.current
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF185C38),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6EFE5),
    onPrimaryContainer = Color(0xFF0E3822),
    secondary = Color(0xFF9A4E16),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFAF0E2),
    onSecondaryContainer = Color(0xFF4F2506),
    tertiary = Color(0xFF9A4E16),
    tertiaryContainer = Color(0xFFFAF0E2),
    onTertiaryContainer = Color(0xFF4F2506),
    background = Color(0xFFFBF7EF),
    onBackground = Color(0xFF182E23),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF182E23),
    surfaceVariant = Color(0xFFEFECE2),
    onSurfaceVariant = Color(0xFF5D6158),
    error = Color(0xFFAB352D),
    errorContainer = Color(0xFFFCEBE9),
    onErrorContainer = Color(0xFF6B1D17),
    outline = Color(0xFFE3DDD1)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD4A3),
    onPrimary = Color(0xFF0B2A1A),
    primaryContainer = Color(0xFF19643F),
    onPrimaryContainer = Color(0xFFE6F5EC),
    secondary = Color(0xFFFFBD85),
    onSecondary = Color(0xFF3E2006),
    secondaryContainer = Color(0xFF3A2C1D),
    onSecondaryContainer = Color(0xFFFFE5CC),
    tertiary = Color(0xFFFFBD85),
    tertiaryContainer = Color(0xFF3A2C1D),
    onTertiaryContainer = Color(0xFFFFE5CC),
    background = Color(0xFF141F1A),
    onBackground = Color(0xFFF3F3E7),
    surface = Color(0xFF1A2821),
    onSurface = Color(0xFFF3F3E7),
    surfaceVariant = Color(0xFF263A30),
    onSurfaceVariant = Color(0xFFB4BDB1),
    error = Color(0xFFFFB6AC),
    errorContainer = Color(0xFF3B2222),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF364C40)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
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
        fontWeight = FontWeight.Bold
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
        fontWeight = FontWeight.Bold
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
