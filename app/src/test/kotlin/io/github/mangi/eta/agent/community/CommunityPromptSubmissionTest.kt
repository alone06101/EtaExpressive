package io.github.mangi.eta.agent.community

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommunityPromptSubmissionTest {
    private val preset = """
        {"schema":2,"name":"严审 · 逐条对照","description":"先拆条款再给证据","mode":"APPEND",
         "append_instructions":"先列条款清单；逐条给证据。","version":2}
    """.trimIndent()

    @Test
    fun buildsPresetPathIndexEntryAndPrefilledLinks() {
        val submission = CommunityPromptSubmissionBuilder.prepare(
            id = "rigorous-review",
            presetJson = preset,
            author = "caudi",
        )
        assertTrue(submission.presetPath == "community/prompts/presets/rigorous-review.json")
        assertTrue(submission.presetJson.contains("\"append_instructions\""))
        assertTrue(submission.indexEntryJson.contains("\"downloadPath\": \"presets/rigorous-review.json\""))
        assertTrue(submission.indexEntryJson.contains("\"version\": 2"))
        assertTrue(submission.issueTitle == "prompt: 严审 · 逐条对照 (rigorous-review)")

        val issueUrl = submission.issueUrl
        assertTrue(issueUrl.startsWith("https://github.com/alone06101/EtaExpressive/issues/new?title="))
        assertTrue(issueUrl.contains("&body="))
        // 空格编成 %20，不是 +
        assertTrue(issueUrl.contains("%20"))
        assertTrue(!issueUrl.contains("+"))

        val newFileUrl = submission.newFileUrl
        assertTrue(newFileUrl.startsWith("https://github.com/alone06101/EtaExpressive/new/main?filename="))
        assertTrue(newFileUrl.contains("community%2Fprompts%2Fpresets%2Frigorous-review.json"))
        assertTrue(newFileUrl.contains("&value="))
    }

    @Test
    fun rejectsUnsafeIdAndMalformedPreset() {
        try {
            CommunityPromptSubmissionBuilder.prepare("../evil", preset)
            fail("id 越界应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("id 不合法"))
        }
        try {
            CommunityPromptSubmissionBuilder.prepare("broken", "{not json")
            fail("坏 JSON 应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("解析失败"))
        }
    }

    @Test
    fun sanitizesAuthorAndFallsBackToIdAsName() {
        val submission = CommunityPromptSubmissionBuilder.prepare(
            id = "no-name",
            presetJson = """{"schema":2,"append_instructions":"x"}""",
            author = "bad\"author\nline",
        )
        assertTrue(submission.issueTitle == "prompt: no-name (no-name)")
        assertTrue(submission.indexEntryJson.contains("\\\"author\\\"").not())
        assertTrue(submission.indexEntryJson.contains("bad\\\"author line"))
    }
}
