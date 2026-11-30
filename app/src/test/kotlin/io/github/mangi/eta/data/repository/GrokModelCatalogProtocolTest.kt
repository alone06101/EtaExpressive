package io.github.mangi.eta.data.repository

import io.github.mangi.eta.data.model.Model
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Grok 目录的协议声明必须和「当前连接用的协议」比，而不是写死 chat_completions。
 *
 * 现场：xAI 订阅目录里每个可见模型都声明 responses，旧判定一律不认，全灭之后抛
 * 「当前订阅连接不使用目录指定的模型协议」。
 */
class GrokModelCatalogProtocolTest {

    private fun decode(json: JsonObject) = Model(
        id = "model-" + (json["id"]?.jsonPrimitive?.content ?: "unknown"),
        modelId = json["id"]?.jsonPrimitive?.content.orEmpty(),
        displayName = json["name"]?.jsonPrimitive?.content ?: "unnamed",
    )

    private fun entries(raw: String): JsonArray =
        Json.parseToJsonElement(raw) as JsonArray

    @Test
    fun chatCompletionsConnectionRejectsResponsesOnlyCatalogWithTheDeclaredValue() {
        val catalog = entries("""[{"id":"grok-4","apiBackend":"responses","name":"Grok 4"}]""")
        val failure = assertThrows(IllegalArgumentException::class.java) {
            GrokModelCatalog.parse(catalog, ::decode)
        }
        val message = failure.message.orEmpty()
        assertTrue(message.contains("responses"))
        assertTrue(message.contains("chat_completions"))
    }

    @Test
    fun responsesConnectionImportsResponsesCatalog() {
        val catalog = entries("""[{"id":"grok-4","apiBackend":"responses","name":"Grok 4"}]""")
        val models = GrokModelCatalog.parse(catalog, ::decode, GrokModelCatalog.RESPONSES_BACKENDS)
        assertEquals(1, models.size)
        assertEquals("Grok 4", models[0].displayName)
    }

    @Test
    fun mixedCatalogKeepsTheMatchingProtocolAndCountsTheRest() {
        var skipped = -1
        val catalog = entries(
            """[{"id":"a","apiBackend":"chat_completions","name":"A"},""" +
                """{"id":"b","apiBackend":"responses","name":"B"}]""",
        )
        val models = GrokModelCatalog.parse(
            entries = catalog,
            decode = ::decode,
            onUnsupportedProtocols = { skipped = it },
        )
        assertEquals(1, models.size)
        assertEquals("a", models[0].modelId)
        assertEquals(1, skipped)
    }

    @Test
    fun missingBackendFieldStaysImportable() {
        val catalog = entries("""[{"id":"grok-code","name":"Grok Code"}]""")
        val models = GrokModelCatalog.parse(catalog, ::decode)
        assertEquals(1, models.size)
        assertEquals("grok-code", models[0].modelId)
    }
}
