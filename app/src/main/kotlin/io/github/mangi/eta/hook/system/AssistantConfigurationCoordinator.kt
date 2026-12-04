package io.github.mangi.eta.hook.system

/**
 * 默认助理配置的并发协调器。
 *
 * 同一用户的连续切换请求不并行执行：第一个进入执行，其余的只登记「结束后需要按最新选择追平一次」；
 * 不同用户互不阻塞。
 */
internal class AssistantConfigurationCoordinator {
    private val inFlight = HashSet<Int>()
    private val pending = HashSet<Int>()

    /** 尝试开始一次配置；返回 false 表示已有同用户请求在执行，本次只登记追平。 */
    @Synchronized
    fun tryBegin(userId: Int): Boolean {
        if (inFlight.add(userId).not()) {
            pending.add(userId)
            return false
        }
        return true
    }

    /** 结束一次配置；返回 true 表示期间有被合并的请求，需要立刻再跑一次。 */
    @Synchronized
    fun finish(userId: Int): Boolean {
        inFlight.remove(userId)
        return pending.remove(userId)
    }
}
