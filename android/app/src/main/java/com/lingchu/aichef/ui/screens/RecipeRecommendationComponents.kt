package com.lingchu.aichef.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.MealComboMutations
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.RecipePortions
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.data.primaryCount
import com.lingchu.aichef.data.primaryTotal
import com.lingchu.aichef.data.isSeasoning
import com.lingchu.aichef.data.seasoningMain
import com.lingchu.aichef.ui.MealRoute
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.FeatureGuideItem
import com.lingchu.aichef.ui.components.FeatureInfoButton
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.components.ShimmerBlock
import com.lingchu.aichef.ui.components.needsCompactControls
import com.lingchu.aichef.ui.theme.LingChuDesign

@Composable
internal fun RecipeSkeletonCard() {
    BentoCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ShimmerBlock(modifier = Modifier.width(160.dp).height(22.dp))
            ShimmerBlock(modifier = Modifier.width(78.dp).height(22.dp), cornerRadius = 50.dp)
        }
        ShimmerBlock(modifier = Modifier.fillMaxWidth().height(8.dp), cornerRadius = 4.dp)
        ShimmerBlock(modifier = Modifier.fillMaxWidth(0.88f).height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShimmerBlock(modifier = Modifier.weight(1f).height(52.dp), cornerRadius = 14.dp)
            ShimmerBlock(modifier = Modifier.weight(1f).height(52.dp), cornerRadius = 14.dp)
            ShimmerBlock(modifier = Modifier.weight(1f).height(52.dp), cornerRadius = 14.dp)
        }
        ShimmerBlock(modifier = Modifier.fillMaxWidth().height(46.dp), cornerRadius = 14.dp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendationControls(
    ai: Boolean,
    selectedMode: MealComboMode,
    ingredientCount: Int,
    hasExistingRecipes: Boolean,
    recommending: Boolean,
    customNote: String = "",
    hasUnappliedNote: Boolean = false,
    onCustomNoteChange: (String) -> Unit = {},
    onSelectMode: (MealComboMode) -> Unit,
    onReroll: () -> Unit,
    onSwitchRoute: (MealRoute) -> Unit
) {
    val t = LingChuDesign.tokens
    val compact = needsCompactControls()
    if (!ai) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (compact) "${ingredientCount} 种食材" else "按 $ingredientCount 种食材匹配",
                color = t.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            if (hasExistingRecipes) {
                val chipShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .clip(chipShape)
                        .background(t.subtleSurface, chipShape)
                        .border(1.dp, t.borderHairline, chipShape)
                        .clickable(enabled = !recommending, role = Role.Button, onClick = onReroll)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!compact) Icon(Icons.Default.Refresh, contentDescription = null, tint = t.textPrimary, modifier = Modifier.size(14.dp))
                    Text("换一批", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = t.textPrimary)
                }
            }
            val aiChipShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .clip(aiChipShape)
                    .background(t.accentSoftBg, aiChipShape)
                    .border(1.dp, t.accentPrimary.copy(alpha = 0.4f), aiChipShape)
                    .clickable(enabled = !recommending, role = Role.Button) { onSwitchRoute(MealRoute.AI) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!compact) Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = t.accentPrimary, modifier = Modifier.size(14.dp))
                Text("AI 定制", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = t.accentPrimary)
            }
        }
        return
    }
    BentoCard(
        containerColor = t.cardElevated,
        borderColor = t.borderStrong,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = t.accentPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (compact) "AI 定制" else "AI 定制 · $ingredientCount 种食材",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = t.textPrimary
                )
            }
            Text(
                text = "切回本地",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = t.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !recommending, role = Role.Button) { onSwitchRoute(MealRoute.RECOMMENDED) }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }

        // 窄屏或大字号下换行，各种组合都能直接看到。
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            MealComboMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val pillShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(if (selected) t.accentSoftBg else t.subtleSurface, pillShape)
                        .border(
                            1.dp,
                            if (selected) t.accentPrimary.copy(alpha = 0.55f) else t.borderHairline,
                            pillShape
                        )
                        .clickable(enabled = !recommending, role = Role.Button) {
                            onSelectMode(mode)
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) t.accentPrimary else t.textSecondary
                    )
                }
            }
        }

        val focusManager = LocalFocusManager.current
        CraftTextField(
            value = customNote,
            onValueChange = onCustomNoteChange,
            placeholder = "提点要求或限制（选填，如：少油免辣、不放香菜、给老人小孩吃）",
            singleLine = false,
            maxLines = 2,
            cornerRadius = 11.dp,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (!recommending) onReroll()
                }
            ),
            trailingContent = if (customNote.isNotEmpty() && !recommending) {
                {
                    IconButton(
                        onClick = { onCustomNoteChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "清空定制要求",
                            tint = t.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )

        val rerollLabel = when {
            recommending -> "AI 生成中..."
            hasExistingRecipes && hasUnappliedNote -> "按新要求生成 · ${selectedMode.label}"
            hasExistingRecipes -> "换一批 · ${selectedMode.label}"
            else -> "开始生成 · ${selectedMode.label}"
        }
        GradientPrimaryButton(
            text = rerollLabel,
            icon = if (hasExistingRecipes && !hasUnappliedNote) Icons.Default.Refresh else Icons.Default.AutoAwesome,
            onClick = {
                focusManager.clearFocus()
                onReroll()
            },
            enabled = !recommending,
            modifier = Modifier.fillMaxWidth(),
            height = 40.dp,
            cornerRadius = 11.dp
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MealComboTrayCard(
    comboRecipes: List<Recipe>,
    onOpenRecipe: (Recipe) -> Unit,
    onRemoveRecipe: (Recipe) -> Unit,
    onClearCombo: () -> Unit,
    onAddAllMissingToCart: () -> Unit,
    onOpenCart: () -> Unit
) {
    val t = LingChuDesign.tokens
    val totalMin = remember(comboRecipes) { MealComboMutations.totalCookMinutes(comboRecipes) }
    val totalKcal = remember(comboRecipes) { MealComboMutations.totalCalories(comboRecipes) }
    val mergedMissing = remember(comboRecipes) { MealComboMutations.mergedMissingIngredients(comboRecipes) }
    var addedComboCart by remember(comboRecipes) { mutableStateOf(false) }

    BentoCard(
        containerColor = t.cardElevated,
        borderColor = t.emerald.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = t.emerald,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "餐桌组合 (${comboRecipes.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = t.textPrimary
                )
            }
            Text(
                text = "清空",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = t.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onClearCombo)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            comboRecipes.forEach { dish ->
                val chipShape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .clip(chipShape)
                        .background(t.emeraldSoftBg, chipShape)
                        .border(1.dp, t.emerald.copy(alpha = 0.35f), chipShape)
                        .clickable(role = Role.Button) { onOpenRecipe(dish) }
                        .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = dish.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = t.emerald
                    )
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "移出组合",
                        tint = t.emerald.copy(alpha = 0.8f),
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(role = Role.Button) { onRemoveRecipe(dish) }
                    )
                }
            }
        }

        Text(
            text = if (comboRecipes.all { it.caloriesKcal > 0 }) "约 ${totalMin}m · ${totalKcal} kcal" else "约 ${totalMin} 分钟",
            style = MaterialTheme.typography.labelSmall,
            color = t.textSecondary
        )

        if (mergedMissing.isNotEmpty()) {
            val btnShape = RoundedCornerShape(11.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(btnShape)
                    .background(if (addedComboCart) t.emeraldSoftBg else t.subtleSurface, btnShape)
                    .border(
                        1.dp,
                        if (addedComboCart) t.emerald.copy(alpha = 0.45f) else t.borderStrong,
                        btnShape
                    )
                    .clickable(role = Role.Button) {
                        if (addedComboCart) {
                            onOpenCart()
                        } else {
                            onAddAllMissingToCart()
                            addedComboCart = true
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (addedComboCart) Icons.Default.Check else Icons.Default.AddShoppingCart,
                    contentDescription = null,
                    tint = if (addedComboCart) t.emerald else t.accentPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (addedComboCart) {
                        "已入清单 · 查看"
                    } else {
                        "缺料入清单 (${mergedMissing.size})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (addedComboCart) t.emerald else t.textPrimary
                )
            }
        }
    }
}

