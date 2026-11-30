package io.github.mangi.eta.agent.github

import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * GitHub OAuth Device Flow。
 *
 * 选设备码而不是回调 OAuth：手机上不需要注册回调地址、也不需要 client secret，
 * 用户只要在浏览器里输一次 8 位码。client_id 沿用 GitHub CLI 的公开应用，
 * 授权记录会出现在 GitHub「Settings → Applications」，可随时撤销。
 */
internal object GitHubDeviceFlow {
    const val CLIENT_ID = "178c6fc778ccc68e1d6a"
    const val SCOPES = "repo read:org workflow gist"

    private const val DEVICE_CODE_URL = "https://github.com/login/device/code"
    private const val TOKEN_URL = "https://github.com/login/oauth/access_token"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val intervalSeconds: Int,
        val expiresAt: Long,
    )

    class AuthorizationPending : Exception("等待授权中")

    class AuthorizationDenied(message: String) : Exception(message)

    suspend fun request(): DeviceCode = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("client_id", CLIENT_ID)
            .add("scope", SCOPES)
            .build()
        val payload = execute(
            Request.Builder()
                .url(DEVICE_CODE_URL)
                .header("Accept", "application/json")
                .post(body)
                .build(),
        )
        val deviceCode = payload.optString("device_code")
        val userCode = payload.optString("user_code")
        if (deviceCode.isBlank() || userCode.isBlank()) {
            throw IOException(payload.optString("error_description", "申请设备码失败"))
        }
        val expiresIn = payload.optInt("expires_in", 900)
        DeviceCode(
            deviceCode = deviceCode,
            userCode = userCode,
            verificationUri = payload.optString("verification_uri", "https://github.com/login/device"),
            intervalSeconds = payload.optInt("interval", 5).coerceAtLeast(5),
            expiresAt = System.currentTimeMillis() + expiresIn * 1000L,
        )
    }

    /** 轮询换取 token；网络抖动只重试不放弃，设备码过期或用户拒绝才抛错。 */
    suspend fun awaitToken(
        code: DeviceCode,
        onWaiting: (elapsedSeconds: Long) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        var interval = code.intervalSeconds
        while (System.currentTimeMillis() < code.expiresAt) {
            delay(interval * 1000L)
            onWaiting((System.currentTimeMillis() - startedAt) / 1000)
            val payload = try {
                execute(
                    Request.Builder()
                        .url(TOKEN_URL)
                        .header("Accept", "application/json")
                        .post(
                            FormBody.Builder()
                                .add("client_id", CLIENT_ID)
                                .add("device_code", code.deviceCode)
                                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                                .build(),
                        )
                        .build(),
                )
            } catch (network: IOException) {
                continue
            } catch (timeout: TimeoutException) {
                continue
            }
            val token = payload.optString("access_token")
            if (token.isNotBlank()) return@withContext token
            when (payload.optString("error")) {
                "authorization_pending" -> Unit
                "slow_down" -> interval += 5
                "expired_token" -> throw AuthorizationDenied("设备码已过期，请重新申请")
                "access_denied" -> throw AuthorizationDenied("授权被拒绝")
                else -> {
                    val description = payload.optString("error_description")
                    if (description.isNotBlank()) throw IOException(description)
                }
            }
        }
        throw AuthorizationDenied("设备码已过期，请重新申请")
    }

    /** 用令牌换出账号名，页面显示真实登录名而不是占位符。 */
    suspend fun fetchLogin(token: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val payload = execute(
                Request.Builder()
                    .url("https://api.github.com/user")
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/vnd.github+json")
                    .build(),
            )
            payload.optString("login")
        }.getOrDefault("")
    }

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("GitHub 返回 HTTP " + response.code)
            }
            return runCatching { JSONObject(body) }
                .getOrElse { throw IOException("GitHub 返回无法解析的响应") }
        }
    }
}
