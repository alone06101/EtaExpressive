package io.github.mangi.eta.agent.localserver

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalOpenAiProtocolTest {
    @Test
    fun parsesChatRequestWithHistory() {
        val body = """{"model":"gpt-x","messages":[
            {"role":"system","content":"be nice"},
            {"role":"user","content":"first"},
            {"role":"assistant","content":"ok"},
            {"role":"user","content":"second"}
        ]}"""
        val request = LocalOpenAiProtocol.parseChatRequest(body).getOrThrow()
        assertEquals("gpt-x", request.model)
        assertEquals(4, request.messages.size)
        assertEquals("second", request.lastUserPrompt)
        assertEquals(3, request.historyBeforeLastUser.size)
        assertEquals("system", request.historyBeforeLastUser.first().role)
        assertEquals(false, request.stream)
    }

    @Test
    fun acceptsArrayContentAndRejectsBadRoles() {
        val body = """{"messages":[{"role":"user","content":[{"type":"text","text":"hi "},{"type":"image_url"},{"type":"text","text":"there"}]}]}"""
        assertEquals("hi there", LocalOpenAiProtocol.parseChatRequest(body).getOrThrow().lastUserPrompt)
        assertTrue(LocalOpenAiProtocol.parseChatRequest("""{"messages":[]}""").isFailure)
        assertTrue(LocalOpenAiProtocol.parseChatRequest("""{"messages":[{"role":"tool","content":"x"}]}""").isFailure)
        assertTrue(LocalOpenAiProtocol.parseChatRequest("not json").isFailure)
    }

    @Test
    fun writesOpenAiShapedResponses() {
        val payload = JSONObject(LocalOpenAiProtocol.chatCompletionResponse("chatcmpl-1", "m", "hello", createdSeconds = 1L, promptTokens = 2, completionTokens = 3))
        assertEquals("chat.completion", payload.getString("object"))
        assertEquals("hello", payload.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"))
        assertEquals(5, payload.getJSONObject("usage").getInt("total_tokens"))

        val models = JSONObject(LocalOpenAiProtocol.modelsResponse(listOf("a", "b", "a")))
        assertEquals(2, models.getJSONArray("data").length())
        assertEquals("a", models.getJSONArray("data").getJSONObject(0).getString("id"))
    }

    @Test
    fun errorResponseKeepsOpenAiShape() {
        val error = JSONObject(LocalOpenAiProtocol.errorResponse("invalid_request_error", "bad"))
        assertEquals("bad", error.getJSONObject("error").getString("message"))
        val list = JSONArray().put("x")
        assertEquals("x", list.getString(0))
    }
}
