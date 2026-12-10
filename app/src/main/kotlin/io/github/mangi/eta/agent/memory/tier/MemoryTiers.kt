package io.github.mangi.eta.agent.memory.tier

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 五层记忆的领域层（纯 JVM，无 Android 依赖，便于单测）。
 *
 * L0 原文 → L1 摘要 → L2 画像 → L3 规则 → L4 长期。
 *
 * 设计取舍：L0-L4 不是五个独立文件，而是同一份 memory-tiers.json 里每条记忆的 tier 字段。
 * 分层是「同一条事实的成熟度」，不是「五份互不相干的文档」；拆文件会让晋升变成跨文件搬移，
 * 一次晋升要么复制两份要么中途丢失，而单文件里只是改一个字段。
 */
internal enum class MemoryTier(
    val key: String,
    val label: String,
    /** 该层在分层记忆预算中的占比，五层合计 1.0。 */
    val budgetShare: Double,
) {
    L0_RAW("L0", "原文", 0.10),
    L1_SUMMARY("L1", "摘要", 0.20),
    L2_PROFILE("L2", "画像", 0.25),
    L3_RULES("L3", "规则", 0.20),
    L4_LONGTERM("L4", "长期", 0.25),
    ;

    val rank: Int get() = ordinal

    fun next(): MemoryTier? = values().getOrNull(ordinal + 1)

    fun previous(): MemoryTier? = values().getOrNull(ordinal - 1)

    companion object {
        fun fromKey(key: String): MemoryTier? {
            val probe = key.trim()
            if (probe.isEmpty()) return null
            return values().firstOrNull { it.key.equals(probe, ignoreCase = true) || it.name.equals(probe, ignoreCase = true) }
        }
    }
}

@Serializable
internal data class MemoryTierEntry(
    val id: String,
    val tier: MemoryTier,
    val title: String,
    val body: String,
    val weight: Int = DEFAULT_WEIGHT,
    val hits: Int = 0,
    val createdAtMs: Long = 0L,
    val lastHitAtMs: Long = 0L,
    val manualApproved: Boolean = false,
    val sourceRefs: List<String> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "记忆条目 id 不能为空" }
        require(title.isNotBlank()) { "记忆条目标题不能为空" }
        require(weight in 0..100) { "记忆权重必须在 0..100 之间" }
        require(hits >= 0) { "记忆命中次数不能为负" }
    }

    /** 命中一次：权重 +HIT_WEIGHT_GAIN，并刷新最近命中时间。 */
    fun hit(nowMs: Long): MemoryTierEntry = copy(
        hits = hits + 1,
        weight = (weight + HIT_WEIGHT_GAIN).coerceAtMost(100),
        lastHitAtMs = nowMs,
    )

    fun withBody(body: String): MemoryTierEntry = copy(body = body.take(MAX_BODY_CHARS))

    /** 渲染成注入行；超长正文在这里截断，避免一条记忆吃掉整层预算。 */
    fun renderLine(nowMs: Long): String {
        val head = "- ${title.trim()}（w=${MemoryTierPolicy.decayedWeight(this, nowMs)}, hits=$hits）"
        val flat = body.replace('\n', ' ').trim()
        if (flat.isEmpty()) return head
        return "$head：${flat.take(RENDER_BODY_CHARS)}"
    }

    companion object {
        const val DEFAULT_WEIGHT = 50
        const val HIT_WEIGHT_GAIN = 5
        const val MAX_BODY_CHARS = 4_000
        const val RENDER_BODY_CHARS = 240
    }
}

/** 一次评估结论：层级是否该动、为什么。 */
internal data class MemoryTierDecision(
    val tier: MemoryTier,
    val reason: String,
) {
    val changed: Boolean get() = reason.isNotEmpty()
}

internal object MemoryTierPolicy {
    const val DAY_MS = 24L * 60L * 60L * 1_000L

    /** 每 DECAY_PERIOD_DAYS 天衰减 DECAY_STEP 点：长期没人引用的事实自然沉底。 */
    const val DECAY_PERIOD_DAYS = 30L
    const val DECAY_STEP = 10

