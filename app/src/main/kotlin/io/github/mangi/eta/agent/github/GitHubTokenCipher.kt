package io.github.mangi.eta.agent.github

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * GitHub token 的加密存储。
 *
 * 之前直接把 token 明文写进 SharedPreferences：设备被 root、或备份被导出就等于泄露。
 * 这里改用 AndroidKeyStore 里的 AES-GCM 密钥（与语音凭据同一套模式），
 * 并且兼容旧版本已经写入的明文 token——首次读取时自动迁移并删除明文。
 */
internal object GitHubTokenCipher {
    private const val KEY_ALIAS = "eta_github_token_v1"
    private const val PREFS = "github_account"
    private const val KEY_TOKEN_LEGACY = "token"
    private const val KEY_TOKEN_ENCRYPTED = "token_enc"

    fun read(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val encrypted = prefs.getString(KEY_TOKEN_ENCRYPTED, null)
        if (!encrypted.isNullOrBlank()) {
            return runCatching { decrypt(encrypted) }.getOrDefault("")
        }
        val legacy = prefs.getString(KEY_TOKEN_LEGACY, "").orEmpty()
        if (legacy.isNotBlank()) {
            // 旧明文：能加密就迁移，失败至少不要留下第二份
            runCatching { write(context, legacy) }
            prefs.edit().remove(KEY_TOKEN_LEGACY).apply()
        }
        return legacy
    }

    fun write(context: Context, token: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (token.isBlank()) {
            prefs.edit().remove(KEY_TOKEN_ENCRYPTED).remove(KEY_TOKEN_LEGACY).apply()
            return
        }
        val encrypted = encrypt(token)
        prefs.edit().putString(KEY_TOKEN_ENCRYPTED, encrypted).remove(KEY_TOKEN_LEGACY).apply()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        require(bytes.size > 12) { "ciphertext too short" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    @Synchronized
    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }
}
