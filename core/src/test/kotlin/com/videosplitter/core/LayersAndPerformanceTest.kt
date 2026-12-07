package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LayersAndPerformanceTest {

    private val layers = listOf(
        TextLayer("t1", "Let's start | the journey! 🌅✨\nline 2", TextFont.CURSIVE, 0xFFFFD60A.toInt(), TextShape.HEART, 0x99000000.toInt(), 0.3f, 0.7f, 1.5f),
        EmojiLayer("e1", "😊", 0.9f, 0.1f, 2f),
        ImageLayer("i1", "/data/user/0/app/files/overlays/logo 1.png", isLogo = true, aspect = 2f, x = 0.95f, y = 0.95f, scale = 0.8f),
    )

    @Test fun `layers survive encode and decode exactly`() {
        val s = LayerCodec.encode(layers)
        assertEquals(layers, LayerCodec.decode(s))
        assertEquals(3, s.lines().size, "one line per layer even with newlines and | in the text")
        assertEquals(emptyList(), LayerCodec.decode(""))
        assertEquals(1, LayerCodec.decode(s + "\nX|garbage").filterIsInstance<TextLayer>().size)
    }

    @Test fun `position is the same in every clip and proportional across resolutions`() {
        val logo = layers[2] as ImageLayer
        val (w1, h1) = LayerGeometry.imageSize(1920, 1080, logo.aspect, true, logo.scale)
        val a = LayerGeometry.place(w1, h1, 1920, 1080, logo.x, logo.y)
        val again = LayerGeometry.place(w1, h1, 1920, 1080, logo.x, logo.y)
        assertEquals(a, again) // deterministic: clip 1, clip 2 … get identical pixels
        val (w2, h2) = LayerGeometry.imageSize(1280, 720, logo.aspect, true, logo.scale)
        val b = LayerGeometry.place(w2, h2, 1280, 720, logo.x, logo.y)
        assertEquals(a.left / 1920, b.left / 1280, 0.001f)
        assertEquals(a.top / 1080, b.top / 720, 0.001f)
    }

    @Test fun `a layer dragged to the edge stays fully inside the frame`() {
        val r = LayerGeometry.place(200f, 100f, 1280, 720, 1f, 1f)
        assertEquals(1080f, r.left); assertEquals(620f, r.top)
        val r2 = LayerGeometry.place(200f, 100f, 1280, 720, 0f, 0f)
        assertEquals(0f, r2.left); assertEquals(0f, r2.top)
        val big = LayerGeometry.place(2000f, 100f, 1280, 720, 0.9f, 0.5f)
        assertEquals((1280 - 2000) / 2f, big.left) // too wide: centred
    }

    @Test fun `scale and position are clamped`() {
        val t = (layers[0] as TextLayer).scaled(10f).moved(1.4f, -0.2f) as TextLayer
        assertEquals(LayerGeometry.MAX_SCALE, t.scale)
        assertEquals(1f, t.x); assertEquals(0f, t.y)
    }

    @Test fun `sizes follow the short side`() {
        assertEquals(1080 * 0.055f, LayerGeometry.textSizePx(1920, 1080, 1f), 0.01f)
        assertEquals(LayerGeometry.textSizePx(1920, 1080, 1f), LayerGeometry.textSizePx(1080, 1920, 1f)) // portrait = same
        val (w, h) = LayerGeometry.imageSize(1000, 1000, 2f, false, 1f)
        assertEquals(300f, w); assertEquals(150f, h)
    }

    @Test fun `shapes are closed outlines that contain the text centre`() {
        for (shape in TextShape.entries.filter { it != TextShape.NONE }) {
            val (w, h) = LayerGeometry.shapeBox(shape, 300f, 60f, 50f)
            val poly = ShapePaths.outline(shape, w, h)
            assertTrue(poly.size >= 8, "$shape has an outline")
            assertTrue(poly.all { it.first in -0.5f..w + 0.5f && it.second in -0.5f..h + 0.5f }, "$shape inside its box")
            val cy = if (shape == TextShape.BUBBLE) h * 0.4f else h / 2
            assertTrue(ShapePaths.contains(poly, w / 2, cy), "$shape contains the text centre")
            assertFalse(ShapePaths.contains(poly, -1f, -1f))
        }
        assertTrue(ShapePaths.outline(TextShape.NONE, 10f, 10f).isEmpty())
    }

    @Test fun `heart is symmetric with a notch at the top`() {
        val poly = ShapePaths.heart(100f, 100f)
        assertTrue(ShapePaths.contains(poly, 50f, 60f))
        assertFalse(ShapePaths.contains(poly, 50f, 3f), "notch between the lobes")
        assertTrue(ShapePaths.contains(poly, 28f, 25f) && ShapePaths.contains(poly, 72f, 25f), "both lobes")
    }

    @Test fun `circle, heart and star boxes are square`() {
        for (s in listOf(TextShape.CIRCLE, TextShape.HEART, TextShape.STAR, TextShape.BURST)) {
            val (w, h) = LayerGeometry.shapeBox(s, 300f, 60f, 50f)
            assertEquals(w, h)
        }
    }

    @Test fun `clip counter is small, at the top centre, and fits three digits`() {
        val r = ClipCounter.rect(1920, 1080)
        assertEquals(960f, r.centerX, 0.01f)
        assertTrue(r.top < 1080 * 0.05f)
        assertEquals(1080 * 0.065f, r.width, 0.01f)
        assertEquals(28f, ClipCounter.diameter(320, 240)) // minimum stays readable
        assertTrue(ClipCounter.textSize(1920, 1080, "100") < ClipCounter.textSize(1920, 1080, "7"))
        assertEquals(listOf("1", "2", "3"), (1..3).map { ClipCounter.label(it) })
    }

    @Test fun `parallel workers`() {
        assertEquals(3, Parallelism.streamCopyWorkers(8, 50))
        assertEquals(2, Parallelism.streamCopyWorkers(4, 50))
        assertEquals(1, Parallelism.streamCopyWorkers(2, 50))
        assertEquals(2, Parallelism.streamCopyWorkers(8, 2))
        assertEquals(1, Parallelism.streamCopyWorkers(8, 1))
        assertEquals(1, Parallelism.streamCopyWorkers(8, 50, lowRamDevice = true))
        assertEquals(1, Parallelism.reencodeWorkers())
    }

    @Test fun `sample buffer never holds more than one big sample`() {
        assertEquals(1 shl 20, Parallelism.sampleBufferBytes(emptyList()))
        assertEquals(2_000_000, Parallelism.sampleBufferBytes(listOf(2_000_000, 8_000)))
        assertEquals(16 shl 20, Parallelism.sampleBufferBytes(listOf(500_000_000)))
        assertEquals(64 * 1024, Parallelism.sampleBufferBytes(listOf(100)))
    }

    @Test fun `parallel progress`() {
        val p = ParallelProgress(10, alreadyDone = 2)
        p.update(3, 0.5f); p.update(4, 0.25f)
        assertEquals((2 + 0.75f) / 10, p.fraction(), 0.0001f)
        p.complete(3)
        assertEquals(3, p.done)
        assertEquals((3 + 0.25f) / 10, p.fraction(), 0.0001f)
        p.abandon(4)
        assertEquals(0.3f, p.fraction(), 0.0001f)
    }
}