    /** 低于该权重就降一层；L0 已经到底，只能等淘汰。 */
    const val DEMOTE_BELOW_WEIGHT = 20

    /** 各层晋升门槛：权重 + 命中 + 存续时间（L2→L3 还要人工确认）。 */
    const val L0_TO_L1_HITS = 2
    const val L0_TO_L1_WEIGHT = 55
    const val L1_TO_L2_HITS = 3
    const val L1_TO_L2_DAYS = 7L
    const val L1_TO_L2_WEIGHT = 60
    const val L2_TO_L3_WEIGHT = 70
    const val L3_TO_L4_HITS = 10
    const val L3_TO_L4_DAYS = 30L
    const val L3_TO_L4_WEIGHT = 80

    /** 权重跌到该值以下且仍在 L0，视为可淘汰（由 store 在衰减时清理）。 */
    const val EVICT_BELOW_WEIGHT = 1

    fun ageDays(entry: MemoryTierEntry, nowMs: Long): Long {
        val anchor = if (entry.lastHitAtMs > 0) entry.lastHitAtMs else entry.createdAtMs
        if (anchor <= 0 || nowMs <= anchor) return 0
        return (nowMs - anchor) / DAY_MS
    }

    /** 按「距上次被命中/创建」的整周期衰减，不按写入次数。 */
    fun decayedWeight(entry: MemoryTierEntry, nowMs: Long): Int {
        val periods = ageDays(entry, nowMs) / DECAY_PERIOD_DAYS
        if (periods <= 0) return entry.weight
        val decayed = entry.weight - periods.toInt() * DECAY_STEP
        return decayed.coerceAtLeast(0)
    }

    /** 层内排序分：衰减后权重优先，其次命中数，最后最近命中时间。 */
    fun score(entry: MemoryTierEntry, nowMs: Long): Long =
        decayedWeight(entry, nowMs).toLong() * 1_000L + minOf(entry.hits, 999) * 10L -
            ageDays(entry, nowMs).coerceAtMost(9L)

    /**
     * 晋升判定：只升一层，且只在该层条件全部满足时升。
     * 返回值是「晋升后的层」；不满足条件时返回原层。
     */
    fun promoted(entry: MemoryTierEntry, nowMs: Long): MemoryTierDecision {
        val weight = decayedWeight(entry, nowMs)
        val age = ageDays(entry, nowMs)
        val target = when (entry.tier) {
            MemoryTier.L0_RAW ->
                if (entry.hits >= L0_TO_L1_HITS && weight >= L0_TO_L1_WEIGHT) MemoryTier.L1_SUMMARY else null
            MemoryTier.L1_SUMMARY ->
                if (entry.hits >= L1_TO_L2_HITS && age >= L1_TO_L2_DAYS && weight >= L1_TO_L2_WEIGHT) MemoryTier.L2_PROFILE else null
            MemoryTier.L2_PROFILE ->
                if (entry.manualApproved && weight >= L2_TO_L3_WEIGHT) MemoryTier.L3_RULES else null
            MemoryTier.L3_RULES ->
                if (entry.hits >= L3_TO_L4_HITS && age >= L3_TO_L4_DAYS && weight >= L3_TO_L4_WEIGHT) MemoryTier.L4_LONGTERM else null
            MemoryTier.L4_LONGTERM -> null
        } ?: return MemoryTierDecision(entry.tier, "")
        return MemoryTierDecision(target, "晋升：${entry.tier.key}→${target.key}（w=$weight, hits=${entry.hits}, age=${age}d）")
    }

    /** 降层判定：权重跌破门槛就沉一层，L0 不再降。 */
    fun demoted(entry: MemoryTierEntry, nowMs: Long): MemoryTierDecision {
        val weight = decayedWeight(entry, nowMs)
        if (weight >= DEMOTE_BELOW_WEIGHT) return MemoryTierDecision(entry.tier, "")
        val lower = entry.tier.previous() ?: return MemoryTierDecision(entry.tier, "")
        return MemoryTierDecision(lower, "降层：${entry.tier.key}→${lower.key}（w=$weight）")
    }

