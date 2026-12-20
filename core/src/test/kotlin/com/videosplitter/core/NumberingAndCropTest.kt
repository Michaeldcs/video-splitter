package com.videosplitter.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NumberingAndCropTest {
    @Test fun `plain number counts 1 2 3`() {
        assertEquals(listOf("1", "2", "3", "4"), (1..4).map { ClipNumbering.label("1", it) })
        assertEquals("1", ClipNumbering.label("", 1))
        assertEquals("7", ClipNumbering.label("  ", 7))
    }

    @Test fun `number inside text is found and counted up`() {
        assertEquals(listOf("parte 2", "parte 3", "parte 4"), (1..3).map { ClipNumbering.label("parte 2", it) })
        assertEquals("Part 10/end", ClipNumbering.label("Part 9/end", 2))
        assertEquals("continuação 3", ClipNumbering.label("continuação 1", 3))
        // the last number counts
        assertEquals("Dia 5 - parte 3", ClipNumbering.label("Dia 5 - parte 1", 3))
        // leading zeros kept, and grow when needed
        assertEquals(listOf("01", "02", "10"), listOf(1, 2, 10).map { ClipNumbering.label("01", it) })
        assertEquals("100", ClipNumbering.label("099", 2))
    }

    @Test fun `text without a number gets one`() {
        assertEquals("continuação 1", ClipNumbering.label("continuação", 1))
        assertEquals("continuação 4", ClipNumbering.label("continuação", 4))
    }

    @Test fun `preview line`() {
        assertEquals("parte 2 · parte 3 · parte 4", ClipNumbering.preview("parte 2", 3))
        assertEquals("1 · 2 · 3 · 4 … 12", ClipNumbering.preview("1", 12))
    }

    @Test fun `number layer becomes the right text per clip and keeps its style`() {
        val n = NumberLayer("n", "parte 2", x = 0.1f, y = 0.9f, opacity = 0.6f, fx = TextFx(outline = 0xFF000000.toInt()))
        val t = n.asTextFor(5)
        assertEquals("parte 6", t.text)
        assertEquals(0.1f, t.x); assertEquals(0.9f, t.y); assertEquals(0.6f, t.opacity)
        assertEquals(n.fx, t.fx)
    }

    @Test fun `effects, number and crop survive save and restore`() {
        val layers = listOf(
            TextLayer("t", "Hello", showSeconds = 5.0, fx = TextFx(outline = 0xFF000000.toInt(), shadow = true, glow = 0xFF00E5FF.toInt(), gradientTo = 0xFFFF0000.toInt(), upper = true)),
            NumberLayer("n", "parte 2", font = TextFont.SERIF_BOLD, fx = TextTheme.GOLD.fx, rotation = 15f, showSeconds = 3.0),
            ImageLayer("i", "/p.png", false, 1.5f, crop = CropRect(0.1f, 0.2f, 0.7f, 0.9f)),
        )
        assertEquals(layers, LayerCodec.decode(LayerCodec.encode(layers)))
        // a revision-2 save (no effects / crop fields) still loads
        val old = LayerCodec.decode("T|t|Hi|BOLD|-1|ROUNDED|-1728053248|0.5|0.82|1.0|1.0|0.0")
        assertEquals(TextFx(), (old.single() as TextLayer).fx)
    }

    @Test fun `themes set font colours shape and effects, caps effect`() {
        val t = TextLayer("t", "gold text").withTheme(TextTheme.GOLD)
        assertEquals(TextFont.SERIF_BOLD, t.font)
        assertTrue(t.fx.gradientTo != 0 && t.fx.outline != 0)
        assertEquals("FIRE!", TextLayer("t", "fire!").withTheme(TextTheme.FIRE).shownText)
        assertTrue(TextTheme.entries.size >= 10)
        assertTrue(TextFont.entries.size >= 20)
    }

    @Test fun `crop ratios and aspect`() {
        val sq = CropMath.centered(1f, 2f) // square inside a 2:1 image
        assertEquals(0.25f, sq.left, 1e-5f); assertEquals(0.75f, sq.right, 1e-5f)
        assertEquals(1f, sq.aspectOf(2f), 1e-5f)
        val wide = CropMath.centered(16f / 9f, 9f / 16f) // 16:9 inside a portrait image
        assertEquals(16f / 9f, wide.aspectOf(9f / 16f), 1e-4f)
        assertEquals(CropRect.FULL, CropMath.centered(null, 1.3f))
    }

    @Test fun `crop dragging stays inside, keeps minimum and ratio`() {
        val r = CropRect(0.2f, 0.2f, 0.6f, 0.6f)
        val moved = CropMath.drag(r, CropHandle.MOVE, 0.9f, -0.9f, null, 1f)
        assertEquals(CropRect(0.6f, 0f, 1f, 0.4f).toString().length > 0, true)
        assertEquals(1f, moved.right, 1e-5f); assertEquals(0f, moved.top, 1e-5f); assertEquals(0.4f, moved.width, 1e-5f)
        val tiny = CropMath.drag(r, CropHandle.BOTTOM_RIGHT, -1f, -1f, null, 1f)
        assertEquals(CropMath.MIN, tiny.width, 1e-5f); assertEquals(CropMath.MIN, tiny.height, 1e-5f)
        val sq = CropMath.drag(r, CropHandle.BOTTOM_RIGHT, 0.3f, 0.1f, 1f, 1f)
        assertEquals(sq.width, sq.height, 1e-5f)
        assertTrue(sq.right <= 1f && sq.bottom <= 1f)
        assertEquals(0.2f, sq.left, 1e-5f); assertEquals(0.2f, sq.top, 1e-5f) // opposite corner fixed
        val tl = CropMath.drag(r, CropHandle.TOP_LEFT, -0.5f, -0.1f, 1f, 1f)
        assertEquals(0.6f, tl.right, 1e-5f); assertEquals(0.6f, tl.bottom, 1e-5f)
        assertTrue(tl.left >= 0f && tl.top >= 0f)
        assertEquals(tl.width, tl.height, 1e-5f)
    }
}
