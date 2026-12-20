package com.videosplitter.core

import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fonts offered by the text tool. All are system font families that ship with Android
 * (no font download, nothing paid). [family] is the name for Typeface.create().
 */
enum class TextFont(val label: String, val family: String, val bold: Boolean = false, val italic: Boolean = false) {
    SANS("Sans", "sans-serif"),
    BOLD("Bold", "sans-serif", bold = true),
    BLACK("Black", "sans-serif-black"),
    LIGHT("Light", "sans-serif-light"),
    CONDENSED("Condensed", "sans-serif-condensed", bold = true),
    SERIF("Serif", "serif"),
    SERIF_ITALIC("Classic", "serif", bold = true, italic = true),
    MONO("Mono", "monospace"),
    CASUAL("Casual", "casual"),
    CURSIVE("Script", "cursive"),
    SMALLCAPS("Small caps", "sans-serif-smallcaps"),
    ITALIC("Italic", "sans-serif", bold = true, italic = true),
    MEDIUM("Medium", "sans-serif-medium"),
    THIN("Thin", "sans-serif-thin"),
    CONDENSED_LIGHT("Narrow", "sans-serif-condensed-light"),
    SERIF_MONO("Typewriter", "serif-monospace"),
    MONO_BOLD("Code", "monospace", bold = true),
    CASUAL_BOLD("Marker", "casual", bold = true),
    CURSIVE_BOLD("Brush", "cursive", bold = true),
    SERIF_BOLD("Headline", "serif", bold = true),
    BLACK_ITALIC("Sport", "sans-serif-black", italic = true);
}

/**
 * Text effects, as in text editors. A colour of 0 means "off".
 * [outline] stroke around the letters, [shadow] soft drop shadow, [glow] coloured halo,
 * [gradientTo] the letters fade from the text colour (top) to this colour (bottom),
 * [upper] writes everything in capitals.
 */
data class TextFx(
    val outline: Int = 0,
    val shadow: Boolean = false,
    val glow: Int = 0,
    val gradientTo: Int = 0,
    val upper: Boolean = false,
    /** Letter animation: 0 parado, 1 pulando, 2 onda, 3 explosão, 4 digitando. */
    val anim: Int = 0,
) {
    fun encode(): String = listOf(outline, if (shadow) 1 else 0, glow, gradientTo, if (upper) 1 else 0, anim).joinToString(",")

    companion object {
        fun decode(s: String?): TextFx {
            val p = s?.split(',')?.mapNotNull { it.toIntOrNull() } ?: return TextFx()
            if (p.size < 5) return TextFx()
            return TextFx(p[0], p[1] == 1, p[2], p[3], p[4] == 1, anim = p.getOrElse(5) { 0 })
        }
    }
}

