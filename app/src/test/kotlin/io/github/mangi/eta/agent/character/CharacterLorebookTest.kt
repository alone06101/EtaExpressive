package io.github.mangi.eta.agent.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterLorebookTest {
    private fun entry(
        keys: List<String> = emptyList(),
        secondary: List<String> = emptyList(),
        content: String = "内容",
        enabled: Boolean = true,
        constant: Boolean = false,
        caseSensitive: Boolean = false,
        order: Int = 0,
    ) = LoreBookEntry(keys, secondary, content, enabled, constant, caseSensitive, order)

    @Test
    fun disabledAndBlankEntriesAreSkipped() {
        val entries = listOf(
            entry(keys = listOf("龙"), content = "关掉的", enabled = false),
            entry(keys = listOf("龙"), content = "   "),
            entry(keys = listOf("龙"), content = "留下的"),
        )
        val matched = CharacterLorebook.match(entries, "一条龙飞过")
        assertEquals(listOf("留下的"), matched.map { it.content })
    }

    @Test
    fun constantEntriesAlwaysInject() {
        val entries = listOf(entry(constant = true, content = "常驻设定"))
        assertEquals(listOf("常驻设定"), CharacterLorebook.match(entries, "完全无关的话").map { it.content })
    }

    @Test
    fun secondaryKeysRequireASecondHit() {
        val entries = listOf(
            entry(keys = listOf("龙"), secondary = listOf("骑士"), content = "龙与骑士"),
            entry(keys = listOf("龙"), content = "只有龙"),
        )
        assertEquals(listOf("只有龙"), CharacterLorebook.match(entries, "湖里有一条龙").map { it.content })
        assertEquals(listOf("龙与骑士", "只有龙"), CharacterLorebook.match(entries, "骑士走近了那条龙").map { it.content })
    }

    @Test
    fun caseSensitiveIsHonoured() {
        val entries = listOf(
            entry(keys = listOf("Dragon"), caseSensitive = true, content = "大写"),
            entry(keys = listOf("dragon"), content = "不区分"),
        )
        assertEquals(listOf("不区分"), CharacterLorebook.match(entries, "a dragon appears").map { it.content })
        assertEquals(listOf("大写", "不区分"), CharacterLorebook.match(entries, "Dragon appears").map { it.content })
    }

    @Test
    fun insertionOrderAndBudgetTruncateTheTail() {
        val entries = listOf(
            entry(keys = listOf("a"), content = "x".repeat(10), order = 2),
            entry(keys = listOf("a"), content = "y".repeat(10), order = 1),
        )
        val all = CharacterLorebook.match(entries, "a", budgetChars = 20)
        assertEquals(listOf("y".repeat(10), "x".repeat(10)), all.map { it.content })
        val cut = CharacterLorebook.match(entries, "a", budgetChars = 15)
        assertEquals(listOf("y".repeat(10)), cut.map { it.content })
        assertTrue(CharacterLorebook.match(entries, "zzz").isEmpty())
    }
}
