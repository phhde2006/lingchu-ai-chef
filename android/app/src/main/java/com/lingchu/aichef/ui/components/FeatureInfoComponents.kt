package com.lingchu.aichef.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.lingchu.aichef.ui.theme.LingChuDesign

data class FeatureGuideItem(
    val title: String,
    val detail: String
)

/**
 * 紧凑型功能介绍入口按钮：点击后弹出独立的说明弹窗，
 * 避免长段规则、安全机制与配置引导占用主界面视觉空间。
 */
@Composable
fun FeatureInfoButton(
    title: String,
    items: List<FeatureGuideItem>,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    contentDescription: String = "查看说明"
) {
    val t = LingChuDesign.tokens
    var showDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(t.subtleSurface, CircleShape)
            .border(1.dp, t.borderHairline, CircleShape)
            .clickable(role = Role.Button) { showDialog = true },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = contentDescription,
            tint = t.textSecondary,
            modifier = Modifier.size(16.dp)
        )
    }

    if (showDialog) {
        FeatureInfoDialog(
            title = title,
            subtitle = subtitle,
            items = items,
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
fun FeatureInfoDialog(
    title: String,
    items: List<FeatureGuideItem>,
    onDismiss: () -> Unit,
    subtitle: String? = null
) {
    val t = LingChuDesign.tokens
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.cardSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconSquircle(
                    icon = Icons.Outlined.Info,
                    tint = t.accentPrimary,
                    containerColor = t.accentSoftBg,
                    size = 36.dp,
                    iconSize = 18.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = t.textPrimary
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textSecondary
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEach { item ->
                    val itemShape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(itemShape)
                            .background(t.subtleSurface, itemShape)
                            .border(1.dp, t.borderHairline, itemShape)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = t.textPrimary
                        )
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "知道了",
                    fontWeight = FontWeight.Bold,
                    color = t.accentPrimary
                )
            }
        }
    )
}
