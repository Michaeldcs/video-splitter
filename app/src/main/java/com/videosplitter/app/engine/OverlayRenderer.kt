package com.videosplitter.app.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.videosplitter.core.ClipCounter
import com.videosplitter.core.EmojiLayer
import com.videosplitter.core.ImageLayer
import com.videosplitter.core.LayerGeometry
import com.videosplitter.core.NumberLayer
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
    /** A text/number layer with showSeconds > 0 is visible only at the start of each clip. */
    fun visibleAt(layer: OverlayLayer, elapsedUs: Long): Boolean {
        val seconds = when (layer) {
            is TextLayer -> layer.showSeconds
            is NumberLayer -> layer.showSeconds
            else -> 0.0
        }
        return seconds <= 0.0 || elapsedUs < (seconds * 1_000_000.0).toLong()
    }

    fun render(width: Int, height: Int, spec: OverlaySpec, base: Bitmap? = null, elapsedUs: Long = 0L): Bitmap {
        val bmp = base?.copy(Bitmap.Config.ARGB_8888, true) ?: renderLayers(width, height, spec, elapsedUs)
        val canvas = Canvas(bmp)
        // Number layers change from clip to clip ("parte 2", "parte 3"…), so they are drawn per clip.
        val n = spec.clipNumber ?: 1
        for (layer in spec.layers) if (layer is NumberLayer && visibleAt(layer, elapsedUs)) runCatching { drawLayer(canvas, width, height, layer, clipNumber = n, elapsedUs = elapsedUs) }
        if (spec.counterCircle) spec.clipNumber?.let { drawCounter(canvas, width, height, it) }
        return bmp
    }

    /** The layers that are the same on every clip, in list order (later layers on top). */
    fun renderLayers(width: Int, height: Int, spec: OverlaySpec, elapsedUs: Long = 0L): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (layer in spec.layers) if (layer !is NumberLayer && visibleAt(layer, elapsedUs)) runCatching { drawLayer(canvas, width, height, layer, elapsedUs = elapsedUs) }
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
    fun drawLayer(canvas: Canvas, w: Int, h: Int, layer: OverlayLayer, images: ImageSource? = null, clipNumber: Int = 1, elapsedUs: Long = 0L) {
        if (layer is NumberLayer) return drawLayer(canvas, w, h, layer.asTextFor(clipNumber), images, elapsedUs = elapsedUs)
        val r = bounds(w, h, layer)
        // Opacity applies to the whole layer (shape + text together), rotation turns it around its centre.
        val alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
        val saved = if (alpha < 255) canvas.saveLayerAlpha(null, alpha) else canvas.save()
        if (layer.rotation != 0f) canvas.rotate(layer.rotation, r.centerX, r.centerY)
        when (layer) {
            is TextLayer -> drawText(canvas, w, h, layer, elapsedUs)
            is EmojiLayer -> drawEmoji(canvas, w, h, layer)
            is ImageLayer -> drawImage(canvas, w, h, layer, images)
            is NumberLayer -> Unit // turned into a TextLayer above
        }
        canvas.restoreToCount(saved)
    }

    /** Where [layer] lands in a [w] x [h] frame (for hit-testing and the selection frame). */
    fun bounds(w: Int, h: Int, layer: OverlayLayer, clipNumber: Int = 1): PixelRect = when (layer) {
        is TextLayer -> textGeometry(w, h, layer)?.rect ?: PixelRect(layer.x * w, layer.y * h, 0f, 0f)
        is NumberLayer -> bounds(w, h, layer.asTextFor(clipNumber))
        is EmojiLayer -> emojiGeometry(w, h, layer).second
        is ImageLayer -> LayerGeometry.imageSize(w, h, layer.shownAspect, layer.isLogo, layer.scale).let { (bw, bh) ->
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

    private class TextGeometry(val text: String, val size: Float, val maxTextW: Int, val textH: Float, val boxW: Float, val boxH: Float, val rect: PixelRect)

    private fun basePaint(l: TextLayer, size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = l.color
        textSize = size
        typeface = typefaceFor(l.font)
    }

    private fun layoutOf(text: String, p: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(4)
            .setIncludePad(false)
            .build()

    private fun textGeometry(w: Int, h: Int, l: TextLayer): TextGeometry? {
        val text = l.shownText
        if (text.isBlank()) return null
        val size = LayerGeometry.textSizePx(w, h, l.scale)
        val maxTextW = (w * 0.86f).roundToInt().coerceAtLeast(1)
        val layout = layoutOf(text, basePaint(l, size), maxTextW)
        var textW = 0f
        for (i in 0 until layout.lineCount) textW = max(textW, layout.getLineWidth(i))
        // Room for the outline / glow around the letters.
        val fxPad = when {
            l.fx.glow != 0 -> size * 0.35f
            l.fx.outline != 0 -> size * 0.12f
            else -> 0f
        }
        val textH = layout.height.toFloat()
        val (boxW, boxH) = LayerGeometry.shapeBox(l.shape, textW + 2 * fxPad, textH + 2 * fxPad, size)
        return TextGeometry(text, size, maxTextW, textH, boxW, boxH, LayerGeometry.place(boxW, boxH, w, h, l.x, l.y))
    }

    /**
     * Shape, then the text in passes: glow (coloured halo), outline (stroke), and the fill
     * (solid or top-to-bottom gradient, with an optional drop shadow).
     */
    private fun drawText(canvas: Canvas, w: Int, h: Int, l: TextLayer, elapsedUs: Long = 0L) {
        // Letter animation (CapCut-style): transform the whole text by the clock.
        val t = elapsedUs / 1_000_000.0
        val animLayer = if (l.fx.anim == 4 && l.shownText.isNotEmpty()) {
            val cycle = (t % 2.0) / 2.0
            val chars = (cycle * (l.shownText.length + 2)).toInt().coerceIn(1, l.shownText.length)
            l.copy(text = l.shownText.take(chars))
        } else l
        val g = textGeometry(w, h, animLayer) ?: return
        val l = animLayer
        val r = g.rect
        val size = g.size
        val fx = l.fx
        if (l.shape != TextShape.NONE) {
            val path = polygonPath(ShapePaths.outline(l.shape, g.boxW, g.boxH), r.left, r.top)
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.shapeColor; style = Paint.Style.FILL })
        }
        // Text block centred in the box (the bubble's body is the top 80%).
        val bodyH = if (l.shape == TextShape.BUBBLE) g.boxH * 0.8f else g.boxH
        // Explosion burst behind the letters.
        if (fx.anim == 3) {
            val phase = ((t % 1.2) / 1.2).toFloat()
            val cx = r.centerX; val cy = r.centerY
            val burst = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (fx.glow != 0) fx.glow else 0xFFFFD60A.toInt()
                style = Paint.Style.STROKE; strokeWidth = size * 0.08f; strokeCap = Paint.Cap.ROUND
                alpha = ((1f - phase) * 255).toInt().coerceIn(0, 255)
            }
            for (i in 0 until 12) {
                val ang = i * Math.PI / 6.0
                val r1 = size * (0.9f + phase * 1.6f); val r2 = r1 + size * 0.45f
                canvas.drawLine(
                    cx + (kotlin.math.cos(ang) * r1).toFloat(), cy + (kotlin.math.sin(ang) * r1).toFloat(),
                    cx + (kotlin.math.cos(ang) * r2).toFloat(), cy + (kotlin.math.sin(ang) * r2).toFloat(), burst,
                )
            }
        }
        canvas.save()
        when (fx.anim) {
            1 -> canvas.translate(0f, (-kotlin.math.abs(kotlin.math.sin(t * Math.PI * 2)) * size * 0.35).toFloat())
            2 -> {
                canvas.translate(0f, (kotlin.math.sin(t * Math.PI * 2) * size * 0.18).toFloat())
                canvas.rotate((kotlin.math.sin(t * Math.PI * 2) * 4).toFloat(), r.centerX, r.centerY)
            }
            3 -> {
                val s = 1f + (kotlin.math.sin((t % 1.2) / 1.2 * Math.PI) * 0.22).toFloat()
                canvas.scale(s, s, r.centerX, r.centerY)
            }
            5 -> canvas.rotate(((t % 1.6) / 1.6 * 360).toFloat(), r.centerX, r.centerY)
            6 -> canvas.translate(
                (kotlin.math.cos(t * Math.PI * 24) * size * 0.04).toFloat(),
                (kotlin.math.sin(t * Math.PI * 24) * size * 0.04).toFloat(),
            )
            7 -> {
                val s = 0.7f + ((t % 1.4) / 1.4 * 0.6).toFloat()
                canvas.scale(s, s, r.centerX, r.centerY)
            }
            8 -> canvas.translate((((t % 1.8) / 1.8) * 2 - 1).toFloat() * size * 1.2f, 0f)
        }
        canvas.translate(r.left + (g.boxW - g.maxTextW) / 2f, r.top + (bodyH - g.textH) / 2f)

        if (fx.glow != 0) {
            // Two soft passes make a stronger neon halo; shadow layers also work on the live preview.
            for (radius in floatArrayOf(size * 0.35f, size * 0.15f)) {
                val p = basePaint(l, size).apply { color = fx.glow; setShadowLayer(radius, 0f, 0f, fx.glow) }
                layoutOf(g.text, p, g.maxTextW).draw(canvas)
            }
        }
        if (fx.outline != 0) {
            val p = basePaint(l, size).apply {
                color = fx.outline
                style = Paint.Style.STROKE
                strokeWidth = size * 0.14f
                strokeJoin = Paint.Join.ROUND
                strokeMiter = 10f
                if (fx.shadow) setShadowLayer(size * 0.12f, size * 0.05f, size * 0.07f, 0xAA000000.toInt())
            }
            layoutOf(g.text, p, g.maxTextW).draw(canvas)
        }
        val fill = basePaint(l, size).apply {
            if (fx.gradientTo != 0) shader = LinearGradient(0f, 0f, 0f, g.textH, l.color, fx.gradientTo, Shader.TileMode.CLAMP)
            when {
                fx.shadow && fx.outline == 0 -> setShadowLayer(size * 0.12f, size * 0.05f, size * 0.07f, 0xAA000000.toInt())
                // Plain text without shape or effects: a soft shadow keeps it readable on any background.
                l.shape == TextShape.NONE && fx.outline == 0 && fx.glow == 0 -> setShadowLayer(size * 0.15f, 0f, size * 0.05f, 0xCC000000.toInt())
            }
        }
        layoutOf(g.text, fill, g.maxTextW).draw(canvas)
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
        val (bw, bh) = LayerGeometry.imageSize(w, h, l.shownAspect, l.isLogo, l.scale)
        // Decode big enough that the cropped part still fills the box sharply.
        val c = l.crop
        val reqW = ceil(bw / c.width.coerceAtLeast(0.05f)).toInt().coerceAtLeast(1)
        val reqH = ceil(bh / c.height.coerceAtLeast(0.05f)).toInt().coerceAtLeast(1)
        val bitmap = (if (images != null) images.load(l.path, reqW, reqH) else decodeScaled(l.path, reqW, reqH)) ?: return
        val r = LayerGeometry.place(bw, bh, w, h, l.x, l.y)
        val src = Rect(
            (c.left * bitmap.width).roundToInt(), (c.top * bitmap.height).roundToInt(),
            (c.right * bitmap.width).roundToInt().coerceAtLeast(1), (c.bottom * bitmap.height).roundToInt().coerceAtLeast(1),
        )
        // ARGB_8888 + filtered draw keeps the PNG's transparency and smooth edges.
        canvas.drawBitmap(bitmap, src, RectF(r.left, r.top, r.right, r.bottom), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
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
