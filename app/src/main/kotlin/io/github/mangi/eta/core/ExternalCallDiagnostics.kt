package io.github.mangi.eta.core

/**
 * 外部请求的统一诊断出口。
 *
 * 背景：米家 401 卡了四个版本才定论，根因不是难，而是失败只抛给界面——toast 一闪、
 * 持久化的 last_error 被下一次操作覆盖，复现完证据就没了。自审、定时、修订各自有
 * 日志文件与各自开关，唯独「云端接口怎么失败的」没人负责。
 *
 * 约定：凡是发往外部服务的请求，失败必须落盘（scope / path / status / 响应摘要），
 * 成功至少留一行（scope / path / 耗时或数量），且都带同一个 `ExtCall ` 前缀，
 * 这样 `grep "ExtCall "` 就能还原一次线上问题的完整外部调用时间线。
 */
internal object ExternalCallDiagnostics {
    const val PREFIX = "ExtCall "

    /** 响应摘要上限：够看清服务端在拒绝什么，又不至于把整包 JSON 塞进日志。 */
    const val BODY_LIMIT = 240

    fun failure(scope: String, path: String, status: Int, body: String, extra: String = "") {
        AppFileLogger.warn(formatFailure(scope, path, status, body, extra))
    }

    fun success(scope: String, detail: String) {
        AppFileLogger.info(PREFIX + "ok scope=" + collapse(scope) + " " + collapse(detail))
    }

    /** 纯函数，便于单测：日志格式一旦漂移，`grep` 的约定就失效了。 */
    fun formatFailure(scope: String, path: String, status: Int, body: String, extra: String = ""): String {
        val tail = collapse(extra).takeIf { it.isNotEmpty() }?.let { " extra=" + it }.orEmpty()
        return PREFIX + "fail scope=" + collapse(scope) +
            " path=" + collapse(path) +
            " status=" + status +
            " body=" + collapse(body).take(BODY_LIMIT) +
            tail
    }

    fun collapse(raw: String): String = raw.replace(WHITESPACE, " ").trim()

    /** 连续空白（含 \r\n、制表符）折成一个空格：日志行必须单行且不出现大段空洞。 */
    private val WHITESPACE = Regex("\\s+")
}
