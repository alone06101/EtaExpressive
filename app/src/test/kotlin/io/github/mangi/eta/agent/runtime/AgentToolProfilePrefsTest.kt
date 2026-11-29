package io.github.mangi.eta.agent.runtime

import android.content.Context
import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.agent.model.AgentToolProfile
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.data.model.ReasoningEffort
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 工具档的「读回」链路：写进 Prefs 之后，constrain 不显式传档位也要能读到。
 *
 * 真机现场「切到纯聊天仍能执行 uname」就是这条链断在 key 上：写的时候用了模型
 * 配置条目的 UUID，读的时候用的却是 config.model（modelId），于是永远回落到 ALL。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentToolProfilePrefsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun modelConfig(providerId: String, modelId: String) = AgentModelClient.ModelConfig(
        baseUrl = "https://example.invalid/v1",
        apiKey = "test-key",
        model = modelId,
        systemPrompt = "",
        terminalTools = true,
        browserTools = true,
        thinkingEnabled = false,
        reasoningEffort = ReasoningEffort.DEFAULT,
        providerId = providerId,
    )

    private val allPermissions = AgentRuntimePolicy.Permissions(
        terminalTools = true,
        browserTools = true,
        screenTools = true,
        deviceTools = true,
        personalTools = true,
        thinking = false,
    )

    @Test
    fun profileWrittenWithModelIdIsReadBackByConstrain() {
        Prefs.initLocal(context)
        val prefs = Prefs.localAgentPreferences()
        Prefs.setToolProfile("provider-1", "deepseek-flash", AgentToolProfile.CHAT, prefs)
        try {
            val constrained = AgentRuntimePolicy.constrain(
                config = modelConfig("provider-1", "deepseek-flash"),
                permissions = allPermissions,
            )

            assertFalse(constrained.terminalTools)
            assertFalse(constrained.browserTools)
            assertFalse(constrained.screenTools)
        } finally {
            Prefs.setToolProfile("provider-1", "deepseek-flash", AgentToolProfile.ALL, prefs)
        }
    }

    @Test
    fun profileForAnotherModelDoesNotLeakAcrossModels() {
        Prefs.initLocal(context)
        val prefs = Prefs.localAgentPreferences()
        Prefs.setToolProfile("provider-1", "deepseek-flash", AgentToolProfile.CHAT, prefs)
        try {
            // 同一服务商下的另一个模型应当完全不受影响。
            val other = AgentRuntimePolicy.constrain(
                config = modelConfig("provider-1", "gpt-5"),
                permissions = allPermissions,
            )

            assertTrue(other.terminalTools)
            assertTrue(other.browserTools)
        } finally {
            Prefs.setToolProfile("provider-1", "deepseek-flash", AgentToolProfile.ALL, prefs)
        }
    }
}
