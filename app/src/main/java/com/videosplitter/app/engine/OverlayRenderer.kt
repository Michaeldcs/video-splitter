package com.videosplitter.app.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.videosplitter.core.ClipCounter
import com.videosplitter.core.EmojiLayer
import com.videosplitter.core.ImageLayer
import com.videosplitter.core.LayerGeometry
import com.videosplitter.core.OverlayLayer
import com.videosplitter.core.PixelRect
import com.videosplitter.core.ShapePaths
import com.videosplitter.core.TextFont
import com.videosplitter.core.TextLayer
import com.videosplitter.core.TextShape
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draws the overlay layers and the clip-number circle on one transparent bitmap the size of the
 * output frame. Media3's OverlayEffect lays it over every frame of the clip, so a layer is in the
 * same place in every clip. All sizes and positions come from core's [LayerGeometry] /
 * [ClipCounter], the same rules the live preview uses.
 */
object OverlayRenderer {

    /**
     * [base] is the layer bitmap without the counter. Render it once per job with [renderLayers]
     * and pass it here for each clip, so images are decoded only once.
     */
    fun render(width: Int, height: Int, spec: OverlaySpec, base: Bitmap? = null): Bitmap {
        val bmp = base?.copy(Bitmap.Config.ARGB_8888, true) ?: renderLayers(width, height, spec)
        spec.clipNumber?.let { drawCounter(Canvas(bmp), width, height, it) }
        return bmp
    }

