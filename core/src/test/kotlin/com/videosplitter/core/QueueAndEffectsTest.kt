package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QueueAndEffectsTest {

    private val jobs = listOf(
        JobProgress("Video 1", JobStatus.COMPLETED, 100, 100),
        JobProgress("Video 2", JobStatus.RUNNING, 90, 61, 0.2f),
        JobProgress("Video 3", JobStatus.QUEUED, 24, 0),
    )

    @Test fun `home export queue lines`() {
        assertEquals("Video 2: Exporting... (68%)", QueueMath.currentLine(jobs))
        assertEquals("2 of 3 videos completing", QueueMath.completingLine(jobs))
        assertEquals("(100 Clips) - Completed", QueueMath.folderSubtitle(jobs[0]))
        assertEquals("(24 Clips) - In Queue", QueueMath.folderSubtitle(jobs[2]))
        assertEquals("Clip 62 of 90 • 29 left", QueueMath.notificationLine(jobs[1]))
        assertEquals("Batch Queue: 3 Videos • 235 Clips", QueueMath.batchSummary(3, 235))
    }

    @Test fun `overall fraction weights by clips`() {
        val f = QueueMath.overallFraction(jobs)
        assertEquals((100 + 61.2f) / 214f, f, 0.001f)
        assertEquals(0f, QueueMath.overallFraction(emptyList()))
    }

    @Test fun `all done`() {
        val done = jobs.map { it.copy(status = JobStatus.COMPLETED, doneClips = it.totalClips) }
        assertEquals("All 3 videos completed", QueueMath.completingLine(done))
        assertEquals("All exports completed", QueueMath.currentLine(done))
    }

    @Test fun `split info text`() {
        val plans = SplitPlanner.plan(180_000_000, SplitMode.Duration(30.0))
        assertEquals("Split into 6 clips, each clip 30s", QueueMath.splitInfo(plans))
    }

    @Test fun `colour looks`() {
        val white = floatArrayOf(1f, 1f, 1f)
        val red = floatArrayOf(1f, 0f, 0f)
        ColorMatrices.apply(ColorMatrices.identity(), red).let { assertTrue(it.contentEquals(red)) }
        val grey = ColorMatrices.apply(ColorMatrices.forEffect(VideoEffect.MONO), red)
        assertEquals(grey[0], grey[1], 1e-5f); assertEquals(grey[1], grey[2], 1e-5f)
        assertEquals(0.2126f, grey[0], 1e-4f)
        ColorMatrices.apply(ColorMatrices.forEffect(VideoEffect.MONO), white).forEach { assertEquals(1f, it, 1e-4f) }
        val sepia = ColorMatrices.apply(ColorMatrices.forEffect(VideoEffect.SEPIA), floatArrayOf(0.5f, 0.5f, 0.5f))
        assertTrue(sepia[0] > sepia[1] && sepia[1] > sepia[2], "sepia is warm")
        val m = ColorMatrices.multiply(ColorMatrices.identity(), ColorMatrices.forEffect(VideoEffect.WARM))
        assertTrue(m.contentEquals(ColorMatrices.forEffect(VideoEffect.WARM)))
        assertEquals(20, ColorMatrices.toAndroidColorMatrix(ColorMatrices.identity()).size)
    }
}
