package io.github.mangi.eta.agent.lsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LspLsposedStatusTest {

    @Test
    fun `parses the real lspctl status output`() {
        val text = listOf(
            "LSPosed 2.2.3 (7995)",
            "API: 102",
            "Developer mode: yes",
            "Safe mode: no",
            "System server: connected",
            "Hook debug: enabled",
            "Modules: 31 installed, 31 enabled user states",
        ).joinToString("\n")

        val parsed = LspLsposedStatus.parseCliStatus(text)

        assertEquals("LSPosed 2.2.3 (7995)", parsed.getString("version"))
        assertEquals(102, parsed.getInt("api"))
        assertTrue(parsed.getBoolean("developerMode"))
        assertFalse(parsed.getBoolean("safeMode"))
        assertEquals("connected", parsed.getString("systemServer"))
        assertTrue(parsed.getBoolean("hookDebug"))
        assertEquals(31, parsed.getInt("modulesInstalled"))
        assertEquals(31, parsed.getInt("modulesEnabledStates"))
    }

    @Test
    fun `noise only text yields an empty payload without throwing`() {
        val parsed = LspLsposedStatus.parseCliStatus("noise only\n\n")
        assertEquals(0, parsed.length())
    }
}
