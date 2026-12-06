package io.github.mangi.eta.agent.voice.asr

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

internal class OssSpeechSignerTest {
    private val config = AsrOssConfig(
        region = "cn-hangzhou",
        bucket = "eta-test",
        endpoint = "oss-cn-hangzhou.aliyuncs.com",
    )
    private val credentials = AsrOssCredentials(accessKeyId = "ak", accessKeySecret = "sk")
    private val now: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun signatureIsLowercaseHex64() {
        val signature = OssSpeechSigner.signature(
            secret = "sk",
            region = "cn-hangzhou",
            time = "20260101T000000Z",
            scope = "20260101/cn-hangzhou/oss/aliyun_v4_request",
            canonical = "GET\n/eta-test/a.wav\n\nhost:x\n\nhost\nUNSIGNED-PAYLOAD",
        )
        assertEquals(64, signature.length)
        assertTrue(signature.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun putRequestCarriesAclDateAndAuthorization() {
        val request = OssSpeechSigner.buildRequest(
            config = config,
            credentials = credentials,
            key = "voice/a.wav",
            method = "PUT",
            contentType = "audio/wav",
            now = now,
        )
        assertEquals("PUT", request.method)
        assertEquals("https://eta-test.oss-cn-hangzhou.aliyuncs.com/voice/a.wav", request.url)
        assertEquals("20260101T000000Z", request.headers["x-oss-date"])
        assertEquals("private", request.headers["x-oss-object-acl"])
        assertEquals("audio/wav", request.headers["content-type"])
        val authorization = request.headers["Authorization"].orEmpty()
        assertTrue(authorization.startsWith("OSS4-HMAC-SHA256 Credential=ak/20260101/cn-hangzhou/oss/aliyun_v4_request, Signature="))
    }

    @Test
    fun presignedUrlCarriesExpiryAndSignature() {
        val url = OssSpeechSigner.presignedUrl(config, credentials, "voice/a.wav", now = now)
        assertTrue(url.startsWith("https://eta-test.oss-cn-hangzhou.aliyuncs.com/voice/a.wav?"))
        assertTrue(url.contains("x-oss-expires=900"))
        assertTrue(url.contains("x-oss-signature-version=OSS4-HMAC-SHA256"))
        assertTrue(url.contains("x-oss-signature="))
    }

    @Test
    fun endpointWithPathIsRejected() {
        val broken = config.copy(endpoint = "https://oss-cn-hangzhou.aliyuncs.com/extra")
        try {
            OssSpeechSigner.buildRequest(broken, credentials, "voice/a.wav", "PUT", now = now)
            fail("带路径的 Endpoint 应当被拒绝")
        } catch (_: IllegalArgumentException) {
            // 期望路径
        }
    }
}
