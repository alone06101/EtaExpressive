package io.github.mangi.eta.data.provider

import android.content.Context
import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.OpenAiCompatibleProviderSetting
import io.github.mangi.eta.data.model.ProviderSourceTypes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * 内置提供商目录的远端覆盖层。
 *
 * 目的：让「内置列表」不必随 App 版本走 —— 服务端发一份 JSON，App 拉下来校验、缓存、合并，
 * 新模型/新提供商当天就能出现在「恢复内置提供商」里。
 *
 * 安全与降级约定（重要）：
 *  - 只接受 HTTPS；JSON 必须能解析且字段合法，任何一步失败都**保留旧缓存**，最终回落编译期常量；
 *  - 缓存带时间戳，默认 7 天有效；过期先尝试刷新，刷新失败仍用旧缓存（不让用户断网就丢内置项）；
 *  - 远端目录只负责「新增/更新」，删除仍由 [ProviderRepository.ensureBuiltInsMerged] 的清理逻辑管；
 *  - 整体开关默认关闭（[ENABLED] 默认 false），打开后才会联网。
 */
internal object BuiltinCatalogOverlay {

    /** 远端目录地址：仓库内 JSON，走 jsDelivr（国内可访问，跟随 main 分支）。 */
    private const val REMOTE_URL =
        "https://cdn.jsdelivr.net/gh/alone06101/EtaExpressive@main/catalog/builtin-providers.json"

    /** 缓存有效期。 */
    private const val MAX_AGE_MILLIS = 7L * 24L * 60L * 60L * 1000L

    private const val CACHE_DIR = "catalog"
    private const val CACHE_FILE = "builtin-providers.json"

    /** 开关：由 [ProviderRepository] 在启动时按设置注入，默认 false（不联网）。 */
    @Volatile
    var enabled: Boolean = false

    private fun cacheFile(context: Context): File =
        File(File(context.noBackupFilesDir, CACHE_DIR), CACHE_FILE)

    /**
     * 返回远端覆盖后的内置提供商定义；任何异常都回落 [BuiltinProviders.PROVIDERS]。
     * 调用方拿到的是「本次可用」的列表，不保证与磁盘缓存一致。
     */
    fun providers(context: Context): List<OpenAiCompatibleProviderSetting> {
        if (!enabled) return BuiltinProviders.PROVIDERS
        val cached = readCache(context) ?: return BuiltinProviders.PROVIDERS
        return cached.ifEmpty { BuiltinProviders.PROVIDERS }
    }

    /** 尝试刷新缓存（网络失败静默返回 false，不影响调用方）。 */
    suspend fun refresh(context: Context): Boolean {
        if (!enabled) return false
        val file = cacheFile(context)
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE_MILLIS) {
            return true
        }
        val raw = runCatching { fetch(REMOTE_URL) }.getOrNull() ?: return false
        val parsed = runCatching { parse(raw) }.getOrNull() ?: return false
        if (parsed.isEmpty()) return false
        return runCatching {
            file.parentFile?.mkdirs()
            file.writeText(raw)
            true
        }.getOrDefault(false)
    }

    private fun readCache(context: Context): List<OpenAiCompatibleProviderSetting>? {
        val file = cacheFile(context)
        if (!file.exists()) return null
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        return runCatching { parse(raw) }.getOrNull()
    }

    private fun fetch(url: String): String {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", "eta-catalog")
        return try {
            if (connection.responseCode !in 200..299) error("HTTP " + connection.responseCode)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    /** 解析远端 JSON；字段缺失或非法时整条丢弃，绝不让坏数据进库。 */
    private fun parse(raw: String): List<OpenAiCompatibleProviderSetting> {
        val root = JSONObject(raw)
        val array: JSONArray = root.optJSONArray("providers") ?: return emptyList()
        val out = ArrayList<OpenAiCompatibleProviderSetting>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            val baseUrl = item.optString("baseUrl").trim()
            if (name.isEmpty() || !baseUrl.startsWith("https://", ignoreCase = true)) continue
            val id = item.optString("id").trim().ifEmpty { "remote-" + index }
            val models = ArrayList<Model>()
            val modelArray = item.optJSONArray("models") ?: JSONArray()
            for (m in 0 until modelArray.length()) {
                val mo = modelArray.optJSONObject(m) ?: continue
                val modelId = mo.optString("modelId").trim()
                if (modelId.isEmpty()) continue
                models += Model(
                    id = UUID.randomUUID().toString(),
                    modelId = modelId,
                    displayName = mo.optString("displayName").trim().ifEmpty { modelId },
                    isEnabled = true,
                    sortOrder = m,
                    inputModalities = listOf("text"),
                )
            }
            out += OpenAiCompatibleProviderSetting(
                id = id,
                name = name,
                baseUrl = baseUrl,
                sourceType = item.optString("sourceType").trim().ifEmpty { ProviderSourceTypes.CUSTOM },
                apiKey = "",
                isEnabled = true,
                isBuiltIn = true,
                sortOrder = item.optInt("sortOrder", 500),
                models = models,
            )
        }
        return out
    }
}
