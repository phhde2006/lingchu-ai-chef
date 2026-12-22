package com.lingchu.aichef

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.AmbientMeshBackground
import com.lingchu.aichef.ui.components.ShoppingListBottomSheet
import com.lingchu.aichef.ui.screens.ChefChatScreen
import com.lingchu.aichef.ui.screens.PantryScanScreen
import com.lingchu.aichef.ui.screens.PantryNavigation
import com.lingchu.aichef.ui.screens.pantryColors
import com.lingchu.aichef.ui.screens.ProfileSettingsScreen
import com.lingchu.aichef.ui.screens.RecipesScreen
import com.lingchu.aichef.ui.theme.LingChuDesign
import com.lingchu.aichef.ui.theme.LingChuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()

            LingChuTheme(themeMode = themeMode) {
                val isDark = LingChuDesign.tokens.isDark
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
                val ingredients by vm.ingredients.collectAsStateWithLifecycle()
                val recipes by vm.recipes.collectAsStateWithLifecycle()
                val activeRecipe by vm.activeRecipe.collectAsStateWithLifecycle()
                val showShoppingSheet by vm.showShoppingSheet.collectAsStateWithLifecycle()

                AmbientMeshBackground {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = if (selectedTab == AppTab.SCAN) pantryColors.paper else Color.Transparent,
                        contentWindowInsets = WindowInsets.statusBars,
                        bottomBar = {
                            // 进入沉浸式大字跟做详情页时自动收起悬浮底栏，腾出完整厨房视野
                            if (selectedTab == AppTab.SCAN) {
                                PantryNavigation(recipes.size, vm::selectTab)
                            } else if (!(selectedTab == AppTab.RECIPES && activeRecipe != null)) {
                                FloatingCapsuleDock(
                                    selectedTab = selectedTab,
                                    ingredientCount = ingredients.size,
                                    recipeCount = recipes.size,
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
                                    fadeIn(animationSpec = tween(180)) togetherWith
                                        fadeOut(animationSpec = tween(130))
                                },
                                label = "tabTransition"
                            ) { tab ->
                                when (tab) {
                                    AppTab.SCAN -> PantryScanScreen(
                                        vm = vm,
                                        onOpenSettings = { vm.selectTab(AppTab.SETTINGS) }
                                    )
                                    AppTab.RECIPES -> RecipesScreen(vm = vm)
                                    AppTab.CHEF -> ChefChatScreen(vm = vm)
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
                }
            }
        }
    }
}

@Composable
private fun FloatingCapsuleDock(
    selectedTab: AppTab,
    ingredientCount: Int,
    recipeCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    val t = LingChuDesign.tokens
    val dockShape = RoundedCornerShape(26.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (t.isDark) 18.dp else 10.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = if (t.isDark) 0.55f else 0.08f),
                    spotColor = Color.Black.copy(alpha = if (t.isDark) 0.65f else 0.12f)
                )
                .clip(dockShape)
                .background(t.dockSurface, dockShape)
                .border(1.dp, t.borderStrong, dockShape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val icon = when (tab) {
                    AppTab.SCAN -> Icons.Default.CameraAlt
                    AppTab.RECIPES -> Icons.Default.RestaurantMenu
                    AppTab.CHEF -> Icons.Default.AutoAwesome
                    AppTab.SETTINGS -> Icons.Default.Tune
                }
                val badgeCount = when (tab) {
                    AppTab.SCAN -> ingredientCount
                    AppTab.RECIPES -> recipeCount
                    else -> 0
                }
                val itemBg by animateColorAsState(
                    targetValue = if (isSelected) t.accentSoftBg else Color.Transparent,
                    animationSpec = tween(200),
                    label = "dockItemBg"
                )
                val itemFg by animateColorAsState(
                    targetValue = if (isSelected) t.accentPrimary else t.textSecondary,
                    animationSpec = tween(200),
                    label = "dockItemFg"
                )
                val itemShape = RoundedCornerShape(20.dp)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(itemShape)
                        .background(itemBg, itemShape)
                        .then(
                            if (isSelected) {
                                Modifier.border(1.dp, t.accentPrimary.copy(alpha = 0.35f), itemShape)
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = itemFg,
                            modifier = Modifier.size(20.dp)
                        )
                        if (badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(start = 12.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (tab == AppTab.RECIPES) t.emerald else t.accentPrimary)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val shortLabel = tab == AppTab.SETTINGS && LocalDensity.current.fontScale > 1.16f
                    Text(
                        text = if (shortLabel) "设置" else tab.label,
                        modifier = if (shortLabel) Modifier.clearAndSetSemantics { contentDescription = tab.label } else Modifier,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = itemFg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