/** Ready-made looks for a text or number: font + colours + shape + effects in one tap. */
enum class TextTheme(
    val label: String,
    val font: TextFont,
    val color: Int,
    val shape: TextShape,
    val shapeColor: Int,
    val fx: TextFx,
) {
    CLASSIC("Classic", TextFont.BOLD, 0xFFFFFFFF.toInt(), TextShape.ROUNDED, 0x99000000.toInt(), TextFx()),
    NEON("Neon", TextFont.CONDENSED, 0xFFFFFFFF.toInt(), TextShape.NONE, 0, TextFx(glow = 0xFF00E5FF.toInt())),
    NEON_PINK("Neon pink", TextFont.CURSIVE_BOLD, 0xFFFFE4F2.toInt(), TextShape.NONE, 0, TextFx(glow = 0xFFFF2D95.toInt())),
    BOLD_OUTLINE("Bold outline", TextFont.BLACK, 0xFFFFFFFF.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF000000.toInt(), upper = true)),
    GOLD("Gold", TextFont.SERIF_BOLD, 0xFFFFF1A8.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF5A3A00.toInt(), shadow = true, gradientTo = 0xFFC98A00.toInt())),
    FIRE("Fire", TextFont.BLACK_ITALIC, 0xFFFFE14D.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF7A0000.toInt(), glow = 0xFFFF5A00.toInt(), gradientTo = 0xFFFF2A00.toInt(), upper = true)),
    ICE("Ice", TextFont.MEDIUM, 0xFFFFFFFF.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF0A4A7A.toInt(), gradientTo = 0xFF7FD8FF.toInt(), glow = 0x8800B7FF.toInt())),
    COMIC("Comic", TextFont.CASUAL_BOLD, 0xFF000000.toInt(), TextShape.BURST, 0xFFFFD60A.toInt(), TextFx(upper = true)),
    STICKER("Sticker", TextFont.BLACK, 0xFFFF375F.toInt(), TextShape.PILL, 0xFFFFFFFF.toInt(), TextFx(shadow = true)),
    RETRO("Retro", TextFont.SERIF_MONO, 0xFFFFB347.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF3B1F0E.toInt(), shadow = true)),
    CANDY("Candy", TextFont.CURSIVE_BOLD, 0xFFFF7EB9.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFFFFFFFF.toInt(), gradientTo = 0xFF8A5CFF.toInt())),
    MINIMAL("Minimal", TextFont.THIN, 0xFFFFFFFF.toInt(), TextShape.NONE, 0, TextFx(shadow = true)),
    NEWS("News", TextFont.CONDENSED, 0xFFFFFFFF.toInt(), TextShape.ROUNDED, 0xFFD70015.toInt(), TextFx(upper = true)),
    SUBTITLE("Subtitle", TextFont.MEDIUM, 0xFFFFD60A.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF000000.toInt())),
    RAINBOW("Arco-íris", TextFont.BLACK, 0xFFFF375F.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFFFFFFFF.toInt(), gradientTo = 0xFF0A84FF.toInt(), upper = true)),
    BUBBLEGUM("Chiclete", TextFont.CASUAL_BOLD, 0xFFFF7EB9.toInt(), TextShape.PILL, 0xFFFFFFFF.toInt(), TextFx(shadow = true)),
    HORROR("Terror", TextFont.SERIF_BOLD, 0xFFFF2A00.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF000000.toInt(), glow = 0xFF7A0000.toInt(), upper = true)),
    CARTOON("Desenho", TextFont.CASUAL_BOLD, 0xFFFFD60A.toInt(), TextShape.BURST, 0xFF0A84FF.toInt(), TextFx(outline = 0xFF000000.toInt(), upper = true)),
    METAL("Metal", TextFont.BLACK_ITALIC, 0xFFE8E8EC.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF222228.toInt(), gradientTo = 0xFF8E8E93.toInt(), upper = true)),
    SUNSET_TXT("Pôr do sol", TextFont.CURSIVE_BOLD, 0xFFFFE14D.toInt(), TextShape.NONE, 0, TextFx(gradientTo = 0xFFFF375F.toInt(), glow = 0xFFFF7A00.toInt())),
    OCEAN_TXT("Oceano", TextFont.MEDIUM, 0xFFBFF3FF.toInt(), TextShape.NONE, 0, TextFx(gradientTo = 0xFF0A84FF.toInt(), glow = 0xFF00B7FF.toInt())),
    LAVENDER_TXT("Lavanda", TextFont.CURSIVE, 0xFFE4D7FF.toInt(), TextShape.NONE, 0, TextFx(glow = 0xFFBF5AF2.toInt(), gradientTo = 0xFF8A5CFF.toInt())),
    MINT_TXT("Menta", TextFont.BOLD, 0xFFC8FFE8.toInt(), TextShape.PILL, 0xFF0B3D2E.toInt(), TextFx()),
    CHERRY_TXT("Cereja", TextFont.BLACK, 0xFFFFD6DE.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFF7A0022.toInt(), gradientTo = 0xFFFF375F.toInt(), upper = true)),
    SKY("Céu", TextFont.LIGHT, 0xFFFFFFFF.toInt(), TextShape.NONE, 0, TextFx(glow = 0xFF7FD8FF.toInt(), shadow = true)),
    PEACH("Pêssego", TextFont.CASUAL, 0xFFFFE3C8.toInt(), TextShape.PILL, 0xFFFF8A5C.toInt(), TextFx()),
    GLITCH("Glitch", TextFont.MONO_BOLD, 0xFF00FFD5.toInt(), TextShape.NONE, 0, TextFx(outline = 0xFFFF2D95.toInt(), upper = true)),
    ROYAL("Realeza", TextFont.SERIF_BOLD, 0xFFFFE9A8.toInt(), TextShape.ROUNDED, 0xFF2A1A4A.toInt(), TextFx(outline = 0xFF8A6A00.toInt())),
}

