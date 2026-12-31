package io.github.mangi.eta.agent.lsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M2 路线 B（随包 sqlite3）的纯逻辑闸门：资产 SHA-256 清单、SQL 文案、root 命令行拼接。
 * 真机侧的执行与写后读回由 scope_add/scope_remove 的 backend=sqlite3 实测覆盖。
 */
class LspSqliteBackendTest {
    @Test fun sha256MatchesTheKnownVectorForAbc() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            LspSqliteBackend.sha256("abc".toByteArray()),
        )
    }

    @Test fun assetsPinTheBundledSqlite3AndItsFiveLibraries() {
        assertEquals(6, LspSqliteBackend.ASSETS.size)
        assertEquals("sqlite3", LspSqliteBackend.ASSETS.first().first)
        assertEquals(
            "3bc60f4ea872a54736fe051bde66e6a5988846db478ba4040d1b29ce40831456",
            LspSqliteBackend.ASSETS.first().second,
        )
        val names = LspSqliteBackend.ASSETS.map { it.first }.toSet()
        assertEquals(
            setOf(
                "sqlite3", "libandroid-support.so", "libncurses.so.6",
                "libncursesw.so.6", "libreadline.so.8", "libz.so.1",
            ),
            names,
        )
        assertTrue(LspSqliteBackend.ASSETS.all { it.second.matches(Regex("[0-9a-f]{64}")) })
    }

    @Test fun scopeSqlCoversUpsertDeleteAndList() {
        assertEquals(
            "INSERT OR REPLACE INTO scope(module_pkg_name, app_pkg_name, user_id) " +
                "VALUES ('io.github.mangi.eta', 'io.github.hyperisland', 0);",
            LspSqliteBackend.scopeUpsertSql("io.github.mangi.eta", "io.github.hyperisland", 0),
        )
        assertEquals(
            "DELETE FROM scope WHERE module_pkg_name = 'io.github.mangi.eta' " +
                "AND app_pkg_name = 'com.web.czero' AND user_id = 0;",
            LspSqliteBackend.scopeDeleteSql("io.github.mangi.eta", "com.web.czero", 0),
        )
        assertEquals(
            "SELECT app_pkg_name FROM scope WHERE module_pkg_name = 'io.github.mangi.eta' ORDER BY app_pkg_name;",
            LspSqliteBackend.scopeListSql("io.github.mangi.eta"),
        )
    }

    @Test fun commandForPointsLibraryPathAtTheExtractedDirectory() {
        val sqlite = "/data/user/0/io.github.mangi.eta/files/lsp/sqlite/sqlite3"
        assertEquals(
            "LD_LIBRARY_PATH=/data/user/0/io.github.mangi.eta/files/lsp/sqlite " +
                "$sqlite /data/adb/lspd/config/modules_config.db \"SELECT 1;\"",
            LspSqliteBackend.commandFor(sqlite, "SELECT 1;"),
        )
    }

    @Test fun matchesRejectsTamperedBytes() {
        val bytes = "sqlite".toByteArray()
        assertTrue(LspSqliteBackend.matches(bytes, LspSqliteBackend.sha256(bytes)))
        assertFalse(LspSqliteBackend.matches(bytes, "0".repeat(64)))
        assertTrue(LspSqliteBackend.matches(bytes, LspSqliteBackend.sha256(bytes).uppercase()))
    }
}
