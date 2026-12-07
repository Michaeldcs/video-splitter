package com.videosplitter.core

/**
 * A crop as fractions of the image (0..1 on each axis), so it does not depend on how big the
 * decoded bitmap is (preview copy or export copy).
 */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    /** Aspect ratio of the cropped part, for an image whose full aspect is [imageAspect]. */
    fun aspectOf(imageAspect: Float): Float {
        val a = if (imageAspect > 0f) imageAspect else 1f
        return if (height <= 0f) a else a * width / height
    }

    fun encode(): String = listOf(left, top, right, bottom).joinToString(",") { ((it * 10_000).toInt() / 10_000f).toString() }

    companion object {
        val FULL = CropRect(0f, 0f, 1f, 1f)
        fun decode(s: String?): CropRect {
            val p = s?.split(',')?.mapNotNull { it.toFloatOrNull() } ?: return FULL
            return if (p.size == 4) CropMath.sanitize(CropRect(p[0], p[1], p[2], p[3])) else FULL
        }
    }
}

/** Crop ratios offered on the crop screen (null = free). */
enum class CropRatio(val label: String, val ratio: Float?) {
    FREE("Free", null), SQUARE("1:1", 1f), FOUR_THREE("4:3", 4f / 3f), THREE_FOUR("3:4", 3f / 4f),
    SIXTEEN_NINE("16:9", 16f / 9f), NINE_SIXTEEN("9:16", 9f / 16f),
}

enum class CropHandle { MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** Crop box rules used by the crop screen; all values are fractions of the image. */
object CropMath {
    /** Smallest crop side: 5 % of the image. */
    const val MIN = 0.05f

    fun sanitize(r: CropRect): CropRect {
        var l = r.left.coerceIn(0f, 1f - MIN); var t = r.top.coerceIn(0f, 1f - MIN)
        var rr = r.right.coerceIn(l + MIN, 1f); var b = r.bottom.coerceIn(t + MIN, 1f)
        return CropRect(l, t, rr, b)
    }

    /**
     * Largest centred crop with [ratio] (width/height in pixels) inside an image of [imageAspect].
     * Used when the user taps a ratio chip.
     */
    fun centered(ratio: Float?, imageAspect: Float): CropRect {
        if (ratio == null) return CropRect.FULL
        val a = if (imageAspect > 0f) imageAspect else 1f
        // in fractions: w/h (fractions) = ratio / a
        val k = ratio / a
        val (w, h) = if (k >= 1f) 1f to 1f / k else k to 1f
        return CropRect((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2)
    }

    /**
     * Drags [handle] by ([dx], [dy]) (fractions of the image). Moving keeps the size; corners
     * resize with the opposite corner fixed, keeping [ratio] when one is chosen. The box always
     * stays inside the image and at least [MIN] big.
     */
    fun drag(r: CropRect, handle: CropHandle, dx: Float, dy: Float, ratio: Float?, imageAspect: Float): CropRect {
        if (handle == CropHandle.MOVE) {
            val nl = (r.left + dx).coerceIn(0f, 1f - r.width)
            val nt = (r.top + dy).coerceIn(0f, 1f - r.height)
            return CropRect(nl, nt, nl + r.width, nt + r.height)
        }
        var l = r.left; var t = r.top; var rr = r.right; var b = r.bottom
        when (handle) {
            CropHandle.TOP_LEFT -> { l += dx; t += dy }
            CropHandle.TOP_RIGHT -> { rr += dx; t += dy }
            CropHandle.BOTTOM_LEFT -> { l += dx; b += dy }
            CropHandle.BOTTOM_RIGHT -> { rr += dx; b += dy }
            CropHandle.MOVE -> Unit
        }
        l = l.coerceIn(0f, r.right - MIN); rr = rr.coerceIn(r.left + MIN, 1f)
        t = t.coerceIn(0f, r.bottom - MIN); b = b.coerceIn(r.top + MIN, 1f)
        if (ratio != null) {
            val a = if (imageAspect > 0f) imageAspect else 1f
            val k = ratio / a // wanted width/height in fractions
            var w = rr - l; var h = b - t
            // follow the larger change, then fit the other side
            if (w / h > k) w = h * k else h = w / k
            // keep the fixed (opposite) corner, and stay inside the image
            val fixRight = handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT
            val fixBottom = handle == CropHandle.TOP_LEFT || handle == CropHandle.TOP_RIGHT
            val maxW = if (fixRight) r.right else 1f - r.left
            val maxH = if (fixBottom) r.bottom else 1f - r.top
            if (w > maxW) { w = maxW; h = w / k }
            if (h > maxH) { h = maxH; w = h * k }
            if (w < MIN || h < MIN) return r
            if (fixRight) { rr = r.right; l = rr - w } else { l = r.left; rr = l + w }
            if (fixBottom) { b = r.bottom; t = b - h } else { t = r.top; b = t + h }
        }
        return CropRect(l, t, rr, b)
    }
}
