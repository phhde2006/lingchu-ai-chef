package com.lingchu.aichef.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val secretsFlow = MutableStateFlow<StoredSecrets?>(null)

    private object Keys {
        val PROFILE_JSON = stringPreferencesKey("user_profile_json")
        val PROFILE_VERSION = longPreferencesKey("user_profile_version")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val DIRECT_BASE_URL = stringPreferencesKey("direct_base_url")
        val DIRECT_MODEL = stringPreferencesKey("direct_model")
        val LEGACY_PLAIN_API_KEY = stringPreferencesKey("direct_api_key")
    }

    suspend fun initializeSecretsAndMigrate() {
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
        ConnectionConfig(
            mode = mode,
            backendUrl = prefs[Keys.BACKEND_URL]?.ifBlank { null } ?: "http://127.0.0.1:18790",
            lanToken = secrets.lanToken,
            directBaseUrl = prefs[Keys.DIRECT_BASE_URL]?.ifBlank { null } ?: "https://api.openai.com/v1",
            directApiKey = secrets.directApiKey,
            directModel = prefs[Keys.DIRECT_MODEL]?.ifBlank { null } ?: "gpt-6.2-sol"
        )
    }

    /** 在 DataStore 单一事务内原子读取并修改档案，彻底避免快速连点覆盖丢失过敏原。 */
    suspend fun updateProfileAtomic(transform: (UserProfile) -> UserProfile) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.PROFILE_JSON]?.let { raw ->
                runCatching { json.decodeFromString<UserProfile>(raw) }.getOrNull()
            } ?: UserProfile()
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
        }
    }

    suspend fun resetCorruptedProfile() {
        context.dataStore.edit { prefs ->
            val nextVer = (prefs[Keys.PROFILE_VERSION] ?: 1L) + 1L
            prefs[Keys.PROFILE_JSON] = json.encodeToString(UserProfile())
            prefs[Keys.PROFILE_VERSION] = nextVer
        }
    }

    suspend fun saveConnectionConfig(config: ConnectionConfig) {
        val newSecrets = StoredSecrets(
            directApiKey = config.directApiKey.trim(),
            lanToken = config.lanToken.trim()
        )
        credentialStore.saveSecrets(newSecrets)
        secretsFlow.value = newSecrets

        context.dataStore.edit { prefs ->
            prefs[Keys.CONNECTION_MODE] = config.mode.name
            prefs[Keys.BACKEND_URL] = config.backendUrl.trim().ifBlank { "http://127.0.0.1:18790" }
            prefs[Keys.DIRECT_BASE_URL] = config.directBaseUrl.trim().ifBlank { "https://api.openai.com/v1" }
            prefs[Keys.DIRECT_MODEL] = config.directModel.trim().ifBlank { "gpt-6.2-sol" }
            prefs.remove(Keys.LEGACY_PLAIN_API_KEY)
        }
    }
}
