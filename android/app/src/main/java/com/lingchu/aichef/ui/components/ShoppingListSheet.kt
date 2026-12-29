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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@Composable
private fun ShoppingListContent(
    vm: MainViewModel,
    modifier: Modifier = Modifier
) {
    val t = LingChuDesign.tokens
    val items by vm.shoppingList.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var newItemName by rememberSaveable { mutableStateOf("") }
    val purchase by vm.purchaseNotice.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var copiedNotice by remember(items) { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }

    val uncheckedCount = items.count { !it.checked }
    val checkedCount = items.size - uncheckedCount

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空买菜清单？") },
            text = { Text("待买和已购共 ${items.size} 项，食材篮里的食材会保留。") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearAllShoppingItems() }) {
                    Text("清空", color = t.danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }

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
                    modifier = Modifier.weight(1f),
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
                            text = when {
                                copiedNotice -> "清单已复制"
                                items.isEmpty() -> "暂无待买"
                                else -> "待买 $uncheckedCount · 已购 $checkedCount"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textSecondary
                        )
                    }
                }

                if (items.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showActions = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多清单操作", tint = t.textPrimary)
                        }
                        DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                            DropdownMenuItem(text = { Text("复制清单") }, onClick = {
                                showActions = false
                                val text = vm.formatShoppingListForShare()
                                if (text.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(text))
                                    copiedNotice = true
                                }
                            })
                            DropdownMenuItem(text = { Text("清空清单", color = t.danger) }, enabled = !purchase.busy,
                                onClick = { showActions = false; confirmClear = true })
                        }
                    }
                }
            }

            // 手动快速补录输入框
            val submitManualItem = {
                if (newItemName.isNotBlank()) {
                    vm.addManualShoppingItem(newItemName)
                    newItemName = ""
                }
            }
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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitManualItem() }),
                    modifier = Modifier.weight(1f)
                )
                val addShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(addShape)
                        .background(t.accentSoftBg, addShape)
                        .border(1.dp, t.accentPrimary.copy(alpha = 0.45f), addShape)
                        .clickable(role = Role.Button, onClick = submitManualItem),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "添加到买菜清单", tint = t.accentPrimary)
                }
            }

            if (purchase.message.isNotBlank()) {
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
                        text = purchase.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = t.emerald,
                        modifier = Modifier.weight(1f)
                    )
                    if (purchase.canUndo) {
                        TextButton(onClick = vm::undoTransferPurchased, enabled = !purchase.busy) {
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
                    modifier = Modifier.fillMaxWidth().weight(1f),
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
                                .semantics { toggleableState = ToggleableState(item.checked) }
                                .clickable(role = Role.Checkbox, enabled = !purchase.busy) { vm.toggleShoppingItem(item.id) }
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
                                    fontWeight = FontWeight.Bold,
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

                // 始终预留相同的底部高度。连续勾选时保持指尖下的行和滚动位置不变。
                GradientPrimaryButton(
                    text = if (checkedCount > 0) "已购 $checkedCount 项入篮" else "勾选已购食材后入篮",
                    icon = Icons.Default.Check,
                    onClick = vm::transferPurchasedToBasket,
                    enabled = checkedCount > 0 && !purchase.busy,
                    modifier = Modifier.fillMaxWidth(),
                    height = 48.dp,
                    cornerRadius = 14.dp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
}
