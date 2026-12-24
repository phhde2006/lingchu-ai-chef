package com.lingchu.aichef.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.theme.LingChuDesign

@Composable
fun ShoppingTabScreen(vm: MainViewModel) {
    ShoppingListContent(
        vm = vm,
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        isFullPage = true
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListBottomSheet(
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    val t = LingChuDesign.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = t.cardSurface,
        contentColor = t.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        ShoppingListContent(
            vm = vm,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            isFullPage = false
        )
    }
}

@Composable
private fun ShoppingListContent(
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    isFullPage: Boolean
) {
    val t = LingChuDesign.tokens
    val items by vm.shoppingList.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var newItemName by remember { mutableStateOf("") }
    var lastTransfer by remember { mutableStateOf<MainViewModel.PurchasedTransferResult?>(null) }
    var transferNotice by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }

    val uncheckedCount = items.count { !it.checked }
    val checkedCount = items.size - uncheckedCount

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            // 顶部标题与操作栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconSquircle(
                        icon = Icons.Default.ShoppingCart,
                        tint = t.accentPrimary,
                        containerColor = t.accentSoftBg,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Column {
                        Text(
                            text = "买菜清单",
                            style = MaterialTheme.typography.titleLarge,
                            color = t.textPrimary
                        )
                        Text(
                            text = if (items.isEmpty()) "暂无待买" else "待买 $uncheckedCount · 已购 $checkedCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textSecondary
                        )
                    }
                }

                if (items.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (checkedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(t.subtleSurface)
                                    .border(1.dp, t.borderHairline, RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { vm.clearCheckedShoppingItems() }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "清已购",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = t.textSecondary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(t.dangerSoftBg)
                                .border(1.dp, t.danger.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { vm.clearAllShoppingItems() }
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = "清空清单",
                                tint = t.danger,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 手动快速补录输入框
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CraftTextField(
                    value = newItemName,
                    onValueChange = {
                        newItemName = it
                        copiedNotice = false
                    },
                    placeholder = "添加待买食材",
                    modifier = Modifier.weight(1f)
                )
                val addShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(addShape)
                        .background(t.accentSoftBg, addShape)
                        .border(1.dp, t.accentPrimary.copy(alpha = 0.45f), addShape)
                        .clickable(role = Role.Button) {
                            if (newItemName.isNotBlank()) {
                                vm.addManualShoppingItem(newItemName)
                                newItemName = ""
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "添加到买菜清单", tint = t.accentPrimary)
                }
            }

            if (checkedCount > 0) {
                GradientPrimaryButton(
                    text = "买齐 $checkedCount 项，一键入食材篮",
                    icon = Icons.Default.Check,
                    onClick = {
                        val result = vm.transferPurchasedToBasket()
                        lastTransfer = result
                        transferNotice = if (result.addedCount > 0) {
                            "已入食材篮 ${result.addedCount} 种并清理已购项"
                        } else {
                            "已清理已购项（食材篮均已包含）"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp,
                    cornerRadius = 14.dp
                )
            }
            if (transferNotice.isNotBlank()) {
                val bannerShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(bannerShape)
                        .background(t.emeraldSoftBg, bannerShape)
                        .border(1.dp, t.emerald.copy(alpha = 0.35f), bannerShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = transferNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = t.emerald,
                        modifier = Modifier.weight(1f)
                    )
                    if (lastTransfer != null) {
                        androidx.compose.material3.TextButton(onClick = {
                            lastTransfer?.let(vm::undoTransferPurchased)
                            lastTransfer = null
                            transferNotice = ""
                        }) {
                            Text("撤销", color = t.accentPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (items.isEmpty()) {
                BentoCard(
                    containerColor = t.subtleSurface,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Text(
                        text = "清单为空",
                        style = MaterialTheme.typography.titleSmall,
                        color = t.textPrimary
                    )
                    Text(
                        text = "可手动添加或从菜谱缺料一键加入",
                        style = MaterialTheme.typography.bodySmall,
                        color = t.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = if (isFullPage) {
                        Modifier.fillMaxWidth().weight(1f)
                    } else {
                        Modifier.fillMaxWidth().heightIn(max = 320.dp)
                    },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        val rowShape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(if (item.checked) t.subtleSurface.copy(alpha = 0.5f) else t.cardElevated, rowShape)
                                .border(
                                    1.dp,
                                    if (item.checked) t.borderHairline else t.borderStrong,
                                    rowShape
                                )
                                .clickable(role = Role.Checkbox) { vm.toggleShoppingItem(item.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (item.checked) t.emerald else Color.Transparent)
                                    .border(
                                        1.5.dp,
                                        if (item.checked) t.emerald else t.textMuted,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.checked) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (item.checked) FontWeight.Normal else FontWeight.Bold,
                                    color = if (item.checked) t.textMuted else t.textPrimary,
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                                )
                                if (item.sourceRecipes.isNotEmpty()) {
                                    Text(
                                        text = "用于：${item.sourceRecipes.joinToString(" · ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { vm.removeShoppingItem(item.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "删除买菜项",
                                    tint = t.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // 一键复制清单按钮（方便粘贴到微信或备忘录）
                GradientPrimaryButton(
                    text = if (copiedNotice) "已复制" else "复制清单",
                    icon = if (copiedNotice) Icons.Default.Check else Icons.Default.ContentCopy,
                    onClick = {
                        val formatted = vm.formatShoppingListForShare()
                        if (formatted.isNotBlank()) {
                            clipboard.setText(AnnotatedString(formatted))
                            copiedNotice = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    height = 48.dp,
                    cornerRadius = 14.dp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
}