/** Shape drawn behind a text (or around it). */
enum class TextShape(val label: String) {
    NONE("None"),
    ROUNDED("Box"),
    PILL("Pill"),
    CIRCLE("Circle"),
    HEART("Heart"),
    STAR("Star"),
    BUBBLE("Bubble"),
    BURST("Burst");
}

/**
 * Something laid over the video. Positions are normalised (0..1) centres relative to the frame,
 * so a layer sits in exactly the same place in every clip and at every output resolution.
 */
sealed interface OverlayLayer {
    val id: String
    val x: Float
    val y: Float
    val scale: Float
    /** 0.1 (almost see-through) .. 1 (solid). */
    val opacity: Float
    /** Clockwise degrees around the layer's centre, -180..180. */
    val rotation: Float
    fun moved(x: Float, y: Float): OverlayLayer
    fun scaled(scale: Float): OverlayLayer
    fun withOpacity(opacity: Float): OverlayLayer
    fun rotated(degrees: Float): OverlayLayer
}

data class TextLayer(
    override val id: String,
    val text: String,
    val font: TextFont = TextFont.BOLD,
    val color: Int = 0xFFFFFFFF.toInt(),
    val shape: TextShape = TextShape.ROUNDED,
    val shapeColor: Int = 0x99000000.toInt(),
    override val x: Float = 0.5f,
    override val y: Float = 0.82f,
    override val scale: Float = 1f,
    override val opacity: Float = 1f,
    override val rotation: Float = 0f,
    val fx: TextFx = TextFx(),
    /** Seconds shown at the start of each clip; 0 = always visible. */
    val showSeconds: Double = 0.0,
) : OverlayLayer {
    /** What is actually drawn (capitals when the "ABC" effect is on). */
    val shownText: String get() = if (fx.upper) text.uppercase() else text
    fun withTheme(t: TextTheme) = copy(font = t.font, color = t.color, shape = t.shape, shapeColor = if (t.shape == TextShape.NONE) shapeColor else t.shapeColor, fx = t.fx)

    override fun moved(x: Float, y: Float) = copy(x = LayerGeometry.clamp01(x), y = LayerGeometry.clamp01(y))
    override fun scaled(scale: Float) = copy(scale = LayerGeometry.clampScale(scale))
    override fun withOpacity(opacity: Float) = copy(opacity = LayerGeometry.clampOpacity(opacity))
    override fun rotated(degrees: Float) = copy(rotation = LayerGeometry.normalizeDegrees(degrees))
}

data class EmojiLayer(
    override val id: String,
    val emoji: String,
    override val x: Float = 0.85f,
    override val y: Float = 0.18f,
    override val scale: Float = 1f,
    override val opacity: Float = 1f,
    override val rotation: Float = 0f,
) : OverlayLayer {
    override fun moved(x: Float, y: Float) = copy(x = LayerGeometry.clamp01(x), y = LayerGeometry.clamp01(y))
    override fun scaled(scale: Float) = copy(scale = LayerGeometry.clampScale(scale))
    override fun withOpacity(opacity: Float) = copy(opacity = LayerGeometry.clampOpacity(opacity))
    override fun rotated(degrees: Float) = copy(rotation = LayerGeometry.normalizeDegrees(degrees))
}

/**
 * Clip number, a movable layer like text: every clip shows its own number from [template].
 * "1" gives 1, 2, 3…; "parte 2" gives parte 2, parte 3, parte 4… (see [ClipNumbering]).
 */
