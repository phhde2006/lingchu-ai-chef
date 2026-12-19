package com.lingchu.aichef.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lingchu.aichef.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "lingchu_prefs")

object ProfileMutations {
    fun toggleCaseInsensitive(list: List<String>, target: String): List<String> {
        val clean = target.trim()
        if (clean.isEmpty()) return list
        val exists = list.any { it.equals(clean, ignoreCase = true) }
        return if (exists) {
            list.filterNot { it.equals(clean, ignoreCase = true) }
        } else {
            dedupCaseInsensitive(list + clean)
        }
    }

    fun addCaseInsensitive(list: List<String>, target: String): List<String> {
        val clean = target.trim()
        if (clean.isEmpty() || clean.length > 30) return list
        if (list.any { it.equals(clean, ignoreCase = true) }) return list
        return list + clean
    }

    fun dedupCaseInsensitive(list: List<String>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>(list.size)
        for (item in list) {
            val trimmed = item.trim()
            if (trimmed.isNotEmpty() && seen.add(trimmed.lowercase())) {
                out.add(trimmed)
            }
        }
        return out
    }
}

class PreferencesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val credentialStore = CredentialStore(context)
    private val secretsFlow = MutableStateFlow<StoredSecrets?>(null)
    private val configMutex = Mutex()

    private object Keys {
        val PROFILE_JSON = stringPreferencesKey("user_profile_json")
        val PROFILE_VERSION = longPreferencesKey("user_profile_version")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val DIRECT_BASE_URL = stringPreferencesKey("direct_base_url")
        val DIRECT_MODEL = stringPreferencesKey("direct_model")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val LEGACY_PLAIN_API_KEY = stringPreferencesKey("direct_api_key")
        val PANTRY_JSON = stringPreferencesKey("persisted_pantry_json")
        val RECENT_MODE = stringPreferencesKey("recent_recipe_mode")
        val RECENT_RECIPES_JSON = stringPreferencesKey("recent_recipes_json")
        val FAVORITE_RECIPES_JSON = stringPreferencesKey("favorite_recipes_json")
        val SHOPPING_LIST_JSON = stringPreferencesKey("shopping_list_json")
        val COOKED_DISHES_JSON = stringPreferencesKey("cooked_dishes_json")
        val CHEF_SESSIONS_JSON = stringPreferencesKey("chef_chat_sessions_json")
        val AUTO_SPEAK_STEPS = booleanPreferencesKey("cook_auto_speak_steps")
        val LIKED_DISHES_JSON = stringPreferencesKey("liked_dishes_manual_json")
        val USE_TASTE_WEIGHT = booleanPreferencesKey("use_taste_preference_weight")
        val DIRECT_REASONING_EFFORT = stringPreferencesKey("direct_reasoning_effort")
        val DIRECT_PROTOCOL_CACHE_JSON = stringPreferencesKey("direct_protocol_cache_json")
    }

    val themeMode: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { AppThemeMode.valueOf(raw) }.getOrNull()
        } ?: AppThemeMode.LIGHT
    }

    suspend fun saveThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun initializeSecretsAndMigrate() = configMutex.withLock {
        var currentSecrets = credentialStore.loadSecrets()
        context.dataStore.edit { prefs ->
            val legacyKey = prefs[Keys.LEGACY_PLAIN_API_KEY]?.trim().orEmpty()
            if (legacyKey.isNotEmpty()) {
                if (currentSecrets.directApiKey.isEmpty()) {
                    currentSecrets = currentSecrets.copy(directApiKey = legacyKey)
                    credentialStore.saveSecrets(currentSecrets)
                }
                prefs.remove(Keys.LEGACY_PLAIN_API_KEY)
            }
        }
        secretsFlow.value = currentSecrets
    }

    val profileState: Flow<ProfileLoadState> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.PROFILE_JSON]
        val ver = prefs[Keys.PROFILE_VERSION] ?: 1L
        if (raw.isNullOrBlank()) {
            ProfileLoadState.Ready(UserProfile(), ver)
        } else {
            runCatching {
                val decoded = json.decodeFromString<UserProfile>(raw)
                val sanitized = decoded.copy(
                    allergens = ProfileMutations.dedupCaseInsensitive(decoded.allergens),
                    excludedFoods = ProfileMutations.dedupCaseInsensitive(decoded.excludedFoods),
                    maxMinutes = decoded.maxMinutes.coerceIn(5, 240)
                )
                ProfileLoadState.Ready(sanitized, ver)
            }.getOrElse {
                ProfileLoadState.Error("本地口味与过敏原档案读取异常，请重新确认后再生成菜谱")
            }
        }
    }

    val connectionConfig: Flow<ConnectionConfig?> = combine(
        context.dataStore.data,
        secretsFlow
    ) { prefs, secrets ->
        if (secrets == null) return@combine null
        val mode = prefs[Keys.CONNECTION_MODE]?.let {
            runCatching { ConnectionMode.valueOf(it) }.getOrNull()
        } ?: ConnectionMode.LOCAL_BACKEND
        val reasoningEffort = prefs[Keys.DIRECT_REASONING_EFFORT]?.let {
            runCatching { DirectReasoningEffort.valueOf(it) }.getOrNull()
        } ?: DirectReasoningEffort.LOW
        ConnectionConfig(
            mode = mode,
            backendUrl = prefs[Keys.BACKEND_URL]?.ifBlank { null } ?: "http://127.0.0.1:18790",
            lanToken = secrets.lanToken,
            directBaseUrl = prefs[Keys.DIRECT_BASE_URL]?.ifBlank { null } ?: "https://api.openai.com/v1",
            directApiKey = secrets.directApiKey,
            directModel = prefs[Keys.DIRECT_MODEL]?.ifBlank { null } ?: "gpt-6.2-sol",
            directReasoningEffort = reasoningEffort
        )
    }

    /** 在 DataStore 单一事务内原子读取并修改档案；若原档案已损坏则中止写入避免误清过敏原。 */
    suspend fun updateProfileAtomic(transform: (UserProfile) -> UserProfile): Long? {
        var savedVersion: Long? = null
        context.dataStore.edit { prefs ->
            val raw = prefs[Keys.PROFILE_JSON]
            val current = if (raw.isNullOrBlank()) {
                UserProfile()
            } else {
                runCatching { json.decodeFromString<UserProfile>(raw) }.getOrNull() ?: return@edit
            }
            val updated = transform(current).let { p ->
                p.copy(
                    allergens = ProfileMutations.dedupCaseInsensitive(p.allergens),
                    excludedFoods = ProfileMutations.dedupCaseInsensitive(p.excludedFoods),
                    maxMinutes = p.maxMinutes.coerceIn(5, 240)
                )
            }
            val nextVer = (prefs[Keys.PROFILE_VERSION] ?: 1L) + 1L
            prefs[Keys.PROFILE_JSON] = json.encodeToString(updated)
            prefs[Keys.PROFILE_VERSION] = nextVer
            savedVersion = nextVer
        }
        return savedVersion
    }

    suspend fun resetCorruptedProfile() {
        context.dataStore.edit { prefs ->
            val nextVer = (prefs[Keys.PROFILE_VERSION] ?: 1L) + 1L
            prefs[Keys.PROFILE_JSON] = json.encodeToString(UserProfile())
            prefs[Keys.PROFILE_VERSION] = nextVer
        }
    }

    suspend fun saveConnectionConfig(config: ConnectionConfig) = configMutex.withLock {
        val newSecrets = StoredSecrets(
            directApiKey = config.directApiKey.trim(),
            lanToken = config.lanToken.trim()
        )
        // 先加密落盘，再原子提交 DataStore，最后发布内存态，杜绝“新凭据 + 旧地址”错配快照
        credentialStore.saveSecrets(newSecrets)
        context.dataStore.edit { prefs ->
            prefs[Keys.CONNECTION_MODE] = config.mode.name
            prefs[Keys.BACKEND_URL] = config.backendUrl.trim().ifBlank { "http://127.0.0.1:18790" }
            prefs[Keys.DIRECT_BASE_URL] = config.directBaseUrl.trim().ifBlank { "https://api.openai.com/v1" }
            prefs[Keys.DIRECT_MODEL] = config.directModel.trim().ifBlank { "gpt-6.2-sol" }
            prefs[Keys.DIRECT_REASONING_EFFORT] = config.directReasoningEffort.name
            prefs.remove(Keys.LEGACY_PLAIN_API_KEY)
        }
        secretsFlow.value = newSecrets
    }

    val favoriteRecipes: Flow<List<Recipe>> = context.dataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_RECIPES_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<Recipe>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val shoppingList: Flow<List<ShoppingItem>> = context.dataStore.data.map { prefs ->
        prefs[Keys.SHOPPING_LIST_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<ShoppingItem>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val cookedDishes: Flow<List<CookedDishRecord>> = context.dataStore.data.map { prefs ->
        prefs[Keys.COOKED_DISHES_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<CookedDishRecord>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val chefSessions: Flow<List<ChefChatSession>> = context.dataStore.data.map { prefs ->
        prefs[Keys.CHEF_SESSIONS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<ChefChatSession>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val autoSpeakSteps: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_SPEAK_STEPS] ?: false
    }

    suspend fun loadSavedPantry(): List<PersistedIngredient> {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.PANTRY_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<PersistedIngredient>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun savePantry(items: List<PersistedIngredient>) {
        context.dataStore.edit { prefs ->
            // Meal size is checked when recommending. The basket must round-trip every saved row.
            prefs[Keys.PANTRY_JSON] = json.encodeToString(items)
        }
    }

    suspend fun loadRecentRecipes(): Pair<MealComboMode, List<Recipe>> {
        val prefs = context.dataStore.data.first()
        val mode = MealComboMode.entries.firstOrNull { it.name == prefs[Keys.RECENT_MODE] } ?: MealComboMode.SINGLE
        return mode to (prefs[Keys.RECENT_RECIPES_JSON]?.let { raw ->
            runCatching {
                RecipeNormalizer.normalizeRecipes(json.decodeFromString<List<Recipe>>(raw))
            }.getOrNull()
        } ?: emptyList())
    }

    suspend fun saveRecentRecipes(recipes: List<Recipe>, mode: MealComboMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RECENT_MODE] = mode.name
            prefs[Keys.RECENT_RECIPES_JSON] = json.encodeToString(recipes.take(10))
        }
    }

    suspend fun updateFavoriteRecipesAtomic(transform: (List<Recipe>) -> List<Recipe>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_RECIPES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<Recipe>>(raw) }.getOrNull()
            } ?: emptyList()
            prefs[Keys.FAVORITE_RECIPES_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateShoppingListAtomic(transform: (List<ShoppingItem>) -> List<ShoppingItem>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SHOPPING_LIST_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<ShoppingItem>>(raw) }.getOrNull()
            } ?: emptyList()
            prefs[Keys.SHOPPING_LIST_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateCookedDishesAtomic(transform: (List<CookedDishRecord>) -> List<CookedDishRecord>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.COOKED_DISHES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<CookedDishRecord>>(raw) }.getOrNull()
            } ?: emptyList()
            prefs[Keys.COOKED_DISHES_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateChefSessionsAtomic(transform: (List<ChefChatSession>) -> List<ChefChatSession>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CHEF_SESSIONS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<ChefChatSession>>(raw) }.getOrNull()
            } ?: emptyList()
            prefs[Keys.CHEF_SESSIONS_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun saveAutoSpeakSteps(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_SPEAK_STEPS] = enabled
        }
    }

    val manualLikedDishes: Flow<List<LikedDishEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.LIKED_DISHES_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<LikedDishEntry>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val useTasteWeight: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.USE_TASTE_WEIGHT] ?: true
    }

    suspend fun updateManualLikedDishesAtomic(transform: (List<LikedDishEntry>) -> List<LikedDishEntry>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LIKED_DISHES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<LikedDishEntry>>(raw) }.getOrNull()
            } ?: emptyList()
            prefs[Keys.LIKED_DISHES_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun saveUseTasteWeight(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USE_TASTE_WEIGHT] = enabled
        }
    }

    suspend fun loadDirectProtocolCache(): Map<String, String> {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.DIRECT_PROTOCOL_CACHE_JSON]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
        } ?: emptyMap()
    }

    suspend fun saveDirectProtocol(cacheKey: String, protocolName: String) {
        if (cacheKey.isBlank() || protocolName.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.DIRECT_PROTOCOL_CACHE_JSON]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            if (current[cacheKey] == protocolName) return@edit
            current[cacheKey] = protocolName
            // 最多保留最近 32 条端点协议映射
            val trimmed = if (current.size > 32) {
                current.entries.toList().takeLast(32).associate { it.key to it.value }
            } else {
                current
            }
            prefs[Keys.DIRECT_PROTOCOL_CACHE_JSON] = json.encodeToString(trimmed)
        }
    }
}
