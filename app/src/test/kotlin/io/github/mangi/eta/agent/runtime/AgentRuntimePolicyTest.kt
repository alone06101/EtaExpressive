package io.github.mangi.eta.agent.runtime

import android.content.SharedPreferences
import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.agent.model.AgentToolProfile
import io.github.mangi.eta.data.model.CustomBody
import io.github.mangi.eta.data.model.ModelReasoningCapabilities
import io.github.mangi.eta.data.model.ReasoningEffort
import java.lang.reflect.Proxy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRuntimePolicyTest {
    @Test fun resumeStripsThinkingOverridesEvenWhenUiAlreadySaysOff() {
        val source = modelConfig(terminalTools = true, browserTools = true, thinking = false).copy(
            reasoningEffort = ReasoningEffort.OFF,
            extraBodyJson = """{"thinking":{"type":"enabled"},"temperature":0.2}""",
            customBody = listOf(CustomBody("reasoning_effort", JsonPrimitive("high"))),
        )
        val result = AgentRuntimePolicy.withoutOptionalThinking(source)
        assertFalse(JSONObject(result.extraBodyJson).has("thinking"))
        assertEquals(0.2, JSONObject(result.extraBodyJson).getDouble("temperature"), 0.0)
        assertTrue(result.customBody.isEmpty())
        assertEquals(ReasoningEffort.OFF, result.reasoningEffort)
    }

    @Test
    fun unavailablePreferencesFailClosed() {
        assertEquals(
            AgentRuntimePolicy.Permissions(
                terminalTools = false,
                browserTools = false,
                screenTools = false,
                thinking = false,
                virtualDisplay = false,
            ),
            AgentRuntimePolicy.permissions(null),
        )
    }

    @Test
    fun missingKeysUseConfiguredCapabilityDefaults() {
        val preferences = booleanPreferences { _, default -> default }

        assertEquals(
            AgentRuntimePolicy.Permissions(
                terminalTools = true,
                browserTools = true,
                screenTools = true,
                deviceTools = true,
                personalTools = true,
                thinking = true,
                virtualDisplay = true,
            ),
            AgentRuntimePolicy.permissions(preferences),
        )
    }

    @Test
    fun preferenceReadFailuresFailClosedForEveryCapability() {
        val preferences = booleanPreferences { _, _ -> error("remote preferences unavailable") }

        assertEquals(
            AgentRuntimePolicy.Permissions(
                terminalTools = false,
                browserTools = false,
                screenTools = false,
                thinking = false,
                virtualDisplay = false,
            ),
            AgentRuntimePolicy.permissions(preferences),
        )
    }

    @Test
    fun callerCannotEnableCapabilitiesThatRuntimeDidNotAuthorize() {
        val constrained = AgentRuntimePolicy.constrain(
            config = modelConfig(
                terminalTools = true,
                browserTools = true,
                thinking = true,
            ).copy(
                deviceTools = true,
                personalTools = true,
            ),
            permissions = AgentRuntimePolicy.Permissions(
                terminalTools = false,
                browserTools = false,
                thinking = false,
            ),
        )

        assertFalse(constrained.terminalTools)
        assertFalse(constrained.browserTools)
        assertFalse(constrained.thinkingEnabled)
        assertEquals(ReasoningEffort.OFF, constrained.reasoningEffort)
        assertFalse(constrained.deviceTools)
        assertFalse(constrained.personalTools)
    }

    @Test
    fun runtimePermissionDoesNotOverrideCallerFeatureSelection() {
        val constrained = AgentRuntimePolicy.constrain(
            config = modelConfig(
                terminalTools = false,
                browserTools = true,
                thinking = false,
            ),
            permissions = AgentRuntimePolicy.Permissions(
                terminalTools = true,
                browserTools = true,
                thinking = true,
            ),
        )

        assertFalse(constrained.terminalTools)
        assertTrue(constrained.browserTools)
        assertFalse(constrained.thinkingEnabled)
    }

    @Test
    fun disabledThinkingCannotBeReenabledThroughCustomRequestBody() {
        val constrained = AgentRuntimePolicy.constrain(
            config = modelConfig(
                terminalTools = false,
                browserTools = false,
                thinking = true,
            ).copy(
                extraBodyJson = """{"thinking":{"budget_tokens":4096},"temperature":0.2}""",
                customBody = listOf(
                    CustomBody("reasoning_effort", JsonPrimitive("high")),
                    CustomBody(
                        "metadata",
                        JsonObject(
                            mapOf(
                                "enable_thinking" to JsonPrimitive(true),
                                "safe" to JsonPrimitive("kept"),
                            )
                        ),
                    ),
                ),
            ),
            permissions = AgentRuntimePolicy.Permissions(
                terminalTools = false,
                browserTools = false,
                thinking = false,
            ),
        )

        assertFalse(constrained.thinkingEnabled)
        val extra = JSONObject(constrained.extraBodyJson)
        assertFalse(extra.has("thinking"))
        assertEquals(0.2, extra.getDouble("temperature"), 0.0)
        assertEquals(listOf("metadata"), constrained.customBody.map { it.key })
        val metadata = constrained.customBody.single().value as JsonObject
        assertFalse("enable_thinking" in metadata)
        assertEquals(JsonPrimitive("kept"), metadata["safe"])
    }


    @Test
    fun toolProfileIsReadBackFromPreferencesForTheBoundModel() {
        // 端到端的最小版：写进 Prefs 后，constrain 不显式传 profile 也要能读回来。
        // 真机现场「切到纯聊天仍能执行命令」，就是这条链路断在 key 上。
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        io.github.mangi.eta.config.Prefs.initLocal(context)
        val prefs = io.github.mangi.eta.config.Prefs.localAgentPreferences()
        io.github.mangi.eta.config.Prefs.setToolProfile(
            providerId = "provider-1",
            modelId = "model-1",
            profile = AgentToolProfile.CHAT,
            preferences = prefs,
        )
        try {
            val constrained = AgentRuntimePolicy.constrain(
                config = modelConfig(terminalTools = true, browserTools = true, thinking = false)
                    .copy(providerId = "provider-1", model = "model-1"),
                permissions = AgentRuntimePolicy.Permissions(
                    terminalTools = true,
                    browserTools = true,
                    thinking = false,
                ),
            )
            assertFalse(constrained.terminalTools)
            assertFalse(constrained.browserTools)
        } finally {
            io.github.mangi.eta.config.Prefs.setToolProfile(
                providerId = "provider-1",
                modelId = "model-1",
                profile = AgentToolProfile.ALL,
                preferences = prefs,
            )
        }
    }

    @Test
    fun toolProfileOnlyNarrowsTheNextRound() {
        val allToolsOn = modelConfig(terminalTools = true, browserTools = true, thinking = false).copy(
            deviceTools = true,
            personalTools = true,
        )
        val permissions = AgentRuntimePolicy.Permissions(
            terminalTools = true,
            browserTools = true,
            screenTools = true,
            deviceTools = true,
            personalTools = true,
            thinking = false,
        )

        val chat = AgentRuntimePolicy.constrain(
            config = allToolsOn,
            permissions = permissions,
            toolProfile = AgentToolProfile.CHAT,
        )
        assertFalse(chat.terminalTools)
        assertFalse(chat.browserTools)
        assertFalse(chat.screenTools)
        assertFalse(chat.deviceTools)
        assertFalse(chat.personalTools)

        val code = AgentRuntimePolicy.constrain(
            config = allToolsOn,
            permissions = permissions,
            toolProfile = AgentToolProfile.CODE,
        )
        assertTrue(code.terminalTools)
        assertTrue(code.browserTools)
        assertFalse(code.screenTools)
        assertFalse(code.deviceTools)
        assertFalse(code.personalTools)

        val phone = AgentRuntimePolicy.constrain(
            config = allToolsOn,
            permissions = permissions,
            toolProfile = AgentToolProfile.PHONE,
        )
        assertFalse(phone.terminalTools)
        assertTrue(phone.screenTools)
        assertTrue(phone.deviceTools)
        assertTrue(phone.personalTools)
    }

    @Test
    fun toolProfileNeverReopensAToolTheUserTurnedOff() {
        val constrained = AgentRuntimePolicy.constrain(
            config = modelConfig(terminalTools = true, browserTools = true, thinking = false),
            permissions = AgentRuntimePolicy.Permissions(
                terminalTools = false,
                browserTools = true,
                thinking = false,
            ),
            toolProfile = AgentToolProfile.ALL,
        )

        assertFalse(constrained.terminalTools)
        assertTrue(constrained.browserTools)
    }

    @Test
    fun conversationChosenDepthSurvivesGlobalThinkingSwitchOff() {
        // 现场 bug：设置里关掉「默认开启思考」后，对话内手选 high/max 也点不动，
        // 表现为开关坏了。全局开关只应决定「未指定档位」时的落地值。
        val constrained = AgentRuntimePolicy.constrain(
            config = modelConfig(terminalTools = true, browserTools = true, thinking = false).copy(
                reasoningEffort = ReasoningEffort.HIGH,
            ),
            permissions = AgentRuntimePolicy.Permissions(
                terminalTools = true,
                browserTools = true,
                thinking = false,
            ),
        )

        assertEquals(ReasoningEffort.HIGH, constrained.reasoningEffort)
        assertTrue(constrained.thinkingEnabled)
    }

    @Test
    fun unspecifiedDepthStillFallsBackToOffWhenThinkingIsSwitchOff() {
        val constrained = AgentRuntimePolicy.constrain(
            config = modelConfig(terminalTools = true, browserTools = true, thinking = false).copy(
                reasoningEffort = ReasoningEffort.DEFAULT,
            ),
            permissions = AgentRuntimePolicy.Permissions(
                terminalTools = true,
                browserTools = true,
                thinking = false,
            ),
        )

        assertEquals(ReasoningEffort.OFF, constrained.reasoningEffort)
        assertFalse(constrained.thinkingEnabled)
    }

    @Test
    fun withoutOptionalThinkingDisablesReasoningButKeepsTools() {
        val constrained = AgentRuntimePolicy.withoutOptionalThinking(
            modelConfig(terminalTools = true, browserTools = true, thinking = true).copy(
                deviceTools = true,
                reasoningEffort = ReasoningEffort.HIGH,
            ),
        )
        assertTrue(constrained.terminalTools)
        assertTrue(constrained.browserTools)
        assertTrue(constrained.deviceTools)
        assertFalse(constrained.thinkingEnabled)
        assertEquals(ReasoningEffort.OFF, constrained.reasoningEffort)
    }

    @Test
    fun compressionUsesOffWhenReasoningCanBeDisabled() {
        val constrained = AgentRuntimePolicy.forCompression(
            modelConfig(terminalTools = true, browserTools = true, thinking = true).copy(
                reasoningEffort = ReasoningEffort.HIGH,
                reasoningCapabilities = ModelReasoningCapabilities(
                    supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
                    canDisable = true,
                    mandatory = false,
                ),
            ),
        )
        assertFalse(constrained.thinkingEnabled)
        assertEquals(ReasoningEffort.OFF, constrained.reasoningEffort)
        assertTrue(constrained.terminalTools)
    }

    @Test
    fun compressionUsesLowestMandatoryEffortInsteadOfChatPreference() {
        val constrained = AgentRuntimePolicy.forCompression(
            modelConfig(terminalTools = true, browserTools = false, thinking = true).copy(
                reasoningEffort = ReasoningEffort.MAX,
                reasoningCapabilities = ModelReasoningCapabilities(
                    supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    canDisable = false,
                    mandatory = true,
                ),
            ),
        )
        assertTrue(constrained.thinkingEnabled)
        assertEquals(ReasoningEffort.MINIMAL, constrained.reasoningEffort)
        assertEquals(
            listOf(
                ReasoningEffort.MINIMAL,
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX,
            ),
            AgentRuntimePolicy.compressionEffortLadder(
                modelConfig(terminalTools = true, browserTools = false, thinking = true).copy(
                    reasoningCapabilities = ModelReasoningCapabilities(
                        supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                        canDisable = false,
                        mandatory = true,
                    ),
                ),
            ),
        )
    }

    @Test
    fun withoutOptionalThinkingKeepsMandatoryReasoning() {
        val source = modelConfig(terminalTools = true, browserTools = false, thinking = true).copy(
            reasoningEffort = ReasoningEffort.MEDIUM,
            reasoningCapabilities = ModelReasoningCapabilities(mandatory = true),
        )
        val constrained = AgentRuntimePolicy.withoutOptionalThinking(source)
        assertEquals(source, constrained)
    }

    private fun modelConfig(
        terminalTools: Boolean,
        browserTools: Boolean,
        thinking: Boolean,
    ): AgentModelClient.ModelConfig =
        AgentModelClient.ModelConfig(
            baseUrl = "https://example.invalid/v1",
            apiKey = "test-key",
            model = "test-model",
            systemPrompt = "",
            terminalTools = terminalTools,
            browserTools = browserTools,
            thinkingEnabled = thinking,
        )

    private fun booleanPreferences(
        getBoolean: (key: String, default: Boolean) -> Boolean,
    ): SharedPreferences =
        Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { proxy, method, arguments ->
            when (method.name) {
                "getBoolean" -> getBoolean(
                    arguments?.get(0) as String,
                    arguments[1] as Boolean,
                )
                "equals" -> proxy === arguments?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "BooleanSharedPreferences"
                else -> error("Unexpected SharedPreferences method: ${method.name}")
            }
        } as SharedPreferences
}
