package com.lingchu.aichef.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lingchu.aichef.R
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MealRoute
import com.lingchu.aichef.ui.HealthBadgeState
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.theme.LingChuDesign

@Immutable
internal class PantryColors(dark: Boolean) {
    val paper = if (dark) Color(0xFF141F1A) else Color(0xFFFBF7EF)
    val heading = if (dark) Color(0xFFF3F3E7) else Color(0xFF182E23)
    val ink = if (dark) Color(0xFFF0F1E9) else Color(0xFF20231F)
    val muted = if (dark) Color(0xFFB4BDB1) else Color(0xFF706E65)
    val line = if (dark) Color(0xFF43564A) else Color(0xFFDBD5C9)
    val field = if (dark) Color(0xFF1C2A23) else Color(0xFFF8F4EB)
    val wash = if (dark) Color(0xFF293F32) else Color(0xFFE9EBD9)
    val active = if (dark) Color(0xFF9BDFB4) else Color(0xFF165F39)
    val button = if (dark) Color(0xFF19643F) else Color(0xFF185C38)
    val warning = if (dark) Color(0xFFFFBD85) else Color(0xFF954716)
    val error = if (dark) Color(0xFFFFB6AC) else Color(0xFFAB352D)
}

private val day = PantryColors(false)
private val night = PantryColors(true)
internal val pantryColors: PantryColors
    @Composable get() = if (LingChuDesign.tokens.isDark) night else day

// Small, local subsets of Noto Serif SC for fixed labels. User text uses the system fallback.
// Match the actual font weights so Compose does not add synthetic bold to the bundled faces.
internal val pantryTitle = FontFamily(Font(R.font.pantry_display, weight = FontWeight(710)))
internal val pantryText = FontFamily(Font(R.font.pantry_text, weight = FontWeight(555)))

@Composable
internal fun PantryHeader(
    health: HealthBadgeState,
    shoppingCount: Int,
    openSettings: () -> Unit,
    openShopping: () -> Unit,
    switchTheme: () -> Unit
) {
    val c = pantryColors
    val dark = LingChuDesign.tokens.isDark
    val status = when {
        health.checking -> "检测中"
        health.modelVerified -> "模型已验证"
        health.connected == true -> "服务已连接"
        health.connected == false -> "连接未通过"
        else -> "本地可用"
    }
    val statusColor = if (health.connected == false) c.warning else c.active
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GeminiChefAvatar(size = 41.dp, cornerRadius = 13.dp)
            Spacer(Modifier.width(9.dp))
            Row(
                Modifier.clip(RoundedCornerShape(14.dp))
                    .clickable(onClickLabel = "打开连接设置", role = Role.Button, onClick = openSettings)
                    .heightIn(min = 48.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(statusColor, CircleShape))
                Spacer(Modifier.width(9.dp))
                Text(status, color = statusColor, fontFamily = pantryTitle, fontSize = 14.sp)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = openShopping) {
                Box {
                    Icon(
                        Icons.Outlined.ShoppingCart,
                        if (shoppingCount > 0) "买菜清单，待买 ${shoppingCount} 项" else "打开买菜清单",
                        tint = c.heading, modifier = Modifier.size(26.dp)
                    )
                    if (shoppingCount > 0) {
                        Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-2).dp)
                            .size(8.dp).background(c.active, CircleShape))
                    }
                }
            }
            IconButton(onClick = switchTheme) {
                Icon(
                    if (dark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                    if (dark) "切换浅色模式" else "切换暗色模式",
                    tint = c.heading, modifier = Modifier.size(27.dp)
                )
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Fit the six Chinese glyphs alongside the still life, including on narrow screens.
            val fontScale = LocalDensity.current.fontScale
            val titleSize = (maxWidth.value * 0.091f / fontScale).coerceAtMost(43f)
            val height = (maxWidth * 0.31f).coerceIn(95.dp, 164.dp)
            Box(Modifier.fillMaxWidth().height(height)) {
                Image(
                    painterResource(R.drawable.pantry_hero), contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.align(Alignment.CenterEnd).offset(x = 8.dp)
                        .fillMaxWidth(0.494f).requiredHeight(height + 10.dp)
                )
                Text(
                    "今天吃什么？", fontSize = titleSize.sp, lineHeight = (titleSize * 1.32f).sp,
                    fontFamily = pantryTitle, color = c.heading, maxLines = 1,
                    modifier = Modifier.align(Alignment.CenterStart).semantics { heading() }
                )
            }
        }
    }
}

