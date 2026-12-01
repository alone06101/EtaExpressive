package io.github.mangi.eta.core

/**
 * 最近日志的环形缓冲：只在诊断日志开启时记录，崩溃时随栈一起落盘。
 *
 * 目的不是替代文件日志，而是把「崩溃前最后发生了什么」留在 crash 文件里，
 * 不用让用户回溯翻整个 eta-app.log。
 */
internal object LogRing {
    private const val CAPACITY = 200
    private val buffer = ArrayDeque<String>(CAPACITY)

    @Synchronized
    fun record(line: String) {
        if (line.isBlank()) return
        if (buffer.size >= CAPACITY) buffer.removeFirst()
        buffer.addLast(line)
    }

    @Synchronized
    fun snapshot(): List<String> = buffer.toList()

    @Synchronized
    fun clear() = buffer.clear()
}