data class NumberLayer(
    override val id: String,
    val template: String = "1",
    val font: TextFont = TextFont.BLACK,
    val color: Int = 0xFFFFFFFF.toInt(),
    val shape: TextShape = TextShape.CIRCLE,
    val shapeColor: Int = 0x99000000.toInt(),
    override val x: Float = 0.9f,
    override val y: Float = 0.1f,
    override val scale: Float = 1f,
    override val opacity: Float = 1f,
    override val rotation: Float = 0f,
    val fx: TextFx = TextFx(),
    /** Seconds shown at the start of each clip; 0 = always visible. */
    val showSeconds: Double = 0.0,
) : OverlayLayer {
    override fun moved(x: Float, y: Float) = copy(x = LayerGeometry.clamp01(x), y = LayerGeometry.clamp01(y))
    override fun scaled(scale: Float) = copy(scale = LayerGeometry.clampScale(scale))
    override fun withOpacity(opacity: Float) = copy(opacity = LayerGeometry.clampOpacity(opacity))
    override fun rotated(degrees: Float) = copy(rotation = LayerGeometry.normalizeDegrees(degrees))
    fun withTheme(t: TextTheme) = copy(font = t.font, color = t.color, shape = t.shape, shapeColor = if (t.shape == TextShape.NONE) shapeColor else t.shapeColor, fx = t.fx)

    /** The text drawn on clip [clipIndex] (1-based), as an ordinary text layer at the same spot. */
    fun asTextFor(clipIndex: Int) = TextLayer(id, ClipNumbering.label(template, clipIndex), font, color, shape, shapeColor, x, y, scale, opacity, rotation, fx, showSeconds)
}

/**
 * Finds the number in what the user typed and counts it up across the clips.
 * The last number in the text is the one that counts ("Day 5 - part 1" -> part 1, part 2…).
 * Leading zeros are kept ("01" -> 02 … 10). Text without a number gets one: "parte" -> "parte 1".
 */
object ClipNumbering {
    private val lastNumber = Regex("\\d+(?!.*\\d)")

    fun label(template: String, clipIndex: Int): String {
        val t = template.trim()
        val offset = (clipIndex - 1).coerceAtLeast(0).toLong()
        if (t.isEmpty()) return (offset + 1).toString()
        val m = lastNumber.find(t) ?: return "$t ${offset + 1}"
        val start = m.value.toBigInteger()
        val next = (start + offset.toBigInteger()).toString().padStart(m.value.length, '0')
        return t.substring(0, m.range.first) + next + t.substring(m.range.last + 1)
    }

    /** First few labels, for the preview line under the text field ("parte 2 · parte 3 · parte 4 …"). */
    fun preview(template: String, clips: Int, max: Int = 4): String {
        val n = clips.coerceAtLeast(1)
        val shown = (1..minOf(n, max)).joinToString(" · ") { label(template, it) }
        return if (n > max) "$shown … ${label(template, n)}" else shown
    }
}

/** A photo from the gallery or a transparent PNG logo (alpha is kept). [path] is an app-private copy. */
data class ImageLayer(
    override val id: String,
    val path: String,
    val isLogo: Boolean,
    /** Image aspect ratio (width / height), used for placement before the bitmap is loaded. */
    val aspect: Float = 1f,
    override val x: Float = if (isLogo) 0.86f else 0.5f,
    override val y: Float = if (isLogo) 0.86f else 0.5f,
    override val scale: Float = 1f,
    override val opacity: Float = 1f,
    override val rotation: Float = 0f,
    /** Part of the image that is shown, as fractions of the full image (whole image by default). */
    val crop: CropRect = CropRect.FULL,
) : OverlayLayer {
    override fun moved(x: Float, y: Float) = copy(x = LayerGeometry.clamp01(x), y = LayerGeometry.clamp01(y))
    override fun scaled(scale: Float) = copy(scale = LayerGeometry.clampScale(scale))
    override fun withOpacity(opacity: Float) = copy(opacity = LayerGeometry.clampOpacity(opacity))
    override fun rotated(degrees: Float) = copy(rotation = LayerGeometry.normalizeDegrees(degrees))

    /** Width / height of what is shown after cropping. */
    val shownAspect: Float get() = crop.aspectOf(aspect)
}

data class PixelRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2
    val centerY: Float get() = top + height / 2
}

/** Shared placement rules for the live preview and the exported frames. */
object LayerGeometry {
    const val MIN_SCALE = 0.3f
    const val MAX_SCALE = 4f

    fun clamp01(v: Float) = v.coerceIn(0f, 1f)
    fun clampScale(v: Float) = v.coerceIn(MIN_SCALE, MAX_SCALE)
    const val MIN_OPACITY = 0.1f
    fun clampOpacity(v: Float) = v.coerceIn(MIN_OPACITY, 1f)

