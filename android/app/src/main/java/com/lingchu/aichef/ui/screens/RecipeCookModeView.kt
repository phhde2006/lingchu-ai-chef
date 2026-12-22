package com.lingchu.aichef.ui.screens

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipePortions
import com.lingchu.aichef.data.isSeasoning
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.data.SavedTimer
import com.lingchu.aichef.data.StepDuration
import com.lingchu.aichef.ui.StepTimerState
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.theme.LingChuDesign
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipeCookModeView(
    vm: MainViewModel,
    recipe: Recipe,
    detailSessionId: Long,
    isFavorite: Boolean,
    onDishSavedToShowcase: (Long) -> Unit
) {
    val t = LingChuDesign.tokens
    val context = LocalContext.current
    val view = LocalView.current
    val activeStepId by vm.activeStepId.collectAsStateWithLifecycle()
    val basket by vm.ingredients.collectAsStateWithLifecycle()
    val omitted by vm.omitted.collectAsStateWithLifecycle()
    val timers by vm.stepTimers.collectAsStateWithLifecycle()
    val timerMessage by vm.timerMessage.collectAsStateWithLifecycle()
    val autoSpeak by vm.autoSpeakSteps.collectAsStateWithLifecycle()

    var ttsReady by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var showShowcaseDialog by remember { mutableStateOf(false) }

    // 厨房免手触核心能力 1：跟做期间自动锁定屏幕常亮，退出自动恢复
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }

    // 厨房免手触核心能力 2：原生中文语音朗读引擎（异步初始化回调校验销毁状态，防止离页竞态）
    DisposableEffect(context) {
        val disposed = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (disposed.get() || status != TextToSpeech.SUCCESS) return@TextToSpeech
            val target = engine ?: return@TextToSpeech
            runCatching {
                val res = target.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (!disposed.get() &&
                    res != TextToSpeech.LANG_MISSING_DATA &&
                    res != TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    target.setSpeechRate(1.02f)
                }
            }
            if (!disposed.get()) {
                mainHandler.post {
                    if (!disposed.get()) {
                        ttsReady = true
                    }
                }
            }
        }
        ttsEngine = engine
        onDispose {
            disposed.set(true)
            mainHandler.removeCallbacksAndMessages(null)
            ttsReady = false
            ttsEngine = null
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
        }
    }

    fun speakStep(indexZeroBased: Int, title: String, heat: String, instruction: String, tip: String) {
        val engine = ttsEngine ?: return
        if (!ttsReady) return
        val script = buildString {
            append("第${indexZeroBased + 1}步，").append(title)
            if (heat.isNotBlank()) append("，火候").append(heat)
            append("。").append(instruction)
            if (tip.isNotBlank()) append("。火候贴士：").append(tip)
        }
        runCatching {
            engine.speak(script, TextToSpeech.QUEUE_FLUSH, null, "step_${indexZeroBased}")
        }
    }

    // 开启「自动连读」时，切换焦点步骤自动语音播报
    LaunchedEffect(activeStepId, autoSpeak, ttsReady) {
        if (autoSpeak && ttsReady) {
            val idx = recipe.steps.indexOfFirst { it.id == activeStepId }
            if (idx >= 0) {
                val s = recipe.steps[idx]
                speakStep(idx, s.title, RecipeNormalizer.resolveStepHeat(s), s.instruction, s.tip)
            }
        }
    }

    BackHandler {
        vm.closeRecipeDetail()
    }

    val activeIndex = recipe.steps.indexOfFirst { it.id == activeStepId }.let { if (it < 0) 0 else it }
    val stepProgress = ((activeIndex + 1).toFloat() / recipe.steps.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 沉浸式顶部跟做进度条栏 + 常亮护航 + 语音开关 + 收藏星标
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { vm.closeRecipeDetail() },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(t.subtleSurface, CircleShape)
                            .border(1.dp, t.borderHairline, CircleShape)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回菜谱列表",
                            tint = t.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = recipe.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = t.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.WbSunny,
                                contentDescription = null,
                                tint = t.emerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "第 ${activeIndex + 1}/${recipe.steps.size} 步 · 常亮",
                                style = MaterialTheme.typography.labelSmall,
                                color = t.emerald
                            )
                        }
                    }

                    // 切换步骤自动语音播报开关
                    val voiceShape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .clip(voiceShape)
                            .background(if (autoSpeak) t.accentSoftBg else t.subtleSurface, voiceShape)
                            .border(
                                1.dp,
                                if (autoSpeak) t.accentPrimary.copy(alpha = 0.45f) else t.borderHairline,
                                voiceShape
                            )
                            .clickable(role = Role.Switch) {
                                val next = !autoSpeak
                                vm.setAutoSpeakSteps(next)
                                if (!next) runCatching { ttsEngine?.stop() }
                            }
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (autoSpeak) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "切换语音播报",
                            tint = if (autoSpeak) t.accentPrimary else t.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (autoSpeak) "连读开" else "连读关",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (autoSpeak) t.accentPrimary else t.textSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isFavorite) t.amberSoftBg else t.subtleSurface)
                            .border(
                                1.dp,
                                if (isFavorite) t.amber.copy(alpha = 0.45f) else t.borderHairline,
                                CircleShape
                            )
                            .clickable(role = Role.Button) { vm.toggleFavoriteRecipe(recipe) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏菜谱",
                            tint = if (isFavorite) t.amber else t.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(t.subtleSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(stepProgress)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(t.primaryGradient)
                    )
                }

                val cookHeatFlow = remember(recipe) { RecipeNormalizer.summarizeHeatFlow(recipe) }
                if (cookHeatFlow.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(t.accentSoftBg)
                            .border(1.dp, t.accentPrimary.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = t.accentPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${cookHeatFlow.joinToString(" → ")} · ${recipe.cookMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = t.accentPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val resumedIndex = remember(detailSessionId) {
                if (timers.isNotEmpty() && activeIndex >= 0 &&
                    SavedTimer.keyFor(recipe, recipe.steps[activeIndex].id) in timers
                ) activeIndex + 1 else 0
            }
            LazyColumn(
                state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = resumedIndex),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "ingredients") {
                    val uri = androidx.compose.ui.platform.LocalUriHandler.current
                    val url = remember(recipe.ragSource) { vm.sourceUrl(recipe) }
                    val portions = remember(recipe) { RecipePortions.forRecipe(recipe) }
                    BentoCard(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(portions.heading, color = t.textPrimary, style = MaterialTheme.typography.titleSmall)
                        val (seasonings, mains) = remember(recipe) {
                            (recipe.matchedIngredients + recipe.missingIngredients).partition(recipe::isSeasoning)
                        }
                        if (mains.isNotEmpty()) {
                            Text(mains.joinToString(" · ", transform = portions::ingredient),
                                color = t.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (seasonings.isNotEmpty()) {
                            Text("常备与调味（免计分）  " + seasonings.joinToString(" · ", transform = portions::ingredient),
                                color = t.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        if (recipe.missingIngredients.isNotEmpty() && basket.any { it.id !in omitted }) {
                            Text("还缺 " + recipe.missingIngredients.joinToString("、"), color = t.amber,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (recipe.ragSource.isNotBlank()) {
                            Text(recipe.ragSource + if (url == null) "" else "  ↗",
                                color = t.accentPrimary, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.clickable(enabled = url != null, role = Role.Button) {
                                    if (url != null) runCatching { uri.openUri(url) }
                                }.padding(vertical = 5.dp))
                        }
                    }
                }
                itemsIndexed(recipe.steps, key = { _, s -> "${recipe.id}_step_${s.id}" }) { idx, step ->
                    val isCurrent = activeStepId == step.id
                    val timerKey = remember(recipe.title, recipe.steps, step.id) {
                        SavedTimer.keyFor(recipe, step.id)
                    }
                    val savedTimer = timers[timerKey]
                    val timerSeconds = savedTimer?.totalSeconds ?: step.timerSeconds
                    val timerState = savedTimer ?: timerSeconds?.let { StepTimerState(it, it) }

                    BentoCard(
                        onClick = { vm.selectStep(step.id) },
                        containerColor = if (isCurrent) t.cardElevated else t.cardSurface,
                        borderColor = if (isCurrent) t.accentPrimary else t.borderHairline,
                        borderWidth = if (isCurrent) 1.5.dp else 1.dp,
                        contentPadding = PaddingValues(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isCurrent) t.accentSoftBg else t.subtleSurface)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "STEP ${idx + 1}",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent) t.accentPrimary else t.textMuted
                                    )
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrent) t.accentPrimary else t.textPrimary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // 单步语音朗读按钮
                                val resolvedHeat = remember(step) { RecipeNormalizer.resolveStepHeat(step) }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(t.subtleSurface)
                                        .border(1.dp, t.borderHairline, RoundedCornerShape(9.dp))
                                        .clickable(role = Role.Button) {
                                            vm.selectStep(step.id)
                                            speakStep(idx, step.title, resolvedHeat, step.instruction, step.tip)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "朗读本步",
                                            tint = t.accentPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "朗读",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = t.textSecondary
                                        )
                                    }
                                }
                                if (isCurrent) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "当前焦点步骤",
                                        tint = t.accentPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // 醒目分步火候徽章
                        val stepHeat = remember(step) { RecipeNormalizer.resolveStepHeat(step) }
                        if (stepHeat.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HeatLevelBadge(heat = stepHeat)
                                if (step.timerSeconds != null && step.timerSeconds > 0) {
                                    val secHint = if (step.timerSeconds >= 60) {
                                        val m = step.timerSeconds / 60
                                        val s = step.timerSeconds % 60
                                        if (s == 0) "建议约 ${m} 分钟" else "建议约 ${m} 分 ${s} 秒"
                                    } else {
                                        "建议约 ${step.timerSeconds} 秒"
                                    }
                                    Text(
                                        text = secHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.textMuted
                                    )
                                }
                            }
                        }

                        Text(
                            text = step.instruction,
                            fontSize = 19.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.Medium,
                            color = t.textPrimary
                        )

                        if (step.tip.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(t.amberSoftBg)
                                    .border(1.dp, t.amber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = t.amber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "贴士：${step.tip}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textPrimary
                                )
                            }
                        }

                        if (timerState == null || timerSeconds == null) {
                            ManualStepTimer(
                                stepTitle = step.title,
                                multipleTimes = remember(step) { StepDuration.read(step) == StepDuration.Manual },
                                onStart = { seconds -> vm.toggleStepTimer(recipe, step.id, seconds) }
                            )
                        } else {
                            val min = timerState.remainingSeconds / 60
                            val sec = timerState.remainingSeconds % 60
                            val formatted = "%02d:%02d".format(min, sec)
                            val podBg = when {
                                timerState.finished -> t.emeraldSoftBg
                                timerState.running -> t.accentSoftBg
                                else -> t.subtleSurface
                            }
                            val podBorder = when {
                                timerState.finished -> t.emerald.copy(alpha = 0.45f)
                                timerState.running -> t.accentPrimary.copy(alpha = 0.45f)
                                else -> t.borderHairline
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(podBg)
                                    .border(1.dp, podBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Timer,
                                            contentDescription = null,
                                            tint = if (timerState.finished) t.emerald else t.accentPrimary
                                        )
                                        Text(
                                            text = if (timerState.finished) "时间到！" else formatted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (timerState.finished) t.emerald else t.textPrimary
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val playShape = RoundedCornerShape(12.dp)
                                        Row(
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(playShape)
                                                .background(t.primaryGradient, playShape)
                                                .clickable(role = Role.Button) {
                                                    vm.toggleStepTimer(recipe, step.id, timerSeconds)
                                                }
                                                .padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                if (timerState.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = when {
                                                    timerState.running -> "暂停"
                                                    timerState.finished -> "重新计时"
                                                    savedTimer != null -> "继续计时"
                                                    else -> "开始计时"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(playShape)
                                                .background(t.cardSurface, playShape)
                                                .border(1.dp, t.borderStrong, playShape)
                                                .clickable(role = Role.Button) {
                                                    vm.resetStepTimer(recipe, step.id)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Refresh,
                                                contentDescription = "重置计时",
                                                tint = t.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (timerState.running || timerMessage.isNotBlank()) {
                                    Text(timerMessage.ifBlank { "返回后继续计时。应用被关闭时可能无法响铃。" },
                                        style = MaterialTheme.typography.labelSmall, color = t.textSecondary)
                                }
                                // 快捷按灶具火力微调计时 (-15s / +15s / +30s)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "微调",
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.textMuted
                                    )
                                    listOf(-15 to "-15秒", 15 to "+15秒", 30 to "+30秒").forEach { (delta, label) ->
                                        val adjShape = RoundedCornerShape(8.dp)
                                        Box(
                                            modifier = Modifier
                                                .clip(adjShape)
                                                .background(t.cardSurface, adjShape)
                                                .border(1.dp, t.borderHairline, adjShape)
                                                .clickable(role = Role.Button) {
                                                    vm.adjustStepTimer(recipe, step.id, timerSeconds, delta)
                                                }
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = t.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 底部：做完打卡存入作品展柜庆祝卡
                item {
                    BentoCard(
                        containerColor = t.cardElevated,
                        borderColor = t.emerald.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GeminiChefAvatar(size = 46.dp, cornerRadius = 14.dp)
                            Text(
                                text = "做好了？打卡存展柜",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = t.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        GradientPrimaryButton(
                            text = "打卡存展柜",
                            icon = Icons.Default.EmojiEvents,
                            onClick = { showShowcaseDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            height = 48.dp,
                            cornerRadius = 14.dp
                        )
                    }
                }
            }
        }

        // 悬浮底部「问 AI 主厨这一步」胶囊按钮（自动进入该菜品的独立对话）
        if (recipe.steps.isNotEmpty()) {
            val fabShape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 18.dp)
                    .shadow(14.dp, fabShape, spotColor = t.accentSecondary.copy(alpha = 0.5f))
                    .clip(fabShape)
                    .background(t.primaryGradient, fabShape)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), fabShape)
                    .clickable(role = Role.Button) { vm.askAboutCurrentStep() }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(
                    text = "问主厨",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }

    if (showShowcaseDialog) {
        var error by remember { mutableStateOf("") }
        val busy by vm.galleryBusy.collectAsStateWithLifecycle()
        val gallery by vm.cookedDishes.collectAsStateWithLifecycle()
        val full = gallery.size >= com.lingchu.aichef.data.CookedDishMutations.MAX_RECORDS
        DishShowcaseDialog(
            recipeTitle = recipe.title,
            busy = busy,
            full = full,
            error = if (full) com.lingchu.aichef.data.CookedDishMutations.FULL_MESSAGE else error,
            onDismiss = { if (!busy) showShowcaseDialog = false },
            onConfirm = { photoUri, rating, note ->
                val capturedSessionId = detailSessionId
                error = ""
                vm.saveCookedDish(
                    recipe = recipe, photoUri = photoUri, rating = rating, note = note,
                    onFailure = { error = it },
                    onComplete = {
                        showShowcaseDialog = false
                        onDishSavedToShowcase(capturedSessionId)
                    }
                )
            }
        )
    }
}

@Composable
private fun DishShowcaseDialog(
    recipeTitle: String,
    busy: Boolean,
    full: Boolean,
    error: String,
    onDismiss: () -> Unit,
    onConfirm: (photoUri: Uri?, rating: Int, note: String) -> Unit
) {
    val t = LingChuDesign.tokens
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var rating by remember { mutableIntStateOf(5) }
    var note by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.cardSurface,
        titleContentColor = t.textPrimary,
        textContentColor = t.textPrimary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("收入作品展柜", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "方案：$recipeTitle",
                    style = MaterialTheme.typography.labelMedium,
                    color = t.accentPrimary
                )
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (error.isNotEmpty()) Text(error, color = t.danger, style = MaterialTheme.typography.bodyMedium)
                // 成品照选图区
                val photoShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                        .clip(photoShape)
                        .background(t.subtleSurface, photoShape)
                        .border(1.dp, t.borderStrong, photoShape)
                        .clickable(role = Role.Button) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedUri != null) {
                        AsyncImage(
                            model = selectedUri,
                            contentDescription = "已选成品照",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = t.accentPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "选成品照（选填）",
                                style = MaterialTheme.typography.labelMedium,
                                color = t.textSecondary
                            )
                        }
                    }
                }

                if (selectedUri != null) {
                    TextButton(enabled = !busy, onClick = { selectedUri = null }) { Text("移除照片", color = t.accentPrimary) }
                }

                // 5 星美味评分
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("评分", style = MaterialTheme.typography.labelLarge, color = t.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (star in 1..5) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "${star}星",
                                tint = if (star <= rating) t.amber else t.textMuted,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { rating = star }
                            )
                        }
                    }
                }

                CraftTextField(
                    value = note,
                    onValueChange = { if (it.length <= 300) note = it },
                    label = "心得笔记（选填）",
                    placeholder = "记下火候或调味心得",
                    singleLine = false,
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && !full, onClick = { onConfirm(selectedUri, rating, note) }) {
                Text(if (busy) "保存中…" else if (selectedUri == null) "无图保存" else "保存", color = t.accentPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text("取消", color = t.textSecondary)
            }
        }
    )
}
