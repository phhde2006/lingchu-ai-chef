package com.lingchu.aichef.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lingchu.aichef.ui.AppTab
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.theme.LingChuDesign

@Composable
internal fun SharedIngredientDialog(
    review: MainViewModel.ShareReview,
    onToggle: (Int) -> Unit,
    onCancel: () -> Unit,
    onAccept: (AppTab) -> Unit
) {
    val t = LingChuDesign.tokens
    val rows = review.ingredients.rows
    val enabled = review.selected.isNotEmpty() && !review.busy
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = t.cardSurface,
        titleContentColor = t.textPrimary,
        textContentColor = t.textPrimary,
        title = { Text(if (rows.isEmpty()) "没认出食材" else "确认食材（${review.selected.size}）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rows.isEmpty()) {
                    Text("请分享食材名称，用逗号、顿号或换行分开。")
                } else {
                    if (review.ingredients.truncated) {
                        Text("文字较长，只列出了前面的食材，请核对。", color = t.textSecondary)
                    }
                    review.error?.let { Text(it, color = t.danger) }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(rows) { index, row ->
                            val selected = index in review.selected
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .toggleable(selected, enabled = !review.busy, role = Role.Checkbox) { onToggle(index) }
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = selected, onCheckedChange = null, enabled = !review.busy)
                                Text(row.text, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (rows.isNotEmpty()) {
                TextButton(enabled = enabled, onClick = { onAccept(AppTab.SHOPPING) }) {
                    Text("加入买菜清单", color = if (enabled) t.accentPrimary else t.textMuted, fontWeight = FontWeight.Bold)
                }
                TextButton(enabled = enabled, onClick = { onAccept(AppTab.SCAN) }) {
                    Text("放入食材篮", color = if (enabled) t.accentPrimary else t.textMuted, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !review.busy) {
                Text(if (rows.isEmpty()) "知道了" else "取消", color = t.textSecondary)
            }
        }
    )
}
