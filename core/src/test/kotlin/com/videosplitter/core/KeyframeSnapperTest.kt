package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals

class KeyframeSnapperTest {
    private val s = 1_000_000L
    // key frame every 2 s
    private val keys = LongArray(31) { it * 2 * s }

    @Test fun nearest() {
        assertEquals(30 * s, KeyframeSnapper.nearest(keys, 30 * s + 900_000))
        assertEquals(32 * s, KeyframeSnapper.nearest(keys, 31 * s + 100_000))
        assertEquals(0L, KeyframeSnapper.nearest(keys, -5))
        assertEquals(60 * s, KeyframeSnapper.nearest(keys, 99 * s))
    }

    @Test fun atOrBefore() {
        assertEquals(30 * s, KeyframeSnapper.atOrBefore(keys, 31 * s + 999_999))
        assertEquals(0L, KeyframeSnapper.atOrBefore(keys, 1))
    }

    @Test fun `snapped clips stay back to back and start on key frames`() {
        val d = 61 * s
        val plans = SplitPlanner.plan(d, SplitMode.Duration(15.0)) // 0,15,30,45,60(+1 merged)
        val snapped = KeyframeSnapper.snap(plans, keys, d)
        snapped.zipWithNext { a, b -> assertEquals(a.endUs, b.startUs) }
        assertEquals(0L, snapped.first().startUs)
        assertEquals(d, snapped.last().endUs)
        snapped.forEach { assertEquals(0L, it.startUs % (2 * s), "start ${it.startUs} on a key frame") }
    }

    @Test fun `clips that collapse are dropped and renumbered`() {
        val sparse = longArrayOf(0, 10 * s)
        val plans = SplitPlanner.plan(20 * s, SplitMode.Quantity(4)) // 0,5,10,15
        val snapped = KeyframeSnapper.snap(plans, sparse, 20 * s)
        assertEquals(listOf(1, 2), snapped.map { it.index })
        assertEquals(listOf(0L, 10 * s), snapped.map { it.startUs })
    }

    @Test fun `no key frame info leaves plans unchanged`() {
        val plans = SplitPlanner.plan(20 * s, SplitMode.Quantity(4))
        assertEquals(plans, KeyframeSnapper.snap(plans, LongArray(0), 20 * s))
    }
}
