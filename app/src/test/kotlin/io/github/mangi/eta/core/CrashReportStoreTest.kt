package io.github.mangi.eta.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportStoreTest {

    @Test
    fun sanitizeRedactsTokensCookiesAndKeys() {
        val raw = "Failed request Authorization: Bearer abcdef.123456 key=sk-secret123456789 Cookie: PHPSESSID=xyz123"
        val clean = CrashReportStore.sanitizeSensitiveText(raw)
        assertFalse(clean.contains("abcdef.123456"))
        assertFalse(clean.contains("sk-secret123456789"))
        assertFalse(clean.contains("PHPSESSID=xyz123"))
        assertTrue(clean.contains("[REDACTED"))
    }

    @Test
    fun breadcrumbsRespectRingBufferCapacity() {
        repeat(160) { index ->
            CrashReportStore.recordBreadcrumb("W", "event-$index")
        }
        val snapshot = CrashReportStore.snapshotBreadcrumbs()
        assertEquals(150, snapshot.size)
        assertTrue(snapshot.last().contains("event-159"))
        assertFalse(snapshot.first().contains("event-0]"))
    }
}
