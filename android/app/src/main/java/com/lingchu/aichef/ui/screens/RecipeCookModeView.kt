package com.lingchu.aichef.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lingchu.aichef.data.CookingTimerNotifier
import com.lingchu.aichef.data.TimerReminder
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipePortions
import com.lingchu.aichef.data.isSeasoning
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.ui.CookedInventoryMutations
import com.lingchu.aichef.ui.EditableIngredient
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.data.SavedTimer
import com.lingchu.aichef.data.StepDuration
import com.lingchu.aichef.ui.StepTimerState
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.components.InteractiveTagPill
import com.lingchu.aichef.ui.components.TagTone
import com.lingchu.aichef.ui.components.needsCompactControls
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
    val compact = needsCompactControls()
    val activeStepId by vm.activeStepId.collectAsStateWithLifecycle()
    val basket by vm.ingredients.collectAsStateWithLifecycle()
    val omitted by vm.omitted.collectAsStateWithLifecycle()
    val timers by vm.stepTimers.collectAsStateWithLifecycle()
    val timerMessage by vm.timerMessage.collectAsStateWithLifecycle()
    val reminders by vm.timerReminders.collectAsStateWithLifecycle()
    val autoSpeak by vm.autoSpeakSteps.collectAsStateWithLifecycle()

    // null 表示引擎仍在初始化，false 表示引擎或中文语音包不可用。
    var ttsReady by remember { mutableStateOf<Boolean?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var showcaseSelection by rememberSaveable(detailSessionId) { mutableStateOf<List<String>?>(null) }
    var showFinishDialog by rememberSaveable(detailSessionId) { mutableStateOf(false) }
    // 灶台默认「专注步」大字防误触单步卡，可一键切换「全览」
    var focusMode by rememberSaveable(detailSessionId) { mutableStateOf(true) }
    var ingredientsExpanded by rememberSaveable(detailSessionId) { mutableStateOf(false) }

    val notifyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { vm.refreshTimerReminders() }

    fun ensureTimerNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            CookingTimerNotifier.shouldRequestNotifications(context)
        ) {
            CookingTimerNotifier.markPermissionRequested(context)
            notifyPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 厨房免手触核心能力 1：跟做期间自动锁定屏幕常亮，退出自动恢复
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }

    fun showSpeechHint() {
        val message = if (ttsReady == null) "语音正在准备，请稍后再试" else "无法朗读，请检查系统中文语音包"
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    var speechState by remember { mutableStateOf(StepSpeechToggleState()) }
    val utteranceSeq = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val currentUtteranceRef = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }

    fun stopStepSpeech() {
        currentUtteranceRef.set(null)
        speechState = speechState.stop()
        runCatching { ttsEngine?.stop() }
    }

    DisposableEffect(context) {
        val disposed = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        var engine: TextToSpeech? = null
        engine = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                mainHandler.post {
                    if (disposed.get()) return@post
                    val target = engine
                    ttsReady = status == TextToSpeech.SUCCESS && target != null && runCatching {
                        val available = target.setLanguage(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE
                        if (available) {
                            target.setSpeechRate(1.02f)
                            target.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit
                                override fun onDone(utteranceId: String?) {
                                    mainHandler.post {
                                        if (!disposed.get() && currentUtteranceRef.compareAndSet(utteranceId, null)) {
                                            speechState = speechState.onUtteranceEnded(utteranceId)
                                        }
                                    }
                                }
                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    mainHandler.post {
                                        if (!disposed.get() && currentUtteranceRef.compareAndSet(utteranceId, null)) {
                                            speechState = speechState.onUtteranceEnded(utteranceId)
                                        }
                                    }
                                }
                                @Deprecated("兼容旧版语音引擎")
                                override fun onError(utteranceId: String?) {
                                    mainHandler.post {
                                        if (!disposed.get()) {
                                            if (currentUtteranceRef.compareAndSet(utteranceId, null)) {
                                                speechState = speechState.onUtteranceEnded(utteranceId)
                                            }
                                            showSpeechHint()
                                        }
                                    }
                                }
                            })
                        }
                        available
                    }.getOrDefault(false)
                }
            }
        }.getOrNull()
        if (engine == null) ttsReady = false
        ttsEngine = engine
        onDispose {
            disposed.set(true)
            mainHandler.removeCallbacksAndMessages(null)
            currentUtteranceRef.set(null)
            speechState = StepSpeechToggleState()
            ttsReady = null
            ttsEngine = null
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
        }
    }

    fun startStepSpeech(indexZeroBased: Int, title: String, heat: String, instruction: String, tip: String) {
        val engine = ttsEngine
        if (engine == null || ttsReady != true) {
            stopStepSpeech()
            return showSpeechHint()
        }
        val uid = "step_${indexZeroBased}_${utteranceSeq.incrementAndGet()}"
        currentUtteranceRef.set(uid)
        speechState = speechState.start(indexZeroBased, uid)
        val script = buildString {
            append("第${indexZeroBased + 1}步，").append(title)
            if (heat.isNotBlank()) append("，火候").append(heat)
            append("。").append(instruction)
            if (tip.isNotBlank()) append("。火候贴士：").append(tip)
        }
        val result = runCatching {
            engine.speak(script, TextToSpeech.QUEUE_FLUSH, null, uid)
        }.getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.ERROR) {
            currentUtteranceRef.set(null)
            speechState = speechState.stop()
            showSpeechHint()
        }
    }

    fun toggleStepSpeech(indexZeroBased: Int, title: String, heat: String, instruction: String, tip: String) {
        if (speechState.isStepSpeaking(indexZeroBased)) {
            stopStepSpeech()
        } else {
            startStepSpeech(indexZeroBased, title, heat, instruction, tip)
        }
    }

    // 开启「自动连读」时，切换焦点步骤自动语音播报；未开启连读时，切步立即终止上一步未读完的手动朗读防串音
    LaunchedEffect(activeStepId, autoSpeak, ttsReady) {
        if (autoSpeak && ttsReady == true) {
            val idx = recipe.steps.indexOfFirst { it.id == activeStepId }
            if (idx >= 0) {
                val s = recipe.steps[idx]
                startStepSpeech(idx, s.title, RecipeNormalizer.resolveStepHeat(s), s.instruction, s.tip)
            }
        } else if (!autoSpeak) {
            stopStepSpeech()
        }
    }

    BackHandler {
        vm.closeRecipeDetail()
    }

    val activeIndex = recipe.steps.indexOfFirst { it.id == activeStepId }.let { if (it < 0) 0 else it }
    val cookHeatFlow = remember(recipe) { RecipeNormalizer.summarizeHeatFlow(recipe) }
    val stepProgress = ((activeIndex + 1).toFloat() / recipe.steps.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 沉浸式顶部跟做进度条栏 + 常亮护航 + 语音开关 + 收藏星标
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 8.dp),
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
                            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = t.textPrimary
                        )
                        if (!compact) Row(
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
                                if (next && ttsReady != true) return@clickable showSpeechHint()
                                vm.setAutoSpeakSteps(next)
                                if (!next) stopStepSpeech()
                            }
                            .padding(horizontal = 9.dp, vertical = if (compact) 11.dp else 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (autoSpeak) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (autoSpeak) "关闭自动连读" else "开启自动连读",
                            tint = if (autoSpeak) t.accentPrimary else t.textSecondary,
                            modifier = Modifier.size(if (compact) 20.dp else 15.dp)
                        )
                        if (!compact) Text(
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (compact) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.WbSunny, "屏幕常亮", Modifier.size(16.dp), tint = t.emerald)
                            Text("第 ${activeIndex + 1}/${recipe.steps.size} 步",
                                style = MaterialTheme.typography.labelMedium, color = t.emerald)
                        }
                    } else if (cookHeatFlow.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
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
                                color = t.accentPrimary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    // 灶台视图切换：专注步（大字防误触） / 全览（列表）
                    val modeShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .clip(modeShape)
                            .background(t.subtleSurface, modeShape)
                            .border(1.dp, t.borderHairline, modeShape)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf(true to "专注步", false to "全览").forEach { (isFocus, label) ->
                            val active = focusMode == isFocus
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) t.cardSurface else Color.Transparent)
                                    .clickable(role = Role.Tab) { focusMode = isFocus }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) t.accentPrimary else t.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 留在滚动内容之外，即使看其他步骤、通知权限被拒，也能看到正在走的计时。
            val otherSteps = remember(recipe.title, recipe.steps, activeIndex, timers.keys, focusMode) {
                recipe.steps.mapIndexedNotNull { index, step ->
                    val key = SavedTimer.keyFor(recipe, step.id)
                    if (key in timers && (index != activeIndex || !focusMode)) index to key else null
                }
            }
            if (otherSteps.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    otherSteps.forEach { (index, key) ->
                        val state = timers[key] ?: return@forEach
                        val left = state.remainingSeconds
                        val label = when {
                            state.finished -> "时间到"
                            state.running -> "%02d:%02d".format(left / 60, left % 60)
                            else -> "暂停 %02d:%02d".format(left / 60, left % 60)
                        }
                        Row(Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (state.finished) t.amberSoftBg else t.accentSoftBg)
                            .clickable(role = Role.Button) {
                                focusMode = true
                                vm.selectStep(recipe.steps[index].id)
                            }.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val tint = if (state.finished) t.amber else t.accentPrimary
                            Icon(Icons.Default.Timer, null, Modifier.size(16.dp), tint = tint)
                            Text("第 ${index + 1} 步 · $label", color = tint, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            val uri = androidx.compose.ui.platform.LocalUriHandler.current
            val url = remember(recipe.ragSource) { vm.sourceUrl(recipe) }
            val portions = remember(recipe) { RecipePortions.forRecipe(recipe) }
            val (seasonings, mains) = remember(recipe) {
                (recipe.matchedIngredients + recipe.missingIngredients).partition(recipe::isSeasoning)
            }

            if (focusMode && recipe.steps.isNotEmpty()) {
                val step = recipe.steps[activeIndex]
                val timerKey = remember(recipe.title, recipe.steps, step.id) {
                    SavedTimer.keyFor(recipe, step.id)
                }
                val savedTimer = timers[timerKey]
                val timerSeconds = savedTimer?.totalSeconds ?: step.timerSeconds
                val timerState = savedTimer ?: timerSeconds?.let { StepTimerState(it, it) }
                val stepHeat = remember(step) { RecipeNormalizer.resolveStepHeat(step) }

                val focusScroll = key(detailSessionId, step.id) { rememberScrollState() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(focusScroll)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 折叠配料单胶囊（点开看克重，平时不占灶台视野）
                    BentoCard(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { ingredientsExpanded = !ingredientsExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val missingTag = if (recipe.missingIngredients.isNotEmpty() && basket.any { it.id !in omitted }) {
                                " · 缺 ${recipe.missingIngredients.size} 样"
                            } else ""
                            Text(
                                text = "配料单（主料 ${mains.size}$missingTag）",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = t.textPrimary
                            )
                            Icon(
                                imageVector = if (ingredientsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (ingredientsExpanded) "收起配料单" else "展开配料单",
                                tint = t.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (ingredientsExpanded) {
                            if (compact && cookHeatFlow.isNotEmpty()) {
                                Text("${cookHeatFlow.joinToString(" → ")} · ${recipe.cookMinutes} 分钟",
                                    style = MaterialTheme.typography.labelMedium, color = t.accentPrimary)
                            }
                            if (mains.isNotEmpty()) {
                                Text(
                                    mains.joinToString(" · ", transform = portions::ingredient),
                                    color = t.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (seasonings.isNotEmpty()) {
                                Text(
                                    "常备调味：" + seasonings.joinToString(" · ", transform = portions::ingredient),
                                    color = t.textMuted,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (recipe.missingIngredients.isNotEmpty() && basket.any { it.id !in omitted }) {
                                Text(
                                    "还缺 " + recipe.missingIngredients.joinToString("、"),
                                    color = t.amber,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (recipe.ragSource.isNotBlank()) {
                                Text(
                                    recipe.ragSource + if (url == null) "" else "  ↗",
                                    color = t.accentPrimary,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable(enabled = url != null, role = Role.Button) {
                                        if (url != null) runCatching { uri.openUri(url) }
                                    }.padding(vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // 超大灶台单步卡：高对比大字 + 大朗读 + 大计时器
                    BentoCard(
                        containerColor = t.cardElevated,
                        borderColor = t.accentPrimary.copy(alpha = 0.55f),
                        borderWidth = 1.5.dp,
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                                if (!compact) Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(t.accentSoftBg)
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "第 ${activeIndex + 1} / ${recipe.steps.size} 步",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = t.accentPrimary
                                    )
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = t.textPrimary
                                )
                            }

                            val isStepSpeaking = speechState.isStepSpeaking(activeIndex)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (isStepSpeaking) t.accentSoftBg else t.subtleSurface)
                                    .border(
                                        1.dp,
                                        if (isStepSpeaking) t.accentPrimary else t.borderStrong,
                                        RoundedCornerShape(11.dp)
                                    )
                                    .clickable(role = Role.Button) {
                                        toggleStepSpeech(activeIndex, step.title, stepHeat, step.instruction, step.tip)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isStepSpeaking) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = if (isStepSpeaking) "停止朗读" else "朗读本步",
                                        tint = t.accentPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    if (!compact) Text(
                                        text = if (isStepSpeaking) "停止" else "朗读",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isStepSpeaking) t.accentPrimary else t.textPrimary
                                    )
                                }
                            }
                        }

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
                                        style = MaterialTheme.typography.labelMedium,
                                        color = t.textMuted
                                    )
                                }
                            }
                        }

                        Text(
                            text = step.instruction,
                            fontSize = 22.sp,
                            lineHeight = 33.sp,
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
                                    .padding(13.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = t.amber,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "贴士：${step.tip}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = t.textPrimary
                                )
                            }
                        }

                        if (timerState == null || timerSeconds == null) {
                            ManualStepTimer(
                                stepTitle = step.title,
                                multipleTimes = remember(step) { StepDuration.read(step) == StepDuration.Manual },
                                onStart = { seconds ->
                                    ensureTimerNotificationPermission()
                                    vm.toggleStepTimer(recipe, step.id, seconds)
                                }
                            )
                        } else {
                            StepTimerPod(
                                timerState = timerState,
                                savedTimer = savedTimer,
                                timerMessage = timerMessage,
                                reminder = reminders[timerKey],
                                onToggle = {
                                    if (!timerState.running) ensureTimerNotificationPermission()
                                    vm.toggleStepTimer(recipe, step.id, timerSeconds)
                                },
                                onReset = { vm.resetStepTimer(recipe, step.id) },
                                onAdjust = { delta ->
                                    if (timerState.running) ensureTimerNotificationPermission()
                                    vm.adjustStepTimer(recipe, step.id, timerSeconds, delta)
                                }
                            )
                        }
                    }
                }
            } else {
                // 第 0 项是配料卡。切换到全览或翻步后，让当前步骤出现在可见区域。
                val overview = rememberLazyListState()
                LaunchedEffect(detailSessionId, activeIndex) {
                    val first = activeIndex == 0 && recipe.steps.firstOrNull()?.let {
                        SavedTimer.keyFor(recipe, it.id) !in timers
                    } != false
                    overview.scrollToItem(if (first) 0 else activeIndex + 1)
                }
                LazyColumn(
                    state = overview,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "ingredients") {
                        BentoCard(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(portions.heading, color = t.textPrimary, style = MaterialTheme.typography.titleSmall)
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
                                            text = if (compact) "${idx + 1}" else "STEP ${idx + 1}",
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
                                    val resolvedHeat = remember(step) { RecipeNormalizer.resolveStepHeat(step) }
                                    val isStepSpeaking = speechState.isStepSpeaking(idx)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (isStepSpeaking) t.accentSoftBg else t.subtleSurface)
                                            .border(
                                                1.dp,
                                                if (isStepSpeaking) t.accentPrimary else t.borderHairline,
                                                RoundedCornerShape(9.dp)
                                            )
                                            .clickable(role = Role.Button) {
                                                if (isStepSpeaking) {
                                                    stopStepSpeech()
                                                } else {
                                                    val switchingStep = step.id != activeStepId
                                                    vm.selectStep(step.id)
                                                    // 开启连读且切换焦点步骤时由 LaunchedEffect 启动播报，避免重复触发。
                                                    if (!autoSpeak || !switchingStep || ttsReady != true) {
                                                        startStepSpeech(idx, step.title, resolvedHeat, step.instruction, step.tip)
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isStepSpeaking) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = if (isStepSpeaking) "停止朗读" else "朗读本步",
                                                tint = t.accentPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            if (!compact) Text(
                                                text = if (isStepSpeaking) "停止" else "朗读",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isStepSpeaking) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isStepSpeaking) t.accentPrimary else t.textSecondary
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
                                    onStart = { seconds ->
                                        ensureTimerNotificationPermission()
                                        vm.toggleStepTimer(recipe, step.id, seconds)
                                    }
                                )
                            } else {
                                StepTimerPod(
                                    timerState = timerState,
                                    savedTimer = savedTimer,
                                    timerMessage = timerMessage,
                                    reminder = reminders[timerKey],
                                    onToggle = {
                                        if (!timerState.running) ensureTimerNotificationPermission()
                                        vm.toggleStepTimer(recipe, step.id, timerSeconds)
                                    },
                                    onReset = { vm.resetStepTimer(recipe, step.id) },
                                    onAdjust = { delta ->
                                        if (timerState.running) ensureTimerNotificationPermission()
                                        vm.adjustStepTimer(recipe, step.id, timerSeconds, delta)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 底部常驻 56dp 超大防误触操作条：上一步 / 问主厨 / 下一步(或出锅完成)
            if (recipe.steps.isNotEmpty()) {
                val isFirst = activeIndex <= 0
                val isLast = activeIndex >= recipe.steps.lastIndex
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(t.canvas)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = t.borderHairline, thickness = 0.75.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val navBtnShape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .weight(if (compact) 1f else 0.85f)
                                .height(54.dp)
                                .clip(navBtnShape)
                                .background(if (isFirst) t.subtleSurface.copy(alpha = 0.45f) else t.subtleSurface, navBtnShape)
                                .border(1.dp, t.borderHairline, navBtnShape)
                                .clickable(enabled = !isFirst, role = Role.Button) {
                                    vm.selectStep(recipe.steps[activeIndex - 1].id)
                                },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "上一步",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isFirst) t.textMuted else t.textPrimary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(if (compact) 1f else 0.95f)
                                .height(54.dp)
                                .clip(navBtnShape)
                                .background(t.accentSoftBg, navBtnShape)
                                .border(1.dp, t.accentPrimary.copy(alpha = 0.35f), navBtnShape)
                                .clickable(role = Role.Button) { vm.askAboutCurrentStep() },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!compact) {
                                Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp), tint = t.accentPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "问主厨",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = t.accentPrimary
                            )
                        }

                        GradientPrimaryButton(
                            text = if (isLast) "出锅完成" else "下一步",
                            icon = if (isLast) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                            onClick = {
                                if (isLast) {
                                    stopStepSpeech()
                                    showFinishDialog = true
                                } else {
                                    vm.selectStep(recipe.steps[activeIndex + 1].id)
                                }
                            },
                            modifier = Modifier.weight(1.35f),
                            height = 54.dp,
                            cornerRadius = 14.dp
                        )
                    }
                }
            }
        }
    }

    if (showFinishDialog) {
        val usedBasketItems = remember(recipe, basket, omitted) {
            CookedInventoryMutations.findUsedBasketIngredients(recipe, basket.filterNot { it.id in omitted })
        }
        FinishCookingInventoryDialog(
            recipeTitle = recipe.title,
            usedItems = usedBasketItems,
            onDismiss = { showFinishDialog = false },
            onFinish = { consumeIds ->
                vm.finishCooking(recipe, consumeIds)
                showFinishDialog = false
                vm.closeRecipeDetail()
            },
            onOpenShowcase = { consumeIds ->
                // 先保留选择，保存作品失败或取消拍照时不改库存。
                showcaseSelection = consumeIds.toList()
                showFinishDialog = false
            }
        )
    }

    showcaseSelection?.let { selected ->
        var error by remember { mutableStateOf("") }
        val busy by vm.galleryBusy.collectAsStateWithLifecycle()
        val gallery by vm.cookedDishes.collectAsStateWithLifecycle()
        val full = gallery.size >= com.lingchu.aichef.data.CookedDishMutations.MAX_RECORDS
        DishShowcaseDialog(
            recipeTitle = recipe.title,
            busy = busy,
            full = full,
            error = if (full) com.lingchu.aichef.data.CookedDishMutations.FULL_MESSAGE else error,
            onDismiss = { if (!busy) showcaseSelection = null },
            onConfirm = { photoUri, rating, note ->
                val capturedSessionId = detailSessionId
                error = ""
                vm.saveCookedDish(
                    recipe = recipe, photoUri = photoUri, rating = rating, note = note,
                    onFailure = { error = it },
                    onComplete = {
                        if (vm.activeDetailSessionId.value == capturedSessionId) {
                            vm.finishCooking(recipe, selected.toSet())
                        }
                        showcaseSelection = null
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepTimerPod(
    timerState: StepTimerState,
    savedTimer: StepTimerState?,
    timerMessage: String,
    reminder: TimerReminder?,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onAdjust: (Int) -> Unit
) {
    val t = LingChuDesign.tokens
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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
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
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (timerState.finished) t.emerald else t.textPrimary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val playShape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(playShape)
                        .background(t.primaryGradient, playShape)
                        .clickable(role = Role.Button, onClick = onToggle)
                        .padding(horizontal = 16.dp),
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
                        .size(44.dp)
                        .clip(playShape)
                        .background(t.cardSurface, playShape)
                        .border(1.dp, t.borderStrong, playShape)
                        .clickable(role = Role.Button, onClick = onReset),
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

        if (timerMessage.isNotBlank()) {
            Text(timerMessage, style = MaterialTheme.typography.labelSmall, color = t.textSecondary)
        }
        if (timerState.running && reminder != null) {
            val context = LocalContext.current
            val hint = when (reminder) {
                TimerReminder.NOTIFICATIONS_OFF -> "通知未开启，请留在应用内计时。"
                TimerReminder.IN_APP -> "后台提醒暂不可用，请留在应用内计时。"
                TimerReminder.APPROXIMATE -> "锁屏或切到后台时，提醒可能延迟。"
                TimerReminder.EXACT -> "已开启后台计时提醒。"
                TimerReminder.FINISH_ONLY -> "倒数通知已关闭，仅保留结束提醒。"
            }
            Text(hint, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
            if (reminder == TimerReminder.APPROXIMATE || reminder == TimerReminder.NOTIFICATIONS_OFF) {
                var unavailable by remember(reminder) { mutableStateOf(false) }
                if (unavailable) {
                    Text("请在系统设置中查看灵厨的提醒权限。", style = MaterialTheme.typography.bodySmall)
                } else {
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        onClick = {
                            runCatching { context.startActivity(CookingTimerNotifier.settingsIntent(context, reminder)) }
                                .onFailure { unavailable = true }
                        }
                    ) {
                        Text(if (reminder == TimerReminder.APPROXIMATE) "允许准时提醒" else "开启通知")
                    }
                }
            }
        }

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
                        .clickable(role = Role.Button) { onAdjust(delta) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishCookingInventoryDialog(
    recipeTitle: String,
    usedItems: List<EditableIngredient>,
    onDismiss: () -> Unit,
    onFinish: (Set<String>) -> Unit,
    onOpenShowcase: (Set<String>) -> Unit
) {
    val t = LingChuDesign.tokens
    var selectedIds by rememberSaveable(usedItems) {
        mutableStateOf(usedItems.map { it.id })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = t.cardSurface,
        titleContentColor = t.textPrimary,
        textContentColor = t.textPrimary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("出锅啦！", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = recipeTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = t.accentPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (usedItems.isNotEmpty()) {
                    Text(
                        text = "顺手清理用完的食材？（没用完的点一下取消）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = t.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        usedItems.forEach { item ->
                            val picked = item.id in selectedIds
                            InteractiveTagPill(
                                text = item.name,
                                selected = picked,
                                tone = TagTone.EMERALD,
                                onClick = {
                                    selectedIds = if (picked) selectedIds - item.id else selectedIds + item.id
                                }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "这道菜已全部完成，可以结束跟做或顺手拍照留存。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = t.textSecondary
                    )
                }

                TextButton(
                    onClick = { onOpenShowcase(selectedIds.toSet()) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = t.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("顺手拍照存进作品展柜", color = t.accentPrimary, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onFinish(selectedIds.toSet()) }) {
                Text(
                    text = if (selectedIds.isNotEmpty()) "移出已用 (${selectedIds.size}) 并完成" else "完成跟做",
                    color = t.accentPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { if (usedItems.isEmpty()) onDismiss() else onFinish(emptySet()) }) {
                Text(
                    text = if (usedItems.isNotEmpty()) "全部保留" else "取消",
                    color = t.textSecondary
                )
            }
        }
    )
}

internal data class StepSpeechToggleState(
    val speakingStepIndex: Int? = null,
    val utteranceId: String? = null
) {
    fun isStepSpeaking(stepIndex: Int): Boolean = speakingStepIndex == stepIndex && utteranceId != null

    fun start(stepIndex: Int, nextUtteranceId: String): StepSpeechToggleState =
        StepSpeechToggleState(speakingStepIndex = stepIndex, utteranceId = nextUtteranceId)

    fun stop(): StepSpeechToggleState = StepSpeechToggleState()

    fun onUtteranceEnded(callbackUtteranceId: String?): StepSpeechToggleState =
        if (callbackUtteranceId != null && callbackUtteranceId == utteranceId) stop() else this
}
