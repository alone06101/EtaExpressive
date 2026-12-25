package io.github.mangi.eta.agent.localserver

import java.io.ByteArrayInputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalChatRouterTest {
    private fun post(path: String, body: String): LocalHttpRequest =
        LocalHttpParser.read(
            ByteArrayInputStream(
                ("POST $path HTTP/1.1\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body").toByteArray(),
            ),
        )!!

    private fun get(path: String): LocalHttpRequest =
        LocalHttpParser.read(ByteArrayInputStream("GET $path HTTP/1.1\r\n\r\n".toByteArray()))!!

    @Test
    fun routesHealthModelsAndCompletions() {
        var seen: LocalOpenAiProtocol.ChatRequest? = null
        val router = LocalChatRouter(
            listModels = { listOf("m1", "m2") },
            complete = { _, req ->
                seen = req
                "hello"
            },
            newId = { "chatcmpl-test" },
        )
        assertEquals(200, router.handle(get("/health")).status)
        val models = JSONObject(router.handle(get("/v1/models")).body)
        assertEquals(2, models.getJSONArray("data").length())
        val body = """{"model":"m1","messages":[{"role":"user","content":"hi"}]}"""
        val response = router.handle(post("/v1/chat/completions", body))
        assertEquals(200, response.status)
        val json = JSONObject(response.body)
        assertEquals("hello", json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"))
        assertEquals("m1", json.getString("model"))
        assertEquals("hi", seen!!.lastUserPrompt)
    }

    @Test
    fun unknownEndpointAndBadBodyAndStreamAreRejected() {
        val router = LocalChatRouter(listModels = { listOf("m") }, complete = { _, _ -> "x" })
        assertEquals(404, router.handle(get("/v1/nope")).status)
        assertEquals(400, router.handle(post("/v1/chat/completions", "{}")).status)
        assertEquals(
            400,
            router.handle(post("/v1/chat/completions", """{"model":"m","stream":true,"messages":[{"role":"user","content":"x"}]}""")).status,
        )
    }

    @Test
    fun upstreamFailureBecomes502AndBlankModelFallsBack() {
        var calledWith = ""
        val router = LocalChatRouter(
            listModels = { listOf("first-model") },
            complete = { model, _ ->
                calledWith = model
                if (model == "first-model") error("boom") else "ok"
            },
        )
        val blank = router.handle(
            post("/v1/chat/completions", """{"messages":[{"role":"user","content":"x"}]}"""),
        )
        assertEquals(502, blank.status)
        assertEquals("first-model", calledWith)
        assertTrue(JSONObject(blank.body).getJSONObject("error").getString("message").contains("boom"))
        assertEquals(400, LocalChatRouter(listModels = { emptyList() }, complete = { _, _ -> "x" })
            .handle(post("/v1/chat/completions", """{"messages":[{"role":"user","content":"x"}]}""")).status)
    }
}
