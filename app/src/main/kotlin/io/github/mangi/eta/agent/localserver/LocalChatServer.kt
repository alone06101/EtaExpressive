package io.github.mangi.eta.agent.localserver

import java.io.BufferedOutputStream
import java.net.BindException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

internal data class LocalHttpResponse(
    val status: Int,
    val contentType: String = "application/json; charset=utf-8",
    val body: String = "",
)

internal sealed interface LocalServerStatus {
    data object Stopped : LocalServerStatus
    data object Starting : LocalServerStatus
    data class Running(val port: Int, val lanAccess: Boolean, val addresses: List<String>) : LocalServerStatus
    /** [portInUse] 为 true 表示端口已被其他应用占用。 */
    data class Failed(val reason: String, val portInUse: Boolean = false) : LocalServerStatus
}

/**
 * 本机对话 HTTP 服务：只支持最小 HTTP 子集（见 [LocalHttpParser]），请求交给 [handler]。
 *
 * 除 `/health` 外都要求 `Authorization: Bearer <token>`；`/health` 不泄露任何数据，供外部探活。
 * 默认只绑回环地址；[lanAccess] 为 true 时绑全部网卡并在 [LocalServerStatus.Running.addresses] 给出局域网地址。
 */
internal class LocalChatServer(
    private val handler: (LocalHttpRequest) -> LocalHttpResponse,
) {
    @Volatile private var socket: ServerSocket? = null
    @Volatile private var acceptThread: Thread? = null
    private val running = AtomicBoolean(false)

    /** 启动；port=0 时由系统选空闲端口（测试用）。 */
    fun start(port: Int, lanAccess: Boolean, token: String): LocalServerStatus {
        if (running.get()) stop()
        return try {
            val bindAddress: InetAddress? = if (lanAccess) null else InetAddress.getLoopbackAddress()
            val server = bindWithRetry(bindAddress, port)
            socket = server
            running.set(true)
            val workers = Executors.newFixedThreadPool(WORKERS) { runnable ->
                Thread(runnable, "local-chat-worker").apply { isDaemon = true }
            }
            val thread = Thread({
                while (running.get()) {
                    val client = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    workers.execute { serve(client, token) }
                }
            }, "local-chat-accept").apply { isDaemon = true }
            acceptThread = thread
            thread.start()
            val actualPort = server.localPort
            LocalServerStatus.Running(
                port = actualPort,
                lanAccess = lanAccess,
                addresses = if (lanAccess) lanAddresses(actualPort) else listOf("http://127.0.0.1:$actualPort"),
            )
        } catch (e: BindException) {
            LocalServerStatus.Failed("端口已被占用：$port", portInUse = true)
        } catch (e: Exception) {
            LocalServerStatus.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun stop() {
        running.set(false)
        val thread = acceptThread
        runCatching { socket?.close() }
        // 停止后立即重绑同一端口（重启服务/单测）时，等 accept 线程退出再返回，避免偶发 BindException。
        runCatching { thread?.join(STOP_JOIN_TIMEOUT_MS) }
        socket = null
        acceptThread = null
    }

    /** 绑定端口；刚关掉的端口偶尔还在内核回收中，重试几次再判「被占用」。 */
    private fun bindWithRetry(bindAddress: InetAddress?, port: Int): ServerSocket {
        var lastError: BindException? = null
        repeat(BIND_ATTEMPTS) { attempt ->
            try {
                val server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(bindAddress, port))
                return server
            } catch (error: BindException) {
                lastError = error
                if (attempt < BIND_ATTEMPTS - 1) runCatching { Thread.sleep(BIND_RETRY_DELAY_MS) }
            }
        }
        throw lastError ?: BindException("bind failed")
    }

    private fun serve(client: Socket, token: String) {
        client.use { conn ->
            runCatching { conn.soTimeout = 10_000 }
            val request = try {
                LocalHttpParser.read(conn.getInputStream())
            } catch (e: LocalHttpException) {
                writeResponse(conn, LocalHttpResponse(e.status, body = errorJson(e.message ?: "bad request")))
                return
            } catch (_: Exception) {
                return
            } ?: return
            if (request.path != "/health" && !authorized(request, token)) {
                writeResponse(conn, LocalHttpResponse(401, body = errorJson("unauthorized")))
                return
            }
            val response = runCatching { handler(request) }.getOrElse { failure ->
                LocalHttpResponse(500, body = errorJson(failure.message ?: "internal error"))
            }
            writeResponse(conn, response)
        }
    }

    private fun authorized(request: LocalHttpRequest, token: String): Boolean =
        token.isNotBlank() && request.bearerToken == token

    private fun writeResponse(socket: Socket, response: LocalHttpResponse) {
        val body = response.body.toByteArray(Charsets.UTF_8)
        val reason = when (response.status) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            405 -> "Method Not Allowed"
            401 -> "Unauthorized"
            404 -> "Not Found"
            411 -> "Length Required"
            413 -> "Payload Too Large"
            431 -> "Request Header Fields Too Large"
            else -> "Error"
        }
        val head = "HTTP/1.1 ${response.status} $reason\r\n" +
            "Content-Type: ${response.contentType}\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = BufferedOutputStream(socket.getOutputStream())
        out.write(head.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun lanAddresses(port: Int): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { "http://${it.hostAddress}:$port" }
    }.getOrDefault(emptyList()).ifEmpty { listOf("http://127.0.0.1:$port") }

    private fun errorJson(message: String): String =
        JSONObject().put("error", JSONObject().put("message", message)).toString()

    companion object {
        private const val WORKERS = 4
        private const val BIND_ATTEMPTS = 3
        private const val BIND_RETRY_DELAY_MS = 60L
        private const val STOP_JOIN_TIMEOUT_MS = 500L
    }

}
