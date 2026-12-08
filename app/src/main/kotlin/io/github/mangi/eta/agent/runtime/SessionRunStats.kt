package io.github.mangi.eta.agent.runtime

/**
 * 会话级运行统计：从事件流聚合，不额外打点、不改执行器。
 *
 * 数据全部来自已有事件：
 *  - ProviderRequestStarted / ProviderResponseStarted → 模型耗时与首 token 延迟（TTFT）
 *  - ToolStarted / ToolFinished → 工具调用次数与累计耗时
 *  - UsageReceived → 输入/输出 token
 *  - RunStarted / RunFinished → 轮次
 *
 * 只在内存里累计，按会话 id 分桶；进程重启即清零（这是「这次会话花了多久」的指标，不是账单）。
 */
internal object SessionRunStats {

    data class Snapshot(
        val rounds: Int = 0,
        val modelMillis: Long = 0L,
        val toolMillis: Long = 0L,
        val toolCalls: Int = 0,
        val firstTokenMillisSum: Long = 0L,
        val firstTokenSamples: Int = 0,
        val inputTokens: Int = 0,
        val outputTokens: Int = 0,
        val outputChars: Int = 0,
    ) {
        /** 首 token 平均延迟；没有样本时为 null。 */
        val averageFirstTokenMillis: Long?
            get() = if (firstTokenSamples == 0) null else firstTokenMillisSum / firstTokenSamples

        /** 输出速度（token/秒）；模型耗时为 0 时为 null。 */
        val outputTokensPerSecond: Double?
            get() = if (modelMillis <= 0L || outputTokens <= 0) null else outputTokens * 1000.0 / modelMillis
    }

    private val buckets = LinkedHashMap<String, Snapshot>()
    private val requestStartedAt = HashMap<String, Long>()
    private val toolStartedAt = HashMap<String, Long>()

    private const val SEP = "\u0000"
    private const val MAX_BUCKETS = 32
    private val lock = Any()

    fun snapshot(sessionId: String): Snapshot = synchronized(lock) { buckets[sessionId] ?: Snapshot() }

    /** 所有会话的累计值：设置页只看「进程内一共跑了多少」，不需要知道当前会话 id。 */
    fun totalSnapshot(): Snapshot = synchronized(lock) {
        buckets.values.fold(Snapshot()) { acc, item ->
            Snapshot(
                rounds = acc.rounds + item.rounds,
                modelMillis = acc.modelMillis + item.modelMillis,
                toolMillis = acc.toolMillis + item.toolMillis,
                toolCalls = acc.toolCalls + item.toolCalls,
                firstTokenMillisSum = acc.firstTokenMillisSum + item.firstTokenMillisSum,
                firstTokenSamples = acc.firstTokenSamples + item.firstTokenSamples,
                inputTokens = acc.inputTokens + item.inputTokens,
                outputTokens = acc.outputTokens + item.outputTokens,
                outputChars = acc.outputChars + item.outputChars,
            )
        }
    }

    fun reset(sessionId: String) {
        synchronized(lock) {
            buckets.remove(sessionId)
            requestStartedAt.keys.removeAll { it.startsWith(sessionId + SEP) }
            toolStartedAt.keys.removeAll { it.startsWith(sessionId + SEP) }
        }
    }

    /** 事件入口。只认这几类，其余直接忽略。 */
    fun onEvent(sessionId: String, event: AgentEvent) {
        if (sessionId.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            when (event) {
                is AgentEvent.RunStarted -> update(sessionId) { it.copy() }
                is AgentEvent.RoundStarted -> update(sessionId) { it.copy(rounds = it.rounds + 1) }
                is AgentEvent.ProviderRequestStarted -> {
                    requestStartedAt[sessionId + SEP + event.round] = now
                }
                is AgentEvent.ProviderResponseStarted -> {
                    val key = sessionId + SEP + event.round
                    val started = requestStartedAt[key] ?: return@synchronized
                    val ttft = now - started
                    update(sessionId) {
                        it.copy(
                            firstTokenMillisSum = it.firstTokenMillisSum + ttft,
                            firstTokenSamples = it.firstTokenSamples + 1,
                        )
                    }
                }
                is AgentEvent.ToolStarted -> {
                    toolStartedAt[sessionId + SEP + event.toolCallId] = now
                }
                is AgentEvent.ToolFinished -> {
                    val key = sessionId + SEP + event.toolCallId
                    val started = toolStartedAt.remove(key)
                    val elapsed = if (started == null) 0L else now - started
                    update(sessionId) {
                        it.copy(toolCalls = it.toolCalls + 1, toolMillis = it.toolMillis + elapsed)
                    }
                }
                is AgentEvent.AssistantReceived -> {
                    // 请求起点 → 响应结束 = 这一轮模型占用的时间（含流式传输）。
                    val key = sessionId + SEP + event.round
                    val started = requestStartedAt.remove(key)
                    if (started != null) {
                        val elapsed = now - started
                        update(sessionId) { it.copy(modelMillis = it.modelMillis + elapsed) }
                    }
                }
                is AgentEvent.UsageReceived -> {
                    val usage = event.usage
                    update(sessionId) {
                        it.copy(
                            inputTokens = it.inputTokens + (usage.inputTokens ?: 0),
                            outputTokens = it.outputTokens + (usage.outputTokens ?: 0),
                        )
                    }
                }
                is AgentEvent.RunFinished -> {
                    // 模型耗时 = 本轮总时长 - 工具占用，避免把等待工具的时间算进模型。
                    requestStartedAt.keys.removeAll { it.startsWith(sessionId + SEP) }
                    update(sessionId) { it.copy(outputChars = it.outputChars + event.contentChars) }
                }
                else -> Unit
            }
        }
    }

    /** 显式记一次完整模型请求耗时（请求开始 → 响应结束），由客户端在收到响应体后调用。 */
    fun recordModelRequest(sessionId: String, round: Int, elapsedMillis: Long) {
        if (sessionId.isBlank() || elapsedMillis <= 0L) return
        synchronized(lock) {
            requestStartedAt.remove(sessionId + SEP + round)
            update(sessionId) { it.copy(modelMillis = it.modelMillis + elapsedMillis) }
        }
    }

    private inline fun update(sessionId: String, transform: (Snapshot) -> Snapshot) {
        val current = buckets[sessionId] ?: Snapshot()
        buckets[sessionId] = transform(current)
        if (buckets.size > MAX_BUCKETS) {
            val oldest = buckets.keys.firstOrNull() ?: return
            buckets.remove(oldest)
        }
    }
}
