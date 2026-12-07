package com.videosplitter.core

import kotlin.math.roundToInt

/** Output resolutions offered on the split screen (Original = stream copy, others = re-encode). */
enum class Resolution(val label: String, val shortSide: Int?) {
    ORIGINAL("Original", null),
    P1080("1080P", 1080),
    P720("720P", 720),
    P480("480P", 480),
    P360("360P", 360),
    P240("240P", 240);

    /**
     * Output size for a source of [srcWidth] x [srcHeight] (as displayed, after rotation).
     * Keeps the aspect ratio, rounds to even numbers (encoders need it) and never upscales:
     * returns null when the source is already this size or smaller, meaning "keep the original".
     */
    fun targetSize(srcWidth: Int, srcHeight: Int): Size? {
        val target = shortSide ?: return null
        require(srcWidth > 0 && srcHeight > 0)
        val srcShort = minOf(srcWidth, srcHeight)
        if (srcShort <= target) return null
        val scale = target.toDouble() / srcShort
        val w = even((srcWidth * scale).roundToInt())
        val h = even((srcHeight * scale).roundToInt())
        return Size(w, h)
    }

    /** A reasonable H.264 bitrate for this output size at ~30 fps (bits per second). */
    fun videoBitrate(size: Size, fps: Double = 30.0): Int {
        val bitsPerPixel = 0.1
        val bps = size.width.toDouble() * size.height * fps * bitsPerPixel
        return bps.roundToInt().coerceIn(300_000, 12_000_000)
    }

    companion object {
        private fun even(v: Int): Int = maxOf(2, v - (v and 1))
        fun fromLabel(label: String): Resolution = entries.firstOrNull { it.label == label } ?: ORIGINAL
    }
}

data class Size(val width: Int, val height: Int)
