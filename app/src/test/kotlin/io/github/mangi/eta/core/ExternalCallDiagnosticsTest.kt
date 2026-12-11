package io.github.mangi.eta.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalCallDiagnosticsTest {
    @Test
    fun failureLineKeepsTheGrepContract() {
        val line = ExternalCallDiagnostics.formatFailure(
            scope = "mijia",
            path = "/app/v2/homeroom/gethome",
            status = 401,
            body = "{\"code\":9,\n\"message\":\"passport validate token fail, code:96008\"}",
            extra = "host=ha.api.io.mi.com",
        )
        assertTrue(line.startsWith("ExtCall fail "))
        assertTrue(line.contains("scope=mijia"))
        assertTrue(line.contains("path=/app/v2/homeroom/gethome"))
        assertTrue(line.contains("status=401"))
        assertTrue(line.contains("code:96008"))
        assertTrue(line.contains("extra=host=ha.api.io.mi.com"))
        // 多行响应必须折成一行，否则 grep 出来的时间线是断的
        assertFalse(line.contains("\n"))
    }

    @Test
    fun bodyIsTruncatedSoOneResponseCannotFloodTheLog() {
        val line = ExternalCallDiagnostics.formatFailure("mijia", "/p", 500, "x".repeat(500))
        assertTrue(line.contains("x".repeat(ExternalCallDiagnostics.BODY_LIMIT)))
        assertFalse(line.contains("x".repeat(ExternalCallDiagnostics.BODY_LIMIT + 1)))
    }

    @Test
    fun blankExtraIsOmitted() {
        val line = ExternalCallDiagnostics.formatFailure("mijia", "/p", 200, "{}")
        assertFalse(line.contains("extra="))
    }

    @Test
    fun collapseFlattensWhitespace() {
        assertEquals("a b c", ExternalCallDiagnostics.collapse("  a\nb\r\n c  "))
    }
}
