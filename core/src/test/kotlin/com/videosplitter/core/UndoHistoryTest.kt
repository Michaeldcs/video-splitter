package com.videosplitter.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class UndoHistoryTest {
    private val sticker = EmojiLayer("e", "😂", 0.5f, 0.5f)
    private val text = TextLayer("t", "Hi")

    @Test fun `undo steps back one action at a time in reverse order`() {
        val h = UndoHistory<List<OverlayLayer>>()
        var layers: List<OverlayLayer> = emptyList()
        fun change(next: List<OverlayLayer>) { h.record(layers); layers = next }
        change(layers + sticker)                       // add sticker
        change(layers + text)                          // add text
        change(layers.filterNot { it.id == "e" })      // remove sticker
        assertEquals(3, h.size)
        layers = h.undo()!!                            // sticker comes back
        assertEquals(listOf(sticker, text), layers)
        layers = h.undo()!!
        assertEquals(listOf(sticker), layers)
        layers = h.undo()!!
        assertEquals(emptyList<OverlayLayer>(), layers)
        assertNull(h.undo())
        assertFalse(h.canUndo)
    }

    @Test fun `one drag gesture is one undo step`() {
        val h = UndoHistory<List<OverlayLayer>>()
        var layers: List<OverlayLayer> = listOf(sticker)
        repeat(30) { i -> h.record(layers, "gesture:1"); layers = listOf(sticker.moved(0.5f + i * 0.01f, 0.5f)) }
        h.breakGroup()
        repeat(10) { h.record(layers, "scale:e"); layers = listOf((layers[0]).scaled(2f)) }
        assertEquals(2, h.size)
        assertEquals(0.79f, h.undo()!![0].x, 0.0001f) // before the resize, after the drag
        assertEquals(listOf(sticker), h.undo())        // before the drag
    }

    @Test fun `same key after breakGroup is a new step`() {
        val h = UndoHistory<Int>()
        h.record(1, "text:t"); h.record(2, "text:t")
        h.breakGroup()
        h.record(3, "text:t")
        assertEquals(2, h.size)
        assertEquals(3, h.undo()); assertEquals(1, h.undo())
    }

    @Test fun `undo all returns the very first state, even past the limit`() {
        val h = UndoHistory<Int>(limit = 5)
        for (i in 0 until 20) h.record(i)
        assertEquals(5, h.size)
        assertEquals(0, h.undoAll())
        assertFalse(h.canUndo)
        assertNull(h.undoAll())
        // works again after a fresh start
        h.record(7); h.record(8)
        assertTrue(h.canUndo)
        assertEquals(7, h.undoAll())
    }

    @Test fun `undo after partial undos keeps the origin right`() {
        val h = UndoHistory<Int>()
        h.record(0); h.record(1); h.record(2)
        assertEquals(2, h.undo())
        h.record(5)
        assertEquals(0, h.undoAll())
    }
}

class LayerEditingTest {
    @Test fun `opacity and rotation survive save and restore, old saves still load`() {
        val layers = listOf(
            TextLayer("t", "Hi", opacity = 0.4f, rotation = -30f),
            EmojiLayer("e", "😂", opacity = 0.75f, rotation = 45f),
            ImageLayer("i", "/x/logo.png", true, 2f, opacity = 0.5f, rotation = 90f),
        )
        assertEquals(layers, LayerCodec.decode(LayerCodec.encode(layers)))
        val old = LayerCodec.decode("E|e|%F0%9F%98%82|0.5|0.5|1.0")
        assertEquals(1f, old.single().opacity); assertEquals(0f, old.single().rotation)
    }

    @Test fun `opacity is clamped, rotation is normalised and snaps straight`() {
        val e = EmojiLayer("e", "⭐")
        assertEquals(0.1f, e.withOpacity(0f).opacity)
        assertEquals(1f, e.withOpacity(3f).opacity)
        assertEquals(-90f, e.rotated(270f).rotation)
        assertEquals(0f, e.rotated(358f).rotation)
        assertEquals(90f, e.rotated(92f).rotation)
        assertEquals(45f, e.rotated(405f).rotation)
        assertEquals(180f, e.rotated(-181f).rotation)
    }

    @Test fun `hit test follows the rotation`() {
        val r = PixelRect(100f, 100f, 200f, 20f) // wide, thin bar centred at (200, 110)
        assertTrue(LayerGeometry.hit(r, 0f, 290f, 110f))
        assertFalse(LayerGeometry.hit(r, 90f, 290f, 110f)) // turned upright: the far right end is now empty
        assertTrue(LayerGeometry.hit(r, 90f, 200f, 195f))   // ...and the bar now reaches down here
        val (hx, hy) = LayerGeometry.handlePoint(r, 90f)
        assertEquals(190f, hx, 0.01f); assertEquals(210f, hy, 0.01f)
    }
}