    /** Layers only, in list order (later layers on top). */
    fun renderLayers(width: Int, height: Int, spec: OverlaySpec): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (layer in spec.layers) runCatching { drawLayer(canvas, width, height, layer) }
        return bmp
    }

    /** Supplies photo/logo bitmaps; the live preview passes a cache so drags don't re-decode. */
    fun interface ImageSource {
        fun load(path: String, reqW: Int, reqH: Int): Bitmap?
    }

    /**
     * Draws one layer on [canvas] for a [w] x [h] frame starting at (0, 0). Used by the export
     * and, unchanged, by the live preview, so what you place is what you get.
     */
    fun drawLayer(canvas: Canvas, w: Int, h: Int, layer: OverlayLayer, images: ImageSource? = null) {
        val r = bounds(w, h, layer)
        // Opacity applies to the whole layer (shape + text together), rotation turns it around its centre.
        val alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
        val saved = if (alpha < 255) canvas.saveLayerAlpha(null, alpha) else canvas.save()
        if (layer.rotation != 0f) canvas.rotate(layer.rotation, r.centerX, r.centerY)
        when (layer) {
            is TextLayer -> drawText(canvas, w, h, layer)
            is EmojiLayer -> drawEmoji(canvas, w, h, layer)
            is ImageLayer -> drawImage(canvas, w, h, layer, images)
        }
        canvas.restoreToCount(saved)
    }

    /** Where [layer] lands in a [w] x [h] frame (for hit-testing and the selection frame). */
    fun bounds(w: Int, h: Int, layer: OverlayLayer): PixelRect = when (layer) {
        is TextLayer -> textGeometry(w, h, layer)?.rect ?: PixelRect(layer.x * w, layer.y * h, 0f, 0f)
        is EmojiLayer -> emojiGeometry(w, h, layer).second
        is ImageLayer -> LayerGeometry.imageSize(w, h, layer.aspect, layer.isLogo, layer.scale).let { (bw, bh) ->
            LayerGeometry.place(bw, bh, w, h, layer.x, layer.y)
        }
    }

    fun typefaceFor(font: TextFont): Typeface {
        val style = when {
            font.bold && font.italic -> Typeface.BOLD_ITALIC
            font.bold -> Typeface.BOLD
            font.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(font.family, style)
    }

    private class TextGeometry(val layout: StaticLayout, val maxTextW: Int, val textH: Float, val boxW: Float, val boxH: Float, val rect: PixelRect)

    private fun textGeometry(w: Int, h: Int, l: TextLayer): TextGeometry? {
        if (l.text.isBlank()) return null
        val size = LayerGeometry.textSizePx(w, h, l.scale)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = l.color
            textSize = size
            typeface = typefaceFor(l.font)
            // Without a shape, a soft shadow keeps the text readable on any background.
            if (l.shape == TextShape.NONE) setShadowLayer(size * 0.15f, 0f, size * 0.05f, 0xCC000000.toInt())
        }
        val maxTextW = (w * 0.86f).roundToInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(l.text, 0, l.text.length, p, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(4)
            .setIncludePad(false)
            .build()
        var textW = 0f
        for (i in 0 until layout.lineCount) textW = max(textW, layout.getLineWidth(i))
        val textH = layout.height.toFloat()
        val (boxW, boxH) = LayerGeometry.shapeBox(l.shape, textW, textH, size)
        return TextGeometry(layout, maxTextW, textH, boxW, boxH, LayerGeometry.place(boxW, boxH, w, h, l.x, l.y))
    }

    private fun drawText(canvas: Canvas, w: Int, h: Int, l: TextLayer) {
        val g = textGeometry(w, h, l) ?: return
        val r = g.rect
        if (l.shape != TextShape.NONE) {
            val path = polygonPath(ShapePaths.outline(l.shape, g.boxW, g.boxH), r.left, r.top)
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.shapeColor; style = Paint.Style.FILL })
        }
        // Text block centred in the box (the bubble's body is the top 80%).
        val bodyH = if (l.shape == TextShape.BUBBLE) g.boxH * 0.8f else g.boxH
        canvas.save()
        canvas.translate(r.left + (g.boxW - g.maxTextW) / 2f, r.top + (bodyH - g.textH) / 2f)
        g.layout.draw(canvas)
        canvas.restore()
    }

    private fun emojiGeometry(w: Int, h: Int, l: EmojiLayer): Pair<TextPaint, PixelRect> {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = LayerGeometry.emojiSizePx(w, h, l.scale) }
        val fm = p.fontMetrics
        return p to LayerGeometry.place(p.measureText(l.emoji), fm.descent - fm.ascent, w, h, l.x, l.y)
    }

    private fun drawEmoji(canvas: Canvas, w: Int, h: Int, l: EmojiLayer) {
        val (p, r) = emojiGeometry(w, h, l)
        canvas.drawText(l.emoji, r.left, r.top - p.fontMetrics.ascent, p)
    }

    private fun drawImage(canvas: Canvas, w: Int, h: Int, l: ImageLayer, images: ImageSource?) {
        val (bw, bh) = LayerGeometry.imageSize(w, h, l.aspect, l.isLogo, l.scale)
        val reqW = ceil(bw).toInt().coerceAtLeast(1); val reqH = ceil(bh).toInt().coerceAtLeast(1)
        val bitmap = (if (images != null) images.load(l.path, reqW, reqH) else decodeScaled(l.path, reqW, reqH)) ?: return
        val r = LayerGeometry.place(bw, bh, w, h, l.x, l.y)
        // ARGB_8888 + filtered draw keeps the PNG's transparency and smooth edges.
        canvas.drawBitmap(bitmap, null, RectF(r.left, r.top, r.right, r.bottom), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (images == null) bitmap.recycle()
    }

    /** Decodes with inSampleSize so a 12 MP photo never lands in memory at full size. */
    fun decodeScaled(path: String, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    /** Small number in a circle at the top centre: dark disc, thin white ring, white bold digits. */
    fun drawCounter(canvas: Canvas, w: Int, h: Int, number: Int) {
        val r = ClipCounter.rect(w, h)
        val cx = r.centerX; val cy = r.centerY; val radius = r.width / 2
        val ring = ClipCounter.ringWidth(w, h)
        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ClipCounter.FILL_ARGB
            setShadowLayer(ring * 1.5f, 0f, ring * 0.5f, 0x66000000)
        })
        canvas.drawCircle(cx, cy, radius - ring / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ClipCounter.RING_ARGB; style = Paint.Style.STROKE; strokeWidth = ring
        })
        val label = ClipCounter.label(number)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ClipCounter.TEXT_ARGB
            textSize = ClipCounter.textSize(w, h, label)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(ring, 0f, ring * 0.4f, 0x99000000.toInt())
        }
        val fm = p.fontMetrics
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2, p)
    }

    private fun polygonPath(points: List<Pair<Float, Float>>, dx: Float, dy: Float): Path = Path().apply {
        points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x + dx, y + dy) else lineTo(x + dx, y + dy) }
        close()
    }
}
