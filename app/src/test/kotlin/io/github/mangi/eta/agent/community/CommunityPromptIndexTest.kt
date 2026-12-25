package io.github.mangi.eta.agent.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommunityPromptIndexTest {
    @Test
    fun parsesEntriesWithDefaultsAndTrimmedFields() {
        val entries = CommunityPromptIndexParser.parse(
            """
            {"prompts":[
              {"id":"concise","name":" 简洁 ","description":"先给结论","author":"caudi","version":3,"downloadPath":"presets/concise.json"},
              {"id":"research_v2","downloadPath":"presets/research.json"}
            ]}
            """.trimIndent(),
        )
        assertEquals(2, entries.size)
        assertEquals("concise", entries[0].id)
        assertEquals("简洁", entries[0].name)
        assertEquals(3, entries[0].version)
        assertEquals("presets/concise.json", entries[0].downloadPath)
        assertEquals("research_v2", entries[1].name)
        assertEquals(1, entries[1].version)
    }

    @Test
    fun rejectsDuplicateIds() {
        try {
            CommunityPromptIndexParser.parse(
                """{"prompts":[{"id":"dup","downloadPath":"a.json"},{"id":"dup","downloadPath":"b.json"}]}""",
            )
            fail("重复 id 应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("id 重复：dup"))
        }
    }

    @Test
    fun rejectsUnsafeIdsAndPaths() {
        listOf(
            """{"prompts":[{"id":"Bad Id","downloadPath":"a.json"}]}""",
            """{"prompts":[{"id":"ok","downloadPath":"../escape.json"}]}""",
            """{"prompts":[{"id":"ok","downloadPath":"/abs/a.json"}]}""",
            """{"prompts":[{"id":"ok","downloadPath":"https://x/a.json"}]}""",
            """{"prompts":[{"id":"ok","downloadPath":"a.txt"}]}""",
        ).forEach { raw ->
            try {
                CommunityPromptIndexParser.parse(raw)
                fail("应当报错：$raw")
            } catch (expected: CommunityPromptException) {
                assertTrue(expected.message.orEmpty().isNotBlank())
            }
        }
    }

    @Test
    fun rejectsEmptyMalformedAndOversizedIndex() {
        listOf(
            "not json",
            """{"skills":[]}""",
            """{"prompts":[]}""",
        ).forEach { raw ->
            try {
                CommunityPromptIndexParser.parse(raw)
                fail("应当报错：$raw")
            } catch (expected: CommunityPromptException) {
                assertTrue(expected.message.orEmpty().isNotBlank())
            }
        }
        val tooMany = buildString {
            append("""{"prompts":[""")
            repeat(CommunityPromptIndexParser.MAX_ENTRIES + 1) { index ->
                if (index > 0) append(',')
                append("""{"id":"p$index","downloadPath":"p$index.json"}""")
            }
            append("]}")
        }
        try {
            CommunityPromptIndexParser.parse(tooMany)
            fail("条目过多应当报错")
        } catch (error: CommunityPromptException) {
            assertTrue(error.message.orEmpty().contains("条目过多"))
        }
    }
}
