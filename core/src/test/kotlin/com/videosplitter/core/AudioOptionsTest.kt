package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioOptionsTest {
    private val hour = 3600L * 1_000_000L

    @Test fun `mockup estimate 1h split every 60s gives 60 clips`() {
        val e = AudioMath.estimate(hour, AudioOptions(AudioFormat.MP3, AudioQuality.K256, AudioSplit.Segments(60)))
        assertEquals(60, e.clipCount)
        assertEquals(115_200_000L, e.totalBytes) // 256 kbps * 3600 s / 8
    }

    @Test fun `bitrate drives mp3 and m4a size`() {
        val k128 = AudioMath.estimate(hour, AudioOptions(AudioFormat.M4A, AudioQuality.K128)).totalBytes
        val k320 = AudioMath.estimate(hour, AudioOptions(AudioFormat.M4A, AudioQuality.K320)).totalBytes
        assertEquals(57_600_000L + 1024, k128)
        assertEquals(144_000_000L + 1024, k320)
    }

    @Test fun `wav ignores bitrate and uses 16-bit PCM`() {
        val a = AudioMath.estimate(hour, AudioOptions(AudioFormat.WAV, AudioQuality.K128), 44_100, 2)
        val b = AudioMath.estimate(hour, AudioOptions(AudioFormat.WAV, AudioQuality.K320), 44_100, 2)
        assertEquals(a, b)
        assertEquals(44_100L * 2 * 2 * 3600 + 44, a.totalBytes)
    }

    @Test fun `wav of a 5 channel source is estimated as stereo`() {
        val e = AudioMath.estimate(10_000_000L, AudioOptions(AudioFormat.WAV), 48_000, 6)
        assertEquals(48_000L * 2 * 2 * 10 + 44, e.totalBytes)
    }

    @Test fun `whole audio is one file`() {
        assertEquals(listOf(TimeRange(0, hour)), AudioMath.segments(hour, AudioSplit.Whole))
    }

    @Test fun `segments cover the audio back to back`() {
        val d = 125L * 1_000_000L
        val segs = AudioMath.segments(d, AudioSplit.Segments(60))
        assertEquals(listOf(TimeRange(0, 60_000_000), TimeRange(60_000_000, 120_000_000), TimeRange(120_000_000, d)), segs)
    }

    @Test fun `interval stepper`() {
        assertEquals(90, AudioMath.nextInterval(60))
        assertEquals(45, AudioMath.previousInterval(60))
        assertEquals(3600, AudioMath.nextInterval(3600))
        assertEquals(5, AudioMath.previousInterval(5))
        assertEquals(10, AudioMath.nextInterval(7))
    }

    @Test fun `mp3 sample rate needs MPEG-1 for high bitrates`() {
        assertEquals(44_100, AudioMath.mp3OutputSampleRate(44_100, 320))
        assertEquals(48_000, AudioMath.mp3OutputSampleRate(48_000, 256))
        assertEquals(44_100, AudioMath.mp3OutputSampleRate(22_050, 256))
        assertEquals(22_050, AudioMath.mp3OutputSampleRate(22_050, 128))
        assertEquals(44_100, AudioMath.mp3OutputSampleRate(96_000, 128))
    }

    @Test fun `aac bitrate is capped for mono`() {
        assertEquals(192_000, AudioMath.aacBitrate(320, 1))
        assertEquals(320_000, AudioMath.aacBitrate(320, 2))
        assertEquals(128_000, AudioMath.aacBitrate(128, 1))
    }

    @Test fun `formats and labels`() {
        assertEquals(listOf("MP3", "M4A", "WAV"), AudioFormat.entries.map { it.label })
        assertEquals(listOf(128, 256, 320), AudioQuality.entries.map { it.kbps })
        assertTrue(AudioFormat.WAV.lossless)
    }
}