    /**
     * 结算一条记忆：先判晋升，再判降层（同一次结算里两者互斥，晋升后不再降）。
     * 同时把衰减结果落回 weight，避免每次评估都从同一个陈旧值重算。
     */
    fun settle(entry: MemoryTierEntry, nowMs: Long): MemoryTierEntry {
        // 衰减值只写一次：晋升/降层判定都基于原始 weight（内部各自做衰减），
        // 否则「先写回衰减值、再拿它衰减一次」会让每月多扣 10 点，L3→L4 永远差一口气。
        val decayed = decayedWeight(entry, nowMs)
        val promoted = promoted(entry, nowMs)
        if (promoted.changed) return entry.copy(tier = promoted.tier, weight = decayed)
        val demoted = demoted(entry, nowMs)
        val tier = if (demoted.changed) demoted.tier else entry.tier
        return entry.copy(tier = tier, weight = decayed)
    }

    /** L0 且权重归零：可淘汰。 */
    fun evictable(entry: MemoryTierEntry, nowMs: Long): Boolean =
        entry.tier == MemoryTier.L0_RAW && decayedWeight(entry, nowMs) < EVICT_BELOW_WEIGHT

    /**
     * 人工抬升一层：用户在记忆页点「升层」时走这里。
     *
     * 与自动晋升分开：自动晋升看命中与存续时间，人工抬升只看用户的判断，
     * 所以顺带把权重加 10（人工确认本身就是一次强信号）。抬到 L3 时置 manualApproved，
     * 否则下一次自动结算会把它当成「没人确认过的画像」，停在 L2→L3 门槛前干等。
     */
    fun manualRaise(entry: MemoryTierEntry): MemoryTierEntry {
        val target = entry.tier.next() ?: return entry
        return entry.copy(
            tier = target,
            weight = (entry.weight + MANUAL_RAISE_WEIGHT_GAIN).coerceAtMost(100),
            manualApproved = entry.manualApproved || target == MemoryTier.L3_RULES,
        )
    }

    /** 人工压低一层：权重一并扣 20，避免刚压下去又被下一次结算抬回来。 */
    fun manualLower(entry: MemoryTierEntry): MemoryTierEntry {
        val target = entry.tier.previous()
        val weight = (entry.weight - MANUAL_LOWER_WEIGHT_LOSS).coerceAtLeast(0)
        // L0 已经没有下一层：这时的「降」只能表达成加速淘汰，所以照样扣权重，
        // 否则用户在 L0 连点几次都会看到数字一动不动。
        return if (target == null) entry.copy(weight = weight) else entry.copy(tier = target, weight = weight)
    }

    const val MANUAL_RAISE_WEIGHT_GAIN = 10
    const val MANUAL_LOWER_WEIGHT_LOSS = 20

    /**
     * 把 MEMORY.md 按一级标题切成 (标题, 正文)。
     *
     * 这是「分层记忆的第一桶料」：用户手写的 MEMORY.md 本来就是结构化的，
     * 直接整篇塞成一条 L0 会让升层粒度粗到毫无意义；按节切开后每条事实都能各自升降。
     * 没有一级标题时整篇作为一条，标题取首个非空行的前 40 字。
     */
    fun sectionsOf(markdown: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var title: String? = null
        val body = StringBuilder()
        fun flush() {
            val current = title ?: return
            val text = sanitizeBody(body.toString())
            if (text.isNotEmpty()) out += current to text
        }
        for (line in markdown.split('\n')) {
            if (line.startsWith("# ")) {
                flush()
                title = line.removePrefix("# ").trim()
                body.setLength(0)
            } else if (title != null) {
                body.append(line).append('\n')
            }
        }
        flush()
        if (out.isEmpty()) {
            val text = markdown.trim()
            if (text.isNotEmpty()) {
                val head = markdown.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(40) ?: "MEMORY"
                out += head to text
            }
        }
        return out
    }

