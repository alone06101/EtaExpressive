package io.github.mangi.eta.agent.github

import android.content.Context

/**
 * GitHub 账号与访问令牌的本地存储。
 *
 * 存应用私有 SharedPreferences：不上传、不写日志，解除绑定时整份清除。
 * 令牌同时可以推进 Linux 终端（[GitHubTerminalSync]），那一步由调用方显式触发。
 */
internal object GitHubAccountManager {
    private const val STORE = "github_account"
    private const val KEY_LOGIN = "login"
    private const val KEY_LINKED_AT = "linked_at"

    data class Account(val login: String, val token: String, val linkedAtMillis: Long)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    fun account(context: Context): Account? {
        val prefs = prefs(context)
        val login = prefs.getString(KEY_LOGIN, "").orEmpty()
        // token 由 GitHubTokenCipher 加密存放（AndroidKeyStore + AES-GCM），旧明文会自动迁移。
        val token = GitHubTokenCipher.read(context)
        if (login.isBlank() || token.isBlank()) return null
        return Account(login, token, prefs.getLong(KEY_LINKED_AT, 0L))
    }

    fun save(context: Context, login: String, token: String) {
        GitHubTokenCipher.write(context, token)
        prefs(context).edit()
            .putString(KEY_LOGIN, login)
            .putLong(KEY_LINKED_AT, System.currentTimeMillis())
            .apply()
    }

    fun clear(context: Context) {
        GitHubTokenCipher.write(context, "")
        prefs(context).edit().clear().apply()
    }
}
