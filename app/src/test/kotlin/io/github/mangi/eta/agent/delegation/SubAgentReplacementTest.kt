package io.github.mangi.eta.agent.delegation

import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.agent.model.AgentModelFailure
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Replacement requires exact provenance, an isolated predecessor and another provider. Not run locally. */
class SubAgentReplacementTest {
    private fun call(c: SubAgentCoordinator, name: String, args: JSONObject) = JSONObject(
        c.execute(AgentModelClient.ToolCall("id", name, args.toString())).content)

    /**
     * 等任务真正进入终态。get_task_result 的 wait_ms 是硬超时：到点就返回当前快照，
     * 在负载高的 runner 上线程调度可能晚于 1s，断言的 running 会变成偶发假红。
     * 这里改成有界轮询，判据仍是任务自己写的 state。
     */
    private fun terminal(c: SubAgentCoordinator, id: String, timeoutMs: Long = 10_000): JSONObject {
        val deadline = System.nanoTime() / 1_000_000 + timeoutMs
        while (true) {
            val snapshot = call(c, "get_task_result", JSONObject().put("task_id", id))
            if (snapshot.optString("status") !in setOf("queued", "running")) return snapshot
            if (System.nanoTime() / 1_000_000 >= deadline) return snapshot
            Thread.sleep(20)
        }
    }
    private val first = AgentModelClient.ModelConfig(baseUrl = "https://first.invalid", apiKey = "secret-one", providerId = "provider-one", model = "model-one", systemPrompt = "")
    private val second = first.copy(baseUrl = "https://second.invalid", apiKey = "secret-two", providerId = "provider-two", model = "model-two")

    @Test fun failedProviderIsNotSilentlyReplacedAndSameProviderIsRejected() {
        SubAgentCoordinator(listOf(first, first.copy(model = "same-provider"), second), executeChild = { config, _, _ ->
            if (config.providerId == "provider-one") throw AgentModelFailure("HTTP_503", true, "HTTP 503")
            "fresh evidence"
        }).use { c ->
            val old = call(c, "delegate_task", JSONObject().put("task", "inspect").put("worker", 1)).getString("task_id")
            val failed = terminal(c, old)
            assertEquals("failed", failed.getString("status"))
            assertTrue(failed.getBoolean("can_replace"))
            assertEquals("model-one", failed.getString("model"))
            assertFalse(failed.toString().contains("secret-one"))
            val args = JSONObject().put("task", "recheck only safe reads").put("replace_task_id", old)
            assertEquals("REPLACEMENT_PROVIDER_UNAVAILABLE", call(c, "delegate_task", JSONObject(args.toString()).put("worker", 2)).getString("code"))
            val newer = call(c, "delegate_task", JSONObject(args.toString()).put("worker", 3))
            assertEquals("completed", terminal(c, newer.getString("task_id")).getString("status"))
            assertEquals("failed", call(c, "get_task_result", JSONObject().put("task_id", old)).getString("status"))
        }
    }

    @Test fun healthyTaskCannotBeReplacedEvenWithDifferentWorker() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        SubAgentCoordinator(listOf(first, second), executeChild = { _, _, _ ->
            started.countDown(); release.await(); "healthy"
        }).use { c ->
            val old = call(c, "delegate_task", JSONObject().put("task", "original").put("worker", 1)).getString("task_id")
            assertTrue(started.await(2, TimeUnit.SECONDS))
            try {
                assertFalse(call(c, "get_task_result", JSONObject().put("task_id", old)).getBoolean("can_replace"))
                assertEquals("REPLACEMENT_NOT_ALLOWED", call(c, "delegate_task", JSONObject().put("task", "duplicate")
                    .put("worker", 2).put("replace_task_id", old)).getString("code"))
            } finally { release.countDown() }
        }
    }
}
