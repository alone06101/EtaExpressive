package io.github.mangi.eta.hook.dynamic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicHookRuleParserTest {

    @Test
    fun `parse reads rules from an object wrapper`() {
        val raw = """
            {"rules":[{"pkg":"io.github.hyperisland","class":"defpackage.t4","method":"e",
            "params":["android.content.Context"],"action":"return_const","value":"9223372036854775807"}]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(1, rules.size)
        val rule = rules.single()
        assertEquals("io.github.hyperisland", rule.pkg)
        assertEquals("defpackage.t4", rule.className)
        assertEquals("e", rule.method)
        assertEquals(listOf("android.content.Context"), rule.params)
        assertEquals(DynamicHookAction.RETURN_CONST, rule.action)
        assertEquals("9223372036854775807", rule.value)
    }

    @Test
    fun `parse accepts a bare array and drops malformed entries`() {
        val raw = """
            [
              {"pkg":"com.web.czero","class":"defpackage.ct0","method":"c","action":"return_true"},
              {"pkg":"com.web.czero","class":"defpackage.ct0","method":"d","action":"bogus"},
              {"pkg":"","class":"x","method":"y","action":"return_true"},
              {"pkg":"a.b","class":"c","method":"d","action":"return_const"}
            ]
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(1, rules.size)
        assertEquals(DynamicHookAction.RETURN_TRUE, rules.single().action)
        assertTrue(rules.single().params.isEmpty())
    }

    @Test
    fun `parse returns empty for blank or garbage input`() {
        assertTrue(DynamicHookRuleParser.parse("").isEmpty())
        assertTrue(DynamicHookRuleParser.parse("   ").isEmpty())
        assertTrue(DynamicHookRuleParser.parse("not json").isEmpty())
    }

    @Test
    fun `rules filter by package and match child processes`() {
        val rules = listOf(
            DynamicHookRule("io.github.hyperisland", "defpackage.t4", "e", listOf("android.content.Context"), DynamicHookAction.RETURN_CONST, "1"),
            DynamicHookRule("com.web.czero", "defpackage.ct0", "c", emptyList(), DynamicHookAction.RETURN_TRUE),
        )

        assertEquals(1, DynamicRuleHooks.rulesForPackage(rules, "io.github.hyperisland").size)
        assertTrue(DynamicRuleHooks.rulesForPackage(rules, "com.other").isEmpty())
        assertTrue(DynamicRuleHooks.matchesProcess("io.github.hyperisland", rules))
        assertTrue(DynamicRuleHooks.matchesProcess("io.github.hyperisland:remote", rules))
        assertFalse(DynamicRuleHooks.matchesProcess("io.github.hyperislan", rules))
        assertFalse(DynamicRuleHooks.matchesProcess(null, rules))
    }

    @Test
    fun `coerce maps literals onto the declared return type`() {
        assertEquals(Long.MAX_VALUE, DynamicHookValueCoercer.coerce("9223372036854775807", "long"))
        assertEquals(true, DynamicHookValueCoercer.coerce("true", "boolean"))
        assertEquals(42, DynamicHookValueCoercer.coerce("42", "int"))
        assertEquals("raw", DynamicHookValueCoercer.coerce("raw", "java.lang.String"))
        assertEquals(null, DynamicHookValueCoercer.coerce(null, "long"))
        assertEquals("fallback", DynamicHookValueCoercer.coerce("fallback", "java.lang.Object"))
    }
}
