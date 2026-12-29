package com.lingchu.aichef.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lingchu.aichef.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
    private val snapshots = ConnectionSnapshots(::readConnection, ::writeConnection)
    val connectionConfig = snapshots.current

    private object Keys {
        val PROFILE_JSON = stringPreferencesKey("user_profile_json")
        val PROFILE_VERSION = longPreferencesKey("user_profile_version")
        val CONNECTION_V2 = stringPreferencesKey("connection_v2_enc")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val DIRECT_BASE_URL = stringPreferencesKey("direct_base_url")
        val DIRECT_MODEL = stringPreferencesKey("direct_model")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val LEGACY_PLAIN_API_KEY = stringPreferencesKey("direct_api_key")
        val TIMERS_JSON = stringPreferencesKey("cooking_timers_v1")
        val COOKING_PROGRESS = stringPreferencesKey("cooking_progress_v1")
        val PANTRY_JSON = stringPreferencesKey("persisted_pantry_json")
        val PANTRY_REVISION = longPreferencesKey("pantry_revision")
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

    suspend fun initializeSecretsAndMigrate() = snapshots.initialize()

    private suspend fun readConnection(): ConnectionConfig {
        val prefs = context.dataStore.data.first()
        prefs[Keys.CONNECTION_V2]?.let { return credentialStore.open(it) }
        val legacy = credentialStore.legacy()
        val defaults = ConnectionConfig()
        val config = defaults.copy(
            mode = prefs[Keys.CONNECTION_MODE]?.let(ConnectionMode::valueOf) ?: defaults.mode,
            backendUrl = prefs[Keys.BACKEND_URL]?.ifBlank { null } ?: defaults.backendUrl,
            lanToken = legacy.lanToken,
            directBaseUrl = prefs[Keys.DIRECT_BASE_URL]?.ifBlank { null } ?: defaults.directBaseUrl,
            directApiKey = legacy.directApiKey.ifEmpty { prefs[Keys.LEGACY_PLAIN_API_KEY]?.trim().orEmpty() },
            directModel = prefs[Keys.DIRECT_MODEL]?.ifBlank { null } ?: defaults.directModel,
            directReasoningEffort = prefs[Keys.DIRECT_REASONING_EFFORT]?.let(DirectReasoningEffort::valueOf)
                ?: defaults.directReasoningEffort
        )
        // No KeyStore access is needed on a clean install for offline cooking.
        if (config != defaults || prefs[Keys.LEGACY_PLAIN_API_KEY] != null) writeConnection(config)
        return config
    }

    private suspend fun writeConnection(config: ConnectionConfig) {
        val sealed = credentialStore.seal(config)
        check(credentialStore.open(sealed) == config)
        context.dataStore.edit { prefs ->
            prefs[Keys.CONNECTION_V2] = sealed
            prefs.remove(Keys.LEGACY_PLAIN_API_KEY)
            prefs.remove(Keys.CONNECTION_MODE)
            prefs.remove(Keys.BACKEND_URL)
            prefs.remove(Keys.DIRECT_BASE_URL)
            prefs.remove(Keys.DIRECT_MODEL)
            prefs.remove(Keys.DIRECT_REASONING_EFFORT)
        }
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

    suspend fun saveConnectionConfig(config: ConnectionConfig) = snapshots.save(config)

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

    val galleryUnreadable: Flow<Boolean> = context.dataStore.data.map { it[Keys.COOKED_DISHES_JSON] }
        .distinctUntilChanged().map { raw ->
            raw != null && runCatching { json.decodeFromString<List<CookedDishRecord>>(raw) }.isFailure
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

    private fun decodeProgress(raw: String?): CookingProgress? = raw?.let {
        runCatching { json.decodeFromString<CookingProgress>(it).validOrNull() }.getOrNull()
    }

    internal val cookingProgress = context.dataStore.data.map { it[Keys.COOKING_PROGRESS] }
        .distinctUntilChanged().map(::decodeProgress)

    internal suspend fun saveCookingProgress(progress: CookingProgress) {
        context.dataStore.edit { it[Keys.COOKING_PROGRESS] = json.encodeToString(progress) }
    }

    internal suspend fun clearCookingProgress(recipe: Recipe) {
        context.dataStore.edit { prefs ->
            if (decodeProgress(prefs[Keys.COOKING_PROGRESS])?.belongsTo(recipe) == true) {
                prefs.remove(Keys.COOKING_PROGRESS)
            }
        }
    }

    suspend fun loadTimers(): List<SavedTimer> =
        context.dataStore.data.first()[Keys.TIMERS_JSON]?.let { json.decodeFromString<List<SavedTimer>>(it) }.orEmpty()

    suspend fun saveTimers(timers: List<SavedTimer>) {
        context.dataStore.edit { prefs ->
            if (timers.isEmpty()) prefs.remove(Keys.TIMERS_JSON)
            else prefs[Keys.TIMERS_JSON] = json.encodeToString(timers)
        }
    }

    private fun Preferences.readPantry() = PantrySnapshot(
        this[Keys.PANTRY_REVISION] ?: 0L,
        this[Keys.PANTRY_JSON]?.let { json.decodeFromString<List<PersistedIngredient>>(it) }.orEmpty()
    )

    // 旧数据没有版本号。仅食材内容变化时递增，其他设置和计时写入无需重新解析。
    internal val pantry = context.dataStore.data.distinctUntilChanged { old, new ->
        old[Keys.PANTRY_REVISION] == new[Keys.PANTRY_REVISION] && old[Keys.PANTRY_JSON] == new[Keys.PANTRY_JSON]
    }.map { it.readPantry() }

    private fun MutablePreferences.writePantry(current: PantrySnapshot, rows: List<PersistedIngredient>) {
        if (rows == current.rows) return
        this[Keys.PANTRY_JSON] = json.encodeToString(rows)
        this[Keys.PANTRY_REVISION] = current.revision + 1
    }

    internal suspend fun editPantry(
        transform: (List<PersistedIngredient>) -> List<PersistedIngredient>
    ): PantrySnapshot = context.dataStore.edit { prefs ->
        val current = prefs.readPantry()
        prefs.writePantry(current, transform(current.rows))
    }.readPantry()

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

    private fun Preferences.readShoppingList() = this[Keys.SHOPPING_LIST_JSON]?.let {
        json.decodeFromString<List<ShoppingItem>>(it)
    }.orEmpty()

    internal suspend fun addRecipeNeeds(recipes: List<Recipe>): Boolean {
        var saved = false
        context.dataStore.edit { prefs ->
            val cart = prefs.readShoppingList()
            // 加购前核对其他窗口刚刚导入的主料。只买用户点选时看到的缺料。
            val selected = prefs.readPantry().rows.filterNot { it.omitted }
                .mapTo(hashSetOf()) { SafetyFilter.cleanIngredientKey(it.name) }
            val needs = recipes.map { recipe ->
                recipe.copy(missingIngredients = recipe.missingIngredients.filterNot {
                    SafetyFilter.cleanIngredientKey(it) in selected
                })
            }
            val next = ShoppingListMutations.addRecipeNeeds(cart, needs) ?: return@edit
            if (next != cart) prefs[Keys.SHOPPING_LIST_JSON] = json.encodeToString(next)
            saved = true
        }
        return saved
    }

    /** 购物行和食材篮一起提交。返回 null 说明清单空间不足，未写入任何改动。 */
    internal suspend fun commitPurchase(
        displayed: List<ShoppingItem>,
        undo: PurchasedTransfer?
    ): Pair<PurchasedTransfer, PantrySnapshot>? {
        var result: PurchasedTransfer? = null
        val committed = context.dataStore.edit { prefs ->
            val pantry = prefs.readPantry()
            val basket = pantry.rows
            val current = prefs.readShoppingList()
            val transfer = undo ?: PurchasedTransfer.plan(basket, current, displayed)
            val nextList = if (undo != null) undo.restoreList(current) ?: return@edit
                else current - transfer.purchased.toSet()
            val nextBasket = undo?.undoBasket(basket) ?: transfer.addTo(basket)
            prefs.writePantry(pantry, nextBasket)
            prefs[Keys.SHOPPING_LIST_JSON] = json.encodeToString(nextList)
            result = transfer
        }
        return result?.let { it to committed.readPantry() }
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
                json.decodeFromString<List<CookedDishRecord>>(raw)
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
