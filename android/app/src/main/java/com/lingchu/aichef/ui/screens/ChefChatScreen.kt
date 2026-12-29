package com.lingchu.aichef.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.ChefChatSession
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.FeatureGuideItem
import com.lingchu.aichef.ui.components.FeatureInfoButton
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.IconSquircle
import com.lingchu.aichef.ui.components.needsCompactControls
import com.lingchu.aichef.ui.theme.LingChuDesign
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ChefStarterCard(
    val category: String,
    val question: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChefChatScreen(
    vm: MainViewModel,
    onClose: (() -> Unit)? = null
) {
    val t = LingChuDesign.tokens
    val compact = needsCompactControls()
    val activeRecipe by vm.activeRecipe.collectAsStateWithLifecycle()
    val activeChatRecipe by vm.activeChatRecipe.collectAsStateWithLifecycle()
    val activeStepId by vm.activeStepId.collectAsStateWithLifecycle()
    val messages by vm.chatMessages.collectAsStateWithLifecycle()
    val sessions by vm.chefSessions.collectAsStateWithLifecycle()
    val activeSessionId by vm.activeChatSessionId.collectAsStateWithLifecycle()
    val activeSessionTitle by vm.activeChatSessionTitle.collectAsStateWithLifecycle()
    val streaming by vm.streamingAnswer.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val boundRecipe = activeChatRecipe
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val stepTip = remember(activeRecipe, boundRecipe, activeStepId, profileState) {
        val current = activeRecipe?.takeIf { boundRecipe != null && it.title == boundRecipe.title && it.steps == boundRecipe.steps }
        val profile = (profileState as? com.lingchu.aichef.data.ProfileLoadState.Ready)?.profile
        com.lingchu.aichef.data.ChatPolicy.stepTip(current, activeStepId, profile)
    }
    val starterPrompts = remember(boundRecipe, activeRecipe, activeStepId) {
        val stepId = activeStepId.takeIf { activeRecipe?.title == boundRecipe?.title }
        val questions = com.lingchu.aichef.data.ChatPolicy.questions(boundRecipe, stepId)
        listOf(
            ChefStarterCard(if (boundRecipe?.missingIngredients.isNullOrEmpty()) "备菜" else "缺料替代", questions[0], Icons.Default.SwapHoriz),
            ChefStarterCard("操作技巧", questions[1], Icons.Default.LocalFireDepartment),
            ChefStarterCard("熟度判断", questions[2], Icons.Default.Restaurant),
            ChefStarterCard("临场调整", questions[3], Icons.Default.FavoriteBorder)
        )
    }
    LaunchedEffect(activeSessionId) { input = "" }

    val isPinnedNearBottom by remember {
        derivedStateOf {
            !listState.canScrollForward ||
                (listState.layoutInfo.totalItemsCount -
                    (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0)) <= 2
        }
    }

    // 失败、停止或重试也会改变最后一条的高度，即使正文长度没有变化。
    val latest = messages.lastOrNull()
    LaunchedEffect(activeSessionId, latest?.id) {
        if (latest != null) listState.scrollToItem(messages.size)
    }
    LaunchedEffect(latest) {
        if (latest != null && isPinnedNearBottom) listState.scrollToItem(messages.size)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // 顶部现代 AI 主厨状态头栏 + 历史对话列表 + 新建对话按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                if (!compact) GeminiChefAvatar(
                    size = 44.dp,
                    cornerRadius = 14.dp,
                    showOnlineDot = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (compact) "AI 主厨" else activeSessionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = t.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val ctxText = if (boundRecipe != null) {
                        val stepSuffix = if (activeRecipe?.title == boundRecipe.title && activeStepId != null) {
                            " · 第 $activeStepId 步"
                        } else ""
                        "${boundRecipe.title}$stepSuffix"
                    } else {
                        "已载入忌口档案"
                    }
                    Text(
                        text = if (compact && boundRecipe == null) "口味已载入" else ctxText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (boundRecipe != null) t.emerald else t.textSecondary,
                        maxLines = if (compact) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureInfoButton(
                    title = "AI 主厨说明",
                    items = remember {
                        listOf(
                            FeatureGuideItem(
                                title = "按菜独立会话",
                                detail = "跟做时自动关联菜谱。独立新聊不带旧菜和步骤，历史保留最近 30 个会话。"
                            ),
                            FeatureGuideItem(
                                title = "实时上下文",
                                detail = "自动结合当前菜谱步骤与个人过敏原/忌口给出建议"
                            )
                        )
                    }
                )
                // 历史对话抽屉按钮
                val pillShape = RoundedCornerShape(11.dp)
                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(t.subtleSurface, pillShape)
                        .border(1.dp, t.borderHairline, pillShape)
                        .clickable(role = Role.Button) { showHistorySheet = true }
                        .padding(horizontal = if (compact) 11.dp else 9.dp, vertical = if (compact) 11.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = "历史对话记录",
                        tint = t.textSecondary,
                        modifier = Modifier.size(if (compact) 20.dp else 15.dp)
                    )
                    if (!compact) Text(
                        text = if (sessions.isNotEmpty()) "历史 ${sessions.size}" else "历史",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = t.textSecondary
                    )
                }

                // 新开独立对话按钮
                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(t.accentSoftBg, pillShape)
                        .border(1.dp, t.accentPrimary.copy(alpha = 0.42f), pillShape)
                        .clickable(role = Role.Button) { vm.startNewChatSession(bindCurrentRecipe = false) }
                        .padding(horizontal = if (compact) 11.dp else 9.dp, vertical = if (compact) 11.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.AddComment,
                        contentDescription = "新开对话",
                        tint = t.accentPrimary,
                        modifier = Modifier.size(if (compact) 20.dp else 15.dp)
                    )
                    if (!compact) Text(
                        text = "新聊",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = t.accentPrimary
                    )
                }

                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭 AI 主厨",
                            tint = t.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 空态：21st.dev 2x2 Bento 快捷提问矩阵
            if (messages.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BentoCard(
                            containerColor = t.cardElevated,
                            borderColor = t.borderStrong,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            if (stepTip != null) {
                                Text("当前步骤 · 菜谱原文", style = MaterialTheme.typography.labelLarge, color = t.accentPrimary)
                                Text(stepTip, style = MaterialTheme.typography.bodyMedium, color = t.textPrimary)
                            } else Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GeminiChefAvatar(size = 44.dp, cornerRadius = 14.dp)
                                Text(
                                    text = if (boundRecipe != null) "护航中：${boundRecipe.title}" else "随时问 AI 主厨",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = t.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (activeRecipe != null && boundRecipe == null) {
                            androidx.compose.material3.TextButton(onClick = { vm.askAboutCurrentStep() }) {
                                Text("继续问「" + activeRecipe!!.title + "」", color = t.accentPrimary)
                            }
                        }
                        starterPrompts.chunked(if (compact) 1 else 2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { card ->
                                    BentoCard(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = if (compact) 76.dp else 114.dp),
                                        cornerRadius = 18.dp,
                                        onClick = { vm.sendChefQuestion(card.question) },
                                        contentPadding = PaddingValues(14.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = card.icon,
                                                contentDescription = null,
                                                tint = t.accentPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = card.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = t.accentPrimary
                                            )
                                        }
                                        Text(
                                            text = card.question,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = t.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                val isLastAssistant = !isUser && msg.id == messages.lastOrNull()?.id

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isUser) {
                        val userShape = RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                            bottomStart = 20.dp,
                            bottomEnd = 6.dp
                        )
                        Box(
                            modifier = Modifier
                                .widthIn(max = 310.dp)
                                .clip(userShape)
                                .background(t.primaryGradient, userShape)
                                .padding(horizontal = 15.dp, vertical = 11.dp)
                        ) {
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    } else if (msg.content.isNotBlank() || (streaming && isLastAssistant && msg.errorMessage == null && !msg.wasStopped)) {
                        val aiShape = RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 20.dp
                        )
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GeminiChefAvatar(
                                size = 30.dp,
                                cornerRadius = 10.dp
                            )
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 296.dp)
                                    .clip(aiShape)
                                    .background(t.cardSurface, aiShape)
                                    .border(1.dp, t.borderHairline, aiShape)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (msg.content.isBlank() && streaming) {
                                    ThinkingPulseDots()
                                } else {
                                    Text(
                                        text = msg.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = t.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (!isUser && (msg.wasStopped || msg.errorMessage != null)) {
                        val showStep = isLastAssistant && stepTip != null && msg.errorMessage != null &&
                            messages.getOrNull(messages.lastIndex - 1)?.contextStepId == activeStepId
                        if (showStep) {
                            Text("当前步骤 · 菜谱原文", color = t.accentPrimary, style = MaterialTheme.typography.labelLarge)
                            Text(stepTip.orEmpty(), color = t.textPrimary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(
                            modifier = Modifier
                                .padding(start = 38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (msg.errorMessage != null) t.dangerSoftBg else t.subtleSurface)
                                .border(
                                    1.dp,
                                    if (msg.errorMessage != null) t.danger.copy(alpha = 0.4f) else t.borderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (showStep) "AI 暂不可用，可先按菜谱继续。" else msg.errorMessage ?: "已停止生成",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.errorMessage != null) t.danger else t.textSecondary,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isLastAssistant && !streaming &&
                                messages.getOrNull(messages.lastIndex - 1)?.role == "user") {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(t.cardSurface)
                                        .border(1.dp, t.borderStrong, RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) { vm.retryLastQuestion() }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = t.accentPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "重试",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = t.accentPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (messages.isNotEmpty()) item(key = "chat-end") { Spacer(Modifier.height(1.dp)) }
        }

        // 底部悬浮式输入舱
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CraftTextField(
                value = input,
                onValueChange = { if (it.length <= 1000) input = it },
                modifier = Modifier.weight(1f),
                singleLine = false,
                maxLines = 3,
                placeholder = "问问主厨...",
                cornerRadius = 20.dp
            )

            val actionEnabled = streaming || input.isNotBlank()
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        brush = when {
                            streaming -> SolidColor(t.danger)
                            actionEnabled -> t.primaryGradient
                            else -> SolidColor(t.subtleSurface)
                        },
                        shape = CircleShape
                    )
                    .border(
                        1.dp,
                        if (actionEnabled) Color.White.copy(alpha = 0.22f) else t.borderHairline,
                        CircleShape
                    )
                    .clickable(enabled = actionEnabled, role = Role.Button) {
                        if (streaming) {
                            vm.stopChefStreaming()
                        } else if (input.isNotBlank()) {
                            vm.sendChefQuestion(input)
                            input = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (streaming) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (streaming) "停止生成" else "发送问题",
                    tint = if (actionEnabled) Color.White else t.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (showHistorySheet) {
        ChefSessionHistorySheet(
            sessions = sessions,
            activeSessionId = activeSessionId,
            onDismiss = { showHistorySheet = false },
            onNewSession = {
                showHistorySheet = false
                vm.startNewChatSession(bindCurrentRecipe = false)
            },
            onSelectSession = { sid ->
                showHistorySheet = false
                vm.selectChatSession(sid)
            },
            onDeleteSession = { sid -> vm.deleteChatSession(sid) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChefSessionHistorySheet(
    sessions: List<ChefChatSession>,
    activeSessionId: String,
    onDismiss: () -> Unit,
    onNewSession: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        icon = Icons.Default.History,
                        tint = t.accentPrimary,
                        containerColor = t.accentSoftBg,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Column {
                        Text("做菜对话记录", style = MaterialTheme.typography.titleLarge, color = t.textPrimary)
                        Text(
                            text = "共 ${sessions.size} 条",
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(t.accentSoftBg)
                        .border(1.dp, t.accentPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onNewSession)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("+ 新建对话", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = t.accentPrimary)
                }
            }

            if (sessions.isEmpty()) {
                BentoCard(containerColor = t.subtleSurface, contentPadding = PaddingValues(18.dp)) {
                    Text("暂无历史对话", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        val isActive = session.id == activeSessionId
                        val formattedTime = remember(session.updatedAtMs) {
                            if (session.updatedAtMs <= 0L) "刚刚"
                            else SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(session.updatedAtMs))
                        }
                        val lastPreview = session.messages.lastOrNull { it.content.isNotBlank() }?.content
                            ?.replace('\n', ' ')
                            ?: "暂无消息"
                        val cardShape = RoundedCornerShape(16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(if (isActive) t.accentSoftBg else t.cardElevated, cardShape)
                                .border(
                                    1.dp,
                                    if (isActive) t.accentPrimary.copy(alpha = 0.55f) else t.borderHairline,
                                    cardShape
                                )
                                .clickable(role = Role.Button) { onSelectSession(session.id) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isActive) t.accentPrimary else t.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!session.recipeTitle.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(t.emeraldSoftBg)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "菜谱绑定",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = t.emerald
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = lastPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$formattedTime · ${session.messages.size} 条消息",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = t.textMuted
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "删除此对话",
                                    tint = t.textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ThinkingPulseDots() {
    val t = LingChuDesign.tokens
    val transition = rememberInfiniteTransition(label = "thinkingDots")
    val a1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d1"
    )
    val a2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "d2"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(a1, (a1 + a2) / 2f, a2).forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(t.accentPrimary.copy(alpha = alpha))
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "主厨正在思考...",
            style = MaterialTheme.typography.labelMedium,
            color = t.textSecondary
        )
    }
}
