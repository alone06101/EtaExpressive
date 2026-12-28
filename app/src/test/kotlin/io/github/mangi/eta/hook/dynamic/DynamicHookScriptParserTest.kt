package io.github.mangi.eta.hook.dynamic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicHookScriptParserTest {

    @Test
    fun `parse reads scripts from wrapper object`() {
        val raw = """
            {"scripts":[
              {"pkg":"a.b","name":"demo","code":"log('hi')"},
              {"pkg":"a.b","name":"off","code":"log('x')","enabled":false},
              {"pkg":"","name":"bad","code":"log('no pkg')"},
              {"pkg":"a.b","name":"empty","code":"   "}
            ]}
        """.trimIndent()

        val scripts = DynamicHookScriptParser.parse(raw)

        assertEquals(2, scripts.size)
        assertEquals("a.b", scripts[0].pkg)
        assertEquals("demo", scripts[0].name)
        assertTrue(scripts[0].enabled)
        assertFalse(scripts[1].enabled)
    }

    @Test
    fun `enabled scripts filter by package and process`() {
        val scripts = listOf(
            DynamicHookScript("a.b", "on", "log('1')"),
            DynamicHookScript("a.b", "off", "log('2')", enabled = false),
            DynamicHookScript("c.d", "other", "log('3')"),
        )

        assertEquals(listOf("on"), DynamicHookScripts.scriptsForPackage(scripts, "a.b").map { it.name })
        assertTrue(DynamicHookScripts.matchesProcess("a.b", scripts))
        assertTrue(DynamicHookScripts.matchesProcess("a.b:play", scripts))
        assertFalse(DynamicHookScripts.matchesProcess(null, scripts))
    }
    @Test
    fun `lang defaults to lua and accepts js`() {
        val raw = """
            {"scripts":[
              {"pkg":"a.b","name":"l","code":"log('l')"},
              {"pkg":"a.b","name":"j","code":"log('j')","lang":"JS"}
            ]}
        """.trimIndent()

        val scripts = DynamicHookScriptParser.parse(raw)

        assertEquals(2, scripts.size)
        assertEquals("lua", scripts[0].lang)
        assertEquals("js", scripts[1].lang)
    }
}
