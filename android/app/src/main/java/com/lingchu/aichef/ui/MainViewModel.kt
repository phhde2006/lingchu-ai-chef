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
import com.lingchu.aichef.data.DirectReasoningEffort
import com.lingchu.aichef.data.DirectResponsesGateway
import com.lingchu.aichef.data.ChatPolicy
import com.lingchu.aichef.data.guardAnswers
import com.lingchu.aichef.data.ImageCompressor
import com.lingchu.aichef.data.IngredientInput
import com.lingchu.aichef.data.LikedDishEntry
import com.lingchu.aichef.data.LikedDishMutations
import com.lingchu.aichef.data.LocalBackendGateway
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.MealComboMutations
import com.lingchu.aichef.data.PersistedIngredient
import com.lingchu.aichef.data.PantryCatalog
import com.lingchu.aichef.data.PreferencesRepository
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.ProfileMutations
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.data.RecipeRagEngine
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.ShoppingItem
import com.lingchu.aichef.data.ShoppingListMutations
import com.lingchu.aichef.data.StreamEvent
import com.lingchu.aichef.data.TastePreferenceSummary
import com.lingchu.aichef.data.TasteProfileAnalyzer
import com.lingchu.aichef.data.UserProfile
import com.lingchu.aichef.ui.theme.AppThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.lingchu.aichef.data.RecommendationLimits
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil

data class EditableIngredient(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val amount: String = "",
    val category: String = "其他",
    val needsReview: Boolean = false
)

data class StepTimerState(
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val remainingMillis: Long = remainingSeconds.coerceAtLeast(0) * 1000L,
    val running: Boolean = false,
    val finished: Boolean = false
)

object StepTimerLogic {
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
        "ConnectionConfigDraft(initialized=$initialized, dirty=$dirty, mode=$mode, backendUrl='$backendUrl', " +
            "lanTokenPresent=${lanToken.isNotBlank()}, directBaseUrl='$directBaseUrl', " +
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

enum class AppTab(val label: String) {
    SCAN("识材"),
    RECIPES("荐菜"),
    CHEF("主厨"),
    SETTINGS("口味与设置")
}

data class HealthBadgeState(
    val checking: Boolean = false,
    val connected: Boolean? = null,
    val isUnverifiedDirect: Boolean = false,
    val message: String = "正在初始化配置..."
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesRepository(application)
    private val ragEngine: RecipeRagEngine by lazy { RecipeRagEngine.getInstance(application) }

    private val _ragRecipeCount = MutableStateFlow(0)
    val ragRecipeCount = _ragRecipeCount.asStateFlow()

    val profileState: StateFlow<ProfileLoadState> = prefs.profileState.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ProfileLoadState.Loading
    )

