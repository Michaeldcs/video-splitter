package com.videosplitter.core

import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Mp3EncoderTest {

    private fun sine(seconds: Double, rate: Int, channels: Int): ShortArray {
        val frames = (seconds * rate).toInt()
        return ShortArray(frames * channels) { i ->
            val f = i / channels
            (sin(2 * PI * 440 * f / rate) * 12_000).toInt().toShort()
        }
    }

    /** Parses MPEG audio frame headers; returns (frameCount, bitrateKbps of first frame, sampleRate). */
    private fun scanFrames(mp3: ByteArray): Triple<Int, Int, Int> {
        val mpeg1L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
        val rates = intArrayOf(44_100, 48_000, 32_000, 0)
        var i = 0
        var count = 0
        var firstKbps = -1
        var rate = -1
        while (i + 4 <= mp3.size) {
            val b1 = mp3[i].toInt() and 0xFF
            val b2 = mp3[i + 1].toInt() and 0xFF
            val b3 = mp3[i + 2].toInt() and 0xFF
            if (b1 == 0xFF && (b2 and 0xE0) == 0xE0) {
                val versionBits = (b2 shr 3) and 3
                val layerBits = (b2 shr 1) and 3
                assertEquals(3, versionBits, "MPEG-1")
                assertEquals(1, layerBits, "Layer III")
                val kbps = mpeg1L3[(b3 shr 4) and 0xF]
                val sr = rates[(b3 shr 2) and 3]
                val pad = (b3 shr 1) and 1
                if (firstKbps < 0) { firstKbps = kbps; rate = sr }
                val len = 144_000 * kbps / sr + pad
                assertTrue(len > 0)
                i += len
                count++
            } else {
                error("lost frame sync at byte $i")
            }
        }
        return Triple(count, firstKbps, rate)
    }

    private fun encode(rate: Int, channels: Int, kbps: Int, seconds: Double): ByteArray {
        val out = ByteArrayOutputStream()
        Mp3Encoder(rate, channels, kbps).use { enc ->
            val pcm = sine(seconds, rate, channels)
            val chunk = 4096 * channels
            var off = 0
            while (off < pcm.size) {
                val n = minOf(chunk, pcm.size - off)
                out.write(enc.encode(pcm.copyOfRange(off, off + n)))
                off += n
            }
            out.write(enc.flush())
        }
        return out.toByteArray()
    }

    @Test fun `encodes stereo 44_1 kHz at each quality with the right bitrate`() {
        for (kbps in AudioQuality.entries.map { it.kbps }) {
            val mp3 = encode(44_100, 2, kbps, 2.0)
            val (frames, firstKbps, sr) = scanFrames(mp3)
            assertEquals(kbps, firstKbps, "bitrate in frame header")
            assertEquals(44_100, sr)
            // 2 s of audio = ~76.6 frames of 1152 samples (+ encoder delay/padding)
            assertTrue(frames in 76..82, "frame count $frames")
            val expected = kbps * 1000 / 8 * 2
            assertTrue(mp3.size in (expected * 0.95).toInt()..(expected * 1.1).toInt(), "size ${mp3.size} ~ $expected")
        }
    }

    @Test fun `mono 48 kHz`() {
        val (frames, kbps, sr) = scanFrames(encode(48_000, 1, 128, 1.0))
        assertEquals(128, kbps)
        assertEquals(48_000, sr)
        assertTrue(frames >= 40)
    }

    @Test fun `low sample rate source is resampled for 320 kbps`() {
        val enc = Mp3Encoder(22_050, 2, 320)
        assertEquals(44_100, enc.outputSampleRate)
        enc.close()
        val (_, kbps, sr) = scanFrames(encode(22_050, 2, 320, 1.0))
        assertEquals(320, kbps)
        assertEquals(44_100, sr)
    }
}