@Composable
internal fun CaptureBar(enabled: Boolean, camera: () -> Unit, album: () -> Unit) {
    val c = pantryColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.wash),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CaptureOption("拍照识食材", Icons.Outlined.PhotoCamera, enabled, camera)
        Box(Modifier.width(1.dp).height(32.dp).background(c.muted.copy(alpha = 0.25f)))
        CaptureOption("相册选图", Icons.Outlined.Photo, enabled, album)
    }
}

@Composable
private fun RowScope.CaptureOption(label: String, symbol: ImageVector, enabled: Boolean, action: () -> Unit) {
    val c = pantryColors
    val color = if (enabled) c.heading else c.muted
    Row(
        Modifier.weight(1f).clickable(enabled = enabled, role = Role.Button, onClick = action)
            .heightIn(min = 53.dp).padding(horizontal = 5.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (LocalDensity.current.fontScale <= 1.15f) {
            Icon(symbol, null, Modifier.size(26.dp), tint = color)
            Spacer(Modifier.width(9.dp))
        }
        Text(label, color = color, fontFamily = pantryTitle, fontSize = 16.sp, lineHeight = 21.sp)
    }
}

@Composable
internal fun PantrySectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.semantics { heading() }, fontFamily = pantryTitle, fontSize = 21.sp,
        lineHeight = 29.sp, color = pantryColors.ink
    )
}

@Composable
internal fun RecommendBar(mealSize: Int, limit: Int, busy: Boolean, onSelect: (MealRoute) -> Unit) {
    val c = pantryColors
    val enabled = !busy && mealSize in 1..limit
    if (enabled) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MealRoute.entries.forEach { route ->
                val primary = route == MealRoute.RECOMMENDED
                val tint = if (primary) Color.White else c.active
                Row(
                    Modifier.weight(if (primary) 1.15f else 1f).heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(15.dp)).background(if (primary) c.button else c.wash)
                        .clickable(role = Role.Button) { onSelect(route) }.padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(route.label, fontFamily = pantryTitle, color = tint,
                        fontSize = (15f / LocalDensity.current.fontScale.coerceAtLeast(1f) *
                            LocalDensity.current.fontScale.coerceIn(1f, 1.14f)).sp, lineHeight = 22.sp)
                }
            }
        }
        return
    }
    val label = when {
        busy -> "正在识别食材"
        mealSize > limit -> "请选择不超过 ${limit} 种食材"
        mealSize == 0 -> "选一样主料试试"
        else -> "生成菜谱（$mealSize）"
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 7.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) c.button else c.wash)
            .heightIn(min = 52.dp).padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        val color = if (enabled) Color.White else c.muted
        Icon(Icons.Default.AutoAwesome, null, Modifier.size(23.dp), tint = color)
        Spacer(Modifier.width(9.dp))
        Text(label, fontFamily = pantryTitle, color = color,
            fontSize = if (mealSize > limit) 16.sp else 19.sp, lineHeight = 25.sp)
    }
}

/** The rest of the app keeps its own dock and its full-screen cooking behavior. */
@Composable
internal fun PantryNavigation(recipeCount: Int, onSelect: (AppTab) -> Unit) {
    val c = pantryColors
    Row(
        Modifier.fillMaxWidth().background(c.paper).navigationBarsPadding()
            .padding(horizontal = 8.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppTab.entries.forEach { tab ->
            val selected = tab == AppTab.SCAN
            val tint = if (selected) c.active else c.muted
            val icon = when (tab) {
                AppTab.SCAN -> Icons.Default.CameraAlt
                AppTab.RECIPES -> Icons.Default.RestaurantMenu
                AppTab.CHEF -> Icons.Default.AutoAwesome
                AppTab.SETTINGS -> Icons.Default.Tune
            }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .selectable(selected, role = Role.Tab) { onSelect(tab) }
                    .heightIn(min = 64.dp).padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box {
                    Icon(icon, null, Modifier.size(24.dp), tint = tint)
                    if (tab == AppTab.RECIPES && recipeCount > 0) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp)
                            .size(6.dp).background(c.active, CircleShape))
                    }
                }
                Spacer(Modifier.height(3.dp))
                val shortLabel = tab == AppTab.SETTINGS && LocalDensity.current.fontScale > 1.16f
                Text(
                    if (shortLabel) "设置" else tab.label,
                    modifier = if (shortLabel) Modifier.clearAndSetSemantics { contentDescription = tab.label } else Modifier,
                    color = tint, fontSize = 13.sp, lineHeight = 18.sp,
                    fontFamily = if (selected) pantryTitle else pantryText,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
