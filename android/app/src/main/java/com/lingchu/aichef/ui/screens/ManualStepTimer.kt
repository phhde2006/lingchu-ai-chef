package com.lingchu.aichef.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lingchu.aichef.ui.StepTimerLogic
import com.lingchu.aichef.ui.theme.LingChuDesign

/** Set a timer without changing the recipe, its favorite, or the key of another running step. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualStepTimer(stepTitle: String, multipleTimes: Boolean, onStart: (Int) -> Unit) {
    val t = LingChuDesign.tokens
    var show by rememberSaveable { mutableStateOf(false) }
    if (multipleTimes) {
        Text("请按实际需要分段计时，每次只设一段。", color = t.amber, style = MaterialTheme.typography.bodySmall)
    }
    TextButton(onClick = { show = true }) {
        Icon(Icons.Default.Timer, null, Modifier.size(18.dp), tint = t.accentPrimary)
        Text("设置计时", Modifier.padding(start = 6.dp), color = t.accentPrimary)
    }
    if (!show) return

    var minutes by rememberSaveable { mutableStateOf("") }
    var seconds by rememberSaveable { mutableStateOf("") }
    val total = StepTimerLogic.customSeconds(minutes, seconds)
    val invalid = total == null && (minutes.isNotEmpty() || seconds.isNotEmpty())
    AlertDialog(
        onDismissRequest = { show = false },
        containerColor = t.cardSurface,
        title = { Text(stepTitle.ifBlank { "设置计时" }, color = t.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("选一个常用时长，或自己填写。", color = t.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (preset in listOf(30, 60, 180, 300)) {
                        FilterChip(
                            selected = total == preset,
                            onClick = {
                                minutes = (preset / 60).toString()
                                seconds = (preset % 60).toString()
                            },
                            label = { Text(if (preset == 30) "30 秒" else "${preset / 60} 分钟") }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = minutes, onValueChange = { if (it.length <= 3 && it.all { ch -> ch in '0'..'9' }) minutes = it },
                        label = { Text("分钟") }, placeholder = { Text("0") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = invalid, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = seconds, onValueChange = { if (it.length <= 2 && it.all { ch -> ch in '0'..'9' }) seconds = it },
                        label = { Text("秒") }, placeholder = { Text("0") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = invalid, modifier = Modifier.weight(1f)
                    )
                }
                if (invalid) Text("总时长为 1 秒至 4 小时，秒数请填 0 到 59。", color = t.danger)
            }
        },
        dismissButton = { TextButton(onClick = { show = false }) { Text("取消") } },
        confirmButton = {
            TextButton(enabled = total != null, onClick = {
                show = false
                total?.let(onStart)
            }) { Text("开始计时") }
        }
    )
}
