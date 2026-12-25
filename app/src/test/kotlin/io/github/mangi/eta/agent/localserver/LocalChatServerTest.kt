package io.github.mangi.eta.agent.localserver

import java.net.InetSocketAddress
import java.net.Socket
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalChatServerTest {
    private var server: LocalChatServer? = null

    @After
    fun tearDown() {
        server?.stop()
    }

    private fun request(port: Int, raw: String): String {
        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", port), 3_000)
            socket.soTimeout = 5_000
            socket.getOutputStream().write(raw.toByteArray(Charsets.UTF_8))
            socket.getOutputStream().flush()
            return socket.getInputStream().readBytes().toString(Charsets.UTF_8)
        }
    }

    private fun started(handler: (LocalHttpRequest) -> LocalHttpResponse = { LocalHttpResponse(200, body = """{"ok":true}""") }): Int {
        val s = LocalChatServer(handler).also { server = it }
        val status = s.start(port = 0, lanAccess = false, token = TOKEN)
        assertTrue("应启动成功：$status", status is LocalServerStatus.Running)
        return (status as LocalServerStatus.Running).port
    }

    @Test
    fun healthNeedsNoTokenButApiDoes() {
        val port = started()
        val health = request(port, "GET /health HTTP/1.1\r\nHost: x\r\n\r\n")
        assertTrue(health.startsWith("HTTP/1.1 200"))
        val denied = request(port, "GET /v1/models HTTP/1.1\r\nHost: x\r\n\r\n")
        assertTrue(denied.startsWith("HTTP/1.1 401"))
        val ok = request(port, "GET /v1/models HTTP/1.1\r\nAuthorization: Bearer $TOKEN\r\n\r\n")
        assertTrue(ok.startsWith("HTTP/1.1 200"))
    }

    @Test
    fun handlerReceivesBodyAndMethod() {
        var seen: LocalHttpRequest? = null
        val port = started { req ->
            seen = req
            LocalHttpResponse(200, body = """{"echo":${req.body.length}}""")
        }
        val body = """{"model":"m"}"""
        val raw = "POST /v1/chat/completions HTTP/1.1\r\n" +
            "Authorization: Bearer $TOKEN\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body"
        val response = request(port, raw)
        assertEquals("POST", seen!!.method)
        assertEquals("/v1/chat/completions", seen!!.path)
        assertEquals(body, seen!!.body)
        assertTrue(response.contains("""{"echo":13}"""))
    }

    @Test
    fun handlerFailureBecomes500() {
        val port = started { error("boom") }
        val response = request(port, "GET /v1/models HTTP/1.1\r\nAuthorization: Bearer $TOKEN\r\n\r\n")
        assertTrue(response.startsWith("HTTP/1.1 500"))
        assertTrue(response.contains("boom"))
    }

    @Test
    fun stopReleasesPortAndStoppedStatus() {
        val port = started()
        server!!.stop()
        // 端口已释放：可以重新绑定同一端口
        val second = LocalChatServer { LocalHttpResponse(200) }.also { server = it }
        val status = second.start(port = port, lanAccess = false, token = TOKEN)
        assertTrue(status is LocalServerStatus.Running)
        assertFalse(status is LocalServerStatus.Failed)
    }

    companion object {
        private const val TOKEN = "eta-test-token"
    }
}
