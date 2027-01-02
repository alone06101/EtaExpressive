package io.github.mangi.eta.agent.lsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LspHookLogTest {

    @Test
    fun `parses install script and hit events from real log lines`() {
        val text = listOf(
            "[ 2026-12-30T23:14:21.377        0:  3654: 12481 I/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,4f62-1a2c7843a40-2-1,0,1] [Script] JS 脚本已装 hook：t4.e（1 个重载）",
            "[ 2026-12-30T23:14:21.387        0:  3654: 12481 I/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,4f62-1a2c7843a40-2-3,0,1] [Dynamic] Hook 安装完成: installed=2, missing=0, failed=0, skipped=0",
            "[ 2026-12-30T23:14:38.466        0:  3654: 14185 I/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,4f62-1a2c7843a40-2-5,0,1] [Dynamic] 命中 hv3.i -> remap_arg（第 100 次）",
            "[ 2026-12-30T23:11:43.085        0:  3654: 14185 I/LSPosedLogDaemon ] (com.web.czero)[io.github.mangi.eta,Eta,3527-1a2c781cea8-2-2,0,1] [Dynamic] 命中 ct0.c -> return_true（第 1 次）",
        ).joinToString("\n")

        val parsed = LspHookLog.parse(text)

        assertEquals(4, parsed.getInt("lines"))
        val hits = parsed.getJSONArray("hits")
        assertEquals(2, hits.length())
        assertEquals("hv3.i", hits.getJSONObject(0).getString("rule"))
        assertEquals("remap_arg", hits.getJSONObject(0).getString("action"))
        assertEquals(100, hits.getJSONObject(0).getInt("maxCount"))
        assertEquals("ct0.c", hits.getJSONObject(1).getString("rule"))
        assertEquals("return_true", hits.getJSONObject(1).getString("action"))
        val installs = parsed.getJSONArray("installs")
        assertEquals(1, installs.length())
        assertEquals(2, installs.getJSONObject(0).getInt("installed"))
        assertEquals(0, installs.getJSONObject(0).getInt("missing"))
        val scripts = parsed.getJSONArray("scripts")
        assertEquals(1, scripts.length())
        assertEquals("t4.e", scripts.getJSONObject(0).getString("hook"))
    }

    @Test
    fun `parses lookup class members from real log lines`() {
        val text = listOf(
            "[ 2027-01-02T00:54:50.524        0:  3280:  8805 I\/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,1f2c-1a2d22cf195-2-3,0,1] [Dynamic] lookup t4: methods=1 fields=1 filter=^e$",
            "[ 2027-01-02T00:54:50.525        0:  3280:  8805 I\/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,1f2c-1a2d22cf195-2-4,0,1] [Dynamic]   m e(android.content.Context) -> long",
            "[ 2027-01-02T00:54:50.525        0:  3280:  8805 I\/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,1f2c-1a2d22cf195-2-5,0,1] [Dynamic]   f hv3 e",
        ).joinToString("\n")

        val parsed = LspHookLog.parse(text)

        val lookups = parsed.getJSONArray("lookups")
        assertEquals(1, lookups.length())
        val entry = lookups.getJSONObject(0)
        assertEquals("io.github.hyperisland", entry.getString("package"))
        assertEquals("t4", entry.getString("class"))
        assertEquals("^e$", entry.getString("filter"))
        assertEquals(1, entry.getJSONArray("methods").length())
        assertEquals("e(android.content.Context) -> long", entry.getJSONArray("methods").getString(0))
        assertEquals(1, entry.getJSONArray("fields").length())
        assertEquals("hv3 e", entry.getJSONArray("fields").getString(0))
    }

    @Test
    fun `unrelated log lines yield empty arrays`() {
        val parsed = LspHookLog.parse("some noise\nanother line\n")
        assertEquals(2, parsed.getInt("lines"))
        assertTrue(parsed.getJSONArray("hits").length() == 0)
        assertTrue(parsed.getJSONArray("installs").length() == 0)
        assertTrue(parsed.getJSONArray("scripts").length() == 0)
    }
}
