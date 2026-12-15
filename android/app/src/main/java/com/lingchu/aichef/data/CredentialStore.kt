package com.lingchu.aichef.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.util.AtomicFile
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
    private val atomicSecretFile = AtomicFile(secretFile)
    private val mutex = Mutex()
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

    suspend fun loadSecrets(): StoredSecrets = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!secretFile.exists()) return@withLock StoredSecrets()
            runCatching {
                val existingKey = getExistingKey() ?: error("keystore key missing")
                val rawText = atomicSecretFile.readFully().toString(Charsets.UTF_8).trim()
                val combined = Base64.decode(rawText, Base64.NO_WRAP)
                require(combined.size > GCM_IV_BYTES) { "invalid encrypted payload" }
                val iv = combined.copyOfRange(0, GCM_IV_BYTES)
                val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, existingKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plain = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
                json.decodeFromString<StoredSecrets>(plain)
            }.getOrElse {
                // 保留密文文件，避免偶发 Keystore 暂不可用导致用户凭据永久丢失
                StoredSecrets()
            }
        }
    }

    suspend fun saveSecrets(secrets: StoredSecrets) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (secrets.directApiKey.isBlank() && secrets.lanToken.isBlank()) {
                atomicSecretFile.delete()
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
            val encodedBytes = Base64.encodeToString(combined, Base64.NO_WRAP).toByteArray(Charsets.UTF_8)
            val fos = atomicSecretFile.startWrite()
            try {
                fos.write(encodedBytes)
                atomicSecretFile.finishWrite(fos)
            } catch (t: Throwable) {
                atomicSecretFile.failWrite(fos)
                throw t
            }
        }
    }
}
