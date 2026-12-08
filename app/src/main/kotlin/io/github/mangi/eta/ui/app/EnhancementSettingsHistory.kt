package io.github.mangi.eta.ui.app

import android.content.Context
import android.content.SharedPreferences
import io.github.mangi.eta.config.PowerAssistantTarget
import io.github.mangi.eta.config.Prefs

/** 只用于断连后的界面展示；从不作为 Hook 配置来源，也不接收离线配置修改。 */
internal class EnhancementSettingsHistory(context: Context) {
    private companion object {
        /**
         * 不在界面历史里镜像的开关。
         *
         * builtin_catalog_remote 是数据源开关（远端目录），不是界面偏好：被历史快照回写后
         * 用户点开的开关会在下次启动被默认值盖回去。
         */
        val UI_HISTORY_EXCLUDED: Set<String> = setOf(Prefs.Keys.BUILTIN_CATALOG_REMOTE)
    }

    private val snapshot = context.applicationContext.getSharedPreferences("eta_enhancement_ui_history", Context.MODE_PRIVATE)

    val hasConnected: Boolean get() = snapshot.getBoolean("has_connected", false)
    val hasUsedSystemizer: Boolean get() = snapshot.getBoolean("has_used_systemizer", false)

    fun captureConnected(preferences: SharedPreferences) {
        snapshot.edit().apply {
            putBoolean("has_connected", true)
            Prefs.Keys.BOOLEAN_DEFAULTS
                .filterKeys { it !in Prefs.Keys.LOCAL_AGENT_KEYS && it !in UI_HISTORY_EXCLUDED }
                .forEach { (key, default) ->
                putBoolean(key, preferences.getBoolean(key, default))
            }
            putString(Prefs.Keys.POWER_KEY_ASSISTANT_TARGET, Prefs.powerAssistantTarget(preferences).persistedValue)
        }.apply()
    }

    fun checked(key: String, default: Boolean): Boolean = snapshot.getBoolean(key, default)

    fun powerTarget(): PowerAssistantTarget = Prefs.powerAssistantTarget(snapshot)

    fun recordCommittedBoolean(key: String, value: Boolean) {
        if (key !in Prefs.Keys.LOCAL_AGENT_KEYS && key !in UI_HISTORY_EXCLUDED) {
            snapshot.edit().putBoolean(key, value).apply()
        }
    }

    fun recordCommittedTarget(target: PowerAssistantTarget) {
        snapshot.edit().putString(Prefs.Keys.POWER_KEY_ASSISTANT_TARGET, target.persistedValue).apply()
    }

    fun recordSystemizerUse() {
        snapshot.edit().putBoolean("has_used_systemizer", true).apply()
    }
}
