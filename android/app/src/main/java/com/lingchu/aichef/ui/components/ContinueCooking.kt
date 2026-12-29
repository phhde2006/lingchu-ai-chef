package com.lingchu.aichef.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.CookingProgress
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.theme.LingChuDesign

@Composable
internal fun ContinueCooking(vm: MainViewModel, progress: CookingProgress) {
    val state by vm.profileState.collectAsStateWithLifecycle()
    val profile = (state as? ProfileLoadState.Ready)?.profile
    val allowed = remember(profile, progress) {
        profile != null && SafetyFilter.isRecipeSafeForProfile(progress.recipe, profile)
    }
    val t = LingChuDesign.tokens
    val step = progress.recipe.steps.getOrNull(progress.index) ?: return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(t.accentSoftBg)
            .clickable(enabled = allowed, role = Role.Button) { vm.continueCooking(progress) }
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.PlayArrow, null, tint = if (allowed) t.accentPrimary else t.textMuted)
        Column(Modifier.weight(1f)) {
            Text("继续做 · " + progress.recipe.title, style = MaterialTheme.typography.titleSmall,
                color = t.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(when {
                profile == null -> "请先确认口味档案"
                !allowed -> "与当前忌口或过敏原冲突"
                else -> "第 ${progress.index + 1} 步 · ${step.title}"
            }, color = if (allowed) t.accentPrimary else t.amber,
                style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { vm.forgetProgress(progress.recipe) }) {
            Icon(Icons.Default.Close, "移除续做记录，保留计时", tint = t.textSecondary)
        }
    }
}
