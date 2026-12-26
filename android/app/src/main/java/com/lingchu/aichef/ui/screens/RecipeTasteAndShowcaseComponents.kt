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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lingchu.aichef.data.CookedDishRecord
import com.lingchu.aichef.data.LikedDishEntry
import com.lingchu.aichef.data.TastePreferenceSummary
import com.lingchu.aichef.data.TasteProfileAnalyzer
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.theme.LingChuDesign
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TasteProfileHeaderCard(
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
                        text = "口味偏好",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = t.textPrimary
                    )
                    Text(
                        text = if (useWeight) "偏好加权：开" else "偏好加权：关",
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
            text = "记录爱吃的菜",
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
internal fun ManualLikedDishesCard(
    entries: List<LikedDishEntry>,
    onRemove: (LikedDishEntry) -> Unit
) {
    val t = LingChuDesign.tokens
    BentoCard(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "手记爱吃 (${entries.size})",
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
internal fun AddLikedDishDialog(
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
                    placeholder = "输入菜名，如糖醋排骨",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (dishName.isNotBlank()) {
                            onSave(dishName, selectedFlavors.toList(), selectedMethods.toList())
                        }
                    })
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("口味标签", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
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
internal fun CookedDishShowcaseCard(
    record: CookedDishRecord,
    hasLinkedSession: Boolean,
    conflictRestrictions: List<String> = emptyList(),
    profileReady: Boolean = true,
    onCookAgain: () -> Unit,
    onOpenChat: () -> Unit,
    onDelete: () -> Unit
) {
    val t = LingChuDesign.tokens
    var confirmDelete by remember(record.id) { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除作品？") },
            text = { Text("将移除「" + record.recipeTitle + "」的打卡记录和展柜照片。需要保留时，请先导出。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("删除", color = t.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
    val formattedDate = remember(record.cookedAtMs) {
        if (record.cookedAtMs <= 0L) "刚刚完成"
        else SimpleDateFormat("yyyy年MM月dd日 HH:mm", Locale.CHINA).format(Date(record.cookedAtMs))
    }

    BentoCard(
        borderColor = if (conflictRestrictions.isNotEmpty()) t.danger.copy(alpha = 0.4f) else t.accentPrimary.copy(alpha = 0.35f),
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
                Icon(
                    Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = t.danger,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "含当前忌口/过敏原：${conflictRestrictions.joinToString("、")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.danger
                )
            }
        }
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
                    text = "$formattedDate · " + record.recipeSnapshot.cookMinutes + " 分钟" +
                        (record.recipeSnapshot.caloriesKcal.takeIf { it > 0 }?.let { " · $it kcal" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted
                )
            }
            IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(34.dp)) {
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
        val canCookAgain = profileReady && conflictRestrictions.isEmpty() && record.recipeSnapshot.steps.isNotEmpty()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GradientPrimaryButton(
                text = if (conflictRestrictions.isNotEmpty()) "与当前忌口冲突" else "再做一次",
                icon = Icons.Default.RestaurantMenu,
                onClick = onCookAgain,
                enabled = canCookAgain,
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
