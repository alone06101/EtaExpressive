package io.github.mangi.eta.agent.plugin.runtime

import android.content.Context

/**
 * 插件登录态的落盘位置。
 *
 * 与插件自己的 kv 存储分开：这里是「用户替这个插件登录过」的事实，
 * 卸载插件时要一起清掉，但插件代码不应该能直接读到别人的 Cookie。
 *
 * 当前只保存 Cookie 请求头字符串；未来若要按域名分别取用，再拆成结构化记录。
 */
internal object PluginAuthStore {

    private const val PREFS = "plugin_auth_sessions"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(pluginId: String) = "cookie:" + pluginId

    fun save(context: Context, pluginId: String, cookieHeader: String) {
        prefs(context).edit().putString(key(pluginId), cookieHeader).apply()
    }

    /** 返回已保存的 Cookie 请求头；没登录过时为 null。 */
    fun cookie(context: Context, pluginId: String): String? =
        prefs(context).getString(key(pluginId), null)?.takeIf { it.isNotBlank() }

    /** 该插件是否已登录（有 Cookie 即视为登录过，不校验是否过期）。 */
    fun isLoggedIn(context: Context, pluginId: String): Boolean = cookie(context, pluginId) != null

    fun clear(context: Context, pluginId: String) {
        prefs(context).edit().remove(key(pluginId)).apply()
    }
}