    val connectionConfig: StateFlow<ConnectionConfig?> = prefs.connectionConfig.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        null
    )

    val themeMode: StateFlow<AppThemeMode> = prefs.themeMode.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppThemeMode.LIGHT
    )

    val favoriteRecipes: StateFlow<List<Recipe>> = prefs.favoriteRecipes.stateIn(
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
        favoriteRecipes,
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

    fun toggleMealIngredient(id: String) {
        _omitted.update { if (id in it) it - id else it + id }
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
    val recipes: StateFlow<List<Recipe>> = _recipes.asStateFlow()
    private val dismissedRecipeTitles = linkedSetOf<String>()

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

    private val _stepTimers = MutableStateFlow<Map<String, StepTimerState>>(emptyMap())
    val stepTimers: StateFlow<Map<String, StepTimerState>> = _stepTimers.asStateFlow()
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

    private val _showShoppingSheet = MutableStateFlow(false)
    val showShoppingSheet: StateFlow<Boolean> = _showShoppingSheet.asStateFlow()

    private val _streamingAnswer = MutableStateFlow(false)
    val streamingAnswer: StateFlow<Boolean> = _streamingAnswer.asStateFlow()
    private var activeAssistantMsgId: String? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _ragRecipeCount.value = ragEngine.size
            // 清理可能残留的临时拍摄文件
            getApplication<Application>().cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("scan_") && f.name.endsWith(".jpg")) {
                    runCatching { f.delete() }
                }
            }
        }
        viewModelScope.launch {
            val savedPantry = prefs.loadSavedPantry()
            if (savedPantry.isNotEmpty() && _ingredients.value.isEmpty()) {
                _omitted.value = savedPantry.filter { it.omitted }.mapTo(hashSetOf()) { it.id }
                _ingredients.value = savedPantry.map {
                    EditableIngredient(
                        id = it.id,
                        name = it.name,
                        amount = it.amount,
                        category = it.category,
                        needsReview = it.needsReview
                    )
                }
            }
            val (mode, savedRecipes) = prefs.loadRecentRecipes()
            val current = profileState.first { it !is ProfileLoadState.Loading } as? ProfileLoadState.Ready
            if (current != null && savedRecipes.isNotEmpty() && _recipes.value.isEmpty() && recommendGen.get() == 0L) {
                _resultMode.value = mode
                _recipes.value = savedRecipes.filter { SafetyFilter.isRecipeSafeForProfile(it, current.profile) }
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
        viewModelScope.launch {
            val persistedProtocols = prefs.loadDirectProtocolCache()
            DirectResponsesGateway.seedProtocolCache(persistedProtocols)
            prefs.initializeSecretsAndMigrate()
            val initialCfg = connectionConfig.filterNotNull().first()
            testConnectionWithSnapshot(initialCfg)
        }
    }

    private fun persistPantrySnapshot() {
        val omittedIds = _omitted.value
        val snapshot = _ingredients.value.map {
            PersistedIngredient(
                id = it.id,
                name = it.name,
                amount = it.amount,
                category = it.category,
                needsReview = it.needsReview,
                omitted = it.id in omittedIds
            )
        }
        viewModelScope.launch { prefs.savePantry(snapshot) }
    }

    private fun persistRecentRecipesSnapshot() {
        val snapshot = _recipes.value
        val mode = _resultMode.value
        viewModelScope.launch { prefs.saveRecentRecipes(snapshot, mode) }
    }

    fun openShoppingSheet() {
        _showShoppingSheet.value = true
    }

    fun closeShoppingSheet() {
        _showShoppingSheet.value = false
    }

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

    fun addMissingIngredientsToShoppingList(recipe: Recipe) {
        if (!permits(recipe)) return
        val realMissing = recipe.missingIngredients.filterNot { SafetyFilter.isDefaultPantryStaple(it) }
        if (realMissing.isEmpty()) return
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { list ->
                ShoppingListMutations.mergeItems(list, realMissing, recipe.title).first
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

    fun clearCheckedShoppingItems() {
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { list ->
                ShoppingListMutations.clearChecked(list)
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

    fun saveCookedDish(
        recipe: Recipe,
        photoUri: Uri?,
        rating: Int,
        note: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val recordId = "dish_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            val savedPhotoPath = if (photoUri != null) {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = ImageCompressor.compressUriToJpeg(getApplication(), photoUri)
                        val dir = File(getApplication<Application>().filesDir, "dish_gallery")
                        if (!dir.exists()) dir.mkdirs()
                        val outFile = File(dir, "$recordId.jpg")
                        outFile.writeBytes(bytes)
                        outFile.absolutePath
                    }.getOrNull()
                }
            } else null

            val linkedSession = ChefSessionMutations.findSessionForRecipe(chefSessions.value, recipe.title)
            val record = CookedDishRecord(
                id = recordId,
                recipeTitle = recipe.title,
                recipeSnapshot = recipe,
                photoPath = savedPhotoPath,
                rating = rating.coerceIn(1, 5),
                note = note.trim().take(300),
                cookedAtMs = System.currentTimeMillis(),
                chatSessionId = linkedSession?.id
            )
            prefs.updateCookedDishesAtomic { list ->
                CookedDishMutations.addRecord(list, record)
            }
            onComplete()
        }
    }

    fun deleteCookedDish(record: CookedDishRecord) {
        viewModelScope.launch {
            prefs.updateCookedDishesAtomic { list ->
                CookedDishMutations.removeRecord(list, record.id)
            }
            record.photoPath?.let { path ->
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching { File(path).delete() }
                }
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
                    if (info.service.startsWith("direct-verified")) {
                        _healthState.value = HealthBadgeState(
                            checking = false,
                            connected = true,
                            isUnverifiedDirect = false,
                            message = "已连通直连 API (${info.reasoningEffort}) · ${info.model} (${ms}ms)"
                        )
                    } else {
                        _healthState.value = HealthBadgeState(
                            checking = false,
                            connected = true,
                            isUnverifiedDirect = false,
                            message = "已连接本地后端 · ${info.model} (${ms}ms)"
                        )
                    }
                }
                .onFailure { err ->
                    if (gen != healthGen.get()) return@onFailure
                    _healthState.value = HealthBadgeState(
                        checking = false,
                        connected = false,
                        message = err.message ?: "无法连接后端服务"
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
                        _scanNotice.value = "识别失败：${err.message}"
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
    fun addManualIngredient(name: String, amount: String = ""): Boolean {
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
                    amount = amount.trim().take(30),
                    category = "手动",
                    needsReview = false
                )
            }
        }
        if (added) persistPantrySnapshot()
        return added
    }

    fun updateIngredient(id: String, newName: String, newAmount: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.length > 40) return false
        val key = PantryCatalog.identity(clean)
        if (_ingredients.value.any { it.id != id && PantryCatalog.identity(it.name) == key }) return false
        _ingredients.update { list ->
            list.map {
                if (it.id != id) it else it.copy(
                    name = clean,
                    amount = newAmount.trim().take(30),
                    category = if (PantryCatalog.identity(it.name) == key) it.category else "手动",
                    needsReview = false
                )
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

    fun toggleRecipeInMealCombo(recipe: Recipe) {
        if (!MealComboMutations.isInCombo(_selectedComboRecipes.value, recipe) && !permits(recipe)) return
        _selectedComboRecipes.update { MealComboMutations.toggleRecipe(it, recipe) }
    }

    fun clearMealCombo() {
        _selectedComboRecipes.value = emptyList()
    }

    fun addMealComboMissingToShoppingList() {
        val combo = _selectedComboRecipes.value
        if (combo.isEmpty() || !combo.all(::permits)) return
        val missing = MealComboMutations.mergedMissingIngredients(combo)
        if (missing.isEmpty()) return
        val label = "今日组合(${combo.size}道)"
        viewModelScope.launch {
            prefs.updateShoppingListAtomic { list ->
                ShoppingListMutations.mergeItems(list, missing, label).first
            }
        }
    }

    fun dismissRecommendedRecipe(recipe: Recipe) {
        val cleanTitle = recipe.title.trim()
        if (cleanTitle.isNotEmpty()) {
            dismissedRecipeTitles.add(cleanTitle)
        }
        _recipes.update { list -> list.filterNot { it.id == recipe.id } }
        _selectedComboRecipes.update { list -> list.filterNot { MealComboMutations.recipeKey(it) == MealComboMutations.recipeKey(recipe) } }
        persistRecentRecipesSnapshot()
    }

    fun rerollRecipes(modeOverride: MealComboMode? = null) {
        if (modeOverride != null) {
            _selectedComboMode.value = modeOverride
        }
        if (_ingredients.value.isEmpty()) {
            _scanNotice.value = "请先拍照识别或勾选食材，再为你重新选菜"
            _selectedTab.value = AppTab.SCAN
            return
        }
        val currentTitles = _recipes.value.map { it.title }
        recommendRecipes(
            comboMode = _selectedComboMode.value,
            excludeTitles = currentTitles
        )
    }

    fun recommendRecipes(
        comboMode: MealComboMode = _selectedComboMode.value,
        excludeTitles: List<String> = emptyList()
    ) {
        val currentIngredients = _ingredients.value.filterNot { it.id in _omitted.value }
        if (currentIngredients.size !in 1..RecommendationLimits.INGREDIENTS) {
            _scanNotice.value = "请为这餐选择 1 至 40 种食材，其他食材会保留在篮中"
            _selectedTab.value = AppTab.SCAN
            return
        }
        if (pendingProfileEdits > 0) return
        val cfgSnapshot = connectionConfig.value
        if (cfgSnapshot == null) {
            _scanNotice.value = "连接配置尚未就绪，请稍候"
            return
        }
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
            _selectedTab.value = AppTab.RECIPES
            closeRecipeDetail()

            try {
                val inputs = currentIngredients.map {
                    IngredientInput(name = it.name, amount = it.amount.ifBlank { null })
                }
                val activeTasteSummary = if (useTasteWeight.value) {
                    tastePreferenceSummary.value.takeUnless { it.isEmpty }
                } else {
                    null
                }
                val mergedExclude = RecommendationLimits.exclusions(excludeTitles, dismissedRecipeTitles)
                val dismissedKeys = (excludeTitles + dismissedRecipeTitles).map(SafetyFilter::titleKey).toSet()
                withContext(Dispatchers.Default) {
                    gatewayFor(cfgSnapshot).recommendRecipes(
                        ingredients = inputs,
                        profile = profSnapshot,
                        comboMode = comboMode,
                        excludeTitles = mergedExclude,
                        tasteSummary = activeTasteSummary
                    )
                }
                    .onSuccess { list ->
                        val latestProfVer = (profileState.value as? ProfileLoadState.Ready)?.version
                        if (gen != recommendGen.get() || latestProfVer != profVer) return@onSuccess
                        val filtered = list.filterNot { SafetyFilter.titleKey(it.title) in dismissedKeys }
                        val tagged = if (activeTasteSummary != null) {
                            filtered.map { rec ->
                                val prefLabel = rec.preferenceMatch.ifBlank {
                                    TasteProfileAnalyzer.describePreferenceMatch(rec, activeTasteSummary)
                                }
                                rec.copy(preferenceMatch = prefLabel)
                            }
                        } else {
                            filtered
                        }
                        _resultMode.value = comboMode
                        _recipes.value = tagged
                        persistRecentRecipesSnapshot()
                        if (tagged.isEmpty()) {
                            _recipeError.value = "这次没有符合条件的新菜谱，请调整本餐食材或选择其他搭配模式"
                        }
                    }
                    .onFailure { err ->
                        if (gen != recommendGen.get()) return@onFailure
                        _recipeError.value = err.message ?: "菜谱推荐失败"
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

    fun openRecipeDetail(recipe: Recipe) {
        if (recipe.steps.isEmpty()) return
        if (!permits(recipe)) return
        clearAllTimers()
        _activeDetailSessionId.value = detailSessionGen.incrementAndGet()
        _activeRecipe.value = recipe
        _activeStepId.value = recipe.steps.first().id
        prepareChatSessionForRecipe(recipe)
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
        clearAllTimers()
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
        _activeStepId.value = stepId
    }

    private fun timerKey(recipeId: String, stepId: Int) = "${recipeId}_$stepId"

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

    fun toggleStepTimer(recipeId: String, stepId: Int, totalSeconds: Int) {
        if (totalSeconds !in 1..14400) return
        val key = timerKey(recipeId, stepId)
        val existing = _stepTimers.value[key] ?: StepTimerState(totalSeconds, totalSeconds)
        if (existing.running) {
            timerJobs.remove(key)?.cancel()
            val deadline = timerDeadlinesMs.remove(key)
            val paused = StepTimerLogic.pauseState(existing, deadline, SystemClock.elapsedRealtime())
            _stepTimers.update { it + (key to paused) }
            if (paused.finished) {
                vibrateTimerFinished()
            }
            return
        }
        val startMs = StepTimerLogic.startMillis(existing, totalSeconds)
        val startSec = StepTimerLogic.displaySeconds(startMs)
        val deadlineMs = SystemClock.elapsedRealtime() + startMs
        timerDeadlinesMs[key] = deadlineMs
        _stepTimers.update {
            it + (key to StepTimerState(totalSeconds, startSec, startMs, running = true, finished = false))
        }
        timerJobs.remove(key)?.cancel()
        timerJobs[key] = viewModelScope.launch {
            try {
                while (true) {
                    delay(250)
                    val leftMs = deadlineMs - SystemClock.elapsedRealtime()
                    if (leftMs <= 0L) break
                    val remSec = StepTimerLogic.displaySeconds(leftMs)
                    _stepTimers.update { map ->
                        val cur = map[key]
                        if (cur != null && cur.remainingSeconds == remSec && cur.running) map
                        else map + (key to StepTimerState(totalSeconds, remSec, leftMs, running = true, finished = false))
                    }
                }
                timerDeadlinesMs.remove(key)
                _stepTimers.update { map ->
                    map + (key to StepTimerState(totalSeconds, 0, 0L, running = false, finished = true))
                }
                timerJobs.remove(key)
                vibrateTimerFinished()
            } finally {
                if (_stepTimers.value[key]?.running != true) {
                    timerJobs.remove(key)
                }
            }
        }
    }

    fun resetStepTimer(recipeId: String, stepId: Int, totalSeconds: Int) {
        if (totalSeconds !in 1..14400) return
        val key = timerKey(recipeId, stepId)
        timerJobs.remove(key)?.cancel()
        timerDeadlinesMs.remove(key)
        _stepTimers.update {
            it + (key to StepTimerState(totalSeconds, totalSeconds, totalSeconds * 1000L, running = false, finished = false))
        }
    }

    fun adjustStepTimer(recipeId: String, stepId: Int, baseSeconds: Int, deltaSeconds: Int) {
        val key = timerKey(recipeId, stepId)
        val cur = _stepTimers.value[key] ?: StepTimerState(baseSeconds, baseSeconds)
        val wasRunning = cur.running
        timerJobs.remove(key)?.cancel()
        val deadline = timerDeadlinesMs.remove(key)
        val adjusted = StepTimerLogic.adjustState(cur, deadline, SystemClock.elapsedRealtime(), deltaSeconds)
        _stepTimers.update {
            it + (key to adjusted)
        }
        if (wasRunning) {
            toggleStepTimer(recipeId, stepId, adjusted.totalSeconds)
        }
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
        chatGen.incrementAndGet()
        chatStreamJob?.cancel()
        _streamingAnswer.value = false
        activeAssistantMsgId = null
        _activeChatSessionId.value = target.id
        _activeChatSessionTitle.value = target.title
        _activeChatRecipe.value = target.recipeSnapshot
        _chatMessages.value = ChatPolicy.restore(target.messages)
        _selectedTab.value = AppTab.CHEF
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
        val recipe = _activeChatRecipe.value ?: _activeRecipe.value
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
            prepareChatSessionForRecipe(currentRecipe)
        }
        _selectedTab.value = AppTab.CHEF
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

        val recipeSnapshot = _activeChatRecipe.value ?: _activeRecipe.value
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
                                        it.copy(content = (it.content + ev.text).take(16_000))
                                    } else it
                                }
                            }
                        }
                        is StreamEvent.Done -> {
                            gotDone = true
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
        stopChefStreaming()
        if (markRecipesStale) {
            recommendGen.incrementAndGet()
            recommendJob?.cancel()
            _recommending.value = false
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
                _recipesStaleNotice.value = "你已更新过敏原或忌口设置，已清空旧推荐与餐桌组合，请重新生成安全菜谱。"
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

    fun setMaxMinutes(minutes: Int) = mutateProfile { p -> p.copy(maxMinutes = minutes.coerceIn(5, 240)) }

    fun toggleCuisine(item: String) = mutateProfile { p ->
        p.copy(cuisines = ProfileMutations.toggleCaseInsensitive(p.cuisines, item))
    }

    fun toggleGoal(item: String) = mutateProfile { p ->
        p.copy(goals = ProfileMutations.toggleCaseInsensitive(p.goals, item))
    }

    fun toggleEquipment(item: String) = mutateProfile { p ->
        p.copy(equipment = ProfileMutations.toggleCaseInsensitive(p.equipment, item))
    }

    fun resetCorruptedProfile() {
        viewModelScope.launch {
            prefs.resetCorruptedProfile()
        }
    }

    fun updateConnectionDraft(transform: (ConnectionConfigDraft) -> ConnectionConfigDraft) {
        _connectionDraft.update { current ->
            transform(current).copy(initialized = true, dirty = true)
        }
    }

    fun saveConnectionDraft() {
        val draft = _connectionDraft.value
        if (!draft.initialized) return
        updateConnectionConfig(draft.toConnectionConfig())
    }

    fun updateConnectionConfig(newConfig: ConnectionConfig) {
        _connectionDraft.value = ConnectionConfigDraft.fromConfig(newConfig)
        // 切换连接配置时取消所有在途请求（含旧测活），并使用新配置快照直接探测
        healthGen.incrementAndGet()
        healthJob?.cancel()
        recognizeGen.incrementAndGet()
        recognizeJob?.cancel()
        _recognizing.value = false
        recommendGen.incrementAndGet()
        recommendJob?.cancel()
        _recommending.value = false
        stopChefStreaming()

        viewModelScope.launch {
            prefs.saveConnectionConfig(newConfig)
            testConnectionWithSnapshot(newConfig)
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