@Composable
internal fun HeatLevelBadge(heat: String) {
    val clean = heat.trim()
    if (clean.isEmpty()) return
    val t = LingChuDesign.tokens
    val (bg, tint, border) = when {
        clean.contains("猛火") || clean.contains("大火") -> Triple(
            t.dangerSoftBg,
            t.danger,
            t.danger.copy(alpha = 0.42f)
        )
        clean.contains("中火") || clean.contains("中小火") -> Triple(
            t.accentSoftBg,
            t.accentPrimary,
            t.accentPrimary.copy(alpha = 0.42f)
        )
        clean.contains("小火") || clean.contains("微火") -> Triple(
            t.amberSoftBg,
            t.amber,
            t.amber.copy(alpha = 0.42f)
        )
        else -> Triple(
            t.emeraldSoftBg,
            t.emerald,
            t.emerald.copy(alpha = 0.35f)
        )
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            Icons.Default.LocalFireDepartment,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = clean,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

@Composable
private fun MainIngredientStatus(recipe: Recipe, missing: List<String>) {
    val t = LingChuDesign.tokens
    val special = recipe.seasoningMain
    val complete = missing.isEmpty()
    val expandable = missing.size > 2
    var expanded by remember(recipe.id, missing) { mutableStateOf(false) }
    val tint = if (complete) t.emerald else t.amber
    val message = when {
        !complete -> {
            val names = if (expanded) missing else missing.take(2)
            "还缺 " + names.joinToString("、", transform = SafetyFilter::bareName)
        }
        special != null -> "主料为$special"
        recipe.primaryTotal == 0 -> "仅调味"
        else -> "主料已齐"
    }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .background(if (complete) t.emeraldSoftBg else t.amberSoftBg)
            .then(if (expandable) Modifier.clickable(role = Role.Button) { expanded = !expanded } else Modifier)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, style = MaterialTheme.typography.titleSmall, color = tint,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (expandable) {
                Text(if (expanded) "收起" else "展开 ${missing.size} 样", color = tint,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
        if (special == null && recipe.primaryTotal > 0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("主料 ${recipe.primaryCount}/${recipe.primaryTotal}", color = t.textSecondary,
                    style = MaterialTheme.typography.labelMedium)
                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(50))
                    .background(t.textMuted.copy(alpha = 0.16f))) {
                    Box(Modifier.fillMaxWidth(recipe.matchPercent.coerceIn(0, 100) / 100f)
                        .height(5.dp).clip(RoundedCornerShape(50)).background(t.primaryGradient))
                }
                Text("匹配 ${recipe.matchPercent}%", color = t.textPrimary,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipeBentoCard(
    rank: Int,
    recipe: Recipe,
    isFavorite: Boolean,
    isInCombo: Boolean,
    conflictRestrictions: List<String>,
    profileReady: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleCombo: () -> Unit,
    onDismissRecipe: (() -> Unit)? = null,
    onAddMissingToCart: () -> Unit,
    onOpenCart: () -> Unit,
    onClick: () -> Unit
) {
    val t = LingChuDesign.tokens
    val portions = remember(recipe) { RecipePortions.forRecipe(recipe) }
    val allowed = profileReady && conflictRestrictions.isEmpty()
    val compact = needsCompactControls()
    val realMissing = remember(recipe.title, recipe.missingIngredients) {
        recipe.missingIngredients.filterNot(recipe::isSeasoning)
    }
    var addedMissingFeedback by remember(recipe.id, realMissing) { mutableStateOf(false) }

    BentoCard(
        onClick = if (allowed && recipe.steps.isNotEmpty()) onClick else null,
        borderColor = if (rank == 1) t.accentPrimary.copy(alpha = 0.42f) else t.borderHairline,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (conflictRestrictions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(t.dangerSoftBg)
                    .border(1.dp, t.danger.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = t.danger, modifier = Modifier.size(16.dp))
                Text(
                    text = "含忌口/过敏原：${conflictRestrictions.joinToString("、")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.danger
                )
            }
        }

        // 窄屏优先为完整菜名留出宽度。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!compact) Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (rank == 1) t.accentSoftBg else t.subtleSurface)
                        .border(
                            1.dp,
                            if (rank == 1) t.accentPrimary.copy(alpha = 0.4f) else t.borderHairline,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (rank < 10) "0$rank" else "$rank",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (rank == 1) t.accentPrimary else t.textSecondary
                    )
                }
                Text(
                    text = recipe.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = t.textPrimary
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isFavorite) t.amberSoftBg else t.subtleSurface)
                        .border(
                            1.dp,
                            if (isFavorite) t.amber.copy(alpha = 0.45f) else t.borderHairline,
                            CircleShape
                        )
                        .clickable(role = Role.Button, onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏菜谱",
                        tint = if (isFavorite) t.amber else t.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (onDismissRecipe != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(t.subtleSurface)
                            .border(1.dp, t.borderHairline, CircleShape)
                            .clickable(role = Role.Button, onClick = onDismissRecipe),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "移除不喜欢的菜谱",
                            tint = t.textMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        MainIngredientStatus(recipe, realMissing)

        // RAG 真实食谱来源 & 爱吃偏好命中轻提示
        if (recipe.ragSource.isNotBlank() || recipe.preferenceMatch.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (recipe.ragSource.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(t.subtleSurface)
                            .border(1.dp, t.borderHairline, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = t.textSecondary, modifier = Modifier.size(12.dp))
                        Text(
                            text = recipe.ragSource,
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textSecondary
                        )
                    }
                }
                if (recipe.preferenceMatch.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(t.accentSoftBg)
                            .border(1.dp, t.accentPrimary.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = t.accentPrimary, modifier = Modifier.size(12.dp))
                        Text(
                            text = recipe.preferenceMatch,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = t.accentPrimary
                        )
                    }
                }
            }
        }

        if (portions.description.isNotBlank()) Text(
            text = portions.description,
            style = MaterialTheme.typography.bodyMedium,
            color = t.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        // 21st.dev 三格微型指标 Bento 栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMiniCell(
                icon = Icons.Default.AccessTime,
                label = "耗时",
                value = "${recipe.cookMinutes}m",
                tint = t.accentPrimary,
                modifier = Modifier.weight(1f)
            )
            StatMiniCell(
                icon = Icons.Default.LocalFireDepartment,
                label = "热量",
                value = if (recipe.caloriesKcal > 0) "${recipe.caloriesKcal} kcal" else "未估算",
                tint = t.amber,
                modifier = Modifier.weight(1f)
            )
            StatMiniCell(
                icon = Icons.Default.Speed,
                label = "难度",
                value = recipe.difficulty,
                tint = t.emerald,
                modifier = Modifier.weight(1f)
            )
        }

        // 整菜火候节奏摘要（一眼看懂开火切换顺序）
        val heatFlow = remember(recipe) { RecipeNormalizer.summarizeHeatFlow(recipe) }
        if (heatFlow.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(t.accentSoftBg)
                    .border(1.dp, t.accentPrimary.copy(alpha = 0.28f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.LocalFireDepartment,
                    contentDescription = null,
                    tint = t.accentPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "火候节奏：${heatFlow.joinToString(" → ")}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = t.accentPrimary
                )
            }
        }

        Text(
            portions.heading,
            color = t.textPrimary,
            style = MaterialTheme.typography.titleSmall
        )
        // Display hints never become inventory or shopping keys.
        val (stapleNeeds, mainMatched) = remember(recipe.title, recipe.matchedIngredients) {
            recipe.matchedIngredients.partition(recipe::isSeasoning)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            mainMatched.forEach { ing ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(t.emeraldSoftBg)
                        .border(1.dp, t.emerald.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "✓ ${portions.ingredient(ing)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.emerald
                    )
                }
            }
            stapleNeeds.forEach { staple ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(t.subtleSurface)
                        .border(1.dp, t.borderStrong, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "常备调味 · ${portions.ingredient(staple)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textSecondary
                    )
                }
            }
            realMissing.forEach { miss ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(t.amberSoftBg)
                        .border(1.dp, t.amber.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "缺 ${portions.ingredient(miss)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.amber
                    )
                }
            }
        }

        // 缺料一键转买菜清单按钮
        if (allowed && realMissing.isNotEmpty()) {
            val cartBtnShape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cartBtnShape)
                    .background(if (addedMissingFeedback) t.emeraldSoftBg else t.subtleSurface, cartBtnShape)
                    .border(
                        1.dp,
                        if (addedMissingFeedback) t.emerald.copy(alpha = 0.45f) else t.borderStrong,
                        cartBtnShape
                    )
                    .clickable(role = Role.Button) {
                        if (addedMissingFeedback) {
                            onOpenCart()
                        } else {
                            onAddMissingToCart()
                            addedMissingFeedback = true
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (addedMissingFeedback) Icons.Default.Check else Icons.Default.AddShoppingCart,
                    contentDescription = null,
                    tint = if (addedMissingFeedback) t.emerald else t.accentPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (addedMissingFeedback) {
                        "已入清单 · 查看"
                    } else {
                        "缺料入清单 (${realMissing.size})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (addedMissingFeedback) t.emerald else t.textPrimary
                )
            }
        }

        // 缺料智能替代卡片
        if (allowed && recipe.substitutions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(t.subtleSurface)
                    .border(1.dp, t.borderHairline, RoundedCornerShape(14.dp))
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                recipe.substitutions.forEach { sub ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = t.accentPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val notePart = if (sub.note.isNotBlank()) "（${sub.note}）" else ""
                        Text(
                            text = "缺「${sub.missing}」→ 可用「${sub.substitute}」$notePart",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textPrimary
                        )
                    }
                }
            }
        }

        if (allowed && recipe.steps.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val comboShape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(comboShape)
                        .background(if (isInCombo) t.emeraldSoftBg else t.subtleSurface, comboShape)
                        .border(
                            1.dp,
                            if (isInCombo) t.emerald.copy(alpha = 0.5f) else t.borderStrong,
                            comboShape
                        )
                        .clickable(role = Role.Button, onClick = onToggleCombo)
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isInCombo) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = null,
                        tint = if (isInCombo) t.emerald else t.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isInCombo) "已选" else if (compact) "组合" else "加入组合",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isInCombo) t.emerald else t.textPrimary
                    )
                }

                GradientPrimaryButton(
                    text = "跟做 (${recipe.steps.size}步)",
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    onClick = onClick,
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                    cornerRadius = 14.dp
                )
            }
        }
    }
}

@Composable
private fun StatMiniCell(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val t = LingChuDesign.tokens
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(t.subtleSurface, shape)
            .border(1.dp, t.borderHairline, shape)
            .padding(horizontal = if (needsCompactControls()) 5.dp else 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = t.textPrimary
        )
    }
}
