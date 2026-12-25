package io.github.mangi.eta.agent.community

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommunityPromptSourceTest {
    private val indexUrl = CommunityPromptUrls.normalizeIndexUrl("https://example.com/c/index.json")

    @Test
    fun resolvesRelativePathsAgainstIndexDirectory() {
        val resolved = CommunityPromptUrls.resolve(indexUrl, "presets/concise.json")
        assertEquals("https://example.com/c/presets/concise.json", resolved.toString())
    }

    @Test
    fun rejectsNonHttpsAndUnsafePaths() {
        listOf(
            "http://example.com/index.json",
            "https://example.com/index.txt",
            "not a url",
        ).forEach { raw ->
            try {
                CommunityPromptUrls.normalizeIndexUrl(raw)
                fail("应当报错：$raw")
            } catch (expected: CommunityPromptException) {
                assertTrue(expected.message.orEmpty().isNotBlank())
            }
        }
        listOf("../escape.json", "/abs.json", "https://evil/x.json", "a/b.txt", "a//b.json").forEach { path ->
            try {
                CommunityPromptUrls.resolve(indexUrl, path)
                fail("应当报错：$path")
            } catch (expected: CommunityPromptException) {
                assertTrue(expected.message.orEmpty().isNotBlank())
            }
        }
    }

    @Test
    fun fetchesIndexAndPresetThroughClient() {
        val bodies = mapOf(
            "https://example.com/c/index.json" to """{"prompts":[{"id":"refined","name":"refined","downloadPath":"presets/refined.json"}]}""",
            "https://example.com/c/presets/refined.json" to """{"schema":2,"name":"refined","append_instructions":"先给结论"}""",
        )
        val source = CommunityPromptSource(stubClient(bodies), indexUrl)

        val entries = source.fetchIndex()
        assertEquals(1, entries.size)
        assertEquals("refined", entries.single().id)
        assertTrue(source.fetchPreset(entries.single()).contains("先给结论"))
    }

    @Test
    fun failsOnHttpErrorAndOversizedBody() {
        val errorSource = CommunityPromptSource(
            stubClient(emptyMap(), code = 404, body = "missing"),
            indexUrl,
        )
        try {
            errorSource.fetchIndex()
            fail("404 应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("HTTP 404"))
        }

        val huge = "x".repeat(600 * 1024)
        val hugeSource = CommunityPromptSource(stubClient(mapOf(indexUrl.toString() to huge)), indexUrl)
        try {
            hugeSource.fetchIndex()
            fail("超限响应应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("响应过大"))
        }
    }

    private fun stubClient(
        bodies: Map<String, String>,
        code: Int = 200,
        body: String? = null,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val url = chain.request().url.toString()
            val text = body ?: bodies[url] ?: ""
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("stub")
                .body(text.toResponseBody("application/json".toMediaType()))
                .build()
        }
        .build()
}