    /**
     * 收录时清洗正文：去掉行首列表符号与标题标记、丢掉空行。
     *
     * MEMORY.md 是给人看的 Markdown，条目摘要只有两行：`- 目标设备：…` 这种前缀会白白吃掉
     * 十几个字符，把真正有信息量的型号挤到省略号后面去。这里只做「去标记 + 压缩空行」，
     * 不改写任何词句，用户原意不丢。
     */
    fun sanitizeBody(raw: String): String {
        val cleaned = raw.split('\n').mapNotNull { line ->
            var text = line.trim()
            while (true) {
                val stripped = when {
                    text.startsWith("- ") || text.startsWith("* ") || text.startsWith("+ ") -> text.substring(2)
                    text.startsWith("#") -> text.trimStart('#').trimStart()
                    else -> null
                } ?: break
                text = stripped
            }
            text.takeIf { it.isNotEmpty() }
        }
        return cleaned.joinToString("\n")
    }

    /** 节内容的稳定 id：标题与正文一起哈希，正文改了就是新条目（旧条目留给用户手动删）。 */
    fun sectionId(title: String, body: String): String {        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(title.toByteArray(Charsets.UTF_8))
        digest.update(body.toByteArray(Charsets.UTF_8))
        return "mem-" + digest.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * 按层配额渲染注入文本。
     *
     * 预算按 MemoryTier.budgetShare 切给各层；某层用不完的余量不回收给别的层，
     * 因为「L4 长期」被 L0 原文挤掉正是分层记忆要避免的事。
     */
    fun render(
        entries: List<MemoryTierEntry>,
        budgetChars: Int,
        nowMs: Long,
    ): RenderedTiers {
        if (entries.isEmpty() || budgetChars <= 0) return RenderedTiers("", 0, 0, emptyList())
        val alive = entries.filter { !evictable(it, nowMs) && it.body.isNotBlank() }
        if (alive.isEmpty()) return RenderedTiers("", 0, 0, emptyList())
        val out = StringBuilder()
        var injected = 0
        val omitted = mutableListOf<String>()
        for (tier in MemoryTier.values()) {
            val bucket = alive.filter { it.tier == tier }.sortedByDescending { score(it, nowMs) }
            if (bucket.isEmpty()) continue
            val quota = (budgetChars * tier.budgetShare).toInt().coerceAtLeast(MIN_TIER_QUOTA_CHARS)
            val header = "[${tier.key} ${tier.label}] ${bucket.size} 条"
            if (out.isNotEmpty()) out.append('\n')
            out.append(header).append('\n')
            var used = header.length
            var kept = 0
            for (entry in bucket) {
                val line = entry.renderLine(nowMs)
                if (used + line.length + 1 > quota) break
                out.append(line).append('\n')
                used += line.length + 1
                kept++
            }
            injected += kept
            if (kept < bucket.size) omitted += "${tier.key} 还有 ${bucket.size - kept} 条未注入"
        }
        if (injected == 0) return RenderedTiers("", 0, entries.size, omitted)
        if (omitted.isNotEmpty()) out.append('[').append(omitted.joinToString("；")).append(']')
        return RenderedTiers(out.toString().trim(), injected, entries.size, omitted)
    }

    private const val MIN_TIER_QUOTA_CHARS = 120
}

internal data class RenderedTiers(
    val text: String,
    val injected: Int,
    val total: Int,
    val omitted: List<String>,
)

/**
 * 结算节流：衰减按天算，没必要每次读取都写一遍盘。
 *
 * 放在这里而不是 Repository，是为了让「多久算一次」这条规则可以被单测钉住——
 * 它决定的是记忆会不会被读到的时候顺手改掉，是最容易被一不小心写成「每次写」的地方。
 */
internal object MemoryTierSettlePolicy {
    const val INTERVAL_MS = 24L * 60L * 60L * 1_000L

