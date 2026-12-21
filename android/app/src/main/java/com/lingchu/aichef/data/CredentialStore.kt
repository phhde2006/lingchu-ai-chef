package com.lingchu.aichef.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class StoredSecrets(
    val directApiKey: String = "",
    val lanToken: String = ""
) {
    override fun toString(): String = "StoredSecrets(redacted)"
}

/** Only publish a complete, committed pair. A failed load locks writes until a successful retry. */
internal class ConnectionSnapshots(
    private val load: suspend () -> ConnectionConfig,
    private val commit: suspend (ConnectionConfig) -> Unit
) {
    private val mutex = Mutex()
    private val loaded = MutableStateFlow<ConnectionConfig?>(null)
    val current = loaded.asStateFlow()

    suspend fun initialize() = mutex.withLock {
        loaded.value = null
        loaded.value = load()
    }

    suspend fun save(next: ConnectionConfig) = mutex.withLock {
        checkNotNull(loaded.value) { "请先恢复连接配置" }
        commit(next)
        loaded.value = next
    }
}

internal class CredentialStore(context: Context) {
    private val secretFile = File(context.noBackupFilesDir, "lingchu_secrets_v1.enc")
    private val atomicSecretFile = AtomicFile(secretFile)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "lingchu_aes_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    /** Migration only. A missing key or corrupt file must never be interpreted as a blank credential. */
    suspend fun legacy(): StoredSecrets = withContext(Dispatchers.IO) {
        if (!secretFile.exists() && !File(secretFile.path + ".bak").exists()) return@withContext StoredSecrets()
        val text = atomicSecretFile.readFully().toString(Charsets.UTF_8).trim()
        json.decodeFromString<StoredSecrets>(decrypt(text, legacy = true))
    }

    private fun decrypt(text: String, legacy: Boolean): String {
        val existingKey = getExistingKey() ?: error("keystore key missing")
        val combined = Base64.decode(text, Base64.NO_WRAP)
        require(combined.size > GCM_IV_BYTES) { "invalid encrypted payload" }
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, existingKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (!legacy) cipher.updateAAD("lingchu.connection.v2".toByteArray())
        return cipher.doFinal(combined, GCM_IV_BYTES, combined.size - GCM_IV_BYTES).toString(Charsets.UTF_8)
    }

    suspend fun open(text: String): ConnectionConfig = withContext(Dispatchers.IO) {
        json.decodeFromString<ConnectionConfig>(decrypt(text, legacy = false))
    }

    suspend fun seal(config: ConnectionConfig): String = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD("lingchu.connection.v2".toByteArray())
        check(cipher.iv.size == GCM_IV_BYTES)
        val bytes = cipher.iv + cipher.doFinal(json.encodeToString(config).toByteArray())
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
