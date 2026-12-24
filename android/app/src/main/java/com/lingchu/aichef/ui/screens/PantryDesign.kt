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
    openSettings: () -> Unit,
    openChef: () -> Unit
) {
    val c = pantryColors
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GeminiChefAvatar(size = 38.dp, cornerRadius = 12.dp)
            Spacer(Modifier.width(9.dp))
            Text("灵厨", color = c.heading, fontFamily = pantryTitle, fontSize = 18.sp)
            if (health.storageError) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "配置需修复",
                    color = c.warning,
                    fontFamily = pantryText,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "打开设置修复配置", role = Role.Button, onClick = openSettings)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.wash)
                    .clickable(role = Role.Button, onClick = openChef)
                    .heightIn(min = 38.dp)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    "问 AI 主厨",
                    tint = c.active,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    "问主厨",
                    color = c.active,
                    fontFamily = pantryText,
                    fontSize = 13.5.sp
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
        val scaledFont = (15f / LocalDensity.current.fontScale.coerceAtLeast(1f) *
            LocalDensity.current.fontScale.coerceIn(1f, 1.14f)).sp
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 主按钮直达选菜，消除“本地 vs AI”前置思考分叉
            Row(
                Modifier.weight(1.65f).heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(15.dp)).background(c.button)
                    .clickable(role = Role.Button) { onSelect(MealRoute.RECOMMENDED) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "看看能做什么（$mealSize）",
                    fontFamily = pantryTitle,
                    color = Color.White,
                    fontSize = scaledFont,
                    lineHeight = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // 次按钮按需直达 AI 定制，不与主按钮平权打架
            Row(
                Modifier.weight(0.85f).heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(15.dp)).background(c.wash)
                    .clickable(role = Role.Button) { onSelect(MealRoute.AI) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp), tint = c.active)
                Spacer(Modifier.width(4.dp))
                Text(
                    "AI 定制",
                    fontFamily = pantryTitle,
                    color = c.active,
                    fontSize = scaledFont,
                    lineHeight = 22.sp,
                    maxLines = 1
                )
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
