package com.lingchu.aichef.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lingchu.aichef.data.ChatMessage
import com.lingchu.aichef.data.ChefAskRequest
import com.lingchu.aichef.data.ChefChatSession
import com.lingchu.aichef.data.ChefGateway
import com.lingchu.aichef.data.ChefSessionMutations
import com.lingchu.aichef.data.ConnectionConfig
import com.lingchu.aichef.data.ConnectionMode
import com.lingchu.aichef.data.CookedDishMutations
import com.lingchu.aichef.data.CookedDishRecord
import com.lingchu.aichef.data.CookingTimerNotifier
import com.lingchu.aichef.data.CookingProgress
import com.lingchu.aichef.data.CustomNoteResolver
import com.lingchu.aichef.data.TimerReminder
import com.lingchu.aichef.data.DishArchive
import com.lingchu.aichef.data.DirectReasoningEffort
import com.lingchu.aichef.data.DirectResponsesGateway
import com.lingchu.aichef.data.ChatPolicy
import com.lingchu.aichef.data.guardAnswers
import com.lingchu.aichef.data.ImageCompressor
import com.lingchu.aichef.data.IngredientInput
import com.lingchu.aichef.data.LikedDishEntry
import com.lingchu.aichef.data.LikedDishMutations
import com.lingchu.aichef.data.LocalBackendGateway
import com.lingchu.aichef.data.MealRules
import com.lingchu.aichef.data.PantryChange
import com.lingchu.aichef.data.PantryProjection
import com.lingchu.aichef.data.PantrySnapshot
import com.lingchu.aichef.data.ShoppingAmount
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.primaryCount
import com.lingchu.aichef.data.MealComboMutations
import com.lingchu.aichef.data.PersistedIngredient
import com.lingchu.aichef.data.PantryCatalog
import com.lingchu.aichef.data.PreferencesRepository
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.ProfileMutations
import com.lingchu.aichef.data.PurchasedTransfer
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.data.RecipeRagEngine
import com.lingchu.aichef.data.SavedTimer
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.SharedIngredients
import com.lingchu.aichef.data.ShoppingItem
import com.lingchu.aichef.data.ShoppingListMutations
import com.lingchu.aichef.data.StreamEvent
import com.lingchu.aichef.data.TastePreferenceSummary
import com.lingchu.aichef.data.TasteProfileAnalyzer
import com.lingchu.aichef.data.UserProfile
import com.lingchu.aichef.ui.theme.AppThemeMode
import com.lingchu.aichef.ui.widget.ShoppingWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.lingchu.aichef.data.RecommendationLimits
import java.io.File
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil

/** 出锅后 1 秒清库存：识别本次菜谱实际消耗且仍在食材篮中的主料（跳过常备调料） */
object CookedInventoryMutations {
    fun findUsedBasketIngredients(
        recipe: Recipe,
        basket: List<EditableIngredient>
    ): List<EditableIngredient> {
        if (basket.isEmpty()) return emptyList()
        // 跟做页已按「今晚用」重新匹配。缺料中可能有刻意留给下一餐的食材。
        val usedKeys = recipe.matchedIngredients
            .filterNot { SafetyFilter.isDefaultPantryStaple(it, recipe.title) }
            .map { ShoppingAmount.parse(it).key }
            .filter { it.isNotBlank() }
            .toSet()
        if (usedKeys.isEmpty()) return emptyList()
        return basket.filter { item ->
            val key = PantryCatalog.identity(item.name)
            key in usedKeys && !SafetyFilter.isDefaultPantryStaple(item.name, recipe.title)
        }
    }
}

data class EditableIngredient(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val amount: String = "",
    val category: String = "其他",
    val needsReview: Boolean = false
) {
    // Preserve old notes on disk for the same item, without treating them as current stock.
    fun renamed(clean: String): EditableIngredient {
        val same = PantryCatalog.identity(name) == PantryCatalog.identity(clean)
        return copy(name = clean, amount = if (same) amount else "",
            category = if (same) category else "手动", needsReview = false)
    }

    fun forRecommendation() = IngredientInput(name = name)
}

data class StepTimerState(
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val remainingMillis: Long = remainingSeconds.coerceAtLeast(0) * 1000L,
    val running: Boolean = false,
    val finished: Boolean = false
)

object StepTimerLogic {
    /** Blank fields mean zero. Match the same limits as saved and model-provided timers. */
    fun customSeconds(minutes: String, seconds: String): Int? {
        if (minutes.length > 3 || seconds.length > 2 ||
            minutes.any { it !in '0'..'9' } || seconds.any { it !in '0'..'9' }) return null
        val m = minutes.toIntOrNull() ?: 0
        val s = seconds.toIntOrNull() ?: 0
        if (s >= 60) return null
        return (m * 60 + s).takeIf { it in 1..14400 }
    }

    private const val MIN_ADJUST_MILLIS = 5_000L
    private const val MAX_ADJUST_MILLIS = 14_400_000L

    fun displaySeconds(remainingMillis: Long): Int =
        if (remainingMillis <= 0L) 0 else ceil(remainingMillis / 1000.0).toInt().coerceAtLeast(1)

    fun startMillis(existing: StepTimerState, totalSeconds: Int): Long =
        if (existing.remainingMillis <= 0L || existing.finished) {
            totalSeconds.coerceAtLeast(1) * 1000L
        } else {
            existing.remainingMillis
        }

    fun pauseState(current: StepTimerState, deadlineMs: Long?, nowMs: Long): StepTimerState {
        val leftMs = if (deadlineMs != null) {
            (deadlineMs - nowMs).coerceAtLeast(0L)
        } else {
            current.remainingMillis.coerceAtLeast(0L)
        }
        return if (leftMs <= 0L) {
            StepTimerState(
                totalSeconds = current.totalSeconds,
                remainingSeconds = 0,
                remainingMillis = 0L,
                running = false,
                finished = true
            )
        } else {
            StepTimerState(
                totalSeconds = current.totalSeconds,
                remainingSeconds = displaySeconds(leftMs),
                remainingMillis = leftMs,
                running = false,
                finished = false
            )
        }
    }

    fun adjustState(
        current: StepTimerState,
        deadlineMs: Long?,
        nowMs: Long,
        deltaSeconds: Int
    ): StepTimerState {
        val baseMs = if (current.running && deadlineMs != null) {
            (deadlineMs - nowMs).coerceAtLeast(0L)
        } else {
            current.remainingMillis.coerceAtLeast(0L)
        }
        val nextMs = (baseMs + deltaSeconds * 1000L).coerceIn(MIN_ADJUST_MILLIS, MAX_ADJUST_MILLIS)
        val nextSec = displaySeconds(nextMs)
        return StepTimerState(
            totalSeconds = maxOf(current.totalSeconds, nextSec),
            remainingSeconds = nextSec,
            remainingMillis = nextMs,
            running = false,
            finished = false
        )
    }
}

data class ConnectionConfigDraft(
    val initialized: Boolean = false,
    val dirty: Boolean = false,
    val mode: ConnectionMode = ConnectionMode.LOCAL_BACKEND,
    val backendUrl: String = "http://127.0.0.1:18790",
    val lanToken: String = "",
    val directBaseUrl: String = "https://api.openai.com/v1",
    val directApiKey: String = "",
    val directModel: String = "gpt-6.2-sol",
    val directReasoningEffort: DirectReasoningEffort = DirectReasoningEffort.LOW
) {
    /** Never attach the previous service's credentials to an edited endpoint. */
    fun edit(changed: ConnectionConfigDraft): ConnectionConfigDraft = changed.copy(
        initialized = true, dirty = true,
        directApiKey = if (changed.directBaseUrl.trim() != directBaseUrl.trim()) "" else changed.directApiKey,
        lanToken = if (changed.backendUrl.trim() != backendUrl.trim()) "" else changed.lanToken
    )

    fun toConnectionConfig(): ConnectionConfig = ConnectionConfig(
        mode = mode,
        backendUrl = backendUrl,
        lanToken = lanToken,
        directBaseUrl = directBaseUrl,
        directApiKey = directApiKey,
        directModel = directModel,
        directReasoningEffort = directReasoningEffort
    )

    override fun toString(): String =
        "ConnectionConfigDraft(initialized=$initialized, dirty=$dirty, mode=$mode, " +
            "lanTokenPresent=${lanToken.isNotBlank()}, " +
            "directApiKeyPresent=${directApiKey.isNotBlank()}, directModel='$directModel', " +
            "directReasoningEffort=$directReasoningEffort)"

    companion object {
        fun fromConfig(cfg: ConnectionConfig): ConnectionConfigDraft = ConnectionConfigDraft(
            initialized = true,
            dirty = false,
            mode = cfg.mode,
            backendUrl = cfg.backendUrl,
            lanToken = cfg.lanToken,
            directBaseUrl = cfg.directBaseUrl,
            directApiKey = cfg.directApiKey,
            directModel = cfg.directModel,
            directReasoningEffort = cfg.directReasoningEffort
        )
    }
}

enum class MealRoute(val label: String) {
    RECOMMENDED("推荐菜品"), AI("AI 定制")
}

enum class AppTab(val label: String) {
    SCAN("食材"),
    RECIPES("做菜"),
    SHOPPING("买菜"),
    SETTINGS("我的")
}

