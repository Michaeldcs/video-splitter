package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FormattersAndNamingTest {
    private val s = 1_000_000L

    @Test fun durations() {
        assertEquals("1h 00m 00s", Formatters.longDuration(3600 * s))
        assertEquals("4m 05s", Formatters.longDuration(245 * s))
        assertEquals("35s", Formatters.longDuration(35 * s))
        assertEquals("1:00:00", Formatters.clock(3600 * s))
        assertEquals("45:20", Formatters.clock((45 * 60 + 20) * s))
        assertEquals("0:30", Formatters.clock(30 * s))
        assertEquals("1h", Formatters.compact(3600 * s))
        assertEquals("45m", Formatters.compact((45 * 60 + 20) * s))
        assertEquals("12m", Formatters.compact((12 * 60 + 15) * s))
        assertEquals("60s", Formatters.clipLength(60 * s))
        assertEquals("30s", Formatters.clipLength(30 * s))
        assertEquals("2.5s", Formatters.clipLength(2_500_000))
        assertEquals("1m 30s", Formatters.clipLength(90 * s))
    }

    @Test fun sizes() {
        assertEquals("12.4 MB", Formatters.size(12_400_000))
        assertEquals("124 MB", Formatters.size(124_000_000))
        assertEquals("980 KB", Formatters.size(980_000))
        assertEquals("1.2 GB", Formatters.size(1_200_000_000))
    }

    @Test fun numbers() {
        assertEquals("01", Formatters.clipNumber(1, 9))
        assertEquals("09", Formatters.clipNumber(9, 100).takeLast(2))
        assertEquals("009", Formatters.clipNumber(9, 100))
        assertEquals("68%", Formatters.percent(0.68f))
    }

    @Test fun naming() {
        assertEquals("My trip", OutputNaming.folderName("My trip.mp4"))
        assertEquals("a_b_c", OutputNaming.folderName("a/b:c.mov"))
        assertEquals("Video", OutputNaming.folderName(".mp4"))
        assertEquals("Trip (3)", OutputNaming.unique("Trip", setOf("Trip", "Trip (2)")))
        assertEquals("Perform_Split_01.mp4", OutputNaming.clipFileName(1, 60))
        assertEquals("Perform_Split_001.mp4", OutputNaming.clipFileName(1, 235))
        assertEquals("Perform_Split_Size_03.mp4", OutputNaming.clipFileName(3, 9, bySize = true))
        assertEquals("Trip.mp3", OutputNaming.audioFileName("Trip.mp4", 1, 1, AudioFormat.MP3))
        assertEquals("Trip_Audio_02.wav", OutputNaming.audioFileName("Trip.mp4", 2, 10, AudioFormat.WAV))
        assertEquals("Movies/Video Splitter/Trip", OutputNaming.videoRelativePath("Trip"))
    }

    @Test fun resolutions() {
        assertEquals(Size(1280, 720), Resolution.P720.targetSize(1920, 1080))
        assertEquals(Size(720, 1280), Resolution.P720.targetSize(1080, 1920)) // portrait
        assertEquals(null, Resolution.P1080.targetSize(1280, 720)) // never upscale
        assertEquals(null, Resolution.ORIGINAL.targetSize(1920, 1080))
        val s = Resolution.P480.targetSize(1918, 1078)!!
        assertEquals(0, s.width % 2); assertEquals(0, s.height % 2)
        assertEquals(listOf("Original", "1080P", "720P", "480P", "360P", "240P"), Resolution.entries.map { it.label })
        assertTrue(Resolution.P720.videoBitrate(Size(1280, 720)) in 2_000_000..4_000_000)
    }

    @Test fun `custom duration input`() {
        assertEquals(45.0, Formatters.parseDuration("45"))
        assertEquals(150.0, Formatters.parseDuration("2:30"))
        assertEquals(3600.0, Formatters.parseDuration("1:00:00"))
        assertEquals(null, Formatters.parseDuration(""))
        assertEquals(null, Formatters.parseDuration("abc"))
        assertEquals(null, Formatters.parseDuration("0"))
        assertEquals(null, Formatters.parseDuration("1::2"))
    }
}