    fun isDue(lastSettledAtMs: Long, nowMs: Long, intervalMs: Long = INTERVAL_MS): Boolean {
        if (nowMs <= 0) return false
        if (lastSettledAtMs <= 0) return true
        // 时钟被往回调（用户改时间/跨时区还原）时不能把间隔算成负数而永远不结算。
        if (nowMs < lastSettledAtMs) return true
        return nowMs - lastSettledAtMs >= intervalMs
    }
}

internal data class MemoryTierContext(
    val section: String,
    val summary: String,
    val revision: String,
    val injected: Int,
    val total: Int,
) {
    companion object {
        val EMPTY = MemoryTierContext("", "", "", 0, 0)
    }
}

internal object MemoryTierContextBuilder {
    fun build(
        entries: List<MemoryTierEntry>,
        budgetChars: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): MemoryTierContext {
        if (entries.isEmpty() || budgetChars <= 0) return MemoryTierContext.EMPTY
        val rendered = MemoryTierPolicy.render(entries, budgetChars, nowMs)
        if (rendered.text.isEmpty()) return MemoryTierContext.EMPTY
        val counts = MemoryTier.values().joinToString(" ") { tier ->
            "${tier.key}=${entries.count { it.tier == tier }}"
        }
        val summary = "tiers=$counts | injected=${rendered.injected}/${rendered.total} | budget_chars=$budgetChars"
        return MemoryTierContext(
            section = rendered.text,
            summary = summary,
            revision = MemoryTierStore.revisionOf(entries),
            injected = rendered.injected,
            total = rendered.total,
        )
    }
}

/**
 * memory-tiers.json 的读写。
 *
 * 单文件、原子替换（写临时文件再 rename），损坏时保留一份 .corrupt 备份后按空集合继续，
 * 让「记忆文件坏了」不会变成「App 起不来」。
 */
internal class MemoryTierStore(private val file: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Synchronized
    fun load(): List<MemoryTierEntry> {
        if (!file.isFile) return emptyList()
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        if (text.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<MemoryTierEntry>>(text) }
            .getOrElse {
                runCatching { file.copyTo(File(file.parentFile, "${file.name}.corrupt"), overwrite = true) }
                emptyList()
            }
            .take(MAX_ENTRIES)
    }

    @Synchronized
    fun save(entries: List<MemoryTierEntry>): List<MemoryTierEntry> {
        val bounded = entries.take(MAX_ENTRIES)
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory) return bounded
        val payload = json.encodeToString(bounded)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        runCatching {
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(payload, Charsets.UTF_8)
                tmp.delete()
            }
        }
        return bounded
    }

    @Synchronized
    fun upsert(entry: MemoryTierEntry): List<MemoryTierEntry> {
        val current = load().toMutableList()
        val index = current.indexOfFirst { it.id == entry.id }
        if (index >= 0) current[index] = entry else current += entry
        return save(current)
    }

    @Synchronized
    fun remove(id: String): List<MemoryTierEntry> = save(load().filterNot { it.id == id })

    /** 结算全部条目：衰减 + 晋升/降层 + 淘汰，并把结果写回。 */
    @Synchronized
    fun settleAll(nowMs: Long): List<MemoryTierEntry> = save(
        load()
            .map { MemoryTierPolicy.settle(it, nowMs) }
            .filterNot { MemoryTierPolicy.evictable(it, nowMs) },
    )

    companion object {
        const val FILE_NAME = "memory-tiers.json"
        const val MAX_ENTRIES = 500
        const val MAX_TOTAL_BYTES = 2 * 1024 * 1024

        fun revisionOf(entries: List<MemoryTierEntry>): String {
            if (entries.isEmpty()) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            entries.sortedBy { it.id }.forEach { entry ->
                digest.update(entry.id.toByteArray(Charsets.UTF_8))
                digest.update(entry.tier.key.toByteArray(Charsets.UTF_8))
                digest.update(entry.title.toByteArray(Charsets.UTF_8))
                digest.update(entry.body.toByteArray(Charsets.UTF_8))
                digest.update(entry.weight.toString().toByteArray(Charsets.UTF_8))
                digest.update(entry.hits.toString().toByteArray(Charsets.UTF_8))
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