data class HealthBadgeState(
    val checking: Boolean = false,
    val connected: Boolean? = null,
    val storageError: Boolean = false,
    val modelVerified: Boolean = false,
    val message: String = "本地菜谱可用，按需测试 AI 连接。"
) {
    fun labelFor(draft: ConnectionConfigDraft): String = when {
        storageError -> "读取失败"
        !draft.initialized -> "读取中"
        checking -> "检测中"
        draft.dirty -> "未保存"
        modelVerified -> "已就绪"
        connected == true -> "已连接"
        connected == false -> "未连接"
        draft.mode == ConnectionMode.DIRECT_API && draft.directApiKey.isBlank() -> "未配置"
        else -> "待验证"
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesRepository(application)
    private val ragEngine: RecipeRagEngine by lazy { RecipeRagEngine.getInstance(application) }

    private val _ragRecipeCount = MutableStateFlow(0)
    val ragRecipeCount = _ragRecipeCount.asStateFlow()
    private val _homeRecipeCount = MutableStateFlow(0)
    val homeRecipeCount = _homeRecipeCount.asStateFlow()

    val profileState: StateFlow<ProfileLoadState> = prefs.profileState.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ProfileLoadState.Loading
    )

    val connectionConfig = prefs.connectionConfig

    val themeMode: StateFlow<AppThemeMode> = prefs.themeMode.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppThemeMode.LIGHT
    )

    private val savedFavorites: StateFlow<List<Recipe>> = prefs.favoriteRecipes.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    val shoppingList: StateFlow<List<ShoppingItem>> = prefs.shoppingList.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    val cookedDishes: StateFlow<List<CookedDishRecord>> = prefs.cookedDishes.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    val chefSessions: StateFlow<List<ChefChatSession>> = prefs.chefSessions.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    val autoSpeakSteps: StateFlow<Boolean> = prefs.autoSpeakSteps.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        false
    )

    val manualLikedDishes: StateFlow<List<LikedDishEntry>> = prefs.manualLikedDishes.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList()
    )

    val useTasteWeight: StateFlow<Boolean> = prefs.useTasteWeight.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        true
    )

    val tastePreferenceSummary: StateFlow<TastePreferenceSummary> = combine(
        savedFavorites,
        manualLikedDishes
    ) { favs, manual ->
        TasteProfileAnalyzer.summarize(favs, manual)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        TastePreferenceSummary()
    )

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            prefs.saveThemeMode(mode)
        }
    }

    fun setAutoSpeakSteps(enabled: Boolean) {
        viewModelScope.launch {
            prefs.saveAutoSpeakSteps(enabled)
        }
    }

    fun setUseTasteWeight(enabled: Boolean) {
        viewModelScope.launch {
            prefs.saveUseTasteWeight(enabled)
        }
    }

    fun addManualLikedDish(title: String, flavors: List<String>, methods: List<String>) {
        if (title.isBlank()) return
        viewModelScope.launch {
            prefs.updateManualLikedDishesAtomic { list ->
                LikedDishMutations.addManualLike(list, title, flavors, methods)
            }
        }
    }

    fun removeManualLikedDish(id: String) {
        viewModelScope.launch {
            prefs.updateManualLikedDishesAtomic { list ->
                LikedDishMutations.removeManualLike(list, id)
            }
        }
    }

    private val healthGen = AtomicLong(0)
    private val recognizeGen = AtomicLong(0)
    private val recommendGen = AtomicLong(0)
    private val chatGen = AtomicLong(0)

    private var healthJob: Job? = null
    private var recognizeJob: Job? = null
    private var recommendJob: Job? = null
    private var chatStreamJob: Job? = null

    private val _selectedTab = MutableStateFlow(AppTab.SCAN)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _healthState = MutableStateFlow(HealthBadgeState())
    val healthState: StateFlow<HealthBadgeState> = _healthState.asStateFlow()

    private val _previewBytes = MutableStateFlow<ByteArray?>(null)
    val previewBytes: StateFlow<ByteArray?> = _previewBytes.asStateFlow()

    private val _recognizing = MutableStateFlow(false)
    val recognizing: StateFlow<Boolean> = _recognizing.asStateFlow()

    private val _ingredients = MutableStateFlow<List<EditableIngredient>>(emptyList())
    val ingredients: StateFlow<List<EditableIngredient>> = _ingredients.asStateFlow()

    private val _omitted = MutableStateFlow<Set<String>>(emptySet())
    val omitted = _omitted.asStateFlow()

    private val pantryRestore = CompletableDeferred<Unit>()
    private val pantry = PantryProjection()
    private val pantryWrites = Mutex()

    private fun selectedKeys(
        basket: List<EditableIngredient> = _ingredients.value, omittedIds: Set<String> = _omitted.value
    ): Set<String> = basket.filterNot { it.id in omittedIds }.mapTo(hashSetOf()) {
        SafetyFilter.cleanIngredientKey(it.name)
    }

    val favoriteRecipes: StateFlow<List<Recipe>> = combine(savedFavorites, ingredients, omitted) { saved, basket, skipped ->
        val keys = selectedKeys(basket, skipped)
        RecipeNormalizer.normalizeRecipes(saved).map { MealRules.reconcile(it, keys) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun currentRecommendations(recipes: List<Recipe>, keys: Set<String>): List<Recipe> {
        val matched = recipes.map { MealRules.reconcile(it, keys) }.filter { it.primaryCount > 0 }
        return if (resultRoute.value == MealRoute.AI) {
            MealRules.selectRoles(matched, _resultMode.value, limit = recipes.size)
        } else MealRules.arrange(matched, _resultMode.value, limit = recipes.size, localHour = LocalTime.now().hour)
    }

    private fun refreshInventory() {
        val keys = selectedKeys()
        fun refresh(recipe: Recipe) = MealRules.reconcile(recipe, keys)
        _recipes.update { currentRecommendations(it, keys) }
        _selectedComboRecipes.update { it.map(::refresh) }
        _activeRecipe.update { it?.let(::refresh) }
        _activeChatRecipe.update { it?.let(::refresh) }
    }

    fun toggleMealIngredient(id: String) {
        _omitted.update { if (id in it) it - id else it + id }
        persistPantrySnapshot()
    }

    fun finishCooking(recipe: Recipe, ids: Set<String>) {
        forgetProgress(recipe)
        val finished = _savedTimers.value.filterValues { it.belongsTo(recipe) }.keys
        if (finished.isNotEmpty()) {
            finished.forEach(::removeTimer)
            persistTimers()
        }

        val selected = ids - _omitted.value
        if (selected.isEmpty()) return
        _ingredients.update { list -> list.filterNot { it.id in selected } }
        persistPantrySnapshot()
    }

    fun selectAllIngredients(select: Boolean) {
        _omitted.value = if (select) emptySet() else _ingredients.value.mapTo(hashSetOf()) { it.id }
        persistPantrySnapshot()
    }

    private val _scanNotice = MutableStateFlow<String?>(null)
    val scanNotice: StateFlow<String?> = _scanNotice.asStateFlow()

    fun dismissScanNotice() {
        if (_recognizing.value) return
        _scanNotice.value = null
        _previewBytes.value = null
    }

    private val _recommending = MutableStateFlow(false)
    val recommending: StateFlow<Boolean> = _recommending.asStateFlow()

    private val _recipes = MutableStateFlow<List<Recipe>>(emptyList())
    private val shownLocalTitles = linkedSetOf<String>()
    private val dismissedRecipeTitles = linkedSetOf<String>()

    private val _mealRoute = MutableStateFlow(MealRoute.RECOMMENDED)
    val mealRoute = _mealRoute.asStateFlow()
    private val resultRoute = MutableStateFlow(MealRoute.RECOMMENDED)
    // Switching to AI opens the controls only. Do not relabel local cards or send an AI request.
    val recipes = combine(_recipes, _mealRoute, resultRoute) { cards, selected, source ->
        if (selected == source) cards else emptyList()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _mealHint = MutableStateFlow("")
    val mealHint = _mealHint.asStateFlow()
    internal data class OfflineGoal(val mode: MealComboMode, val note: String)
    private val _offlineGoal = MutableStateFlow<OfflineGoal?>(null)
    internal val offlineGoal = _offlineGoal.asStateFlow()
    private val _extraTimeMeal = MutableStateFlow<RecipeRagEngine.ExtraTimeMeal?>(null)
    internal val extraTimeMeal = _extraTimeMeal.asStateFlow()

    fun sourceUrl(recipe: Recipe) = ragEngine.sourceUrl(recipe.ragSource)

    internal val dishSearch = DishSearchController(viewModelScope, { ragEngine }, {
        SearchKitchen(
            (profileState.value as? ProfileLoadState.Ready)?.profile?.takeIf { pendingProfileEdits == 0 },
            _ingredients.value.filterNot { it.id in _omitted.value }.map { it.forRecommendation() },
            tastePreferenceSummary.value.takeIf { useTasteWeight.value && !it.isEmpty },
            connectionConfig.value
        )
    }, ::gatewayFor, ::connectionHint)

    private val _resultMode = MutableStateFlow(MealComboMode.SINGLE)
    val resultMode = _resultMode.asStateFlow()

    private val _selectedComboMode = MutableStateFlow(MealComboMode.SINGLE)
    val selectedComboMode: StateFlow<MealComboMode> = _selectedComboMode.asStateFlow()

    private val _selectedComboRecipes = MutableStateFlow<List<Recipe>>(emptyList())
    val selectedComboRecipes: StateFlow<List<Recipe>> = _selectedComboRecipes.asStateFlow()

    private val _recipesStaleNotice = MutableStateFlow<String?>(null)
    val recipesStaleNotice: StateFlow<String?> = _recipesStaleNotice.asStateFlow()

    private val _recipeError = MutableStateFlow<String?>(null)
    val recipeError: StateFlow<String?> = _recipeError.asStateFlow()

    private val _activeRecipe = MutableStateFlow<Recipe?>(null)
    val activeRecipe: StateFlow<Recipe?> = _activeRecipe.asStateFlow()

    private val detailSessionGen = AtomicLong(0)
    private val _activeDetailSessionId = MutableStateFlow(0L)
    val activeDetailSessionId: StateFlow<Long> = _activeDetailSessionId.asStateFlow()

    private val _activeStepId = MutableStateFlow<Int?>(null)
    val activeStepId: StateFlow<Int?> = _activeStepId.asStateFlow()
    private val progressWrites = Mutex()
    internal val cookingProgress = prefs.cookingProgress.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _stepTimers = MutableStateFlow<Map<String, StepTimerState>>(emptyMap())
    val stepTimers: StateFlow<Map<String, StepTimerState>> = _stepTimers.asStateFlow()
    private val boot by lazy {
        runCatching {
            android.provider.Settings.Global.getInt(getApplication<Application>().contentResolver,
                android.provider.Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)
    }
    private val _savedTimers = MutableStateFlow<Map<String, SavedTimer>>(emptyMap())
    val savedTimers = _savedTimers.asStateFlow()
    private val _timerMessage = MutableStateFlow("")
    val timerMessage = _timerMessage.asStateFlow()
    private val _timerReminders = MutableStateFlow<Map<String, TimerReminder>>(emptyMap())
    val timerReminders = _timerReminders.asStateFlow()
    private val timerRestore: Job
    private var inForeground = false
    private var timerStorageReady = false
    private val timerJobs = mutableMapOf<String, Job>()
    private val timerDeadlinesMs = mutableMapOf<String, Long>()
    private var timerAlertJob: Job? = null

    private val _connectionDraft = MutableStateFlow(ConnectionConfigDraft())
    val connectionDraft: StateFlow<ConnectionConfigDraft> = _connectionDraft.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _activeChatSessionId = MutableStateFlow(UUID.randomUUID().toString())
    val activeChatSessionId: StateFlow<String> = _activeChatSessionId.asStateFlow()

    private val _activeChatSessionTitle = MutableStateFlow("新烹饪对话")
    val activeChatSessionTitle: StateFlow<String> = _activeChatSessionTitle.asStateFlow()

    private val _activeChatRecipe = MutableStateFlow<Recipe?>(null)
    val activeChatRecipe: StateFlow<Recipe?> = _activeChatRecipe.asStateFlow()

    private val _showChefSheet = MutableStateFlow(false)
    val showChefSheet: StateFlow<Boolean> = _showChefSheet.asStateFlow()

    private val _profileSection = MutableStateFlow(0) // 0=口味与设置, 1=作品展柜
    val profileSection: StateFlow<Int> = _profileSection.asStateFlow()

    fun setProfileSection(section: Int) {
        _profileSection.value = section.coerceIn(0, 1)
    }

    fun openChefSheet() {
        _showChefSheet.value = true
    }

    fun closeChefSheet() {
        _showChefSheet.value = false
    }

    fun openShowcaseInProfile() {
        _profileSection.value = 1
        _selectedTab.value = AppTab.SETTINGS
    }

    private val _streamingAnswer = MutableStateFlow(false)
    val streamingAnswer: StateFlow<Boolean> = _streamingAnswer.asStateFlow()
    private var activeAssistantMsgId: String? = null

    init {
        timerRestore = viewModelScope.launch { restoreTimers() }
        viewModelScope.launch {
            combine(profileState, ingredients, omitted, connectionConfig, useTasteWeight) { _, _, _, _, _ -> Unit }
                .collect { dishSearch.refresh() }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _homeRecipeCount.value = ragEngine.homeCount
            _ragRecipeCount.value = ragEngine.size
            // 清理可能残留的临时拍摄文件
            getApplication<Application>().cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("scan_") && f.name.endsWith(".jpg")) {
                    runCatching { f.delete() }
                }
            }
        }
        // 即使上一次桌面组合已结束，应用内更改（包括整批入篮与撤销）也要唤醒小组件。
        viewModelScope.launch {
            combine(shoppingList, themeMode) { _, _ -> Unit }.collect { ShoppingWidget.refresh(application) }
        }
        viewModelScope.launch {
            prefs.pantry.catch {
                _scanNotice.value = "食材篮读取失败，已保留原数据。请重新打开应用。"
                pantryRestore.complete(Unit)
            }.collect { stored ->
                reflectPantry(stored)
                pantryRestore.complete(Unit)
            }
        }
        viewModelScope.launch {
            pantryRestore.join()
            val (mode, savedRecipes) = prefs.loadRecentRecipes()
            val current = profileState.first { it !is ProfileLoadState.Loading } as? ProfileLoadState.Ready
            if (current != null && savedRecipes.isNotEmpty() && _recipes.value.isEmpty() && recommendGen.get() == 0L) {
                val isLocal = savedRecipes.all { it.ragSource.startsWith("离线") }
                val restoredMode = mode
                if (isLocal && mode != MealComboMode.SINGLE) {
                    _offlineGoal.value = OfflineGoal(mode, "")
                    _mealHint.value = "本地菜谱 · " + mode.label
                }
                _resultMode.value = restoredMode
                resultRoute.value = if (isLocal) MealRoute.RECOMMENDED else MealRoute.AI
                _mealRoute.value = resultRoute.value
                _selectedComboMode.value = restoredMode
                _recipes.value = currentRecommendations(savedRecipes.filter {
                    SafetyFilter.isRecipeSafeForProfile(it, current.profile) && MealRules.allowed(it, current.profile, restoredMode)
                }, selectedKeys())
            }
        }
        viewModelScope.launch {
            connectionConfig.filterNotNull().collect { loaded ->
                val cur = _connectionDraft.value
                if (!cur.initialized || !cur.dirty) {
                    _connectionDraft.value = ConnectionConfigDraft.fromConfig(loaded)
                }
            }
        }
        reloadConnection()
    }

    fun reloadConnection() {
        viewModelScope.launch {
            _connectionDraft.value = ConnectionConfigDraft()
            try {
                prefs.initializeSecretsAndMigrate()
                DirectResponsesGateway.seedProtocolCache(prefs.loadDirectProtocolCache())
                _healthState.value = HealthBadgeState()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _healthState.value = HealthBadgeState(storageError = true, message =
                    "连接配置暂时无法读取，已暂停保存和联网。可重试读取或先用本地菜谱。")
            }
        }
    }

    private fun reflectPantry(stored: PantrySnapshot?, completed: PantryChange? = null) {
        val snapshot = pantry.accept(stored, completed)
        if (snapshot == pantrySnapshot()) return
        _omitted.value = snapshot.filter { it.omitted }.mapTo(hashSetOf()) { it.id }
        _ingredients.value = snapshot.map { EditableIngredient(it.id, it.name, it.amount, it.category, it.needsReview) }
        onPantryChanged()
    }

    private fun persistPantrySnapshot() {
        val next = pantrySnapshot()
        if (next == pantry.visible) return
        val change = pantry.enqueue(next)
        onPantryChanged()
        viewModelScope.launch {
            pantryWrites.withLock {
                try {
                    reflectPantry(prefs.editPantry(change::applyTo), change)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    reflectPantry(null, change)
                    _scanNotice.value = "食材改动未能保存，请重试。"
                }
            }
        }
    }

    private fun onPantryChanged() {
        if (_recommending.value) {
            recommendGen.incrementAndGet()
            recommendJob?.cancel()
            _recommending.value = false
            _scanNotice.value = "本餐食材已变动，已停止上次推荐。"
        }
        _recipeError.value = null
        dismissedRecipeTitles.clear()
        shownLocalTitles.clear()
        refreshInventory()
        _extraTimeMeal.value = null
        if (selectedKeys().isEmpty()) _offlineGoal.value = null
        _mealHint.value = if (_recipes.value.isNotEmpty()) "已按本餐食材更新，菜谱用量供参考。" else ""
        if (pantryRestore.isCompleted && _selectedTab.value == AppTab.RECIPES &&
            _activeRecipe.value == null && _mealRoute.value == MealRoute.RECOMMENDED &&
            dishSearch.state.value.text.isBlank() && selectedKeys().isNotEmpty()) {
            requestLocalMeals()
        }
    }

    private fun pantrySnapshot(): List<PersistedIngredient> {
        val omittedIds = _omitted.value
        return _ingredients.value.map {
            PersistedIngredient(
                id = it.id,
                name = it.name,
                amount = it.amount,
                category = it.category,
                needsReview = it.needsReview,
                omitted = it.id in omittedIds
            )
        }
    }

    private fun persistRecentRecipesSnapshot() {
        val snapshot = _recipes.value
        val mode = _resultMode.value
        viewModelScope.launch { prefs.saveRecentRecipes(snapshot, mode) }
    }

    internal data class ShareReview(
        val ingredients: SharedIngredients,
        val selected: Set<Int> = ingredients.rows.indices.toSet(),
        val busy: Boolean = false,
        val error: String? = null
    )

    private var shareParsing: Job? = null
    private val _sharedReview = MutableStateFlow<ShareReview?>(null)
    internal val sharedReview = _sharedReview.asStateFlow()

    internal fun reviewSharedIngredients(text: String) {
        shareParsing?.cancel()
        _sharedReview.value = null
        shareParsing = viewModelScope.launch {
            val ingredients = withContext(Dispatchers.Default) { SharedIngredients.parse(text) }
            _sharedReview.value = ShareReview(ingredients)
        }
    }

    internal fun cancelSharedIngredients() {
        if (_sharedReview.value?.busy != true) _sharedReview.value = null
    }

    internal fun toggleSharedIngredient(index: Int) {
        val review = _sharedReview.value ?: return
        if (review.busy || index !in review.ingredients.rows.indices) return
        val picked = review.selected
        _sharedReview.value = review.copy(selected = if (index in picked) picked - index else picked + index,
            error = null)
    }

    internal fun importSharedIngredients(destination: AppTab) {
        val review = _sharedReview.value ?: return
        if (review.busy || review.selected.isEmpty() || destination !in listOf(AppTab.SCAN, AppTab.SHOPPING)) return
        val incoming = review.ingredients.copy(rows = review.ingredients.rows.filterIndexed { i, _ -> i in review.selected })
        val working = review.copy(busy = true)
        _sharedReview.value = working
        viewModelScope.launch {
            try {
                if (destination == AppTab.SCAN) {
                    pantryRestore.join()
                    pantryWrites.withLock {
                        reflectPantry(prefs.editPantry(incoming::addToBasket))
                    }
                } else {
                    var full = false
                    prefs.updateShoppingListAtomic { existing ->
                        incoming.addToShopping(existing) ?: existing.also { full = true }
                    }
                    if (full) {
                        if (_sharedReview.value === working) {
                            _sharedReview.value = review.copy(error = "清单放不下，请少选几样或先清理已买项。")
                        }
                        return@launch
                    }
                }
                if (_sharedReview.value === working) {
                    _sharedReview.value = null
                    openList(destination)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (_sharedReview.value === working) _sharedReview.value = review.copy(error = "暂时无法保存，请重试。")
            }
        }
    }

    internal fun openList(destination: AppTab) {
        closeChefSheet()
        closeRecipeDetail()
        selectTab(destination)
    }

    fun openShoppingSheet() = openList(AppTab.SHOPPING)

    fun toggleFavoriteRecipe(recipe: Recipe) {
        viewModelScope.launch {
            prefs.updateFavoriteRecipesAtomic { list ->
                RecipeFavoritesMutations.toggleFavorite(list, recipe)
            }
        }
    }

    private fun permits(recipe: Recipe): Boolean {
        val current = profileState.value as? ProfileLoadState.Ready
        if (current == null || pendingProfileEdits > 0) {
            _recipeError.value = "请等待口味档案就绪后再试"
            return false
        }
        if (!SafetyFilter.isRecipeSafeForProfile(recipe, current.profile)) {
            _recipeError.value = "「" + recipe.title + "」与当前过敏原或忌口设置冲突"
            return false
        }
        return true
    }

    fun addMissingIngredientsToShoppingList(recipe: Recipe) = addRecipeNeeds(listOf(recipe))

    private fun addRecipeNeeds(recipes: List<Recipe>) {
        if (recipes.isEmpty() || !recipes.all(::permits)) return
        viewModelScope.launch {
            val issue = try {
                pantryRestore.join()
                if (pantryWrites.withLock { prefs.addRecipeNeeds(recipes) }) return@launch
                "买菜清单空间不足，未加入。请先清理已购项。"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "清单未能保存，请重试。"
            }
            android.widget.Toast.makeText(getApplication<Application>(), issue, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    data class PurchaseNotice(val message: String = "", val canUndo: Boolean = false, val busy: Boolean = false)
    private val _purchaseNotice = MutableStateFlow(PurchaseNotice())
    val purchaseNotice = _purchaseNotice.asStateFlow()
    private var lastTransfer: PurchasedTransfer? = null

    fun transferPurchasedToBasket() = commitTransfer(null)

    fun undoTransferPurchased() {
        lastTransfer?.let { commitTransfer(it) }
    }

    private fun commitTransfer(undo: PurchasedTransfer?) {
        val displayed = shoppingList.value
        if (_purchaseNotice.value.busy || (undo == null && displayed.none { it.checked })) return
        _purchaseNotice.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                pantryRestore.join()
                pantryWrites.withLock {
                    val result = prefs.commitPurchase(displayed, undo)
                    if (result == null) {
                        _purchaseNotice.value = PurchaseNotice("清单已满，腾出位置后可再撤销。", canUndo = true)
                        return@withLock
                    }
                    val (transfer, committed) = result
                    reflectPantry(committed)
                    if (transfer.purchased.isEmpty()) return@withLock
                    lastTransfer = if (undo == null) transfer else null
                    _purchaseNotice.value = when {
                        undo != null -> PurchaseNotice()
                        transfer.added.isEmpty() -> PurchaseNotice("已购食材都在篮里，已清理已购项。", true)
                        else -> PurchaseNotice("已入食材篮 ${transfer.added.size} 种并清理已购项", true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _purchaseNotice.value = PurchaseNotice("操作未能保存，请重试。", lastTransfer != null)
            } finally {
                _purchaseNotice.update { it.copy(busy = false) }
            }
        }
    }

    fun addManualShoppingItem(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { list ->
                ShoppingListMutations.mergeItems(list, listOf(clean), null).first
            }
        }
    }

    fun toggleShoppingItem(id: String) {
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { list ->
                ShoppingListMutations.toggleChecked(list, id)
            }
        }
    }

    fun removeShoppingItem(id: String) {
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { list ->
                ShoppingListMutations.removeItem(list, id)
            }
        }
    }

    fun clearAllShoppingItems() {
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { emptyList() }
        }
    }

    fun formatShoppingListForShare(): String =
        ShoppingListMutations.formatForShare(shoppingList.value)

    private val galleryDir get() = File(getApplication<Application>().filesDir, "dish_gallery")
    val galleryUnreadable = prefs.galleryUnreadable.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val _galleryStatus = MutableStateFlow("")
    val galleryStatus = _galleryStatus.asStateFlow()
    private val _galleryBusy = MutableStateFlow(false)
    val galleryBusy = _galleryBusy.asStateFlow()

    fun saveCookedDish(
        recipe: Recipe,
        photoUri: Uri?,
        rating: Int,
        note: String,
        onFailure: (String) -> Unit,
        onComplete: () -> Unit
    ) {
        if (_galleryBusy.value) return
        if (cookedDishes.value.size >= CookedDishMutations.MAX_RECORDS) {
            onFailure(CookedDishMutations.FULL_MESSAGE)
            return
        }
        _galleryBusy.value = true
        _galleryStatus.value = ""
        viewModelScope.launch {
            val recordId = "dish_" + UUID.randomUUID()
            val output = File(galleryDir, recordId + ".jpg")
            var photoReady = photoUri == null
            var full = false
            try {
                if (photoUri != null) {
                    withContext(Dispatchers.IO) {
                        val bytes = ImageCompressor.compressUriToJpeg(getApplication(), photoUri)
                        check(bytes.isNotEmpty())
                        galleryDir.mkdirs()
                        output.writeBytes(bytes)
                    }
                    photoReady = true
                }
                val record = CookedDishRecord(
                    id = recordId,
                    recipeTitle = recipe.title,
                    recipeSnapshot = recipe,
                    photoPath = if (photoUri != null) output.absolutePath else null,
                    rating = rating,
                    note = note,
                    cookedAtMs = System.currentTimeMillis(),
                    chatSessionId = ChefSessionMutations.findSessionForRecipe(chefSessions.value, recipe.title)?.id
                )
                prefs.updateCookedDishesAtomic { list ->
                    full = list.size >= CookedDishMutations.MAX_RECORDS
                    check(!full)
                    CookedDishMutations.addRecord(list, record)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (photoUri != null) withContext(Dispatchers.IO) { runCatching { output.delete() } }
                onFailure(when {
                    full -> CookedDishMutations.FULL_MESSAGE
                    !photoReady -> "照片未能保存。请重选照片，或点「移除照片」后再保存。"
                    else -> "作品未保存。请检查存储空间和展柜记录后重试。"
                })
                return@launch
            } finally {
                _galleryBusy.value = false
            }
            onComplete()
        }
    }

    fun exportCookedDishes(uri: Uri) {
        if (_galleryBusy.value || galleryUnreadable.value) return
        val records = cookedDishes.value
        if (records.isEmpty()) return
        _galleryBusy.value = true
        _galleryStatus.value = "正在导出…"
        viewModelScope.launch {
            try {
                val missing = withContext(Dispatchers.IO) {
                    val output = checkNotNull(getApplication<Application>().contentResolver.openOutputStream(uri, "wt"))
                    output.use { DishArchive.write(records, galleryDir, it) }
                }
                _galleryStatus.value = "已导出 " + records.size + " 件作品" +
                    if (missing > 0) "，其中 " + missing + " 张原图缺失。" else "，原记录已保留。"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _galleryStatus.value = "导出未完成，请检查目标位置和可用空间。原记录已保留。"
            } finally {
                _galleryBusy.value = false
            }
        }
    }

    fun deleteCookedDish(record: CookedDishRecord) {
        if (_galleryBusy.value) return
        _galleryBusy.value = true
        _galleryStatus.value = ""
        viewModelScope.launch {
            try {
                var removable: String? = null
                prefs.updateCookedDishesAtomic { list ->
                    val remaining = CookedDishMutations.removeRecord(list, record.id)
                    val stored = list.find { it.id == record.id }
                    removable = stored?.photoPath?.takeIf { path -> remaining.none { it.photoPath == path } }
                    remaining
                }
                removable?.let { path ->
                    withContext(Dispatchers.IO) { DishArchive.photo(galleryDir, path)?.delete() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _galleryStatus.value = "删除未完成，请检查展柜后重试。"
            } finally {
                _galleryBusy.value = false
            }
        }
    }

    private suspend fun gatewayFor(cfg: ConnectionConfig): ChefGateway =
        if (cfg.mode == ConnectionMode.DIRECT_API) {
            DirectResponsesGateway(
                configSnapshot = cfg,
                ragEngine = withContext(Dispatchers.IO) { ragEngine },
                onProtocolResolved = { key, proto ->
                    viewModelScope.launch {
                        prefs.saveDirectProtocol(key, proto.name)
                    }
                }
            )
        } else {
            LocalBackendGateway(cfg)
        }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    /** 仅底栏的用户点击触发查菜。通知、展柜和继续跟做直接打开指定步骤。 */
    fun selectNavigationTab(tab: AppTab) {
        val from = _selectedTab.value
        selectTab(tab)
        if (tab != AppTab.RECIPES || from == tab || _activeRecipe.value != null || _recommending.value) return
        if (from != AppTab.SCAN && dishSearch.state.value.text.isNotBlank()) return
        if (from != AppTab.SCAN && _mealRoute.value == MealRoute.AI && _recipesStaleNotice.value == null) return
        requestLocalMeals()
    }

    private var localEntry: Job? = null

    private fun requestLocalMeals() {
        localEntry?.cancel()
        val generation = recommendGen.get()
        localEntry = viewModelScope.launch {
            pantryRestore.join()
            profileState.first { it !is ProfileLoadState.Loading }
            if (_selectedTab.value != AppTab.RECIPES || generation != recommendGen.get() ||
                _activeRecipe.value != null || pendingProfileEdits > 0) return@launch
            // 空篮仍允许搜菜、查收藏和回到倒计时。
            if (_ingredients.value.none { it.id !in _omitted.value }) {
                _recipesStaleNotice.value = null
                return@launch
            }
            recommendRecipes(MealRoute.RECOMMENDED)
        }
    }

    private fun connectionHint(error: Throwable): String = when (error) {
        is java.net.SocketTimeoutException -> "连接超时，请检查网络"
        is java.io.IOException -> "暂时连不上 AI 服务，请检查地址或网络"
        else -> error.message?.takeIf { it.any { ch -> ch.code in 0x3400..0x9fff } }?.trimEnd('。')
            ?: "服务返回异常，请核对配置"
    }

    private fun markVerified(config: ConnectionConfig?) {
        if (config != null && config == connectionConfig.value) {
            _healthState.value = HealthBadgeState(connected = true, modelVerified = true, message = "模型已验证")
        }
    }

    fun testConnection() {
        val cfg = connectionConfig.value ?: return
        testConnectionWithSnapshot(cfg)
    }

    private fun testConnectionWithSnapshot(cfg: ConnectionConfig) {
        val gen = healthGen.incrementAndGet()
        healthJob?.cancel()
        healthJob = viewModelScope.launch {
            _healthState.value = HealthBadgeState(checking = true, connected = null, message = "正在检测配置与连通性...")
            val start = SystemClock.elapsedRealtime()
            gatewayFor(cfg).checkHealth()
                .onSuccess { info ->
                    if (gen != healthGen.get()) return@onSuccess
                    val ms = SystemClock.elapsedRealtime() - start
                    if (info.service == "direct-reachable" && info.status == "limited") {
                        _healthState.value = HealthBadgeState(
                            connected = true,
                            message = "接口已连接，测试回答达到长度上限。请试问主厨。"
                        )
                    } else if (info.service.startsWith("direct-verified")) {
                        _healthState.value = HealthBadgeState(
                            checking = false,
                            connected = true,
                            modelVerified = true,
                            message = "模型已验证 · ${info.reasoningEffort} · ${info.model} · ${ms} 毫秒"
                        )
                    } else {
                        _healthState.value = HealthBadgeState(
                            checking = false,
                            connected = true,
                            message = if (info.status == "ready")
                                "服务已连接并通过授权 · ${info.model} (${ms}ms)，使用 AI 后验证模型"
                            else "服务可达，旧版后端尚未验证口令或模型配置"
                        )
                    }
                }
                .onFailure { err ->
                    if (gen != healthGen.get()) return@onFailure
                    _healthState.value = HealthBadgeState(
                        checking = false,
                        connected = false,
                        message = connectionHint(err)
                    )
                }
        }
    }

    fun recognizeFromUri(uri: Uri, tempCaptureFile: File? = null) {
        val cfgSnapshot = connectionConfig.value
        if (cfgSnapshot == null) {
            _scanNotice.value = "配置仍在初始化，请稍候再试"
            tempCaptureFile?.let { runCatching { it.delete() } }
            return
        }
        val gen = recognizeGen.incrementAndGet()
        recognizeJob?.cancel()
        recognizeJob = viewModelScope.launch {
            _recognizing.value = true
            _scanNotice.value = null
            try {
                val jpegBytes = try {
                    ImageCompressor.compressUriToJpeg(getApplication(), uri)
                } finally {
                    // 无论成功或取消，立即清理相机原始临时文件
                    tempCaptureFile?.let { runCatching { it.delete() } }
                }
                if (gen != recognizeGen.get()) return@launch
                _previewBytes.value = jpegBytes

                gatewayFor(cfgSnapshot).recognizeIngredients(jpegBytes)
                    .onSuccess { items ->
                        if (gen != recognizeGen.get()) return@onSuccess
                        markVerified(cfgSnapshot)
                        if (items.isEmpty()) {
                            _scanNotice.value = "图里暂未识别到明确食材，可换个角度拍或手动添加"
                        } else {
                            var addedCount = 0
                            _ingredients.update { existing ->
                                val seen = existing.mapTo(hashSetOf()) { PantryCatalog.identity(it.name) }
                                val newlyAdded = items.mapNotNull { raw ->
                                    val cleanName = raw.name.trim()
                                    if (cleanName.isEmpty() || !seen.add(PantryCatalog.identity(cleanName))) {
                                        null
                                    } else {
                                        addedCount++
                                        EditableIngredient(
                                            name = cleanName,
                                            category = raw.category.ifBlank { "其他" },
                                            needsReview = raw.needsReview
                                        )
                                    }
                                }
                                existing + newlyAdded
                            }
                            persistPantrySnapshot()
                            _scanNotice.value = if (addedCount > 0) {
                                "新增 $addedCount 种食材（共识别到 ${items.size} 项），请核对后推荐菜谱"
                            } else {
                                "识别到的食材已在清单中"
                            }
                        }
                    }
                    .onFailure { err ->
                        if (gen != recognizeGen.get()) return@onFailure
                        _scanNotice.value = connectionHint(err) + "，可手动添加或前往设置。"
                    }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (gen == recognizeGen.get()) {
                    _scanNotice.value = "图片处理失败：${e.message}"
                }
            } finally {
                if (gen == recognizeGen.get()) {
                    _recognizing.value = false
                }
            }
        }
    }

    /** 返回 true 表示新增成功，false 表示为空或已存在同名项 */
    fun addManualIngredient(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > 40) return false
        var added = false
        _ingredients.update { current ->
            if (current.any { PantryCatalog.identity(it.name) == PantryCatalog.identity(clean) }) {
                current
            } else {
                added = true
                current + EditableIngredient(
                    name = clean,
                    category = "手动",
                    needsReview = false
                )
            }
        }
        if (added) persistPantrySnapshot()
        return added
    }

    fun updateIngredient(id: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.length > 40) return false
        val key = PantryCatalog.identity(clean)
        if (_ingredients.value.any { it.id != id && PantryCatalog.identity(it.name) == key }) return false
        _ingredients.update { list ->
            list.map {
                if (it.id != id) it else it.renamed(clean)
            }
        }
        persistPantrySnapshot()
        return true
    }

    fun removeIngredient(id: String) {
        _omitted.update { it - id }
        _ingredients.update { list -> list.filterNot { it.id == id } }
        persistPantrySnapshot()
    }

    fun clearIngredients() {
        recognizeGen.incrementAndGet()
        recognizeJob?.cancel()
        _recognizing.value = false
        _ingredients.value = emptyList()
        _omitted.value = emptySet()
        _previewBytes.value = null
        _scanNotice.value = null
        persistPantrySnapshot()
    }

    fun selectComboMode(mode: MealComboMode) {
        _selectedComboMode.value = mode
    }

    private val _customRequirement = MutableStateFlow("")
    val customRequirement: StateFlow<String> = _customRequirement.asStateFlow()

    private val _appliedCustomRequirement = MutableStateFlow("")
    val appliedCustomRequirement: StateFlow<String> = _appliedCustomRequirement.asStateFlow()

    fun updateCustomRequirement(note: String) {
        _customRequirement.value = note
            .replace('\r', ' ')
            .replace('\n', ' ')
            .take(RecommendationLimits.CUSTOM_NOTE_MAX)
    }

    fun toggleRecipeInMealCombo(recipe: Recipe) {
        if (!MealComboMutations.isInCombo(_selectedComboRecipes.value, recipe) && !permits(recipe)) return
        _selectedComboRecipes.update { MealComboMutations.toggleRecipe(it, MealRules.reconcile(recipe, selectedKeys())) }
    }

    fun clearMealCombo() {
        _selectedComboRecipes.value = emptyList()
    }

    fun addMealComboMissingToShoppingList() = addRecipeNeeds(_selectedComboRecipes.value)

    fun dismissRecommendedRecipe(recipe: Recipe) {
        val cleanTitle = recipe.title.trim()
        if (cleanTitle.isNotEmpty()) {
            dismissedRecipeTitles.add(cleanTitle)
        }
        _recipes.update { list -> list.filterNot { it.id == recipe.id } }
        _selectedComboRecipes.update { list -> list.filterNot { MealComboMutations.recipeKey(it) == MealComboMutations.recipeKey(recipe) } }
        persistRecentRecipesSnapshot()
    }

    fun selectMeals(route: MealRoute) {
        dishSearch.edit("")
        if (_recommending.value) return
        if (route == MealRoute.RECOMMENDED) {
            _selectedTab.value = AppTab.RECIPES
            requestLocalMeals()
            return
        }
        // Selecting a style is free. Only the explicit generate action below calls the gateway.
        recommendGen.incrementAndGet()
        _mealRoute.value = route
        _recipeError.value = null
        _extraTimeMeal.value = null
        _mealHint.value = ""
        _recipesStaleNotice.value = null
        _selectedTab.value = AppTab.RECIPES
        closeRecipeDetail()
    }

    fun showSingleMeals() {
        _offlineGoal.value = null
        _selectedComboMode.value = MealComboMode.SINGLE
        requestLocalMeals()
    }

    internal fun openExtraTimeMeal(option: RecipeRagEngine.ExtraTimeMeal) {
        if (option != _extraTimeMeal.value || _mealRoute.value != MealRoute.RECOMMENDED) return
        val profile = (profileState.value as? ProfileLoadState.Ready)?.profile ?: return
        val dish = MealRules.reconcile(option.recipe, selectedKeys())
        if (dish.missingIngredients.isNotEmpty() || dish.cookMinutes - profile.maxMinutes != option.minutes ||
            !MealRules.allowed(dish, profile.copy(maxMinutes = dish.cookMinutes), MealComboMode.SINGLE)) return
        openRecipeDetail(dish)
    }

    fun rerollRecipes() {
        val noteChanged = _mealRoute.value == MealRoute.AI &&
            CustomNoteResolver.sanitize(_customRequirement.value) != _appliedCustomRequirement.value
        recommendRecipes(_mealRoute.value, reroll = !noteChanged)
    }

    fun recommendRecipes(route: MealRoute = _mealRoute.value, reroll: Boolean = false) {
        dishSearch.edit("")
        val previousGoal = if (route == MealRoute.RECOMMENDED) _offlineGoal.value else null
        val comboMode = if (route == MealRoute.AI) _selectedComboMode.value else previousGoal?.mode ?: MealComboMode.SINGLE
        val noteSnapshot = if (route == MealRoute.AI) {
            CustomNoteResolver.sanitize(_customRequirement.value)
        } else previousGoal?.note.orEmpty()
        val excludeTitles = if (reroll && resultRoute.value == route && comboMode == _resultMode.value) {
            _recipes.value.map { it.title }
        } else emptyList()
        val currentIngredients = _ingredients.value.filterNot { it.id in _omitted.value }
        if (currentIngredients.size !in 1..RecommendationLimits.INGREDIENTS) {
            _scanNotice.value = if (currentIngredients.isEmpty()) "选一样主料试试" else
                "这餐最多选择 40 种食材，其他食材会保留在篮中"
            _selectedTab.value = AppTab.SCAN
            return
        }
        if (pendingProfileEdits > 0) return
        val cfgSnapshot = connectionConfig.value
        val profState = profileState.value
        val (profSnapshot, profVer) = when (profState) {
            is ProfileLoadState.Loading -> {
                _scanNotice.value = "正在加载你的口味与过敏原档案，请稍候..."
                return
            }
            is ProfileLoadState.Error -> {
                _scanNotice.value = profState.message
                _selectedTab.value = AppTab.SETTINGS
                return
            }
            is ProfileLoadState.Ready -> profState.profile to profState.version
        }

        val gen = recommendGen.incrementAndGet()
        recommendJob?.cancel()
        recommendJob = viewModelScope.launch {
            _recommending.value = true
            _recipeError.value = null
            _recipesStaleNotice.value = null
            _mealHint.value = ""
            _extraTimeMeal.value = null
            _mealRoute.value = route
            _selectedTab.value = AppTab.RECIPES
            closeRecipeDetail()

            try {
                val inputs = currentIngredients.map { it.forRecommendation() }
                val activeTasteSummary = if (useTasteWeight.value) {
                    tastePreferenceSummary.value.takeUnless { it.isEmpty }
                } else {
                    null
                }
                val mergedExclude = RecommendationLimits.exclusions(excludeTitles, dismissedRecipeTitles)
                val seasoningsOnly = inputs.all { SafetyFilter.isDefaultPantryStaple(it.name) }
                val useAi = route == MealRoute.AI && !seasoningsOnly
                val remote = if (useAi && cfgSnapshot != null) withContext(Dispatchers.Default) {
                    gatewayFor(cfgSnapshot).recommendRecipes(
                        inputs, profSnapshot, comboMode, mergedExclude, activeTasteSummary, noteSnapshot
                    )
                } else null
                if (gen != recommendGen.get()) return@launch
                val online = remote?.getOrNull()
                var hint = ""
                val actualRoute = if (online != null) MealRoute.AI else MealRoute.RECOMMENDED
                val fallback = if (useAi && online == null) OfflineGoal(comboMode, noteSnapshot) else previousGoal
                val actualMode = if (seasoningsOnly) MealComboMode.SINGLE else comboMode
                var extraTime: RecipeRagEngine.ExtraTimeMeal? = null
                val continuing = actualRoute == route && excludeTitles.isNotEmpty()
                val dismissed = dismissedRecipeTitles.toList()
                val previous = if (continuing) shownLocalTitles + excludeTitles else emptySet()
                var restarted = false
                val candidates = if (online != null) {
                    markVerified(cfgSnapshot)
                    online.map { recipe ->
                        recipe.copy(preferenceMatch = activeTasteSummary?.let {
                            TasteProfileAnalyzer.describePreferenceMatch(recipe, it)
                        }.orEmpty())
                    }
                } else {
                    hint = when {
                        seasoningsOnly -> "选一样主料试试。常备调味不参与评分。"
                        useAi -> "AI 暂不可用，已按「${comboMode.label}」查找本地菜谱。"
                        fallback != null -> "本地菜谱 · " + comboMode.label
                        else -> ""
                    }
                    withContext(Dispatchers.Default) {
                        val localHour = LocalTime.now().hour
                        val localProfile = if (fallback != null) CustomNoteResolver.applyToProfile(profSnapshot, noteSnapshot).second
                            else profSnapshot
                        if (fallback == null && !seasoningsOnly) {
                            extraTime = ragEngine.extraTimeMeal(inputs, localProfile, dismissed)
                        }
                        fun local(skip: Collection<String>) = ragEngine.homeMeals(
                            inputs, localProfile, actualMode, dismissed + skip, activeTasteSummary, localHour
                        )
                        val next = local(previous)
                        if (next.isEmpty() && previous.size > excludeTitles.size) {
                            restarted = true
                            local(excludeTitles)
                        } else next
                    }
                }
                val latestProfVer = (profileState.value as? ProfileLoadState.Ready)?.version
                if (gen != recommendGen.get() || latestProfVer != profVer || pendingProfileEdits > 0) return@launch
                val checked = if (online != null) {
                    val excluded = (excludeTitles + dismissed).mapTo(hashSetOf(), SafetyFilter::titleKey)
                    MealRules.selectRoles(candidates.filterNot { SafetyFilter.titleKey(it.title) in excluded }, comboMode)
                } else candidates
                if (checked.isEmpty() && continuing && _recipes.value.isNotEmpty()) {
                    _extraTimeMeal.value = extraTime
                    _mealHint.value = hint + "暂时没有其他符合条件的菜，已保留上一批。"
                    return@launch
                }
                if (actualRoute == MealRoute.RECOMMENDED) {
                    if (!continuing || restarted) shownLocalTitles.clear()
                    shownLocalTitles.addAll(checked.map { it.title })
                }
                _mealHint.value = hint
                _extraTimeMeal.value = extraTime
                _offlineGoal.value = fallback
                resultRoute.value = actualRoute
                _mealRoute.value = actualRoute
                _resultMode.value = actualMode
                if (actualRoute == MealRoute.AI) {
                    _appliedCustomRequirement.value = noteSnapshot
                }
                _recipes.value = checked
                persistRecentRecipesSnapshot()
                if (checked.isEmpty() && !seasoningsOnly && extraTime == null) {
                    _recipeError.value = MealRules.shortage(checked, actualMode).ifBlank {
                        if (actualRoute == MealRoute.AI) "这次没有合适的定制菜，可以换个搭配或看看推荐菜品。"
                        else "暂时没有匹配的家常菜，试试换一种主料或选择 AI 定制。"
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                if (gen == recommendGen.get()) {
                    _recommending.value = false
                }
            }
        }
    }

    fun openRecipeDetail(recipe: Recipe, resumeStep: Int? = null): Boolean {
        val normalized = RecipeNormalizer.normalizeRecipes(listOf(recipe)).singleOrNull() ?: return false
        val current = MealRules.reconcile(normalized, selectedKeys())
        if (!permits(current)) return false
        val target = resumeStep ?: cookingProgress.value?.takeIf { it.belongsTo(current) }?.stepId
        val step = current.steps.find { it.id == target }
            ?: current.steps.find { SavedTimer.keyFor(current, it.id) in _savedTimers.value }
            ?: current.steps.first()
        _activeDetailSessionId.value = detailSessionGen.incrementAndGet()
        _activeRecipe.value = current
        _activeStepId.value = step.id
        writeProgress { prefs.saveCookingProgress(CookingProgress(current, step.id)) }
        prepareChatSessionForRecipe(current)
        return true
    }

    private fun prepareChatSessionForRecipe(recipe: Recipe) {
        if (_streamingAnswer.value) return
        val existing = ChefSessionMutations.findSessionForRecipe(chefSessions.value, recipe.title)
        if (existing != null) {
            _activeChatSessionId.value = existing.id
            _activeChatSessionTitle.value = existing.title
            _activeChatRecipe.value = recipe
            _chatMessages.value = ChatPolicy.restore(existing.messages)
        } else {
            // 新做另一道菜时，自动新开一个属于该菜品的独立对话
            _activeChatSessionId.value = UUID.randomUUID().toString()
            _activeChatSessionTitle.value = ChefSessionMutations.deriveTitle(recipe.title, null)
            _activeChatRecipe.value = recipe
            _chatMessages.value = emptyList()
        }
    }

    fun closeRecipeDetail() {
        _activeDetailSessionId.value = 0L
        _activeRecipe.value = null
        _activeStepId.value = null
    }

    fun closeRecipeDetailIfSession(sessionId: Long): Boolean {
        if (sessionId == 0L || _activeDetailSessionId.value != sessionId) return false
        closeRecipeDetail()
        return true
    }

    fun selectStep(stepId: Int) {
        val recipe = _activeRecipe.value ?: return
        if (_activeStepId.value == stepId || recipe.steps.none { it.id == stepId }) return
        _activeStepId.value = stepId
        writeProgress { prefs.saveCookingProgress(CookingProgress(recipe, stepId)) }
    }

    private fun writeProgress(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                progressWrites.withLock { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _timerMessage.value = "跟做进度未能保存，离开前请记下步骤。"
            }
        }
    }

    fun forgetProgress(recipe: Recipe) = writeProgress { prefs.clearCookingProgress(recipe) }

    internal fun continueCooking(progress: CookingProgress) {
        if (progress != cookingProgress.value) return
        if (openRecipeDetail(progress.recipe, progress.stepId)) {
            selectTab(AppTab.RECIPES)
        } else {
            _scanNotice.value = _recipeError.value
        }
    }

    fun openTimer(key: String) {
        viewModelScope.launch {
            timerRestore.join()
            pantryRestore.join()
            profileState.first { it !is ProfileLoadState.Loading }
            val timer = _savedTimers.value[key] ?: return@launch
            closeChefSheet()
            selectTab(AppTab.RECIPES)
            openRecipeDetail(timer.recipe, timer.stepId)
        }
    }

    fun setAppVisible(visible: Boolean) {
        inForeground = visible
        if (visible) refreshTimerReminders()
    }

    /** 首次授权或从系统设置返回时补发通知，沿用原截止时间，暂停的步骤不重启。 */
    fun refreshTimerReminders() {
        for ((key, deadline) in timerDeadlinesMs) {
            val saved = _savedTimers.value[key] ?: continue
            if (deadline > SystemClock.elapsedRealtime()) {
                scheduleReminder(key, saved.recipe, saved.stepId, deadline)
            }
        }
    }

    private fun scheduleReminder(key: String, recipe: Recipe, stepId: Int, deadline: Long) {
        val title = recipe.steps.find { it.id == stepId }?.title.orEmpty()
        val reminder = CookingTimerNotifier.schedule(getApplication(), key, recipe.title, title, deadline)
        _timerReminders.update { it + (key to reminder) }
    }

    private fun completeReminder(key: String, timer: SavedTimer, deadline: Long) {
        _timerReminders.update { it - key }
        val title = timer.recipe.steps.find { it.id == timer.stepId }?.title.orEmpty()
        val needsLocalAlert = CookingTimerNotifier.finish(getApplication(), key, deadline, timer.recipe.title, title)
        if (needsLocalAlert && inForeground) vibrateTimerFinished()
    }

    private suspend fun restoreTimers() {
        val entries = try {
            prefs.loadTimers()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _timerMessage.value = "暂时无法读取旧计时，本次仅在应用内计时。请重启后重试。"
            return
        }
        val now = SystemClock.elapsedRealtime()
        var needsSync = false
        for (saved in entries) {
            // Old step metadata may normalize differently now. Use exactly the snapshot opened by the detail page.
            val normalized = RecipeNormalizer.normalizeRecipes(listOf(saved.recipe)).singleOrNull()
            if (normalized == null) {
                needsSync = true
                continue
            }
            val entry = saved.copy(recipe = normalized)
            if (entry.totalSeconds !in 1..14400 || entry.recipe.steps.none { it.id == entry.stepId }) {
                needsSync = true
                continue
            }
            val left = entry.left(now, boot)
            val running = entry.canResume(boot) && left > 0L
            if (!running && entry.deadlineMs != null && left > 0L) {
                _timerMessage.value = "设备已重启或无法确认开机时间，计时已暂停，请核对火候再继续。"
            }
            if (!running && entry.deadlineMs != null) {
                needsSync = true
            }
            val key = entry.key
            val state = StepTimerState(entry.totalSeconds, StepTimerLogic.displaySeconds(left), left, running, left == 0L)
            _stepTimers.update { it + (key to state) }
            _savedTimers.update { it + (key to entry.copy(remainingMs = left, deadlineMs = if (running) now + left else null)) }
            if (running) {
                scheduleReminder(key, entry.recipe, entry.stepId, now + left)
                scheduleTick(key, entry.totalSeconds, now + left)
            } else if (entry.canResume(boot) && left == 0L) {
                completeReminder(key, entry, requireNotNull(entry.deadlineMs))
            } else if (entry.deadlineMs != null) {
                CookingTimerNotifier.cancel(getApplication(), key)
            }
        }
        timerStorageReady = true
        if (needsSync) persistTimers()
    }

    private fun rememberTimer(recipe: Recipe, stepId: Int, key: String) {
        val state = _stepTimers.value[key] ?: return
        val snapshot = SavedTimer(recipe, stepId, state.totalSeconds, state.remainingMillis, timerDeadlinesMs[key], boot)
        _savedTimers.update { it + (key to snapshot) }
        persistTimers()
    }

    private fun persistTimers() {
        if (!timerStorageReady) return
        val snapshot = _savedTimers.value.values.toList()
        viewModelScope.launch {
            try {
                prefs.saveTimers(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _timerMessage.value = "计时进度未能保存，退出应用前请记录剩余时间。"
            }
        }
    }

    private fun clearAllTimers() {
        timerJobs.values.forEach { it.cancel() }
        timerJobs.clear()
        timerDeadlinesMs.clear()
        timerAlertJob?.cancel()
        timerAlertJob = null
        runCatching {
            val ctx = getApplication<Application>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator?.cancel()
            } else {
                @Suppress("DEPRECATION")
                (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.cancel()
            }
        }
        _stepTimers.value = emptyMap()
    }

    fun toggleStepTimer(recipe: Recipe, stepId: Int, totalSeconds: Int) {
        if (totalSeconds !in 1..14400) return
        selectStep(stepId)
        val key = SavedTimer.keyFor(recipe, stepId)
        val existing = _stepTimers.value[key] ?: StepTimerState(totalSeconds, totalSeconds)
        if (existing.running) {
            timerJobs.remove(key)?.cancel()
            val deadline = timerDeadlinesMs.remove(key)
            val paused = StepTimerLogic.pauseState(existing, deadline, SystemClock.elapsedRealtime())
            _stepTimers.update { it + (key to paused) }
            _timerReminders.update { it - key }
            if (paused.finished && deadline != null) {
                _savedTimers.value[key]?.let { completeReminder(key, it, deadline) }
            } else {
                CookingTimerNotifier.cancel(getApplication(), key)
            }
        } else {
            val startMs = StepTimerLogic.startMillis(existing, totalSeconds)
            val total = if (existing.finished) totalSeconds else existing.totalSeconds
            val state = StepTimerState(total, StepTimerLogic.displaySeconds(startMs), startMs, running = true)
            _stepTimers.update { it + (key to state) }
            val deadline = SystemClock.elapsedRealtime() + startMs
            scheduleReminder(key, recipe, stepId, deadline)
            scheduleTick(key, total, deadline)
        }
        rememberTimer(recipe, stepId, key)
    }

    private fun scheduleTick(key: String, totalSeconds: Int, deadlineMs: Long) {
        timerJobs.remove(key)?.cancel()
        timerDeadlinesMs[key] = deadlineMs
        timerJobs[key] = viewModelScope.launch {
            while (true) {
                delay(250)
                val left = deadlineMs - SystemClock.elapsedRealtime()
                if (left <= 0L) break
                val seconds = StepTimerLogic.displaySeconds(left)
                if (_stepTimers.value[key]?.remainingSeconds != seconds) {
                    _stepTimers.update { it + (key to StepTimerState(totalSeconds, seconds, left, running = true)) }
                }
            }
            timerDeadlinesMs.remove(key)
            timerJobs.remove(key)
            _stepTimers.update { it + (key to StepTimerState(totalSeconds, 0, finished = true)) }
            val saved = _savedTimers.value[key]
            saved?.let {
                rememberTimer(it.recipe, it.stepId, key)
                completeReminder(key, it, deadlineMs)
            }
        }
    }

    fun resetStepTimer(recipe: Recipe, stepId: Int) {
        removeTimer(SavedTimer.keyFor(recipe, stepId))
        persistTimers()
    }

    private fun removeTimer(key: String) {
        timerJobs.remove(key)?.cancel()
        timerDeadlinesMs.remove(key)
        CookingTimerNotifier.cancel(getApplication(), key)
        _timerReminders.update { it - key }
        _stepTimers.update { it - key }
        _savedTimers.update { it - key }
    }

    fun adjustStepTimer(recipe: Recipe, stepId: Int, baseSeconds: Int, deltaSeconds: Int) {
        if (baseSeconds !in 1..14400) return
        val key = SavedTimer.keyFor(recipe, stepId)
        val cur = _stepTimers.value[key] ?: StepTimerState(baseSeconds, baseSeconds)
        timerJobs.remove(key)?.cancel()
        CookingTimerNotifier.cancel(getApplication(), key)
        val adjusted = StepTimerLogic.adjustState(cur, timerDeadlinesMs.remove(key), SystemClock.elapsedRealtime(), deltaSeconds)
        _stepTimers.update { it + (key to adjusted) }
        if (cur.running) toggleStepTimer(recipe, stepId, adjusted.totalSeconds)
        else rememberTimer(recipe, stepId, key)
    }

    private fun vibrateTimerFinished() {
        runCatching {
            val ctx = getApplication<Application>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 350, 150, 400), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                v?.vibrate(VibrationEffect.createOneShot(600, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
        // 厨房油烟机噪声较大，同步叠加清脆的三连闹钟提示音（退出跟做页可立即中断）
        timerAlertJob?.cancel()
        timerAlertJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 92)
                try {
                    repeat(3) { idx ->
                        toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 260)
                        if (idx < 2) delay(360) else delay(300)
                    }
                } finally {
                    toneGen.release()
                }
            }
        }
    }

    fun startNewChatSession(bindCurrentRecipe: Boolean = false) {
        stopChefStreaming()
        chatGen.incrementAndGet()
        chatStreamJob?.cancel()
        _streamingAnswer.value = false
        activeAssistantMsgId = null
        val targetRecipe = if (bindCurrentRecipe) _activeRecipe.value else null
        _activeChatSessionId.value = UUID.randomUUID().toString()
        _activeChatRecipe.value = targetRecipe
        _activeChatSessionTitle.value = ChefSessionMutations.deriveTitle(targetRecipe?.title, null)
        _chatMessages.value = emptyList()
    }

    fun selectChatSession(sessionId: String) {
        val target = chefSessions.value.firstOrNull { it.id == sessionId } ?: return
        stopChefStreaming()
        chatGen.incrementAndGet()
        chatStreamJob?.cancel()
        _streamingAnswer.value = false
        activeAssistantMsgId = null
        _activeChatSessionId.value = target.id
        _activeChatSessionTitle.value = target.title
        _activeChatRecipe.value = target.recipeSnapshot?.let { MealRules.reconcile(it, selectedKeys()) }
        _chatMessages.value = ChatPolicy.restore(target.messages)
        _showChefSheet.value = true
    }

    fun deleteChatSession(sessionId: String) {
        viewModelScope.launch {
            prefs.updateChefSessionsAtomic { ChefSessionMutations.deleteSession(it, sessionId) }
        }
        if (_activeChatSessionId.value == sessionId) {
            startNewChatSession(bindCurrentRecipe = false)
        }
    }

    private fun persistCurrentChatSession() {
        val msgs = _chatMessages.value
        if (msgs.isEmpty()) return
        val sid = _activeChatSessionId.value
        val recipe = _activeChatRecipe.value
        val firstUserQ = msgs.firstOrNull { it.role == "user" }?.content
        val derivedTitle = ChefSessionMutations.deriveTitle(recipe?.title, firstUserQ)
        _activeChatSessionTitle.value = derivedTitle
        val session = ChefChatSession(
            id = sid,
            title = derivedTitle,
            recipeTitle = recipe?.title,
            recipeSnapshot = recipe,
            updatedAtMs = System.currentTimeMillis(),
            messages = msgs
        )
        viewModelScope.launch {
            prefs.updateChefSessionsAtomic { ChefSessionMutations.upsertSession(it, session) }
        }
    }

    fun askAboutCurrentStep(presetQuestion: String? = null) {
        val currentRecipe = _activeRecipe.value
        if (currentRecipe != null && !_activeChatRecipe.value?.title.equals(currentRecipe.title, ignoreCase = true)) {
            stopChefStreaming()
            prepareChatSessionForRecipe(currentRecipe)
        }
        _showChefSheet.value = true
        if (!presetQuestion.isNullOrBlank()) {
            sendChefQuestion(presetQuestion)
        }
    }

    fun sendChefQuestion(questionText: String) {
        val q = questionText.trim().take(1000)
        if (q.isEmpty() || _streamingAnswer.value) return
        val cfgSnapshot = connectionConfig.value ?: return
        val profReady = profileState.value as? ProfileLoadState.Ready
        if (profReady == null || pendingProfileEdits > 0) {
            _chatMessages.update {
                it + ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = "",
                    errorMessage = "口味与过敏原档案尚未就绪，请先在「口味与设置」页确认档案。"
                )
            }
            return
        }

        // 仅将完整、无错误的会话消息带入上下文历史，绝不把报错文本或中断半截混入历史
        val cleanHistory = ChatPolicy.history(_chatMessages.value)

        val recipeSnapshot = _activeChatRecipe.value
        if (recipeSnapshot != null && !SafetyFilter.isRecipeSafeForProfile(recipeSnapshot, profReady.profile)) {
            _chatMessages.update { messages ->
                messages + ChatMessage(UUID.randomUUID().toString(), "assistant", "",
                    errorMessage = "该菜谱与当前口味档案冲突，请新开对话")
            }
            return
        }
        val stepSnapshot = if (recipeSnapshot != null && _activeRecipe.value?.title == recipeSnapshot.title) _activeStepId.value else null

        val req = ChefAskRequest(
            question = q,
            recipe = recipeSnapshot,
            stepId = stepSnapshot,
            history = cleanHistory,
            profile = profReady.profile
        )

        val userMsg = ChatMessage(id = UUID.randomUUID().toString(), role = "user", content = q, contextStepId = stepSnapshot)
        val assistantId = UUID.randomUUID().toString()
        val assistantMsg = ChatMessage(id = assistantId, role = "assistant", content = "")
        _chatMessages.update { (it + userMsg + assistantMsg).takeLast(60) }
        persistCurrentChatSession()

        startStreamForAssistant(cfgSnapshot, req, assistantId)
    }

    fun retryLastQuestion() {
        if (_streamingAnswer.value) return
        val profile = (profileState.value as? ProfileLoadState.Ready)?.profile
        val cfgSnapshot = connectionConfig.value
        val recipe = _activeChatRecipe.value
        val error = when {
            profile == null || pendingProfileEdits > 0 -> "请等待口味档案加载后重试"
            cfgSnapshot == null -> "请等待连接配置加载后重试"
            recipe != null && !SafetyFilter.isRecipeSafeForProfile(recipe, profile) ->
                "该菜谱与当前档案冲突，请新建对话"
            else -> null
        }
        val req = profile?.let { ChatPolicy.retry(_chatMessages.value, recipe, it) }
        if (error != null || req == null || cfgSnapshot == null) {
            _chatMessages.update { list ->
                val last = list.lastOrNull() ?: return@update list
                list.dropLast(1) + last.copy(errorMessage = error ?: "找不到原提问，请重新输入")
            }
            return
        }
        val assistantId = UUID.randomUUID().toString()
        _chatMessages.update { it.dropLast(1) + ChatMessage(assistantId, "assistant", "") }
        startStreamForAssistant(cfgSnapshot, req, assistantId)
    }

    private fun startStreamForAssistant(
        cfgSnapshot: ConnectionConfig,
        req: ChefAskRequest,
        assistantId: String
    ) {
        val gen = chatGen.incrementAndGet()
        activeAssistantMsgId = assistantId
        _streamingAnswer.value = true
        chatStreamJob?.cancel()
        chatStreamJob = viewModelScope.launch {
            var gotDone = false
            try {
                gatewayFor(cfgSnapshot).streamChefAsk(req).guardAnswers(req.profile).collect { ev ->
                    if (gen != chatGen.get()) return@collect
                    when (ev) {
                        is StreamEvent.Delta -> {
                            _chatMessages.update { list ->
                                list.map {
                                    if (it.id == assistantId) {
                                        it.copy(content = it.content + ev.text)
                                    } else it
                                }
                            }
                        }
                        is StreamEvent.Done -> {
                            gotDone = true
                            if (_chatMessages.value.any { it.id == assistantId && it.content.isNotBlank() }) markVerified(cfgSnapshot)
                            _chatMessages.update { list ->
                                list.map {
                                    if (it.id == assistantId && it.content.isBlank()) {
                                        it.copy(errorMessage = "模型未返回文字内容，请点击重试")
                                    } else it
                                }
                            }
                        }
                        is StreamEvent.Error -> {
                            gotDone = true
                            _chatMessages.update { list ->
                                list.map {
                                    if (it.id == assistantId) it.copy(errorMessage = ev.message) else it
                                }
                            }
                        }
                    }
                }
                if (!gotDone && gen == chatGen.get()) {
                    _chatMessages.update { list ->
                        list.map {
                            if (it.id == assistantId && it.errorMessage == null && !it.wasStopped) {
                                it.copy(errorMessage = "回答未完整结束，请点击重试")
                            } else it
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (gen == chatGen.get()) {
                    _chatMessages.update { list ->
                        list.map {
                            if (it.id == assistantId) {
                                it.copy(errorMessage = t.message ?: "回答生成异常，请重试")
                            } else it
                        }
                    }
                }
            } finally {
                if (gen == chatGen.get()) {
                    _streamingAnswer.value = false
                    activeAssistantMsgId = null
                    persistCurrentChatSession()
                }
            }
        }
    }

    fun stopChefStreaming() {
        val targetId = activeAssistantMsgId ?: return
        if (!_streamingAnswer.value) return
        chatGen.incrementAndGet()
        chatStreamJob?.cancel()
        _streamingAnswer.value = false
        activeAssistantMsgId = null
        _chatMessages.update { list ->
            list.map {
                if (it.id == targetId) it.copy(wasStopped = true) else it
            }
        }
        persistCurrentChatSession()
    }

    fun clearChat() {
        startNewChatSession(bindCurrentRecipe = false)
    }

    // 原子化个人口味与过敏原变更（避免快速点击互相覆盖）
    private var pendingProfileEdits = 0

    private fun mutateProfile(markRecipesStale: Boolean = false, block: (UserProfile) -> UserProfile) {
        pendingProfileEdits++
        dishSearch.refresh()
        stopChefStreaming()
        if (markRecipesStale) {
            _extraTimeMeal.value = null
            recommendGen.incrementAndGet()
            recommendJob?.cancel()
            _recommending.value = false
            shownLocalTitles.clear()
            val hadAny = _recipes.value.isNotEmpty() || _selectedComboRecipes.value.isNotEmpty() || _activeRecipe.value != null
            if (_recipes.value.isNotEmpty()) {
                _recipes.value = emptyList()
                persistRecentRecipesSnapshot()
            }
            if (_selectedComboRecipes.value.isNotEmpty()) {
                _selectedComboRecipes.value = emptyList()
            }
            if (_activeRecipe.value != null) {
                closeRecipeDetail()
            }
            if (hadAny) {
                _recipesStaleNotice.value = "厨房条件已更新，请按新条件重新选菜。"
            }
        }
        viewModelScope.launch {
            try {
                val version = prefs.updateProfileAtomic(block)
                if (version != null) {
                    val state = profileState.first { it is ProfileLoadState.Ready && it.version >= version }
                    val bound = _activeChatRecipe.value
                    if (markRecipesStale && bound != null && state is ProfileLoadState.Ready &&
                        !SafetyFilter.isRecipeSafeForProfile(bound, state.profile)) {
                        startNewChatSession()
                    }
                }
            } finally {
                pendingProfileEdits--
                if (pendingProfileEdits == 0) {
                    dishSearch.refresh()
                    if (_selectedTab.value == AppTab.RECIPES && _activeRecipe.value == null &&
                        dishSearch.state.value.text.isBlank() && !_recommending.value) requestLocalMeals()
                }
            }
        }
    }

    fun toggleAllergen(item: String) = mutateProfile(markRecipesStale = true) { p ->
        p.copy(allergens = ProfileMutations.toggleCaseInsensitive(p.allergens, item))
    }

    fun addCustomAllergen(item: String) = mutateProfile(markRecipesStale = true) { p ->
        p.copy(allergens = ProfileMutations.addCaseInsensitive(p.allergens, item))
    }

    fun toggleExcludedFood(item: String) = mutateProfile(markRecipesStale = true) { p ->
        p.copy(excludedFoods = ProfileMutations.toggleCaseInsensitive(p.excludedFoods, item))
    }

    fun addCustomExcludedFood(item: String) = mutateProfile(markRecipesStale = true) { p ->
        p.copy(excludedFoods = ProfileMutations.addCaseInsensitive(p.excludedFoods, item))
    }

    fun setSpiceLevel(level: String) = mutateProfile { p -> p.copy(spiceLevel = level) }

    fun setMaxMinutes(minutes: Int) = mutateProfile(markRecipesStale = true) { p -> p.copy(maxMinutes = minutes.coerceIn(5, 240)) }

    fun toggleCuisine(item: String) = mutateProfile { p ->
        p.copy(cuisines = ProfileMutations.toggleCaseInsensitive(p.cuisines, item))
    }

    fun toggleGoal(item: String) = mutateProfile { p ->
        p.copy(goals = ProfileMutations.toggleCaseInsensitive(p.goals, item))
    }

    fun toggleEquipment(item: String) = mutateProfile(markRecipesStale = true) { p ->
        p.copy(equipment = ProfileMutations.toggleCaseInsensitive(p.equipment, item))
    }

    fun resetCorruptedProfile() {
        viewModelScope.launch {
            prefs.resetCorruptedProfile()
        }
    }

    fun updateConnectionDraft(transform: (ConnectionConfigDraft) -> ConnectionConfigDraft) {
        if (_healthState.value.storageError || _healthState.value.checking) return
        _connectionDraft.update { current ->
            if (!current.initialized) return@update current
            val changed = transform(current)
            val next = current.edit(changed)
            if ((next.directApiKey != changed.directApiKey) || (next.lanToken != changed.lanToken)) {
                _healthState.value = HealthBadgeState(message = "地址已修改，请为新地址重新填写凭据。")
            } else if (next != current) {
                _healthState.value = HealthBadgeState(message = "配置已修改，保存后生效。")
            }
            next
        }
    }

    fun saveConnectionDraft(verify: Boolean = false) {
        val draft = _connectionDraft.value
        if (!draft.initialized || _healthState.value.storageError || _healthState.value.checking) return
        val config = draft.toConnectionConfig().let {
            it.copy(backendUrl = it.backendUrl.trim(), directBaseUrl = it.directBaseUrl.trim(),
                lanToken = it.lanToken.trim(), directApiKey = it.directApiKey.trim(),
                directModel = it.directModel.trim().ifBlank { ConnectionConfig().directModel })
        }
        try {
            if (config.mode == ConnectionMode.LOCAL_BACKEND) {
                com.lingchu.aichef.data.EndpointValidator.parseAndValidateLocalBackend(config.backendUrl)
            } else {
                com.lingchu.aichef.data.EndpointValidator.parseAndValidateDirectApi(config.directBaseUrl)
                if (verify) require(config.directApiKey.isNotBlank()) { "请填写 API Key 后再验证模型" }
            }
        } catch (e: IllegalArgumentException) {
            _healthState.value = HealthBadgeState(connected = false, message = e.message ?: "请检查服务地址")
            return
        }
        healthGen.incrementAndGet()
        healthJob?.cancel()
        recognizeGen.incrementAndGet()
        recognizeJob?.cancel()
        _recognizing.value = false
        recommendGen.incrementAndGet()
        recommendJob?.cancel()
        _recommending.value = false
        stopChefStreaming()
        _healthState.value = HealthBadgeState(checking = true, message = "正在保存连接配置")
        viewModelScope.launch {
            try {
                prefs.saveConnectionConfig(config)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _healthState.value = HealthBadgeState(connected = false, message = "保存失败，仍在使用上次的完整配置，请重试。")
                return@launch
            }
            _connectionDraft.value = ConnectionConfigDraft.fromConfig(config)
            if (verify) testConnectionWithSnapshot(config)
            else _healthState.value = HealthBadgeState(message = "配置已保存，尚未测试。")
        }
    }

    override fun onCleared() {
        super.onCleared()
        clearAllTimers()
        healthJob?.cancel()
        recognizeJob?.cancel()
        recommendJob?.cancel()
        chatStreamJob?.cancel()
    }
}
