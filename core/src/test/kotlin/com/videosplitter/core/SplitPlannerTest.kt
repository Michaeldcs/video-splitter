package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SplitPlannerTest {
    private val s = 1_000_000L

    private fun assertContiguous(plans: List<ClipPlan>, duration: Long) {
        assertEquals(0L, plans.first().startUs)
        assertEquals(duration, plans.last().endUs)
        plans.zipWithNext { a, b -> assertEquals(a.endUs, b.startUs, "clips must be back to back") }
        plans.forEachIndexed { i, p -> assertEquals(i + 1, p.index) }
    }

    @Test fun `one hour in 60s clips gives 60 clips (mockup Video 1)`() {
        val plans = SplitPlanner.plan(3600 * s, SplitMode.Duration(60.0))
        assertEquals(60, plans.size)
        assertTrue(plans.all { it.durationUs == 60 * s })
        assertContiguous(plans, 3600 * s)
    }

    @Test fun `30s pill on 1h30m`() {
        val plans = SplitPlanner.plan(90 * 60 * s, SplitMode.Duration(30.0))
        assertEquals(180, plans.size)
    }

    @Test fun `15s pill with remainder keeps a shorter last clip`() {
        val plans = SplitPlanner.plan(100 * s, SplitMode.Duration(15.0))
        assertEquals(7, plans.size)
        assertEquals(10 * s, plans.last().durationUs)
        assertContiguous(plans, 100 * s)
    }

    @Test fun `tiny tail is merged into previous clip`() {
        val plans = SplitPlanner.plan(60 * s + 400_000, SplitMode.Duration(30.0))
        assertEquals(2, plans.size)
        assertEquals(30 * s + 400_000, plans.last().durationUs)
        assertEquals(2, SplitPlanner.countByDuration(60 * s + 400_000, 30 * s))
    }

    @Test fun `countByDuration matches plan size`() {
        for (d in listOf(1 * s, 59 * s, 61 * s, 3599 * s + 999_999, 45 * 60 * s + 20 * s)) {
            for (c in listOf(15 * s, 30 * s, 60 * s, 90 * s)) {
                assertEquals(SplitPlanner.byDuration(d, c).size, SplitPlanner.countByDuration(d, c), "d=$d c=$c")
            }
        }
    }

    @Test fun `clip longer than video gives one clip`() {
        assertEquals(1, SplitPlanner.plan(20 * s, SplitMode.Duration(60.0)).size)
    }

    @Test fun `whatsapp 90s`() {
        val plans = SplitPlanner.plan(5 * 60 * s, SplitMode.WhatsApp(90))
        assertEquals(listOf(90 * s, 90 * s, 90 * s, 30 * s), plans.map { it.durationUs })
    }

    @Test fun `whatsapp only allows 60 or 90`() {
        assertFailsWith<IllegalArgumentException> { SplitMode.WhatsApp(30) }
    }

    @Test fun `quantity splits equally and covers whole video`() {
        val d = 100 * s + 1
        val plans = SplitPlanner.plan(d, SplitMode.Quantity(3))
        assertEquals(3, plans.size)
        assertContiguous(plans, d)
        assertTrue(plans.maxOf { it.durationUs } - plans.minOf { it.durationUs } <= 1)
    }

    @Test fun `quantity is capped so clips are at least one second`() {
        assertEquals(5, SplitPlanner.plan(5 * s, SplitMode.Quantity(50)).size)
    }

    @Test fun `file size mode keeps clips under the limit`() {
        // 124 MB over one hour, max 16 MB per clip
        val size = 124_000_000L
        val d = 3600 * s
        val plans = SplitPlanner.plan(d, SplitMode.FileSize(16_000_000L), size)
        val bytesPerUs = size.toDouble() / d
        assertTrue(plans.all { it.durationUs * bytesPerUs <= 16_000_000 }, "every clip under 16 MB")
        assertEquals(9, plans.size)
        assertContiguous(plans, d)
    }

    @Test fun `file size bigger than source gives one clip`() {
        assertEquals(1, SplitPlanner.plan(60 * s, SplitMode.FileSize(50_000_000), 10_000_000).size)
    }

    @Test fun `custom points are sorted and cleaned`() {
        val d = 100 * s
        val plans = SplitPlanner.plan(d, SplitMode.CustomPoints(listOf(50 * s, 10 * s, 10 * s + 200_000, 99_500_000, -5, 200 * s)))
        assertEquals(listOf(0L, 10 * s, 50 * s), plans.map { it.startUs })
        assertContiguous(plans, d)
    }

    @Test fun `no custom points gives the whole video`() {
        assertEquals(1, SplitPlanner.plan(10 * s, SplitMode.CustomPoints(emptyList())).size)
    }

    @Test fun `trim keeps only the selection`() {
        val p = SplitPlanner.plan(100 * s, SplitMode.Trim(10 * s, 40 * s)).single()
        assertEquals(TimeRange(10 * s, 40 * s), p.ranges.single())
    }

    @Test fun `trim selection is clamped to the video`() {
        val p = SplitPlanner.plan(100 * s, SplitMode.Trim(90 * s, 500 * s)).single()
        assertEquals(100 * s, p.endUs)
    }

    @Test fun `trim too short fails`() {
        assertFailsWith<PlanException.TooShort> { SplitPlanner.plan(100 * s, SplitMode.Trim(10 * s, 10 * s + 500_000)) }
        assertFailsWith<PlanException.InvalidSelection> { SplitPlanner.plan(100 * s, SplitMode.Trim(40 * s, 10 * s)) }
    }

    @Test fun `cut center as two clips`() {
        val plans = SplitPlanner.plan(100 * s, SplitMode.CutCenter(30 * s, 60 * s, twoClips = true))
        assertEquals(listOf(TimeRange(0, 30 * s), TimeRange(60 * s, 100 * s)), plans.map { it.ranges.single() })
    }

    @Test fun `cut center joined is one clip with two ranges`() {
        val p = SplitPlanner.plan(100 * s, SplitMode.CutCenter(30 * s, 60 * s, twoClips = false)).single()
        assertEquals(2, p.ranges.size)
        assertEquals(70 * s, p.durationUs)
    }

    @Test fun `cut center at the start leaves one part`() {
        val plans = SplitPlanner.plan(100 * s, SplitMode.CutCenter(0, 60 * s, twoClips = true))
        assertEquals(1, plans.size)
        assertEquals(TimeRange(60 * s, 100 * s), plans.single().ranges.single())
    }

    @Test fun `removing everything fails`() {
        assertFailsWith<PlanException.InvalidSelection> { SplitPlanner.plan(100 * s, SplitMode.CutCenter(0, 100 * s, true)) }
    }

    @Test fun `video shorter than a second is too short`() {
        assertFailsWith<PlanException.TooShort> { SplitPlanner.plan(500_000, SplitMode.Duration(30.0)) }
        assertEquals(0, SplitPlanner.countClips(500_000, SplitMode.Duration(30.0)))
    }

    @Test fun `mockup batch queue 1h + 45m20s + 12m15s at 30s`() {
        val durations = listOf(3600 * s, (45 * 60 + 20) * s, (12 * 60 + 15) * s)
        val total = durations.sumOf { SplitPlanner.countClips(it, SplitMode.Duration(30.0)) }
        assertEquals(120 + 91 + 25, total)
    }
}