    /** Any angle -> -180..180, snapped to 0/±90/180 when within 3° (easy to get it straight). */
    fun normalizeDegrees(d: Float): Float {
        var a = d % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        for (snap in floatArrayOf(-180f, -90f, 0f, 90f, 180f)) if (kotlin.math.abs(a - snap) < 3f) return if (snap == -180f) 180f else snap
        return a
    }

    /**
     * Hit test for a rotated layer: [px],[py] are turned back by the layer's rotation around the
     * centre of [rect], then checked against the rect grown by [slop].
     */
    fun hit(rect: PixelRect, rotationDeg: Float, px: Float, py: Float, slop: Float = 0f): Boolean {
        val (lx, ly) = rotatePoint(px, py, rect.centerX, rect.centerY, -rotationDeg)
        return lx >= rect.left - slop && lx <= rect.right + slop && ly >= rect.top - slop && ly <= rect.bottom + slop
    }

    fun rotatePoint(x: Float, y: Float, cx: Float, cy: Float, deg: Float): Pair<Float, Float> {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r); val s = sin(r)
        val dx = x - cx; val dy = y - cy
        return (cx + dx * c - dy * s).toFloat() to (cy + dx * s + dy * c).toFloat()
    }

    /** Where the resize/rotate handle sits: the layer's bottom-right corner, turned with it. */
    fun handlePoint(rect: PixelRect, rotationDeg: Float): Pair<Float, Float> =
        rotatePoint(rect.right, rect.bottom, rect.centerX, rect.centerY, rotationDeg)

    /** Text size in px: 5.5% of the frame's short side at scale 1. */
    fun textSizePx(frameW: Int, frameH: Int, scale: Float) = min(frameW, frameH) * 0.055f * scale

    /** Emoji size in px: 12% of the short side at scale 1. */
    fun emojiSizePx(frameW: Int, frameH: Int, scale: Float) = min(frameW, frameH) * 0.12f * scale

    /** Image box: 30% (photo) / 18% (logo) of the short side wide at scale 1, keeping the aspect ratio. */
    fun imageSize(frameW: Int, frameH: Int, aspect: Float, isLogo: Boolean, scale: Float): Pair<Float, Float> {
        val w = min(frameW, frameH) * (if (isLogo) 0.18f else 0.30f) * scale
        val a = if (aspect > 0f) aspect else 1f
        return w to w / a
    }

    /**
     * Rect of a [w] x [h] layer whose normalised centre is ([x], [y]), kept fully inside the frame
     * when it fits (so a logo dragged to a corner never gets cut off).
     */
    fun place(w: Float, h: Float, frameW: Int, frameH: Int, x: Float, y: Float): PixelRect {
        var left = clamp01(x) * frameW - w / 2
        var top = clamp01(y) * frameH - h / 2
        left = if (w <= frameW) left.coerceIn(0f, frameW - w) else (frameW - w) / 2
        top = if (h <= frameH) top.coerceIn(0f, frameH - h) else (frameH - h) / 2
        return PixelRect(left, top, w, h)
    }

    /** Padding around a text inside its shape (circles, hearts and stars need more room). */
    fun shapePadding(shape: TextShape, textSize: Float): Pair<Float, Float> = when (shape) {
        TextShape.NONE -> 0f to 0f
        TextShape.ROUNDED -> textSize * 0.45f to textSize * 0.25f
        TextShape.PILL -> textSize * 0.8f to textSize * 0.3f
        TextShape.BUBBLE -> textSize * 0.6f to textSize * 0.35f
        TextShape.CIRCLE -> textSize * 0.55f to textSize * 0.55f
        TextShape.HEART -> textSize * 0.9f to textSize * 1.0f
        TextShape.STAR, TextShape.BURST -> textSize * 1.1f to textSize * 1.1f
    }

    /** Final box of a shape around a [textW] x [textH] text block. Circles/hearts/stars are square. */
    fun shapeBox(shape: TextShape, textW: Float, textH: Float, textSize: Float): Pair<Float, Float> {
        val (px, py) = shapePadding(shape, textSize)
        val w = textW + 2 * px
        val h = textH + 2 * py
        return when (shape) {
            TextShape.CIRCLE, TextShape.HEART, TextShape.STAR, TextShape.BURST -> max(w, h).let { it to it }
            TextShape.BUBBLE -> w to h * 1.25f // room for the tail
            else -> w to h
        }
    }
}

