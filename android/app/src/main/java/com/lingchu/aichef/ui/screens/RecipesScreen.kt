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
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.MealRoute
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
    val search by vm.dishSearch.state.collectAsStateWithLifecycle()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val recommending by vm.recommending.collectAsStateWithLifecycle()
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val mealHint by vm.mealHint.collectAsStateWithLifecycle()
    val aiUnavailable by vm.aiUnavailable.collectAsStateWithLifecycle()
    val mealRoute by vm.mealRoute.collectAsStateWithLifecycle()
    val ingredients by vm.ingredients.collectAsStateWithLifecycle()
    val resultMode by vm.resultMode.collectAsStateWithLifecycle()
    val ragRecipeCount by vm.ragRecipeCount.collectAsStateWithLifecycle()
    val homeRecipeCount by vm.homeRecipeCount.collectAsStateWithLifecycle()
    val omitted by vm.omitted.collectAsStateWithLifecycle()
    val selectedComboMode by vm.selectedComboMode.collectAsStateWithLifecycle()
    val selectedComboRecipes by vm.selectedComboRecipes.collectAsStateWithLifecycle()
    val favorites by vm.favoriteRecipes.collectAsStateWithLifecycle()
    val manualLikedDishes by vm.manualLikedDishes.collectAsStateWithLifecycle()
    val useTasteWeight by vm.useTasteWeight.collectAsStateWithLifecycle()
    val tasteSummary by vm.tastePreferenceSummary.collectAsStateWithLifecycle()
    val cookedDishes by vm.cookedDishes.collectAsStateWithLifecycle()
    val galleryBusy by vm.galleryBusy.collectAsStateWithLifecycle()
    val galleryUnreadable by vm.galleryUnreadable.collectAsStateWithLifecycle()
    val galleryStatus by vm.galleryStatus.collectAsStateWithLifecycle()
    val exportGallery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
    ) { it?.let(vm::exportCookedDishes) }
    val shoppingList by vm.shoppingList.collectAsStateWithLifecycle()
    val chefSessions by vm.chefSessions.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val staleNotice by vm.recipesStaleNotice.collectAsStateWithLifecycle()
    val errorMsg by vm.recipeError.collectAsStateWithLifecycle()
    val savedTimers by vm.savedTimers.collectAsStateWithLifecycle()
    val timerMessage by vm.timerMessage.collectAsStateWithLifecycle()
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

    val searching = subTab == RecipesSubTab.RECOMMENDED && search.text.isNotBlank()
    androidx.activity.compose.BackHandler(enabled = searching) { vm.dishSearch.edit("") }
    LazyColumn(
        state = listState,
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
                                        title = "搜菜",
                                        detail = "输菜名、做法、主料或口味就能查本地，拼音也可以。打开 AI 补充后，点搜索会按当前厨房档案和本餐食材生成新菜。"
                                    ),
                                FeatureGuideItem(
                                    title = "主料匹配度",
                                    detail = "按已选主料占所需主料的比例排序。缺多少都能看，常备调味和用量不扣分。点击缺料提示可展开长清单。"
                                ),
                                FeatureGuideItem(
                                    title = "食谱库参考",
                                    detail = if (ragRecipeCount > 0) {
                                        "离线可以跟做 $homeRecipeCount 道家常菜。AI 定制能从 $ragRecipeCount 条记录中查找参考。"
                                    } else {
                                        "结合现有食材与口味档案智能生成菜谱"
                                    }
                                ),
                                FeatureGuideItem(
                                    title = "安全硬过滤",
                                    detail = "已按档案筛查过敏原和忌口，请核对实际配料。"
                                ),
                                FeatureGuideItem(
                                    title = "换一批与移除",
                                    detail = "点卡片右上角 × 可移除不喜欢的菜谱，换一批会自动避开已移除与当前菜品"
                                ),
                                FeatureGuideItem(
                                    title = "自动留存",
                                    detail = "推荐结果自动本地保存，重新打开时按本餐食材核对缺料"
                                )
                            )
                            RecipesSubTab.FAVORITES -> listOf(
                                FeatureGuideItem(
                                    title = "记录爱吃",
                                    detail = "点亮菜谱星标或手动添加平时爱吃的菜，自动汇总你的口味与做法画像"
                                ),
                                FeatureGuideItem(
                                    title = "口味偏好",
                                    detail = "开启后，AI 定制会参考爱吃记录。本地选菜优先看缺少几样主料。"
                                )
                            )
                            RecipesSubTab.SHOWCASE -> listOf(
                                FeatureGuideItem(
                                    title = "打卡留存",
                                    detail = "本机可存 60 件作品，满后不会自动删除。导出 ZIP 包含照片、菜谱、评分与心得，不含对话。"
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
                            RecipesSubTab.RECOMMENDED -> if (recipes.isEmpty()) "本餐" else "本餐 (${recipes.size})"
                            RecipesSubTab.FAVORITES -> "爱吃 ($totalLikedCount)"
                            RecipesSubTab.SHOWCASE -> "展柜 (${cookedDishes.size})"
                        }
                    },
                    onSelect = { subTab = it }
                )
                if (subTab == RecipesSubTab.RECOMMENDED) {
                    DishSearchBar(search, vm.dishSearch)
                }
            }
        }

        if (timerMessage.isNotBlank()) item { Text(timerMessage, color = t.amber) }
        items(savedTimers.values.toList(), key = { "timer_" + it.key }) { saved ->
            val times by vm.stepTimers.collectAsStateWithLifecycle()
            val state = times[saved.key] ?: return@items
            val left = state.remainingSeconds
            val conflicts = remember(saved.recipe, currentProfile) {
                RecipeFavoritesMutations.findConflictingRestrictions(saved.recipe, currentProfile)
            }
            val stepName = saved.recipe.steps.find { it.id == saved.stepId }?.title.orEmpty()
            val label = when {
                state.finished -> "时间到"
                state.running -> "计时中"
                else -> "已暂停"
            }
            BentoCard(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(saved.recipe.title + " · " + stepName, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label + " %02d:%02d".format(left / 60, left % 60), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium, color = if (state.finished) t.amber else t.accentPrimary)
                    if (conflicts.isEmpty()) {
                        androidx.compose.material3.TextButton(
                            enabled = currentProfile != null,
                            onClick = { vm.openRecipeDetail(saved.recipe, saved.stepId) }
                        ) { Text("回到跟做", color = t.accentPrimary) }
                    } else {
                        Text("与档案冲突", color = t.danger, style = MaterialTheme.typography.labelSmall)
                    }
                    androidx.compose.material3.TextButton(onClick = { vm.resetStepTimer(saved.recipe, saved.stepId) }) {
                        Text(if (state.finished) "知道了" else "结束计时", color = t.textSecondary)
                    }
                }
            }
        }
        when (subTab) {
            RecipesSubTab.RECOMMENDED -> {
                if (searching) {
                    dishSearchResults(search, vm, favorites)
                    return@LazyColumn
                }
                val isAi = mealRoute == MealRoute.AI
                val selectedCount = ingredients.count { it.id !in omitted }
                item(key = "meal_source") {
                    SegmentedPillSwitch(
                        options = MealRoute.entries,
                        selected = mealRoute,
                        labelProvider = { it.label },
                        onSelect = { if (!recommending && it != mealRoute) vm.selectMeals(it) }
                    )
                }
                if (selectedCount > 0 && (isAi || recipes.isNotEmpty()) && staleNotice.isNullOrBlank()) {
                    item(key = "recommendation_controls") {
                        RecommendationControls(
                            ai = isAi,
                            selectedMode = selectedComboMode,
                            ingredientCount = selectedCount,
                            hasExistingRecipes = recipes.isNotEmpty() && selectedComboMode == resultMode,
                            recommending = recommending,
                            onSelectMode = vm::selectComboMode,
                            onReroll = vm::rerollRecipes,
                            onGoScan = { vm.selectTab(AppTab.SCAN) }
                        )
                    }
                }
                if (!recommending && mealHint.isNotBlank()) {
                    item(key = "meal_hint") {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(mealHint, color = t.textSecondary, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f))
                            if (aiUnavailable) {
                                androidx.compose.material3.TextButton(onClick = { vm.selectTab(AppTab.SETTINGS) }) {
                                    Text("去配置", color = t.accentPrimary)
                                }
                            }
                        }
                    }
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

                val shortage = com.lingchu.aichef.data.MealRules.shortage(recipes, resultMode)
                if (!recommending && recipes.isNotEmpty() && shortage.isNotEmpty()) {
                    item { Text(shortage, color = t.amber, style = MaterialTheme.typography.bodyMedium) }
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
                                        text = if (mealRoute == MealRoute.AI) "正在生成菜谱..." else "正在查找本地菜谱...",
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
                                containerColor = t.cardElevated,
                                borderColor = t.borderStrong
                            ) {
                                Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = t.textSecondary)
                                if (!isAi || selectedCount == 0) {
                                    GradientPrimaryButton(
                                        text = "重选食材",
                                        onClick = { vm.selectTab(AppTab.SCAN) },
                                        modifier = Modifier.fillMaxWidth(),
                                        height = 46.dp
                                    )
                                }
                            }
                        }
                    }

                    recipes.isEmpty() && isAi && selectedCount > 0 -> Unit
                    recipes.isEmpty() -> {
                        item {
                            BentoCard(
                                contentPadding = PaddingValues(24.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                GeminiChefAvatar(size = 54.dp, cornerRadius = 16.dp)
                                Text(
                                    text = if (selectedCount == 0) "选一样主料试试" else "再选点食材试试",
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
                item {
                    Column {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("本机 " + cookedDishes.size + " / 60 件", color = t.textSecondary)
                            androidx.compose.material3.TextButton(
                                enabled = !galleryBusy && !galleryUnreadable && cookedDishes.isNotEmpty(),
                                onClick = { exportGallery.launch("LingChu-gallery.zip") }
                            ) { Text("导出作品 ZIP", color = t.accentPrimary) }
                        }
                        if (galleryUnreadable) Text("原展柜暂时无法读取，已保留原始记录。", color = t.danger)
                        if (galleryStatus.isNotEmpty()) Text(galleryStatus, color = t.textSecondary)
                        if (cookedDishes.size >= 60) Text("展柜已满，请先导出再自行移除旧作品。", color = t.amber)
                    }
                }
                if (cookedDishes.isEmpty() && !galleryUnreadable) {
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
