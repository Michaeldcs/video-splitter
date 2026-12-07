package com.videosplitter.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class WavAndPcmTest {

    @Test fun `wav header fields`() {
        val h = WavHeader.build(44_100, 2, 16, 1_000L)
        assertEquals(44, h.size)
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(h, 0, 4))
        assertEquals(1036, b.getInt(4))
        assertEquals("WAVEfmt ", String(h, 8, 8))
        assertEquals(16, b.getInt(16))
        assertEquals(1, b.getShort(20).toInt())
        assertEquals(2, b.getShort(22).toInt())
        assertEquals(44_100, b.getInt(24))
        assertEquals(176_400, b.getInt(28))
        assertEquals(4, b.getShort(32).toInt())
        assertEquals(16, b.getShort(34).toInt())
        assertEquals("data", String(h, 36, 4))
        assertEquals(1000, b.getInt(40))
    }

    @Test fun `bytes and shorts round trip`() {
        val shorts = shortArrayOf(0, 1, -1, Short.MAX_VALUE, Short.MIN_VALUE, 1234)
        val bytes = PcmTools.shortsToBytes(shorts)
        assertContentEquals(shorts, PcmTools.bytesToShorts(bytes, 0, bytes.size))
    }

    @Test fun `downmix 6 channels to stereo`() {
        val six = shortArrayOf(1000, 2000, 0, 0, 0, 0)
        val st = PcmTools.downmixToStereo(six, 6)
        assertEquals(2, st.size)
        assertEquals(700, st[0].toInt())
        assertEquals(1400, st[1].toInt())
        val stereo = shortArrayOf(1, 2)
        assertContentEquals(stereo, PcmTools.downmixToStereo(stereo, 2))
    }

    private class Recorder : PcmSegmenter.Listener {
        val bytes = HashMap<Int, Int>()
        val events = ArrayList<String>()
        override fun onSegmentStart(index: Int) { events += "start$index" }
        override fun onData(index: Int, pcm: ByteArray, offset: Int, length: Int) { bytes.merge(index, length, Int::plus) }
        override fun onSegmentEnd(index: Int) { events += "end$index" }
    }

    @Test fun `segmenter cuts at exact sample boundaries`() {
        val rate = 1000 // 1000 frames/s keeps numbers readable
        val ch = 2
        val segs = AudioMath.segments(2_500_000, AudioSplit.Segments(1)) // 0-1, 1-2, 2-2.5 s
        // the 0.5 s tail is not merged (it is not < 1 s? it is) -> merged: 0-1, 1-2.5
        val rec = Recorder()
        val seg = PcmSegmenter(rate, ch, segs, rec)
        // feed 2.5 s in chunks of 0.3 s (300 frames = 1200 bytes)
        var pts = 0L
        val chunk = ByteArray(300 * ch * 2)
        while (pts < 2_500_000) {
            val framesLeft = ((2_500_000 - pts) * rate / 1_000_000).toInt()
            val len = minOf(chunk.size, framesLeft * ch * 2)
            seg.feed(chunk, 0, len, pts)
            pts += len / (ch * 2) * 1_000_000L / rate
        }
        seg.finish()
        assertEquals(segs.size, seg.finishedSegments)
        segs.forEachIndexed { i, r ->
            val frames = (r.endUs - r.startUs) * rate / 1_000_000
            assertEquals((frames * ch * 2).toInt(), rec.bytes[i], "segment $i size")
        }
        assertEquals(segs.indices.flatMap { listOf("start$it", "end$it") }, rec.events)
    }

    @Test fun `segmenter handles a stream starting mid-way and gaps`() {
        val rate = 1000
        val segs = listOf(TimeRange(0, 1_000_000), TimeRange(1_000_000, 2_000_000))
        val rec = Recorder()
        val seg = PcmSegmenter(rate, 1, segs, rec)
        seg.feed(ByteArray(1000), 0, 1000, 500_000) // 500 frames from 0.5 s to 1.0 s
        seg.feed(ByteArray(2000), 0, 2000, 1_000_000) // 1000 frames from 1.0 s to 2.0 s
        seg.feed(ByteArray(200), 0, 200, 2_000_000) // past the end: ignored
        seg.finish()
        assertEquals(1000, rec.bytes[0])
        assertEquals(2000, rec.bytes[1])
        assertEquals(2, seg.finishedSegments)
    }
}