/**
 * Shape outlines as polygons (points in a [w] x [h] box), used both by the Compose preview and
 * by the Canvas renderer of the export, so both look identical.
 */
object ShapePaths {

    fun outline(shape: TextShape, w: Float, h: Float): List<Pair<Float, Float>> = when (shape) {
        TextShape.NONE -> emptyList()
        TextShape.ROUNDED -> roundedRect(w, h, min(w, h) * 0.22f)
        TextShape.PILL -> roundedRect(w, h, min(w, h) / 2)
        TextShape.CIRCLE -> ellipse(w, h)
        TextShape.HEART -> heart(w, h)
        TextShape.STAR -> star(w, h, 5, 0.5f)
        TextShape.BURST -> star(w, h, 12, 0.78f)
        TextShape.BUBBLE -> bubble(w, h)
    }

    fun roundedRect(w: Float, h: Float, r0: Float, perCorner: Int = 8): List<Pair<Float, Float>> {
        val r = r0.coerceAtMost(min(w, h) / 2)
        val pts = ArrayList<Pair<Float, Float>>()
        val corners = listOf(
            Triple(w - r, r, -PI / 2), Triple(w - r, h - r, 0.0), Triple(r, h - r, PI / 2), Triple(r, r, PI),
        )
        for ((cx, cy, start) in corners) {
            for (i in 0..perCorner) {
                val a = start + (PI / 2) * i / perCorner
                pts += (cx + r * cos(a)).toFloat() to (cy + r * sin(a)).toFloat()
            }
        }
        return pts
    }

    fun ellipse(w: Float, h: Float, n: Int = 48): List<Pair<Float, Float>> = (0 until n).map {
        val a = 2 * PI * it / n
        (w / 2 + w / 2 * cos(a)).toFloat() to (h / 2 + h / 2 * sin(a)).toFloat()
    }

    /** Classic parametric heart, fitted to the box. */
    fun heart(w: Float, h: Float, n: Int = 72): List<Pair<Float, Float>> {
        val raw = (0 until n).map {
            val t = 2 * PI * it / n
            val x = 16 * sin(t).pow(3)
            val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
            x to -y
        }
        val minX = raw.minOf { it.first }; val maxX = raw.maxOf { it.first }
        val minY = raw.minOf { it.second }; val maxY = raw.maxOf { it.second }
        return raw.map { (x, y) ->
            ((x - minX) / (maxX - minX) * w).toFloat() to ((y - minY) / (maxY - minY) * h).toFloat()
        }
    }

    fun star(w: Float, h: Float, points: Int, innerRatio: Float): List<Pair<Float, Float>> = (0 until points * 2).map {
        val a = -PI / 2 + PI * it / points
        val r = if (it % 2 == 0) 1f else innerRatio
        (w / 2 + w / 2 * r * cos(a)).toFloat() to (h / 2 + h / 2 * r * sin(a)).toFloat()
    }

    /** Speech bubble: rounded body in the top 80% with a tail at the bottom left. */
    fun bubble(w: Float, h: Float): List<Pair<Float, Float>> {
        val bodyH = h * 0.8f
        val body = roundedRect(w, bodyH, min(w, bodyH) * 0.3f)
        // insert the tail between the bottom-right and bottom-left corners
        val idx = body.indexOfFirst { it.first < w * 0.5f && it.second >= bodyH - 0.01f }.coerceAtLeast(0)
        val tail = listOf(w * 0.34f to bodyH, w * 0.18f to h, w * 0.22f to bodyH)
        return body.subList(0, idx) + tail + body.subList(idx, body.size)
    }

    /** Ray-casting point-in-polygon test (used by tests and hit-testing). */
    fun contains(poly: List<Pair<Float, Float>>, x: Float, y: Float): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val (xi, yi) = poly[i]; val (xj, yj) = poly[j]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }
}

/**
 * Clip-number counter burnt on each clip: a small number inside a circle at the top centre.
 * Dark translucent disc + thin white ring + white bold number = readable on bright and dark video.
 */
object ClipCounter {
    const val FILL_ARGB = 0x8C000000.toInt()   // 55% black
    const val RING_ARGB = 0xE6FFFFFF.toInt()   // 90% white
    const val TEXT_ARGB = 0xFFFFFFFF.toInt()

