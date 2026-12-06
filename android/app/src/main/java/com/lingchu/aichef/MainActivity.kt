package com.lingchu.aichef

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.screens.ChefChatScreen
import com.lingchu.aichef.ui.screens.PantryScanScreen
import com.lingchu.aichef.ui.screens.ProfileSettingsScreen
import com.lingchu.aichef.ui.screens.RecipesScreen
import com.lingchu.aichef.ui.theme.LingChuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LingChuTheme {
                val vm: MainViewModel = viewModel()
                val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            AppTab.entries.forEach { tab ->
                                val icon = when (tab) {
                                    AppTab.SCAN -> Icons.Default.CameraAlt
                                    AppTab.RECIPES -> Icons.Default.RestaurantMenu
                                    AppTab.CHEF -> Icons.Default.ChatBubbleOutline
                                    AppTab.SETTINGS -> Icons.Default.Tune
                                }
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { vm.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        when (selectedTab) {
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
        }
    }
}
