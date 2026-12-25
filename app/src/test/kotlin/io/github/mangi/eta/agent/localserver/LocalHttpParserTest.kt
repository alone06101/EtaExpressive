package io.github.mangi.eta.agent.localserver

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalHttpParserTest {
    private fun parse(raw: String) = LocalHttpParser.read(ByteArrayInputStream(raw.toByteArray(Charsets.UTF_8)))

    @Test
    fun parsesGetWithHeadersAndBearerToken() {
        val req = parse(
            "GET /v1/models?limit=5 HTTP/1.1\r\n" +
                "Host: 127.0.0.1:11435\r\n" +
                "Authorization: Bearer eta-abc\r\n" +
                "\r\n",
        )!!
        assertEquals("GET", req.method)
        assertEquals("/v1/models", req.path)
        assertEquals("127.0.0.1:11435", req.header("host"))
        assertEquals("eta-abc", req.bearerToken)
        assertEquals("", req.body)
    }

    @Test
    fun parsesPostBodyByContentLength() {
        val body = """{"model":"gpt","messages":[{"role":"user","content":"hi"}]}"""
        val raw = "POST /v1/chat/completions HTTP/1.1\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: ${body.toByteArray().size}\r\n\r\n" + body
        val req = parse(raw)!!
        assertEquals("POST", req.method)
        assertEquals(body, req.body)
        assertNull(req.bearerToken)
    }

    @Test
    fun emptyStreamAndBlankLineReturnNull() {
        assertNull(LocalHttpParser.read(ByteArrayInputStream(ByteArray(0))))
        assertNull(LocalHttpParser.read(ByteArrayInputStream("\r\n".toByteArray())))
    }

    @Test
    fun rejectsBadRequestLineMissingUrlAndChunkedBodies() {
        for (raw in listOf(
            "BROKEN\r\n\r\n",
            "POST /x HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n",
        )) {
            val failure = runCatching { parse(raw) }.exceptionOrNull()
            assertTrue(failure is LocalHttpException)
        }
        assertEquals(400, runCatching { parse("BROKEN\r\n\r\n") }.exceptionOrNull().let { (it as LocalHttpException).status })
        assertEquals(411, runCatching { parse("POST /x HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n") }
            .exceptionOrNull().let { (it as LocalHttpException).status })
    }

    @Test
    fun oversizedBodyAndHeadersAreRejected() {
        val tooBig = "POST /x HTTP/1.1\r\nContent-Length: ${LocalHttpParser.MAX_BODY_BYTES + 1}\r\n\r\n"
        assertEquals(413, runCatching { parse(tooBig) }.exceptionOrNull().let { (it as LocalHttpException).status })
        val hugeHeader = "GET / HTTP/1.1\r\nX: " + "a".repeat(LocalHttpParser.MAX_HEADER_BYTES + 10) + "\r\n\r\n"
        assertEquals(431, runCatching { parse(hugeHeader) }.exceptionOrNull().let { (it as LocalHttpException).status })
    }

    @Test
    fun newTokenIsPrefixedAndUnique() {
        val a = LocalServerSettings.newToken()
        val b = LocalServerSettings.newToken()
        assertTrue(a.startsWith("eta-"))
        assertTrue(a.length > 20)
        assertTrue(a != b)
    }

    @Test
    fun portIsClamped() {
        assertEquals(LocalServerSettings.MIN_PORT, LocalServerSettings.sanitizePort(80))
        assertEquals(LocalServerSettings.MAX_PORT, LocalServerSettings.sanitizePort(70000))
        assertEquals(11435, LocalServerSettings.sanitizePort(11435))
    }
}
