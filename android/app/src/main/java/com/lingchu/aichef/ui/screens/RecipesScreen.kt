package com.lingchu.aichef.ui.screens

import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lingchu.aichef.data.CookedDishRecord
import com.lingchu.aichef.data.LikedDishEntry
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.MealComboMutations
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.TastePreferenceSummary
import com.lingchu.aichef.data.TasteProfileAnalyzer
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.StepTimerState
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.components.IconSquircle
import com.lingchu.aichef.ui.components.SegmentedPillSwitch
import com.lingchu.aichef.ui.components.ShimmerBlock
import com.lingchu.aichef.ui.theme.LingChuDesign
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RecipesSubTab {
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
            isFavorite = RecipeFavoritesMutations.isFavorite(favorites, activeRecipe!!),
            onDishSavedToShowcase = {
                vm.closeRecipeDetail()
                subTab = RecipesSubTab.SHOWCASE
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
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(t.emeraldSoftBg)
                                    .border(1.dp, t.emerald.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "SAFETY VERIFIED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = t.emerald
                                )
                            }
                            Text(
                                text = if (vm.ragRecipeCount > 0) "食谱库 RAG · ${vm.ragRecipeCount} 道" else "双层过敏原硬过滤已生效",
                                style = MaterialTheme.typography.labelSmall,
                                color = t.textMuted
                            )
                        }
                        Text(
                            text = when (subTab) {
                                RecipesSubTab.RECOMMENDED -> "今日精选菜谱"
                                RecipesSubTab.FAVORITES -> "我的爱吃与口味"
                                RecipesSubTab.SHOWCASE -> "我的作品展柜"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = t.textPrimary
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
                        ingredientCount = ingredients.size,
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
                                        text = "AI 主厨正在结合你的口味档案推演最佳搭配...",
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
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "暂未生成菜谱方案",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = t.textPrimary
                                    )
                                    Text(
                                        text = "前往「识材」页拍一拍手头食材或勾选常备菜，生成结果会自动本地留存，关掉 App 也不会丢。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = t.textSecondary
                                    )
                                }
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
                                isUnlockMode = selectedComboMode == MealComboMode.UNLOCK_NEW,
                                conflictRestrictions = emptyList(),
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
                                text = "记录你平时爱吃的菜",
                                style = MaterialTheme.typography.titleLarge,
                                color = t.textPrimary
                            )
                            Text(
                                text = "点亮菜谱右上角星标，或点击上方「记录爱吃的菜」手动添加。系统会自动提炼你的口味偏好，作为约 30% 的权重融入日常推荐。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = t.textSecondary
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
                                text = "作品展柜虚位以待",
                                style = MaterialTheme.typography.titleLarge,
                                color = t.textPrimary
                            )
                            Text(
                                text = "按照任意菜谱进入「大字分步跟做」完成烹饪后，点击底部的「做完了！拍照打卡存展柜」，即可把成品美图、评分与心得永久展示在这里。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = t.textSecondary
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteProfileHeaderCard(
    summary: TastePreferenceSummary,
    useWeight: Boolean,
    onToggleWeight: (Boolean) -> Unit,
    onOpenAddDialog: () -> Unit
) {
    val t = LingChuDesign.tokens
    BentoCard(
        containerColor = t.cardElevated,
        borderColor = if (useWeight && !summary.isEmpty) t.accentPrimary.copy(alpha = 0.4f) else t.borderStrong,
        contentPadding = PaddingValues(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.Favorite,
                    contentDescription = null,
                    tint = t.accentPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "我的味觉偏好画像",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = t.textPrimary
                    )
                    Text(
                        text = if (useWeight) "已作为约 30% 权重融入日常荐菜" else "已暂停偏好加权（纯按食材推荐）",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted
                    )
                }
            }
            Switch(
                checked = useWeight,
                onCheckedChange = onToggleWeight
            )
        }

        if (!summary.isEmpty) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                summary.topFlavors.take(4).forEach { (tag, count) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(t.accentSoftBg)
                            .border(1.dp, t.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "口味 · $tag ×$count",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = t.accentPrimary
                        )
                    }
                }
                summary.topMethods.take(3).forEach { (tag, count) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(t.emeraldSoftBg)
                            .border(1.dp, t.emerald.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "做法 · $tag ×$count",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = t.emerald
                        )
                    }
                }
            }
        }

        GradientPrimaryButton(
            text = "记录一道平时爱吃的菜",
            icon = Icons.Default.Add,
            onClick = onOpenAddDialog,
            modifier = Modifier.fillMaxWidth(),
            height = 42.dp,
            cornerRadius = 12.dp
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualLikedDishesCard(
    entries: List<LikedDishEntry>,
    onRemove: (LikedDishEntry) -> Unit
) {
    val t = LingChuDesign.tokens
    BentoCard(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "手动记下的爱吃菜（${entries.size} 道）",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = t.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            entries.forEach { entry ->
                val tagText = (entry.flavors.take(1) + entry.methods.take(1)).joinToString("·")
                val shape = RoundedCornerShape(11.dp)
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(t.subtleSurface, shape)
                        .border(1.dp, t.borderStrong, shape)
                        .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (tagText.isNotEmpty()) "${entry.title} ($tagText)" else entry.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = t.textPrimary
                    )
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "删除记录",
                        tint = t.textMuted,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(role = Role.Button) { onRemove(entry) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddLikedDishDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, flavors: List<String>, methods: List<String>) -> Unit
) {
    val t = LingChuDesign.tokens
    var dishName by remember { mutableStateOf("") }
    var selectedFlavors by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedMethods by remember { mutableStateOf<Set<String>>(emptySet()) }
    var userTouchedTags by remember { mutableStateOf(false) }

    // 用户输入菜名时自动推断默认口味与做法，减少操作负担
    LaunchedEffect(dishName) {
        if (!userTouchedTags && dishName.trim().length >= 2) {
            selectedFlavors = TasteProfileAnalyzer.inferFlavors(dishName).toSet()
            selectedMethods = TasteProfileAnalyzer.inferMethods(dishName).toSet()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.cardElevated,
        title = {
            Text(
                text = "记录一道爱吃的菜",
                style = MaterialTheme.typography.titleLarge,
                color = t.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CraftTextField(
                    value = dishName,
                    onValueChange = { dishName = it },
                    placeholder = "例如：糖醋排骨、蒜蓉西兰花、水煮肉片",
                    singleLine = true
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("口味标签（自动推断，可点击调整）", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TasteProfileAnalyzer.availableFlavors.forEach { fl ->
                            val picked = fl in selectedFlavors
                            val chipShape = RoundedCornerShape(9.dp)
                            Box(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(if (picked) t.accentSoftBg else t.subtleSurface, chipShape)
                                    .border(
                                        1.dp,
                                        if (picked) t.accentPrimary.copy(alpha = 0.5f) else t.borderHairline,
                                        chipShape
                                    )
                                    .clickable(role = Role.Checkbox) {
                                        userTouchedTags = true
                                        selectedFlavors = if (picked) selectedFlavors - fl else selectedFlavors + fl
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = fl,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                    color = if (picked) t.accentPrimary else t.textSecondary
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("偏好做法", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TasteProfileAnalyzer.availableMethods.forEach { md ->
                            val picked = md in selectedMethods
                            val chipShape = RoundedCornerShape(9.dp)
                            Box(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(if (picked) t.emeraldSoftBg else t.subtleSurface, chipShape)
                                    .border(
                                        1.dp,
                                        if (picked) t.emerald.copy(alpha = 0.5f) else t.borderHairline,
                                        chipShape
                                    )
                                    .clickable(role = Role.Checkbox) {
                                        userTouchedTags = true
                                        selectedMethods = if (picked) selectedMethods - md else selectedMethods + md
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = md,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                    color = if (picked) t.emerald else t.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = dishName.isNotBlank(),
                onClick = { onSave(dishName, selectedFlavors.toList(), selectedMethods.toList()) }
            ) {
                Text("加入爱吃", fontWeight = FontWeight.Bold, color = t.accentPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = t.textSecondary)
            }
        }
    )
}

@Composable
private fun CookedDishShowcaseCard(
    record: CookedDishRecord,
    hasLinkedSession: Boolean,
    onCookAgain: () -> Unit,
    onOpenChat: () -> Unit,
    onDelete: () -> Unit
) {
    val t = LingChuDesign.tokens
    val formattedDate = remember(record.cookedAtMs) {
        if (record.cookedAtMs <= 0L) "刚刚完成"
        else SimpleDateFormat("yyyy年MM月dd日 HH:mm", Locale.CHINA).format(Date(record.cookedAtMs))
    }

    BentoCard(
        borderColor = t.accentPrimary.copy(alpha = 0.35f),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 成品实拍大图展示区
        val photoFile = record.photoPath?.let { File(it) }?.takeIf { it.exists() }
        if (photoFile != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, t.borderStrong, RoundedCornerShape(16.dp))
            ) {
                AsyncImage(
                    model = photoFile,
                    contentDescription = "${record.recipeTitle} 成品照片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        repeat(record.rating.coerceIn(1, 5)) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(t.subtleSurface)
                    .border(1.dp, t.borderHairline, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GeminiChefAvatar(size = 44.dp, cornerRadius = 12.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "已完成作品打卡",
                        style = MaterialTheme.typography.labelMedium,
                        color = t.accentPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(record.rating.coerceIn(1, 5)) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = t.amber,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // 标题与烹饪时间戳
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.recipeTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = t.textPrimary
                )
                Text(
                    text = "完成于 $formattedDate · ${record.recipeSnapshot.cookMinutes}分钟 · ${record.recipeSnapshot.caloriesKcal} kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "删除作品",
                    tint = t.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (record.note.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(t.subtleSurface)
                    .border(1.dp, t.borderHairline, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "“${record.note}”",
                    style = MaterialTheme.typography.bodyMedium,
                    color = t.textPrimary
                )
            }
        }

        // 底部动作胶囊：按原方案再做 + 查看当时对话
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GradientPrimaryButton(
                text = "按原方案再做",
                icon = Icons.Default.RestaurantMenu,
                onClick = onCookAgain,
                modifier = Modifier.weight(1f),
                height = 44.dp,
                cornerRadius = 12.dp
            )
            if (hasLinkedSession) {
                val chatShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(chatShape)
                        .background(t.subtleSurface, chatShape)
                        .border(1.dp, t.borderStrong, chatShape)
                        .clickable(role = Role.Button, onClick = onOpenChat)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = t.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "做菜对话",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = t.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeSkeletonCard() {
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

@Composable
private fun ComboAndRerollCard(
    selectedMode: MealComboMode,
    ingredientCount: Int,
    hasExistingRecipes: Boolean,
    recommending: Boolean,
    onSelectMode: (MealComboMode) -> Unit,
    onReroll: () -> Unit,
    onGoScan: () -> Unit
) {
    val t = LingChuDesign.tokens
    BentoCard(
        containerColor = t.cardElevated,
        borderColor = t.borderStrong,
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
                    Icons.Default.RestaurantMenu,
                    contentDescription = null,
                    tint = t.accentPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "组合搭配与重选",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = t.textPrimary
                )
            }
            Text(
                text = if (ingredientCount > 0) "已备 $ingredientCount 种食材" else "待选食材",
                style = MaterialTheme.typography.labelSmall,
                color = t.textMuted
            )
        }

        // 横向 5 种餐桌组合胶囊
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(MealComboMode.entries) { mode ->
                val selected = mode == selectedMode
                val pillShape = RoundedCornerShape(12.dp)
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
                        .padding(horizontal = 12.dp, vertical = 7.dp)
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

        Text(
            text = selectedMode.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = t.textSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val rerollLabel = when {
                recommending -> "主厨重新配菜中..."
                hasExistingRecipes && selectedMode == MealComboMode.SINGLE -> "换一批菜谱"
                hasExistingRecipes -> "按「${selectedMode.label}」重选"
                else -> "按「${selectedMode.label}」生成"
            }
            GradientPrimaryButton(
                text = rerollLabel,
                icon = Icons.Default.Refresh,
                onClick = onReroll,
                enabled = !recommending,
                modifier = Modifier.weight(1.45f),
                height = 42.dp,
                cornerRadius = 12.dp
            )

            val scanShape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .weight(0.95f)
                    .height(42.dp)
                    .clip(scanShape)
                    .background(t.subtleSurface, scanShape)
                    .border(1.dp, t.borderStrong, scanShape)
                    .clickable(enabled = !recommending, role = Role.Button, onClick = onGoScan)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = t.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "重选食材",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = t.textPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealComboTrayCard(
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
                    text = "今日餐桌组合（已选 ${comboRecipes.size} 道）",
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
            text = "整桌预计耗时约 $totalMin 分钟 · 合并热量约 $totalKcal kcal（点击菜名直接开始跟做）",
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
                        "整桌缺料已合并入清单 · 点此查看"
                    } else {
                        "合并整桌 ${mergedMissing.size} 项缺料一键入买菜清单"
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
private fun HeatLevelBadge(heat: String) {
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
            fontWeight = FontWeight.ExtraBold,
            color = tint
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeBentoCard(
    rank: Int,
    recipe: Recipe,
    isFavorite: Boolean,
    isInCombo: Boolean,
    isUnlockMode: Boolean = false,
    conflictRestrictions: List<String>,
    onToggleFavorite: () -> Unit,
    onToggleCombo: () -> Unit,
    onDismissRecipe: (() -> Unit)? = null,
    onAddMissingToCart: () -> Unit,
    onOpenCart: () -> Unit,
    onClick: () -> Unit
) {
    val t = LingChuDesign.tokens
    val matchPct = recipe.matchPercent.coerceIn(0, 100)
    var addedMissingFeedback by remember(recipe.id) { mutableStateOf(false) }
    val realMissingPreview = remember(recipe.missingIngredients) {
        recipe.missingIngredients.filterNot { SafetyFilter.isDefaultPantryStaple(it) }
    }

    BentoCard(
        onClick = if (recipe.steps.isNotEmpty()) onClick else null,
        borderColor = if (rank == 1) t.accentPrimary.copy(alpha = 0.42f) else t.borderHairline,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 补料解锁模式顶部高亮条：直白告知补买哪 1~2 样主配菜即可解锁
        if (isUnlockMode && realMissingPreview.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(t.amberSoftBg)
                    .border(1.dp, t.amber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null, tint = t.amber, modifier = Modifier.size(16.dp))
                Text(
                    text = "补买【${realMissingPreview.take(2).joinToString("、")}】即可解锁这道新菜",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = t.amber
                )
            }
        }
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
                    text = "注意：此历史收藏含当前过敏原/忌口（${conflictRestrictions.joinToString("、")}）",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.danger
                )
            }
        }

        // 顶部编号 + 标题 + 收藏星标 + 匹配率胶囊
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
                Box(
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
                        fontWeight = FontWeight.ExtraBold,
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

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(t.emeraldSoftBg)
                        .border(1.dp, t.emerald.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "匹配 $matchPct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = t.emerald
                    )
                }
            }
        }

        // 渐变匹配度细进度条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(t.subtleSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(matchPct / 100f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(t.primaryGradient)
            )
        }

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
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = t.textSecondary, modifier = Modifier.size(12.dp))
                        Text(
                            text = "参考 ${recipe.ragSource}",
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

        Text(
            text = recipe.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = t.textSecondary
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
                value = "${recipe.caloriesKcal} kcal",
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
                    color = t.accentPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 已有主料 vs 所需常备调料 vs 缺少采购食材
        val (stapleNeeds, mainMatched) = remember(recipe.matchedIngredients) {
            recipe.matchedIngredients.partition { SafetyFilter.isDefaultPantryStaple(it) }
        }
        val realMissing = remember(recipe.missingIngredients) {
            recipe.missingIngredients.filterNot { SafetyFilter.isDefaultPantryStaple(it) }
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
                        text = "✓ $ing",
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
                        text = "需调料 · $staple",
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
                        text = "缺 $miss",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.amber
                    )
                }
            }
        }

        // 缺料一键转买菜清单按钮
        if (realMissing.isNotEmpty()) {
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
                        "已加入买菜清单 · 点此查看或复制"
                    } else {
                        "将 ${realMissing.size} 项缺料一键加入买菜清单"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (addedMissingFeedback) t.emerald else t.textPrimary
                )
            }
        }

        // 缺料智能替代卡片
        if (recipe.substitutions.isNotEmpty()) {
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

        if (recipe.steps.isNotEmpty()) {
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
                        text = if (isInCombo) "已选组合" else "加入组合",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isInCombo) t.emerald else t.textPrimary
                    )
                }

                GradientPrimaryButton(
                    text = "开始跟做 (${recipe.steps.size} 步)",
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
            color = t.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun RecipeCookModeView(
    vm: MainViewModel,
    recipe: Recipe,
    isFavorite: Boolean,
    onDishSavedToShowcase: () -> Unit
) {
    val t = LingChuDesign.tokens
    val context = LocalContext.current
    val view = LocalView.current
    val activeStepId by vm.activeStepId.collectAsStateWithLifecycle()
    val timers by vm.stepTimers.collectAsStateWithLifecycle()
    val autoSpeak by vm.autoSpeakSteps.collectAsStateWithLifecycle()

    var ttsReady by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var showShowcaseDialog by remember { mutableStateOf(false) }

    // 厨房免手触核心能力 1：跟做期间自动锁定屏幕常亮，退出自动恢复
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }

    // 厨房免手触核心能力 2：原生中文语音朗读引擎（退出自动销毁不泄漏）
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = engine?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine?.setSpeechRate(1.02f)
                    ttsReady = true
                } else {
                    ttsReady = true // 允许系统默认语言兜底
                }
            }
        }
        ttsEngine = engine
        onDispose {
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
            ttsEngine = null
            ttsReady = false
        }
    }

    fun speakStep(indexZeroBased: Int, title: String, heat: String, instruction: String, tip: String) {
        val engine = ttsEngine ?: return
        if (!ttsReady) return
        val script = buildString {
            append("第${indexZeroBased + 1}步，").append(title)
            if (heat.isNotBlank()) append("，火候").append(heat)
            append("。").append(instruction)
            if (tip.isNotBlank()) append("。火候贴士：").append(tip)
        }
        runCatching {
            engine.speak(script, TextToSpeech.QUEUE_FLUSH, null, "step_${indexZeroBased}")
        }
    }

    // 开启「自动连读」时，切换焦点步骤自动语音播报
    LaunchedEffect(activeStepId, autoSpeak, ttsReady) {
        if (autoSpeak && ttsReady) {
            val idx = recipe.steps.indexOfFirst { it.id == activeStepId }
            if (idx >= 0) {
                val s = recipe.steps[idx]
                speakStep(idx, s.title, RecipeNormalizer.resolveStepHeat(s), s.instruction, s.tip)
            }
        }
    }

    BackHandler {
        vm.closeRecipeDetail()
    }

    val activeIndex = recipe.steps.indexOfFirst { it.id == activeStepId }.let { if (it < 0) 0 else it }
    val stepProgress = ((activeIndex + 1).toFloat() / recipe.steps.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 沉浸式顶部跟做进度条栏 + 常亮护航 + 语音开关 + 收藏星标
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { vm.closeRecipeDetail() },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(t.subtleSurface, CircleShape)
                            .border(1.dp, t.borderHairline, CircleShape)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回菜谱列表",
                            tint = t.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = recipe.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = t.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.WbSunny,
                                contentDescription = null,
                                tint = t.emerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "常亮防息屏 · 第 ${activeIndex + 1}/${recipe.steps.size} 步",
                                style = MaterialTheme.typography.labelSmall,
                                color = t.emerald
                            )
                        }
                    }

                    // 切换步骤自动语音播报开关
                    val voiceShape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .clip(voiceShape)
                            .background(if (autoSpeak) t.accentSoftBg else t.subtleSurface, voiceShape)
                            .border(
                                1.dp,
                                if (autoSpeak) t.accentPrimary.copy(alpha = 0.45f) else t.borderHairline,
                                voiceShape
                            )
                            .clickable(role = Role.Switch) {
                                val next = !autoSpeak
                                vm.setAutoSpeakSteps(next)
                                if (!next) runCatching { ttsEngine?.stop() }
                            }
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (autoSpeak) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "切换语音播报",
                            tint = if (autoSpeak) t.accentPrimary else t.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (autoSpeak) "连读开" else "连读关",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (autoSpeak) t.accentPrimary else t.textSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isFavorite) t.amberSoftBg else t.subtleSurface)
                            .border(
                                1.dp,
                                if (isFavorite) t.amber.copy(alpha = 0.45f) else t.borderHairline,
                                CircleShape
                            )
                            .clickable(role = Role.Button) { vm.toggleFavoriteRecipe(recipe) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏菜谱",
                            tint = if (isFavorite) t.amber else t.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(t.subtleSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(stepProgress)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(t.primaryGradient)
                    )
                }

                val cookHeatFlow = remember(recipe) { RecipeNormalizer.summarizeHeatFlow(recipe) }
                if (cookHeatFlow.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(t.accentSoftBg)
                            .border(1.dp, t.accentPrimary.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = t.accentPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "全菜火候：${cookHeatFlow.joinToString(" → ")} · 预计 ${recipe.cookMinutes} 分钟",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = t.accentPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(recipe.steps, key = { _, s -> "${recipe.id}_step_${s.id}" }) { idx, step ->
                    val isCurrent = activeStepId == step.id
                    val timerState: StepTimerState? = step.timerSeconds?.let { sec ->
                        timers["${recipe.id}_${step.id}"] ?: StepTimerState(sec, sec)
                    }

                    BentoCard(
                        onClick = { vm.selectStep(step.id) },
                        containerColor = if (isCurrent) t.cardElevated else t.cardSurface,
                        borderColor = if (isCurrent) t.accentPrimary else t.borderHairline,
                        borderWidth = if (isCurrent) 1.5.dp else 1.dp,
                        contentPadding = PaddingValues(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isCurrent) t.accentSoftBg else t.subtleSurface)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "STEP ${idx + 1}",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isCurrent) t.accentPrimary else t.textMuted
                                    )
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrent) t.accentPrimary else t.textPrimary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // 单步语音朗读按钮
                                val resolvedHeat = remember(step) { RecipeNormalizer.resolveStepHeat(step) }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(t.subtleSurface)
                                        .border(1.dp, t.borderHairline, RoundedCornerShape(9.dp))
                                        .clickable(role = Role.Button) {
                                            vm.selectStep(step.id)
                                            speakStep(idx, step.title, resolvedHeat, step.instruction, step.tip)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "朗读本步",
                                            tint = t.accentPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "朗读",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = t.textSecondary
                                        )
                                    }
                                }
                                if (isCurrent) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "当前焦点步骤",
                                        tint = t.accentPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // 醒目分步火候徽章
                        val stepHeat = remember(step) { RecipeNormalizer.resolveStepHeat(step) }
                        if (stepHeat.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HeatLevelBadge(heat = stepHeat)
                                if (step.timerSeconds != null && step.timerSeconds > 0) {
                                    val secHint = if (step.timerSeconds >= 60) {
                                        val m = step.timerSeconds / 60
                                        val s = step.timerSeconds % 60
                                        if (s == 0) "建议约 ${m} 分钟" else "建议约 ${m} 分 ${s} 秒"
                                    } else {
                                        "建议约 ${step.timerSeconds} 秒"
                                    }
                                    Text(
                                        text = secHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.textMuted
                                    )
                                }
                            }
                        }

                        Text(
                            text = step.instruction,
                            fontSize = 19.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.Medium,
                            color = t.textPrimary
                        )

                        if (step.tip.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(t.amberSoftBg)
                                    .border(1.dp, t.amber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = t.amber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "主厨火候贴士：${step.tip}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textPrimary
                                )
                            }
                        }

                        // 等宽数字倒计时器舱（到点同步震动 + 响铃提示音）
                        if (step.timerSeconds != null && step.timerSeconds > 0 && timerState != null) {
                            val min = timerState.remainingSeconds / 60
                            val sec = timerState.remainingSeconds % 60
                            val formatted = "%02d:%02d".format(min, sec)
                            val podBg = when {
                                timerState.finished -> t.emeraldSoftBg
                                timerState.running -> t.accentSoftBg
                                else -> t.subtleSurface
                            }
                            val podBorder = when {
                                timerState.finished -> t.emerald.copy(alpha = 0.45f)
                                timerState.running -> t.accentPrimary.copy(alpha = 0.45f)
                                else -> t.borderHairline
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(podBg)
                                    .border(1.dp, podBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Timer,
                                            contentDescription = null,
                                            tint = if (timerState.finished) t.emerald else t.accentPrimary
                                        )
                                        Text(
                                            text = if (timerState.finished) "时间到！" else formatted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (timerState.finished) t.emerald else t.textPrimary
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val playShape = RoundedCornerShape(12.dp)
                                        Row(
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(playShape)
                                                .background(t.primaryGradient, playShape)
                                                .clickable(role = Role.Button) {
                                                    vm.toggleStepTimer(recipe.id, step.id, step.timerSeconds)
                                                }
                                                .padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                if (timerState.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = if (timerState.running) "暂停" else "开始计时",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(playShape)
                                                .background(t.cardSurface, playShape)
                                                .border(1.dp, t.borderStrong, playShape)
                                                .clickable(role = Role.Button) {
                                                    vm.resetStepTimer(recipe.id, step.id, step.timerSeconds)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Refresh,
                                                contentDescription = "重置计时",
                                                tint = t.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                // 快捷按灶具火力微调计时 (-15s / +15s)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "按火力微调：",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.textMuted
                                    )
                                    listOf(-15 to "-15秒", 15 to "+15秒", 30 to "+30秒").forEach { (delta, label) ->
                                        val adjShape = RoundedCornerShape(8.dp)
                                        Box(
                                            modifier = Modifier
                                                .clip(adjShape)
                                                .background(t.cardSurface, adjShape)
                                                .border(1.dp, t.borderHairline, adjShape)
                                                .clickable(role = Role.Button) {
                                                    vm.adjustStepTimer(recipe.id, step.id, step.timerSeconds, delta)
                                                }
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = t.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 底部：做完打卡存入作品展柜庆祝卡
                item {
                    BentoCard(
                        containerColor = t.cardElevated,
                        borderColor = t.emerald.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GeminiChefAvatar(size = 46.dp, cornerRadius = 14.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "出锅啦！记录这道美味作品",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = t.textPrimary
                                )
                                Text(
                                    text = "上传成品美图、打分并写下心得，收入「作品展柜」永久展示，自动绑定本方案与做菜对话。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textSecondary
                                )
                            }
                        }
                        GradientPrimaryButton(
                            text = "完成打卡 · 收入作品展柜",
                            icon = Icons.Default.EmojiEvents,
                            onClick = { showShowcaseDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            height = 48.dp,
                            cornerRadius = 14.dp
                        )
                    }
                }
            }
        }

        // 悬浮底部「问 AI 主厨这一步」胶囊按钮（自动进入该菜品的独立对话）
        if (recipe.steps.isNotEmpty()) {
            val fabShape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 18.dp)
                    .shadow(14.dp, fabShape, spotColor = t.accentSecondary.copy(alpha = 0.5f))
                    .clip(fabShape)
                    .background(t.primaryGradient, fabShape)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), fabShape)
                    .clickable(role = Role.Button) { vm.askAboutCurrentStep() }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(
                    text = "问 AI 主厨这一步",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }

    if (showShowcaseDialog) {
        DishShowcaseDialog(
            recipeTitle = recipe.title,
            onDismiss = { showShowcaseDialog = false },
            onConfirm = { photoUri, rating, note ->
                showShowcaseDialog = false
                vm.saveCookedDish(
                    recipe = recipe,
                    photoUri = photoUri,
                    rating = rating,
                    note = note,
                    onComplete = onDishSavedToShowcase
                )
            }
        )
    }
}

@Composable
private fun DishShowcaseDialog(
    recipeTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (photoUri: Uri?, rating: Int, note: String) -> Unit
) {
    val t = LingChuDesign.tokens
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var rating by remember { mutableIntStateOf(5) }
    var note by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.cardSurface,
        titleContentColor = t.textPrimary,
        textContentColor = t.textPrimary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("收入作品展柜", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "方案：$recipeTitle",
                    style = MaterialTheme.typography.labelMedium,
                    color = t.accentPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 成品照选图区
                val photoShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                        .clip(photoShape)
                        .background(t.subtleSurface, photoShape)
                        .border(1.dp, t.borderStrong, photoShape)
                        .clickable(role = Role.Button) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedUri != null) {
                        AsyncImage(
                            model = selectedUri,
                            contentDescription = "已选成品照",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = t.accentPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "点击从相册选一张成品美图（选填）",
                                style = MaterialTheme.typography.labelMedium,
                                color = t.textSecondary
                            )
                        }
                    }
                }

                // 5 星美味评分
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("成品满意度", style = MaterialTheme.typography.labelLarge, color = t.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (star in 1..5) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "${star}星",
                                tint = if (star <= rating) t.amber else t.textMuted,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { rating = star }
                            )
                        }
                    }
                }

                CraftTextField(
                    value = note,
                    onValueChange = { if (it.length <= 300) note = it },
                    label = "味觉心得 / 下次改进笔记（选填）",
                    placeholder = "例如：少放半勺盐刚好，最后多收汁 1 分钟更入味！",
                    singleLine = false,
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedUri, rating, note) }) {
                Text("保存到展柜", color = t.accentPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍后再说", color = t.textSecondary)
            }
        }
    )
}
