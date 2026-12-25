package io.github.mangi.eta.agent.community

import io.github.mangi.eta.data.model.PromptPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommunityPromptStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val preset = """
        {"schema":2,"name":"社区·结论先行","description":"先给结论","mode":"APPEND",
         "append_instructions":"先给结论，再给依据。","tool_mode":"ALLOW_ALL","allowed_tools":[]}
    """.trimIndent()

    @Test
    fun installsListsAndRemovesCommunityPreset() {
        val context = RuntimeEnvironment.getApplication()

        val file = CommunityPromptStore.install(context, "community-concise", preset)
        assertTrue(file.isFile)
        assertEquals(listOf("community-concise"), CommunityPromptStore.installed(context).map { it.id })
        assertEquals("先给结论，再给依据。", CommunityPromptStore.installed(context).single().appendInstructions)

        // PromptPresets.load 会把社区预设和内置一起给出，且内置仍齐全。
        val loaded = PromptPresets.load(context).map { it.id }
        assertTrue(loaded.contains("community-concise"))
        assertTrue(loaded.contains("concise"))

        assertTrue(CommunityPromptStore.remove(context, "community-concise"))
        assertFalse(CommunityPromptStore.installed(context).any { it.id == "community-concise" })
    }

    @Test
    fun rejectsUnsafeIdAndMalformedPreset() {
        val context = RuntimeEnvironment.getApplication()
        try {
            CommunityPromptStore.install(context, "../escape", preset)
            fail("id 越界应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("id 不合法"))
        }
        try {
            CommunityPromptStore.install(context, "broken-preset", "{\"schema\":2,")
            fail("坏 JSON 应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("解析失败"))
        }
        assertFalse(CommunityPromptStore.installed(context).any { it.id == "broken-preset" })
    }
}
