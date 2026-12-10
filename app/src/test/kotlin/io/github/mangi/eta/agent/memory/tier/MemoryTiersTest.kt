package io.github.mangi.eta.agent.memory.tier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MemoryTiersTest {
    private val day = MemoryTierPolicy.DAY_MS

    private fun entry(
        tier: MemoryTier = MemoryTier.L0_RAW,
        weight: Int = MemoryTierEntry.DEFAULT_WEIGHT,
        hits: Int = 0,
        ageDays: Long = 0,
        manualApproved: Boolean = false,
        body: String = "正文",
        id: String = "e1",
        nowMs: Long = 0L,
    ) = MemoryTierEntry(
        id = id,
        tier = tier,
        title = "条目$id",
        body = body,
        weight = weight,
        hits = hits,
        createdAtMs = nowMs - ageDays * day,
        lastHitAtMs = if (ageDays > 0) nowMs - ageDays * day else 0L,
        manualApproved = manualApproved,
    )

    @Test
    fun weightDecaysTenPointsPerThirtyDays() {
        // nowMs 必须给得比最大年龄更大：createdAt 落到负数会被 ageDays 当成“无锚点”返回 0
        val nowMs = 2_000L * day
        assertEquals(50, MemoryTierPolicy.decayedWeight(entry(ageDays = 29, nowMs = nowMs), nowMs))
        assertEquals(40, MemoryTierPolicy.decayedWeight(entry(ageDays = 30, nowMs = nowMs), nowMs))
        assertEquals(30, MemoryTierPolicy.decayedWeight(entry(ageDays = 60, nowMs = nowMs), nowMs))
        assertEquals(0, MemoryTierPolicy.decayedWeight(entry(ageDays = 300, nowMs = nowMs), nowMs))
    }

    @Test
    fun l0PromotesAtTwoHitsAndWeight55() {
        val nowMs = 10L * day
        val almost = entry(weight = 55, hits = 1, nowMs = nowMs)
        assertEquals(MemoryTier.L0_RAW, MemoryTierPolicy.settle(almost, nowMs).tier)
        val ready = entry(weight = 55, hits = 2, nowMs = nowMs)
        assertEquals(MemoryTier.L1_SUMMARY, MemoryTierPolicy.settle(ready, nowMs).tier)
    }

    @Test
    fun l1NeedsHitsAgeAndWeightTogether() {
        val nowMs = 100L * day
        val tooFresh = entry(tier = MemoryTier.L1_SUMMARY, weight = 60, hits = 3, ageDays = 6, nowMs = nowMs)
        assertEquals(MemoryTier.L1_SUMMARY, MemoryTierPolicy.settle(tooFresh, nowMs).tier)
        val ready = entry(tier = MemoryTier.L1_SUMMARY, weight = 60, hits = 3, ageDays = 7, nowMs = nowMs)
        assertEquals(MemoryTier.L2_PROFILE, MemoryTierPolicy.settle(ready, nowMs).tier)
    }

    @Test
    fun l2RequiresManualApproval() {
        val nowMs = 10L * day
        val unapproved = entry(tier = MemoryTier.L2_PROFILE, weight = 90, hits = 20, nowMs = nowMs)
        assertEquals(MemoryTier.L2_PROFILE, MemoryTierPolicy.settle(unapproved, nowMs).tier)
        val approved = entry(tier = MemoryTier.L2_PROFILE, weight = 90, hits = 20, manualApproved = true, nowMs = nowMs)
        assertEquals(MemoryTier.L3_RULES, MemoryTierPolicy.settle(approved, nowMs).tier)
    }

    @Test
    fun l3PromotesOnlyAfterTenHitsAndThirtyDays() {
        val nowMs = 400L * day
        val young = entry(tier = MemoryTier.L3_RULES, weight = 80, hits = 10, ageDays = 29, nowMs = nowMs)
        assertEquals(MemoryTier.L3_RULES, MemoryTierPolicy.settle(young, nowMs).tier)
        // 30 天本身扣 10 点：原始 90 衰减后正好 80，才满足 w≥80
        val ready = entry(tier = MemoryTier.L3_RULES, weight = 90, hits = 10, ageDays = 30, nowMs = nowMs)
        assertEquals(MemoryTier.L4_LONGTERM, MemoryTierPolicy.settle(ready, nowMs).tier)
    }

    @Test
    fun l4NeverPromotesFurther() {
        val nowMs = 1_000L * day
        val top = entry(tier = MemoryTier.L4_LONGTERM, weight = 100, hits = 99, ageDays = 1, nowMs = nowMs)
        assertEquals(MemoryTier.L4_LONGTERM, MemoryTierPolicy.settle(top, nowMs).tier)
    }

    @Test
    fun weightBelowTwentyDemotesOneLayerAndL0Stays() {
        val nowMs = 2_000L * day
        // 90 天只衰减到 20（不触发降层），120 天才掉到 10
        val sinking = entry(tier = MemoryTier.L2_PROFILE, weight = 50, hits = 1, ageDays = 120, nowMs = nowMs)
        assertEquals(MemoryTier.L1_SUMMARY, MemoryTierPolicy.settle(sinking, nowMs).tier)
        val bottom = entry(tier = MemoryTier.L0_RAW, weight = 50, hits = 0, ageDays = 120, nowMs = nowMs)
        assertEquals(MemoryTier.L0_RAW, MemoryTierPolicy.settle(bottom, nowMs).tier)
    }

    @Test
    fun settleWritesDecayedWeightBack() {
        val nowMs = 100L * day
        val settled = MemoryTierPolicy.settle(entry(weight = 90, ageDays = 60, nowMs = nowMs), nowMs)
        assertEquals(70, settled.weight)
    }

    @Test
    fun zeroWeightL0IsEvictable() {
        val nowMs = 1_000L * day
        assertTrue(MemoryTierPolicy.evictable(entry(weight = 10, ageDays = 900, nowMs = nowMs), nowMs))
        assertFalse(MemoryTierPolicy.evictable(entry(tier = MemoryTier.L1_SUMMARY, weight = 10, ageDays = 900, nowMs = nowMs), nowMs))
    }

    @Test
    fun renderKeepsLayerOrderAndReportsOmitted() {
        val nowMs = 10L * day
        val entries = buildList {
            repeat(4) { add(entry(tier = MemoryTier.L4_LONGTERM, weight = 90, body = "长期结论$it", id = "l4-$it", nowMs = nowMs)) }
            add(entry(tier = MemoryTier.L0_RAW, weight = 90, body = "原始素材", id = "l0-1", nowMs = nowMs))
        }
        val rendered = MemoryTierPolicy.render(entries, budgetChars = 400, nowMs = nowMs)
        assertTrue(rendered.text.startsWith("[L0 原文]"))
        assertTrue(rendered.text.contains("[L4 长期]"))
        assertTrue(rendered.text.contains("未注入"))
        assertTrue(rendered.injected in 1..entries.size)
    }

    @Test
    fun skipBlankBodyButCountTotal() {
        val nowMs = 10L * day
        val entries = listOf(
            entry(body = "", id = "blank", nowMs = nowMs),
            entry(body = "有内容", id = "ok", nowMs = nowMs),
        )
        val rendered = MemoryTierPolicy.render(entries, budgetChars = 400, nowMs = nowMs)
        assertTrue(rendered.injected >= 1)
        assertEquals(2, rendered.total)
    }

    @Test
    fun revisionTracksContentAndIgnoresOrder() {
        val nowMs = 10L * day
        val a = entry(id = "a", nowMs = nowMs)
        val b = entry(id = "b", nowMs = nowMs)
        assertEquals(MemoryTierStore.revisionOf(listOf(a, b)), MemoryTierStore.revisionOf(listOf(b, a)))
        assertNotEquals(
            MemoryTierStore.revisionOf(listOf(a, b)),
            MemoryTierStore.revisionOf(listOf(a, b.copy(weight = 90))),
        )
        assertEquals("", MemoryTierStore.revisionOf(emptyList()))
    }

    @Test
    fun storeRoundTripsUpsertsAndRemoves() {
        val dir = createTempDirectory("tiers").toFile()
        try {
            val store = MemoryTierStore(File(dir, MemoryTierStore.FILE_NAME))
            assertTrue(store.load().isEmpty())
            val nowMs = 10L * day
            store.upsert(entry(id = "a", nowMs = nowMs))
            store.upsert(entry(id = "b", tier = MemoryTier.L2_PROFILE, nowMs = nowMs))
            store.upsert(entry(id = "a", weight = 80, nowMs = nowMs))
            val loaded = store.load()
            assertEquals(2, loaded.size)
            assertEquals(80, loaded.first { it.id == "a" }.weight)
            assertEquals(MemoryTier.L2_PROFILE, loaded.first { it.id == "b" }.tier)
            store.remove("b")
            assertEquals(listOf("a"), store.load().map { it.id })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun settleAllEvictsDeadL0Entries() {
        val dir = createTempDirectory("tiers").toFile()
        try {
            val store = MemoryTierStore(File(dir, MemoryTierStore.FILE_NAME))
            val nowMs = 1_000L * day
            store.save(listOf(entry(id = "dead", weight = 10, ageDays = 900, nowMs = nowMs), entry(id = "alive", weight = 90, nowMs = nowMs)))
            val settled = store.settleAll(nowMs)
            assertEquals(listOf("alive"), settled.map { it.id })
            assertEquals(listOf("alive"), store.load().map { it.id })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun corruptFileIsBackedUpAndTreatedAsEmpty() {
        val dir = createTempDirectory("tiers").toFile()
        try {
            val file = File(dir, MemoryTierStore.FILE_NAME)
            file.writeText("{not-json", Charsets.UTF_8)
            val store = MemoryTierStore(file)
            assertTrue(store.load().isEmpty())
            assertTrue(File(dir, "${MemoryTierStore.FILE_NAME}.corrupt").isFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun manualRaiseMovesOneLayerAndMarksApprovalAtL3() {
        val nowMs = 10L * day
        val l0 = entry(tier = MemoryTier.L0_RAW, weight = 50, nowMs = nowMs)
        val raised = MemoryTierPolicy.manualRaise(l0)
        assertEquals(MemoryTier.L1_SUMMARY, raised.tier)
        assertEquals(60, raised.weight)

        val l2 = entry(tier = MemoryTier.L2_PROFILE, weight = 70, nowMs = nowMs)
        val approvedRaise = MemoryTierPolicy.manualRaise(l2)
        assertEquals(MemoryTier.L3_RULES, approvedRaise.tier)
        assertTrue(approvedRaise.manualApproved)
        assertEquals(80, approvedRaise.weight)

        val top = entry(tier = MemoryTier.L4_LONGTERM, weight = 90, nowMs = nowMs)
        assertEquals(MemoryTier.L4_LONGTERM, MemoryTierPolicy.manualRaise(top).tier)
    }

    @Test
    fun manualLowerDropsOneLayerAndTwentyWeight() {
        val nowMs = 10L * day
        val l2 = entry(tier = MemoryTier.L2_PROFILE, weight = 60, nowMs = nowMs)
        val lowered = MemoryTierPolicy.manualLower(l2)
        assertEquals(MemoryTier.L1_SUMMARY, lowered.tier)
        assertEquals(40, lowered.weight)

        val bottom = entry(tier = MemoryTier.L0_RAW, weight = 10, nowMs = nowMs)
        assertEquals(MemoryTier.L0_RAW, MemoryTierPolicy.manualLower(bottom).tier)
        assertEquals(0, MemoryTierPolicy.manualLower(bottom).weight)
    }

    @Test
    fun settleIsDueOncePerDayAndSurvivesClockRollback() {
        val now = 10_000_000L
        assertTrue(MemoryTierSettlePolicy.isDue(0L, now))
        assertFalse(MemoryTierSettlePolicy.isDue(now, now + MemoryTierSettlePolicy.INTERVAL_MS - 1))
        assertTrue(MemoryTierSettlePolicy.isDue(now, now + MemoryTierSettlePolicy.INTERVAL_MS))
        // 时钟被往回调也要结算一次，否则永远追不上 lastSettledAt
        assertTrue(MemoryTierSettlePolicy.isDue(now, now - 1))
        assertFalse(MemoryTierSettlePolicy.isDue(0L, 0L))
    }

    @Test
    fun sanitizeBodyStripsListAndHeadingMarkers() {
        val raw = "- 目标设备：tv.danmaku.bili 9.13.0\n\n## 子标题\n  * 细节一\n"
        assertEquals(
            "目标设备：tv.danmaku.bili 9.13.0\n子标题\n细节一",
            MemoryTierPolicy.sanitizeBody(raw),
        )
    }

    @Test
    fun sectionsOfSplitsTopLevelHeadingsAndDropsPreamble() {
        val md = "前言不该单独成条\n# 关系\n家人\n# 项目\nEta\n"
        val sections = MemoryTierPolicy.sectionsOf(md)
        assertEquals(listOf("关系" to "家人", "项目" to "Eta"), sections)
    }

    @Test
    fun sectionsOfFallsBackToWholeDocument() {
        val sections = MemoryTierPolicy.sectionsOf("只有一段正文\n第二行")
        assertEquals(1, sections.size)
        assertTrue(sections.first().second.contains("第二行"))
    }

    @Test
    fun sectionIdChangesWithBody() {
        assertEquals(MemoryTierPolicy.sectionId("a", "b"), MemoryTierPolicy.sectionId("a", "b"))
        assertNotEquals(MemoryTierPolicy.sectionId("a", "b"), MemoryTierPolicy.sectionId("a", "c"))
    }

    @Test
    fun contextSummaryCountsLayersAndSkipsEmptyRenders() {
        assertEquals(MemoryTierContext.EMPTY, MemoryTierContextBuilder.build(emptyList(), 400))
        val nowMs = 10L * day
        val context = MemoryTierContextBuilder.build(
            listOf(entry(id = "a", nowMs = nowMs), entry(id = "b", tier = MemoryTier.L4_LONGTERM, nowMs = nowMs)),
            400,
            nowMs,
        )
        assertTrue(context.section.startsWith("[L0 原文]"))
        assertTrue(context.summary.contains("L4=1"))
        assertEquals(2, context.total)
    }
}