    /** Diameter: 6.5% of the short side, never below 28 px. */
    fun diameter(frameW: Int, frameH: Int): Float = max(28f, min(frameW, frameH) * 0.065f)

    /** Circle rect, centred horizontally, a little below the top edge. */
    fun rect(frameW: Int, frameH: Int): PixelRect {
        val d = diameter(frameW, frameH)
        val margin = max(8f, min(frameW, frameH) * 0.03f)
        return PixelRect(frameW / 2f - d / 2, margin, d, d)
    }

    /** Number size so that up to 3 digits fit inside the circle. */
    fun textSize(frameW: Int, frameH: Int, label: String): Float {
        val d = diameter(frameW, frameH)
        return d * when (label.length) { 1 -> 0.55f; 2 -> 0.48f; else -> 0.38f }
    }

    fun ringWidth(frameW: Int, frameH: Int): Float = max(1.5f, diameter(frameW, frameH) * 0.06f)

    fun label(index: Int): String = index.toString()
}

/** Text form of the layer list, stored with each job (no JSON library needed, survives any text). */
object LayerCodec {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
    private fun f(v: Float) = ((v * 10_000).roundToInt() / 10_000f).toString()
    /** Opacity/rotation were added later: older saved layers simply don't have them. */
    private fun opt(p: List<String>, i: Int, default: Float) = p.getOrNull(i)?.toFloatOrNull() ?: default

    fun encode(layers: List<OverlayLayer>): String = layers.joinToString("\n") { l ->
        when (l) {
            is TextLayer -> listOf("T", enc(l.id), enc(l.text), l.font.name, l.color.toString(), l.shape.name, l.shapeColor.toString(), f(l.x), f(l.y), f(l.scale))
            is EmojiLayer -> listOf("E", enc(l.id), enc(l.emoji), f(l.x), f(l.y), f(l.scale))
            is ImageLayer -> listOf("I", enc(l.id), enc(l.path), if (l.isLogo) "1" else "0", f(l.aspect), f(l.x), f(l.y), f(l.scale))
            is NumberLayer -> listOf("N", enc(l.id), enc(l.template), l.font.name, l.color.toString(), l.shape.name, l.shapeColor.toString(), f(l.x), f(l.y), f(l.scale))
        }.plus(listOf(f(l.opacity), f(l.rotation))).plus(
            when (l) {
                is TextLayer -> listOf(l.fx.encode(), l.showSeconds.toString())
                is NumberLayer -> listOf(l.fx.encode(), l.showSeconds.toString())
                is ImageLayer -> listOf(l.crop.encode())
                else -> emptyList()
            },
        ).joinToString("|")
    }

    fun decode(s: String): List<OverlayLayer> = s.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        val p = line.split('|')
        runCatching {
            when (p[0]) {
                "T" -> TextLayer(dec(p[1]), dec(p[2]), TextFont.valueOf(p[3]), p[4].toInt(), TextShape.valueOf(p[5]), p[6].toInt(), p[7].toFloat(), p[8].toFloat(), p[9].toFloat(), opt(p, 10, 1f), opt(p, 11, 0f), TextFx.decode(p.getOrNull(12)), p.getOrNull(13)?.toDoubleOrNull() ?: 0.0)
                "E" -> EmojiLayer(dec(p[1]), dec(p[2]), p[3].toFloat(), p[4].toFloat(), p[5].toFloat(), opt(p, 6, 1f), opt(p, 7, 0f))
                "I" -> ImageLayer(dec(p[1]), dec(p[2]), p[3] == "1", p[4].toFloat(), p[5].toFloat(), p[6].toFloat(), p[7].toFloat(), opt(p, 8, 1f), opt(p, 9, 0f), CropRect.decode(p.getOrNull(10)))
                "N" -> NumberLayer(dec(p[1]), dec(p[2]), TextFont.valueOf(p[3]), p[4].toInt(), TextShape.valueOf(p[5]), p[6].toInt(), p[7].toFloat(), p[8].toFloat(), p[9].toFloat(), opt(p, 10, 1f), opt(p, 11, 0f), TextFx.decode(p.getOrNull(12)), p.getOrNull(13)?.toDoubleOrNull() ?: 0.0)
                else -> null
            }
        }.getOrNull()
    }
}
