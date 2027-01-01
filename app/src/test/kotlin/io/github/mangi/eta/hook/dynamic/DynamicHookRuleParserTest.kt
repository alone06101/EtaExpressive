package io.github.mangi.eta.hook.dynamic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun `lookup accepts wildcard or empty method and optional regex value`() {
        val raw = """
            [{"pkg":"io.github.hyperisland","class":"defpackage.t4","action":"lookup","method":"*","value":"^e$"},
             {"pkg":"io.github.hyperisland","class":"defpackage.t4","action":"lookup"},
             {"pkg":"io.github.hyperisland","class":"defpackage.t4","method":"","action":"return_true"}]
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(2, rules.size)
        assertEquals(DynamicHookAction.LOOKUP, rules[0].action)
        assertEquals("*", rules[0].method)
        assertEquals("^e$", rules[0].value)
        assertEquals("*", rules[1].method)
        assertEquals(null, rules[1].value)
    }

    @Test
    fun `parseSingle rejects wrapper object and malformed rules`() {
        assertNull(DynamicHookRuleParser.parseSingle("""{"rules":[{"pkg":"a","class":"b","method":"c","action":"return_true"}]}"""))
        assertNull(DynamicHookRuleParser.parseSingle("""{"pkg":"a","class":"b","method":"c","action":"bogus"}"""))
        assertNull(DynamicHookRuleParser.parseSingle("""{"pkg":"a","class":"b","action":"return_true"}"""))
        assertNull(DynamicHookRuleParser.parseSingle(""))
        val ok = DynamicHookRuleParser.parseSingle("""{"pkg":"a","class":"b","method":"c","action":"return_true"}""")
        assertTrue(ok != null)
        assertEquals(DynamicHookAction.RETURN_TRUE, ok!!.action)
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
    @Test
    fun `remap_field rule parses both sides of the arrow`() {
        val raw = """
            {"rules":[{"pkg":"io.github.hyperisland","class":"defpackage.du3","method":"getValue",
            "action":"remap_field","value":"defpackage.p4#e=>defpackage.p4#f"}]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(1, rules.size)
        val rule = rules.single()
        assertEquals(DynamicHookAction.REMAP_FIELD, rule.action)
        val remap = DynamicHookFieldRemap.parse(rule.value.orEmpty())
        assertEquals("defpackage.p4", remap?.fromClass)
        assertEquals("e", remap?.fromField)
        assertEquals("defpackage.p4", remap?.toClass)
        assertEquals("f", remap?.toField)
    }

    @Test
    fun `remap_field without arrow is rejected`() {
        val raw = """
            {"rules":[{"pkg":"a.b","class":"c","method":"d","action":"remap_field","value":"no-arrow"}]}
        """.trimIndent()

        assertTrue(DynamicHookRuleParser.parse(raw).isEmpty())
        assertEquals(null, DynamicHookFieldRemap.parse("no-arrow"))
        assertEquals(null, DynamicHookFieldRemap.parse("only#one"))
    }
    @Test
    fun `remap_arg rule parses index and both field sides`() {
        val raw = """
            {"rules":[{"pkg":"io.github.hyperisland","class":"du3","method":"i",
            "params":["java.lang.Object","java.lang.Object"],"action":"remap_arg","value":"1:p4#e=>p4#f"}]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(1, rules.size)
        val remap = DynamicHookArgRemap.parse(rules.single().value.orEmpty())
        assertEquals(1, remap?.argIndex)
        assertEquals("p4", remap?.fromClass)
        assertEquals("e", remap?.fromField)
        assertEquals("f", remap?.toField)
    }

    @Test
    fun `remap_arg rejects missing index or arrow`() {
        assertEquals(null, DynamicHookArgRemap.parse("p4#e=>p4#f"))
        assertEquals(null, DynamicHookArgRemap.parse("-1:p4#e=>p4#f"))
        assertEquals(null, DynamicHookArgRemap.parse("1:p4#e"))
        assertTrue(
            DynamicHookRuleParser.parse(
                """[{"pkg":"a.b","class":"c","method":"d","action":"remap_arg","value":"nope"}]""",
            ).isEmpty(),
        )
    }
    @Test
    fun `new actions and condition parse from json`() {
        val raw = """
            {"rules":[
              {"pkg":"a.b","class":"c","method":"m1","action":"return_arg","value":"1"},
              {"pkg":"a.b","class":"c","method":"m2","action":"return_field","value":"flag"},
              {"pkg":"a.b","class":"c","method":"m3","action":"replace_string","value":"VIP=>FREE"},
              {"pkg":"a.b","class":"c","method":"m4","action":"observe"},
              {"pkg":"a.b","class":"c","method":"m5","action":"return_true","enabled":false,
               "when":{"arg":0,"equals":"target"}}
            ]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(5, rules.size)
        assertEquals(DynamicHookAction.RETURN_ARG, rules[0].action)
        assertEquals(DynamicHookAction.RETURN_FIELD, rules[1].action)
        assertEquals(DynamicHookAction.REPLACE_STRING, rules[2].action)
        assertEquals(DynamicHookAction.OBSERVE, rules[3].action)
        assertFalse(rules[4].enabled)
        assertEquals(DynamicHookCondition(0, "target"), rules[4].condition)
        assertTrue(rules[4].condition!!.matches(listOf("target")))
        assertFalse(rules[4].condition!!.matches(listOf("other")))
        assertFalse(rules[4].condition!!.matches(emptyList()))
    }

    @Test
    fun `new actions reject malformed values`() {
        val bad = listOf(
            """{"rules":[{"pkg":"a.b","class":"c","method":"m","action":"return_arg","value":"x"}]}""",
            """{"rules":[{"pkg":"a.b","class":"c","method":"m","action":"return_field"}]}""",
            """{"rules":[{"pkg":"a.b","class":"c","method":"m","action":"replace_string","value":"noarrow"}]}""",
        )
        bad.forEach { assertTrue(it, DynamicHookRuleParser.parse(it).isEmpty()) }
    }
    @Test
    fun `when supports notEquals and regex matches`() {
        val raw = """
            {"rules":[
              {"pkg":"a.b","class":"c","method":"m1","action":"return_true",
               "when":{"arg":0,"notEquals":"skip"}},
              {"pkg":"a.b","class":"c","method":"m2","action":"return_true",
               "when":{"arg":1,"matches":"^BV[0-9A-Z]+$"}}
            ]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(2, rules.size)
        val notEquals = rules[0].condition!!
        assertTrue(notEquals.matches(listOf("keep")))
        assertFalse(notEquals.matches(listOf("skip")))

        val regex = rules[1].condition!!
        assertTrue(regex.matches(listOf("x", "BV1XX411C7MD")))
        assertFalse(regex.matches(listOf("x", "not-a-bv")))
    }
    @Test
    fun `process-scoped rules only match the named process`() {
        val raw = """
            {"rules":[
              {"pkg":"a.b","class":"c","method":"m1","action":"return_true","process":":play"},
              {"pkg":"a.b","class":"c","method":"m2","action":"return_true"},
              {"pkg":"a.b","class":"c","method":"m3","action":"return_true","process":"a.b:worker"}
            ]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)
        assertEquals(3, rules.size)
        assertEquals(":play", rules[0].process)
        assertEquals(null, rules[1].process)

        assertEquals(listOf("m1", "m2"), DynamicRuleHooks.rulesForProcess(rules, "a.b", "a.b:play").map { it.method })
        assertEquals(listOf("m2"), DynamicRuleHooks.rulesForProcess(rules, "a.b", "a.b").map { it.method })
        assertEquals(listOf("m2", "m3"), DynamicRuleHooks.rulesForProcess(rules, "a.b", "a.b:worker").map { it.method })
    }

    @Test
    fun `skip_original parses with and without a return value`() {
        val raw = """
            {"rules":[
              {"pkg":"a.b","class":"c","method":"m1","action":"skip_original"},
              {"pkg":"a.b","class":"c","method":"m2","params":["int"],"action":"skip_original","value":"1"}
            ]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(2, rules.size)
        assertEquals(DynamicHookAction.SKIP_ORIGINAL, rules[0].action)
        assertEquals(null, rules[0].value)
        assertEquals(DynamicHookAction.SKIP_ORIGINAL, rules[1].action)
        assertEquals("1", rules[1].value)
    }

    @Test
    fun `replace_args parses the JSON array into per-argument entries`() {
        val raw = """
            {"rules":[
              {"pkg":"a.b","class":"c","method":"m","params":["int","java.lang.String"],
               "action":"replace_args","value":"[\"@a.b#FIELD\", null, \"literal\"]"}
            ]}
        """.trimIndent()

        val rules = DynamicHookRuleParser.parse(raw)

        assertEquals(1, rules.size)
        assertEquals(DynamicHookAction.REPLACE_ARGS, rules.single().action)
        val patch = DynamicHookArgsPatch.parse(rules.single().value)
        assertTrue("replace_args 没解析出来", patch != null)
        assertEquals(3, patch!!.entries.size)
        assertEquals(DynamicHookArgsPatch.Entry.StaticField("a.b", "FIELD"), patch.entries[0])
        assertEquals(DynamicHookArgsPatch.Entry.Keep, patch.entries[1])
        assertEquals(DynamicHookArgsPatch.Entry.Literal("literal"), patch.entries[2])
    }

    @Test
    fun `replace_args rejects non-array or all-keep values`() {
        val raw = """
            {"rules":[
              {"pkg":"a.b","class":"c","method":"m1","action":"replace_args","value":"not-json"},
              {"pkg":"a.b","class":"c","method":"m2","action":"replace_args","value":"[null,null]"},
              {"pkg":"a.b","class":"c","method":"m3","action":"replace_args","value":"[]"}
            ]}
        """.trimIndent()

        assertTrue(DynamicHookRuleParser.parse(raw).isEmpty())
        assertTrue(DynamicHookArgsPatch.parse("not-json") == null)
        assertTrue(DynamicHookArgsPatch.parse("[null]") == null)
        assertTrue(DynamicHookArgsPatch.parse("[]") == null)
    }
}
