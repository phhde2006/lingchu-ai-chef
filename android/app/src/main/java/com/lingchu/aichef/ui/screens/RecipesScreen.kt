package com.lingchu.aichef.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.MealComboMutations
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.FeatureGuideItem
import com.lingchu.aichef.ui.components.FeatureInfoButton
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.components.IconSquircle
import com.lingchu.aichef.ui.components.SegmentedPillSwitch
import com.lingchu.aichef.ui.theme.LingChuDesign

internal enum class RecipesSubTab {
    RECOMMENDED,
    FAVORITES,
    SHOWCASE
}

@Composable
fun RecipesScreen(vm: MainViewModel) {
    val t = LingChuDesign.tokens
    val recommending by vm.recommending.collectAsStateWithLifecycle()
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val ingredients by vm.ingredients.collectAsStateWithLifecycle()
    val resultMode by vm.resultMode.collectAsStateWithLifecycle()
    val ragRecipeCount by vm.ragRecipeCount.collectAsStateWithLifecycle()
    val omitted by vm.omitted.collectAsStateWithLifecycle()
    val selectedComboMode by vm.selectedComboMode.collectAsStateWithLifecycle()
    val selectedComboRecipes by vm.selectedComboRecipes.collectAsStateWithLifecycle()
    val favorites by vm.favoriteRecipes.collectAsStateWithLifecycle()
    val manualLikedDishes by vm.manualLikedDishes.collectAsStateWithLifecycle()
    val useTasteWeight by vm.useTasteWeight.collectAsStateWithLifecycle()
    val tasteSummary by vm.tastePreferenceSummary.collectAsStateWithLifecycle()
    val cookedDishes by vm.cookedDishes.collectAsStateWithLifecycle()
    val shoppingList by vm.shoppingList.collectAsStateWithLifecycle()
    val chefSessions by vm.chefSessions.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val staleNotice by vm.recipesStaleNotice.collectAsStateWithLifecycle()
    val errorMsg by vm.recipeError.collectAsStateWithLifecycle()
    val activeRecipe by vm.activeRecipe.collectAsStateWithLifecycle()
    val activeDetailSessionId by vm.activeDetailSessionId.collectAsStateWithLifecycle()

    var subTab by remember { mutableStateOf(RecipesSubTab.RECOMMENDED) }
    var showAddLikedDialog by remember { mutableStateOf(false) }
    val uncheckedShopCount = shoppingList.count { !it.checked }
    val currentProfile = (profileState as? ProfileLoadState.Ready)?.profile
    val totalLikedCount = favorites.size + manualLikedDishes.size

    // 如果正在生成新菜谱，自动切回「本次推荐」展示流光加载态
    LaunchedEffect(recommending) {
        if (recommending) subTab = RecipesSubTab.RECOMMENDED
    }

    if (activeRecipe != null) {
        RecipeCookModeView(
            vm = vm,
            recipe = activeRecipe!!,
            detailSessionId = activeDetailSessionId,
            isFavorite = RecipeFavoritesMutations.isFavorite(favorites, activeRecipe!!),
            onDishSavedToShowcase = { savedSessionId ->
                if (vm.closeRecipeDetailIfSession(savedSessionId)) {
                    subTab = RecipesSubTab.SHOWCASE
                }
            }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (subTab) {
                                RecipesSubTab.RECOMMENDED -> "今日菜谱"
                                RecipesSubTab.FAVORITES -> "我的爱吃"
                                RecipesSubTab.SHOWCASE -> "作品展柜"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = t.textPrimary
                        )
                        val infoTitle = when (subTab) {
                            RecipesSubTab.RECOMMENDED -> "荐菜说明"
                            RecipesSubTab.FAVORITES -> "爱吃与偏好权重"
                            RecipesSubTab.SHOWCASE -> "作品展柜说明"
                        }
                        val infoItems = when (subTab) {
                            RecipesSubTab.RECOMMENDED -> listOf(
                                FeatureGuideItem(
                                    title = "食谱库参考",
                                    detail = if (ragRecipeCount > 0) {
                                        "内置 ${ragRecipeCount} 道离线开源食谱 RAG 检索，结合现有食材生成靠谱菜谱"
                                    } else {
                                        "结合现有食材与口味档案智能生成菜谱"
                                    }
                                ),
                                FeatureGuideItem(
                                    title = "安全硬过滤",
                                    detail = "过敏原（含衍生酱料）与个人忌口在双端程序化硬拦截，不会出现在推荐中"
                                ),
                                FeatureGuideItem(
                                    title = "换一批与移除",
                                    detail = "点卡片右上角 × 可移除不喜欢的菜谱，换一批会自动避开已移除与当前菜品"
                                ),
                                FeatureGuideItem(
                                    title = "自动留存",
                                    detail = "推荐结果自动本地保存，关闭应用也不会丢失"
                                )
                            )
                            RecipesSubTab.FAVORITES -> listOf(
                                FeatureGuideItem(
                                    title = "记录爱吃",
                                    detail = "点亮菜谱星标或手动添加平时爱吃的菜，自动汇总你的口味与做法画像"
                                ),
                                FeatureGuideItem(
                                    title = "30% 偏好权重",
                                    detail = "开启加权后，将以约 30% 权重融入日常荐菜（贴合偏爱同时保留新意）；关闭则纯按食材推荐"
                                )
                            )
                            RecipesSubTab.SHOWCASE -> listOf(
                                FeatureGuideItem(
                                    title = "打卡留存",
                                    detail = "跟做完成后在底部打卡，即可永久保存成品照片、评分、心得，并关联当次做菜方案与对话"
                                )
                            )
                        }
                        FeatureInfoButton(
                            title = infoTitle,
                            items = infoItems
                        )
                    }

                    // 买菜清单快捷入口胶囊
                    val cartShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .clip(cartShape)
                            .background(if (uncheckedShopCount > 0) t.accentSoftBg else t.subtleSurface, cartShape)
                            .border(
                                1.dp,
                                if (uncheckedShopCount > 0) t.accentPrimary.copy(alpha = 0.45f) else t.borderHairline,
                                cartShape
                            )
                            .clickable(role = Role.Button) { vm.openShoppingSheet() }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.ShoppingCart,
                            contentDescription = "打开买菜清单",
                            tint = if (uncheckedShopCount > 0) t.accentPrimary else t.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (uncheckedShopCount > 0) "清单 $uncheckedShopCount" else "买菜清单",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (uncheckedShopCount > 0) t.accentPrimary else t.textSecondary
                        )
                    }
                }

                // 三段式现代分段胶囊：本次推荐 / 爱吃 / 展柜
                SegmentedPillSwitch(
                    options = RecipesSubTab.entries,
                    selected = subTab,
                    labelProvider = { tab ->
                        when (tab) {
                            RecipesSubTab.RECOMMENDED -> "推荐 (${recipes.size})"
                            RecipesSubTab.FAVORITES -> "爱吃 ($totalLikedCount)"
                            RecipesSubTab.SHOWCASE -> "展柜 (${cookedDishes.size})"
                        }
                    },
                    onSelect = { subTab = it }
                )
            }
        }

        when (subTab) {
            RecipesSubTab.RECOMMENDED -> {
                // 顶部：组合搭配模式 + 一键重新选菜控制卡
                item(key = "combo_reroll_panel") {
                    ComboAndRerollCard(
                        selectedMode = selectedComboMode,
                        ingredientCount = ingredients.count { it.id !in omitted },
                        hasExistingRecipes = recipes.isNotEmpty(),
                        recommending = recommending,
                        onSelectMode = { vm.selectComboMode(it) },
                        onReroll = { vm.rerollRecipes() },
                        onGoScan = { vm.selectTab(AppTab.SCAN) }
                    )
                }

                // 若用户已手动勾选「今日餐桌组合」，顶部置顶展示整桌汇总卡
                if (selectedComboRecipes.isNotEmpty()) {
                    item(key = "meal_combo_tray") {
                        MealComboTrayCard(
                            comboRecipes = selectedComboRecipes,
                            onOpenRecipe = { vm.openRecipeDetail(it) },
                            onRemoveRecipe = { vm.toggleRecipeInMealCombo(it) },
                            onClearCombo = { vm.clearMealCombo() },
                            onAddAllMissingToCart = { vm.addMealComboMissingToShoppingList() },
                            onOpenCart = { vm.openShoppingSheet() }
                        )
                    }
                }

                when {
                    recommending -> {
                        item {
                            BentoCard(
                                containerColor = t.cardElevated,
                                borderColor = t.accentPrimary.copy(alpha = 0.45f),
                                contentPadding = PaddingValues(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = t.accentPrimary
                                    )
                                    Text(
                                        text = "正在生成菜谱...",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = t.accentPrimary
                                    )
                                }
                            }
                        }
                        items(2) {
                            RecipeSkeletonCard()
                        }
                    }

                    !staleNotice.isNullOrBlank() -> {
                        item {
                            BentoCard(
                                containerColor = t.amberSoftBg,
                                borderColor = t.amber.copy(alpha = 0.45f)
                            ) {
                                Text(staleNotice!!, style = MaterialTheme.typography.bodyMedium, color = t.amber)
                                GradientPrimaryButton(
                                    text = "返回识材页重新生成",
                                    onClick = { vm.selectTab(AppTab.SCAN) },
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 46.dp
                                )
                            }
                        }
                    }

                    !errorMsg.isNullOrBlank() -> {
                        item {
                            BentoCard(
                                containerColor = t.dangerSoftBg,
                                borderColor = t.danger.copy(alpha = 0.45f)
                            ) {
                                Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = t.danger)
                                GradientPrimaryButton(
                                    text = "重新尝试生成菜谱",
                                    onClick = { vm.recommendRecipes() },
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 46.dp
                                )
                            }
                        }
                    }

                    recipes.isEmpty() -> {
                        item {
                            BentoCard(
                                contentPadding = PaddingValues(24.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                GeminiChefAvatar(size = 54.dp, cornerRadius = 16.dp)
                                Text(
                                    text = "暂无推荐菜谱",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = t.textPrimary
                                )
                                GradientPrimaryButton(
                                    text = "去选食材",
                                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                                    onClick = { vm.selectTab(AppTab.SCAN) },
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 48.dp
                                )
                            }
                        }
                    }

                    else -> {
                        itemsIndexed(recipes, key = { _, r -> "rec_${r.id}" }) { index, recipe ->
                            RecipeBentoCard(
                                rank = index + 1,
                                recipe = recipe,
                                isFavorite = RecipeFavoritesMutations.isFavorite(favorites, recipe),
                                isInCombo = MealComboMutations.isInCombo(selectedComboRecipes, recipe),
                                isUnlockMode = resultMode == MealComboMode.UNLOCK_NEW,
                                conflictRestrictions = remember(recipe, currentProfile) {
                                    RecipeFavoritesMutations.findConflictingRestrictions(recipe, currentProfile)
                                },
                                profileReady = currentProfile != null,
                                onToggleFavorite = { vm.toggleFavoriteRecipe(recipe) },
                                onToggleCombo = { vm.toggleRecipeInMealCombo(recipe) },
                                onDismissRecipe = { vm.dismissRecommendedRecipe(recipe) },
                                onAddMissingToCart = { vm.addMissingIngredientsToShoppingList(recipe) },
                                onOpenCart = { vm.openShoppingSheet() },
                                onClick = { vm.openRecipeDetail(recipe) }
                            )
                        }
                    }
                }
            }

            RecipesSubTab.FAVORITES -> {
                // 顶部：我的味觉偏好画像 & 推荐部分权重控制卡
                item(key = "taste_profile_header") {
                    TasteProfileHeaderCard(
                        summary = tasteSummary,
                        useWeight = useTasteWeight,
                        onToggleWeight = { vm.setUseTasteWeight(it) },
                        onOpenAddDialog = { showAddLikedDialog = true }
                    )
                }

                // 手动记下的平时爱吃菜名
                if (manualLikedDishes.isNotEmpty()) {
                    item(key = "manual_liked_dishes_card") {
                        ManualLikedDishesCard(
                            entries = manualLikedDishes,
                            onRemove = { vm.removeManualLikedDish(it.id) }
                        )
                    }
                }

                if (favorites.isEmpty() && manualLikedDishes.isEmpty()) {
                    item {
                        BentoCard(
                            contentPadding = PaddingValues(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconSquircle(
                                icon = Icons.Default.Favorite,
                                tint = t.accentPrimary,
                                containerColor = t.accentSoftBg,
                                size = 48.dp,
                                iconSize = 24.dp
                            )
                            Text(
                                text = "暂无爱吃记录",
                                style = MaterialTheme.typography.titleLarge,
                                color = t.textPrimary
                            )
                        }
                    }
                } else if (favorites.isNotEmpty()) {
                    if (selectedComboRecipes.isNotEmpty()) {
                        item(key = "fav_meal_combo_tray") {
                            MealComboTrayCard(
                                comboRecipes = selectedComboRecipes,
                                onOpenRecipe = { vm.openRecipeDetail(it) },
                                onRemoveRecipe = { vm.toggleRecipeInMealCombo(it) },
                                onClearCombo = { vm.clearMealCombo() },
                                onAddAllMissingToCart = { vm.addMealComboMissingToShoppingList() },
                                onOpenCart = { vm.openShoppingSheet() }
                            )
                        }
                    }
                    itemsIndexed(favorites, key = { _, r -> "fav_${r.id}" }) { index, recipe ->
                        val conflicts = remember(recipe, currentProfile) {
                            RecipeFavoritesMutations.findConflictingRestrictions(recipe, currentProfile)
                        }
                        RecipeBentoCard(
                            rank = index + 1,
                            recipe = recipe,
                            isFavorite = true,
                            isInCombo = MealComboMutations.isInCombo(selectedComboRecipes, recipe),
                            isUnlockMode = false,
                            conflictRestrictions = conflicts,
                            profileReady = currentProfile != null,
                            onToggleFavorite = { vm.toggleFavoriteRecipe(recipe) },
                            onToggleCombo = { vm.toggleRecipeInMealCombo(recipe) },
                            onAddMissingToCart = { vm.addMissingIngredientsToShoppingList(recipe) },
                            onOpenCart = { vm.openShoppingSheet() },
                            onClick = { vm.openRecipeDetail(recipe) }
                        )
                    }
                }
            }

            RecipesSubTab.SHOWCASE -> {
                if (cookedDishes.isEmpty()) {
                    item {
                        BentoCard(
                            contentPadding = PaddingValues(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconSquircle(
                                icon = Icons.Default.EmojiEvents,
                                tint = t.accentPrimary,
                                containerColor = t.accentSoftBg,
                                size = 48.dp,
                                iconSize = 24.dp
                            )
                            Text(
                                text = "暂无打卡作品",
                                style = MaterialTheme.typography.titleLarge,
                                color = t.textPrimary
                            )
                        }
                    }
                } else {
                    items(cookedDishes, key = { it.id }) { record ->
                        val hasLinkedSession = record.chatSessionId != null &&
                            chefSessions.any { it.id == record.chatSessionId }
                        CookedDishShowcaseCard(
                            record = record,
                            hasLinkedSession = hasLinkedSession,
                            onCookAgain = { vm.openRecipeDetail(record.recipeSnapshot) },
                            onOpenChat = {
                                record.chatSessionId?.let { vm.selectChatSession(it) }
                            },
                            onDelete = { vm.deleteCookedDish(record) }
                        )
                    }
                }
            }
        }
    }

    if (showAddLikedDialog) {
        AddLikedDishDialog(
            onDismiss = { showAddLikedDialog = false },
            onSave = { title, flavors, methods ->
                vm.addManualLikedDish(title, flavors, methods)
                showAddLikedDialog = false
            }
        )
    }
}
