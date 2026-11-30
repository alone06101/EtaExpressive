package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentHistoryRepairTest {

    private fun assistant(content: String, vararg calls: String) = JSONObject()
        .put("role", "assistant")
        .put("content", content)
        .put("tool_calls", JSONArray(calls.map { id ->
            JSONObject().put("id", id).put("type", "function")
                .put("function", JSONObject().put("name", "terminal").put("arguments", "{}"))
        }))

    private fun tool(id: String, content: String = "ok") = JSONObject()
        .put("role", "tool").put("tool_call_id", id).put("content", content)

    private fun user(content: String) = JSONObject().put("role", "user").put("content", content)

    @Test
    fun duplicatedAssistantDeclarationIsDegradedToPlainText() {
        // 现场形态：同一条 assistant 写了两遍，共用同一个 tool_call id。
        val messages = JSONArray()
            .put(user("做吧"))
            .put(assistant("明白，这两种一起做", "call_x"))
            .put(assistant("明白，这两种一起做", "call_x"))
            .put(tool("call_x"))
        val cleared = AgentHistoryRepair.apply(messages)
        assertEquals(1, cleared)
        assertFalse(messages.getJSONObject(1).has("tool_calls"))
        assertTrue(messages.getJSONObject(2).has("tool_calls"))
        assertEquals("明白，这两种一起做", messages.getJSONObject(1).getString("content"))
    }

    @Test
    fun healthyBatchStaysUntouched() {
        val messages = JSONArray()
            .put(user("go"))
            .put(assistant("", "call_a", "call_b"))
            .put(tool("call_a"))
            .put(tool("call_b"))
        assertEquals(0, AgentHistoryRepair.apply(messages))
        assertTrue(messages.getJSONObject(1).has("tool_calls"))
    }

    @Test
    fun assistantAfterDeclarationEndsTheBatchBeforeIt() {
        val messages = JSONArray()
            .put(assistant("先看一下", "call_lost"))
            .put(assistant("我换一种办法"))
            .put(user("继续"))
        assertEquals(1, AgentHistoryRepair.apply(messages))
        assertFalse(messages.getJSONObject(0).has("tool_calls"))
    }

    @Test
    fun systemPrefixIsNeverTouched() {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "sys")
                .put("tool_calls", JSONArray().put(JSONObject().put("id", "call_sys"))))
            .put(user("hi"))
        assertEquals(0, AgentHistoryRepair.apply(messages, startExclusive = 1))
        assertTrue(messages.getJSONObject(0).has("tool_calls"))
    }

    @Test
    fun trailingDeclarationWithoutResultIsDegraded() {
        val messages = JSONArray()
            .put(user("go"))
            .put(assistant("调用被中断了", "call_tail"))
        assertEquals(1, AgentHistoryRepair.apply(messages))
        assertFalse(messages.getJSONObject(1).has("tool_calls"))
    }
}
