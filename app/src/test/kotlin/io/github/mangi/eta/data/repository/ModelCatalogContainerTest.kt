package io.github.mangi.eta.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 各家 /models 的容器字段不一样：OpenAI 用 data，Codex 用 models，也有中转直接返回数组。
 * 目录解析必须都能吃下，否则「拉取模型」对自建服务就是必失败。
 */
class ModelCatalogContainerTest {

    @Test
    fun dataContainerIsAccepted() {
        val models = RemoteModelFetcher.parseOpenAiModels("""{"data":[{"id":"gpt-x"},{"id":"gpt-y"}]}""")
        assertEquals(listOf("gpt-x", "gpt-y"), models.map { it.modelId })
    }

    @Test
    fun modelsContainerIsAccepted() {
        val models = RemoteModelFetcher.parseOpenAiModels("""{"models":[{"id":"chat-a"}]}""")
        assertEquals(listOf("chat-a"), models.map { it.modelId })
    }

    @Test
    fun bareArrayIsAccepted() {
        val models = RemoteModelFetcher.parseOpenAiModels("""[{"id":"bare"}]""")
        assertEquals(listOf("bare"), models.map { it.modelId })
    }

    @Test
    fun errorEnvelopeStillFails() {
        // require(...) 抛的是 IllegalArgumentException，不是 error(...) 的 IllegalStateException。
        val failure = assertThrows(IllegalArgumentException::class.java) {
            RemoteModelFetcher.parseOpenAiModels("""{"error":{"message":"invalid key"}}""")
        }
        assertTrue(failure.message.orEmpty().contains("错误"))
    }

    @Test
    fun missingContainerFails() {
        assertThrows(IllegalStateException::class.java) {
            RemoteModelFetcher.parseOpenAiModels("""{"object":"list"}""")
        }
    }
}
