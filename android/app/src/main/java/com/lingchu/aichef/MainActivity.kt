package com.lingchu.aichef

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.CookingTimerNotifier
import com.lingchu.aichef.data.SharedIngredients
import com.lingchu.aichef.ui.components.SharedIngredientDialog
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.ShoppingListBottomSheet
import com.lingchu.aichef.ui.components.ShoppingTabScreen
import com.lingchu.aichef.ui.screens.ChefChatScreen
import com.lingchu.aichef.ui.screens.PantryScanScreen
import com.lingchu.aichef.ui.screens.ProfileSettingsScreen
import com.lingchu.aichef.ui.screens.RecipesScreen
import com.lingchu.aichef.ui.screens.pantryText
import com.lingchu.aichef.ui.screens.pantryTitle
import com.lingchu.aichef.ui.theme.LingChuDesign
import com.lingchu.aichef.ui.theme.LingChuTheme
import com.lingchu.aichef.ui.widget.ShoppingWidget

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleEntry(intent)
    }

    private fun handleEntry(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.substringBefore(';') == "text/plain") {
            // 只取纯文本，不打开分享方的文件、URI 或链接，也不自动入篮。
            val raw = runCatching {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                text?.take(SharedIngredients.MAX_TEXT + 1)?.toString()
            }.getOrNull().orEmpty()
            vm.reviewSharedIngredients(raw)
        } else if (intent.action == ShoppingWidget.OPEN) {
            vm.openList(AppTab.SHOPPING)
        } else {
            CookingTimerNotifier.openedTimer(intent)?.let(vm::openTimer)
        }
    }

    override fun onResume() {
        super.onResume()
        vm.setAppVisible(true)
    }

    override fun onPause() {
        vm.setAppVisible(false)
        super.onPause()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleEntry(intent)
        setContent {
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()

            LingChuTheme(themeMode = themeMode) {
                val t = LingChuDesign.tokens
                val isDark = t.isDark
                DisposableEffect(isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        }
                    )
                    onDispose {}
                }

                val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
                val recipes by vm.recipes.collectAsStateWithLifecycle()
                val shoppingList by vm.shoppingList.collectAsStateWithLifecycle()
                val activeRecipe by vm.activeRecipe.collectAsStateWithLifecycle()
                val showShoppingSheet by vm.showShoppingSheet.collectAsStateWithLifecycle()
                val showChefSheet by vm.showChefSheet.collectAsStateWithLifecycle()
                val uncheckedShopCount = shoppingList.count { !it.checked }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = t.canvas,
                    contentWindowInsets = WindowInsets.statusBars,
                    bottomBar = {
                        // 全站统一一套稳固贴底导航栏；进入全屏跟做详情页时自动收起腾出完整厨房视野
                        if (!(selectedTab == AppTab.RECIPES && activeRecipe != null)) {
                            LingChuBottomBar(
                                selectedTab = selectedTab,
                                recipeCount = recipes.size,
                                uncheckedShopCount = uncheckedShopCount,
                                onSelectTab = { vm.selectTab(it) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(160)) togetherWith
                                    fadeOut(animationSpec = tween(120))
                            },
                            label = "tabTransition"
                        ) { tab ->
                            when (tab) {
                                AppTab.SCAN -> PantryScanScreen(
                                    vm = vm,
                                    onOpenSettings = {
                                        vm.setProfileSection(0)
                                        vm.selectTab(AppTab.SETTINGS)
                                    }
                                )
                                AppTab.RECIPES -> RecipesScreen(vm = vm)
                                AppTab.SHOPPING -> ShoppingTabScreen(vm = vm)
                                AppTab.SETTINGS -> ProfileSettingsScreen(vm = vm)
                            }
                        }
                    }
                }

                if (showShoppingSheet) {
                    ShoppingListBottomSheet(
                        vm = vm,
                        onDismiss = { vm.closeShoppingSheet() }
                    )
                }

                val review by vm.sharedReview.collectAsStateWithLifecycle()
                review?.let {
                    SharedIngredientDialog(
                        review = it,
                        onToggle = vm::toggleSharedIngredient,
                        onCancel = vm::cancelSharedIngredients,
                        onAccept = vm::importSharedIngredients
                    )
                }

                if (showChefSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { vm.closeChefSheet() },
                        sheetState = sheetState,
                        containerColor = t.canvas,
                        contentColor = t.textPrimary,
                        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.86f)
                        ) {
                            ChefChatScreen(
                                vm = vm,
                                onClose = { vm.closeChefSheet() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LingChuBottomBar(
    selectedTab: AppTab,
    recipeCount: Int,
    uncheckedShopCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    val t = LingChuDesign.tokens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(t.dockSurface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = t.borderHairline, thickness = 0.75.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val tint = if (selected) t.accentPrimary else t.textMuted
                val icon = when (tab) {
                    AppTab.SCAN -> Icons.Default.Kitchen
                    AppTab.RECIPES -> Icons.Default.RestaurantMenu
                    AppTab.SHOPPING -> Icons.Default.ShoppingCart
                    AppTab.SETTINGS -> Icons.Default.PersonOutline
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(selected = selected, role = Role.Tab) { onSelectTab(tab) }
                        .heightIn(min = 60.dp)
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(23.dp), tint = tint)
                        if (tab == AppTab.RECIPES && recipeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 5.dp, y = (-1).dp)
                                    .size(6.dp)
                                    .background(t.accentPrimary, CircleShape)
                            )
                        } else if (tab == AppTab.SHOPPING && uncheckedShopCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 9.dp, y = (-4).dp)
                                    .clip(CircleShape)
                                    .background(t.accentPrimary)
                                    .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (uncheckedShopCount > 9) "9+" else "$uncheckedShopCount",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 11.sp
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        color = tint,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontFamily = if (selected) pantryTitle else pantryText,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
