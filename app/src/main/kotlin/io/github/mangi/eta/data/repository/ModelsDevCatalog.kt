package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.ModelSource
import io.github.mangi.eta.data.model.ProviderSetting
import io.github.mangi.eta.data.model.ProviderSourceTypes
import java.io.FileNotFoundException
import java.util.UUID
import java.util.zip.GZIPInputStream
import org.json.JSONObject

/**
 * models.dev 目录（随包分发的 gzip 快照）。
 *
 * 用途：内置服务商第一次接入时，除了仓库自带的官方模型清单，还能用这份社区目录补齐
 * 上下文长度、模态、工具调用与推理标记。只在「该服务商还没有任何模型」时作为种子使用，
 * 不覆盖用户已经手工维护的列表。
 */
internal object ModelsDevCatalog {
    private const val ASSET = "catalog/models-dev-api.json.gzip"
    private const val MAX_MODELS_PER_PROVIDER = 200

    /** 我们内置的 sourceType → models.dev 的 provider id；对不上的返回 null。 */
    private fun catalogKey(provider: ProviderSetting): String? = when (provider.sourceType) {
        ProviderSourceTypes.OPENAI -> "openai"
        ProviderSourceTypes.XAI -> "xai"
        ProviderSourceTypes.ANTHROPIC -> "anthropic"
        ProviderSourceTypes.DEEPSEEK -> "deepseek"
        ProviderSourceTypes.MOONSHOT -> "moonshotai"
        ProviderSourceTypes.MINIMAX -> "minimax"
        ProviderSourceTypes.STEPFUN -> "stepfun"
        ProviderSourceTypes.SILICONFLOW -> "siliconflow"
        ProviderSourceTypes.OPENROUTER -> "openrouter"
        ProviderSourceTypes.BAILIAN -> "alibaba"
        ProviderSourceTypes.MIMO -> "xiaomi"
        else -> null
    }

    fun modelsForProvider(context: Context, provider: ProviderSetting): List<Model> {
        val key = catalogKey(provider) ?: return emptyList()
        val root = runCatching { load(context) }.getOrNull() ?: return emptyList()
        val entry = root.optJSONObject(key) ?: return emptyList()
        val models = entry.optJSONObject("models") ?: return emptyList()
        val result = ArrayList<Model>()
        val names = models.keys()
        while (names.hasNext() && result.size < MAX_MODELS_PER_PROVIDER) {
            val id = names.next()
            val raw = models.optJSONObject(id) ?: continue
            result += toModel(provider, id, raw, result.size)
        }
        return result
    }

    private fun toModel(provider: ProviderSetting, id: String, raw: JSONObject, index: Int): Model {
        val limit = raw.optJSONObject("limit")
        val contextWindow = limit?.optInt("context") ?: 0
        val modalities = raw.optJSONObject("modalities")
        val input = modalities?.optJSONArray("input").toStringList().ifEmpty { listOf(Model.TEXT_MODALITY) }
        val output = modalities?.optJSONArray("output").toStringList().ifEmpty { listOf(Model.TEXT_MODALITY) }
        return Model(
            id = UUID.randomUUID().toString(),
            modelId = id,
            displayName = raw.optString("name").ifBlank { id },
            ownedBy = provider.sourceType,
            isBuiltIn = false,
            sortOrder = index,
            contextWindow = contextWindow.takeIf { it > 0 },
            inputModalities = input,
            outputModalities = output,
            attachment = if (raw.has("attachment")) raw.optBoolean("attachment") else null,
            toolCall = if (raw.has("tool_call")) raw.optBoolean("tool_call") else null,
            reasoning = if (raw.has("reasoning")) raw.optBoolean("reasoning") else null,
            supportsTemperature = if (raw.has("temperature")) raw.optBoolean("temperature") else null,
            source = ModelSource.CATALOG,
        )
    }

    private fun load(context: Context): JSONObject {
        val stream = try {
            context.assets.open(ASSET)
        } catch (missing: FileNotFoundException) {
            return JSONObject()
        }
        return stream.use { raw ->
            GZIPInputStream(raw).bufferedReader().use { reader ->
                JSONObject(reader.readText())
            }
        }
    }

    private fun org.json.JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val values = ArrayList<String>(length())
        for (index in 0 until length()) {
            optString(index).trim().takeIf { it.isNotEmpty() }?.let(values::add)
        }
        return values
    }
}
