package com.lingchu.aichef.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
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

class CredentialStore(context: Context) {
    private val secretFile = File(context.noBackupFilesDir, "lingchu_secrets_v1.enc")
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "lingchu_aes_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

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

    suspend fun loadSecrets(): StoredSecrets = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!secretFile.exists()) return@withLock StoredSecrets()
            runCatching {
                val combined = Base64.decode(secretFile.readText(Charsets.UTF_8).trim(), Base64.NO_WRAP)
                require(combined.size > GCM_IV_BYTES) { "invalid encrypted payload" }
                val iv = combined.copyOfRange(0, GCM_IV_BYTES)
                val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                val plain = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
                json.decodeFromString<StoredSecrets>(plain)
            }.getOrElse {
                // 若硬件密钥失效或文件损坏，安全清空损坏文件，不崩溃
                runCatching { secretFile.delete() }
                StoredSecrets()
            }
        }
    }

    suspend fun saveSecrets(secrets: StoredSecrets) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (secrets.directApiKey.isBlank() && secrets.lanToken.isBlank()) {
                if (secretFile.exists()) secretFile.delete()
                return@withLock
            }
            val plainBytes = json.encodeToString(secrets).toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainBytes)
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            val tmpFile = File(secretFile.parentFile, "${secretFile.name}.tmp")
            tmpFile.writeText(encoded, Charsets.UTF_8)
            if (!tmpFile.renameTo(secretFile)) {
                secretFile.writeText(encoded, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }
}
