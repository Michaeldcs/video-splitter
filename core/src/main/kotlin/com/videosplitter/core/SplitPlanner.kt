package com.videosplitter.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** A half-open time range [startUs, endUs) in microseconds. */
data class TimeRange(val startUs: Long, val endUs: Long) {
    init {
        require(startUs >= 0) { "startUs must be >= 0 (was $startUs)" }
        require(endUs >= startUs) { "endUs ($endUs) must be >= startUs ($startUs)" }
    }
    val durationUs: Long get() = endUs - startUs
}

/**
 * One output file. Most clips have a single range; a "cut center" joined clip has two
 * ranges (everything before and everything after the removed part) written back to back.
 */
data class ClipPlan(val index: Int, val ranges: List<TimeRange>) {
    init { require(ranges.isNotEmpty()) }
    val durationUs: Long get() = ranges.sumOf { it.durationUs }
    val startUs: Long get() = ranges.first().startUs
    val endUs: Long get() = ranges.last().endUs
}

/** How a video should be split. Mirrors the modes described in the study report, plus the mockup pills. */
sealed interface SplitMode {
    /** WhatsApp status clips: 60 s or 90 s each. */
    data class WhatsApp(val seconds: Int) : SplitMode {
        init { require(seconds == 60 || seconds == 90) { "WhatsApp mode supports 60 or 90 seconds" } }
    }

    /** Each clip lasts [seconds] (the 15s / 30s / 60s / Custom pills). */
    data class Duration(val seconds: Double) : SplitMode {
        init { require(seconds > 0) }
    }

    /** Split into [count] equal clips. */
    data class Quantity(val count: Int) : SplitMode {
        init { require(count >= 1) }
    }

    /** Each clip at most [maxBytes] (estimated from the average bitrate of the source). */
    data class FileSize(val maxBytes: Long) : SplitMode {
        init { require(maxBytes > 0) }
    }

    /** "Custom Split": the user placed split points on the timeline. */
    data class CustomPoints(val pointsUs: List<Long>) : SplitMode

    /** "Trim" / Custom Cut, keep mode: save only the selected part. */
    data class Trim(val startUs: Long, val endUs: Long) : SplitMode

    /**
     * Custom Cut, remove mode ("Cut center"): delete the selected part.
     * [twoClips] = true writes the parts before and after as two files; false joins them into one.
     */
    data class CutCenter(val startUs: Long, val endUs: Long, val twoClips: Boolean) : SplitMode
}

sealed class PlanException(message: String) : IllegalArgumentException(message) {
    class TooShort(message: String = "The duration is too short.") : PlanException(message)
    class InvalidSelection(message: String) : PlanException(message)
}

object SplitPlanner {
    /** Clips shorter than this are not produced on their own. */
    const val MIN_CLIP_US: Long = 1_000_000L

    /** A trailing remainder shorter than this is merged into the previous clip instead of becoming a tiny clip. */
    const val MERGE_TAIL_US: Long = 1_000_000L

    /** Safety margin for file-size mode (container overhead, bitrate variance). */
    const val FILE_SIZE_SAFETY = 0.95

    fun plan(durationUs: Long, mode: SplitMode, sourceSizeBytes: Long = 0L): List<ClipPlan> {
        if (durationUs < MIN_CLIP_US) throw PlanException.TooShort()
        val ranges: List<List<TimeRange>> = when (mode) {
            is SplitMode.WhatsApp -> byDuration(durationUs, mode.seconds * 1_000_000L)
            is SplitMode.Duration -> byDuration(durationUs, (mode.seconds * 1_000_000.0).roundToLong())
            is SplitMode.Quantity -> byQuantity(durationUs, mode.count)
            is SplitMode.FileSize -> byFileSize(durationUs, sourceSizeBytes, mode.maxBytes)
            is SplitMode.CustomPoints -> byPoints(durationUs, mode.pointsUs)
            is SplitMode.Trim -> listOf(listOf(selection(durationUs, mode.startUs, mode.endUs)))
            is SplitMode.CutCenter -> cutCenter(durationUs, mode)
        }
        return ranges.mapIndexed { i, r -> ClipPlan(i + 1, r) }
    }

    /** Fixed clip length; the last clip holds the remainder (merged if tiny). */
    fun byDuration(durationUs: Long, clipUs: Long): List<List<TimeRange>> {
        require(clipUs > 0)
        if (clipUs >= durationUs) return listOf(listOf(TimeRange(0, durationUs)))
        val out = ArrayList<List<TimeRange>>()
        var start = 0L
        while (start < durationUs) {
            val end = min(start + clipUs, durationUs)
            out += listOf(TimeRange(start, end))
            start = end
        }
        if (out.size >= 2) {
            val last = out.last().single()
            if (last.durationUs < MERGE_TAIL_US) {
                out.removeAt(out.size - 1)
                val prev = out.removeAt(out.size - 1).single()
                out += listOf(TimeRange(prev.startUs, last.endUs))
            }
        }
        return out
    }

    /** Equal parts; the count is capped so no clip is shorter than [MIN_CLIP_US]. */
    fun byQuantity(durationUs: Long, count: Int): List<List<TimeRange>> {
        val maxCount = max(1L, durationUs / MIN_CLIP_US).toInt()
        val n = count.coerceIn(1, maxCount)
        return (0 until n).map { i ->
            val s = durationUs * i / n
            val e = if (i == n - 1) durationUs else durationUs * (i + 1) / n
            listOf(TimeRange(s, e))
        }
    }

    /** Clip duration that keeps each clip under [maxBytes], assuming a constant average bitrate. */
    fun clipDurationForSize(durationUs: Long, sourceSizeBytes: Long, maxBytes: Long): Long {
        require(sourceSizeBytes > 0) { "Source size is needed for file-size mode" }
        val bytesPerUs = sourceSizeBytes.toDouble() / durationUs
        val us = (maxBytes * FILE_SIZE_SAFETY / bytesPerUs).toLong()
        return max(us, MIN_CLIP_US)
    }

    fun byFileSize(durationUs: Long, sourceSizeBytes: Long, maxBytes: Long): List<List<TimeRange>> {
        if (sourceSizeBytes in 1..maxBytes) return listOf(listOf(TimeRange(0, durationUs)))
        return byDuration(durationUs, clipDurationForSize(durationUs, sourceSizeBytes, maxBytes))
    }

    /** Split at user points. Points outside the video or too close to an edge / another point are dropped. */
    fun byPoints(durationUs: Long, pointsUs: List<Long>): List<List<TimeRange>> {
        val clean = ArrayList<Long>()
        for (p in pointsUs.sorted()) {
            if (p < MIN_CLIP_US || p > durationUs - MIN_CLIP_US) continue
            if (clean.isNotEmpty() && p - clean.last() < MIN_CLIP_US) continue
            clean += p
        }
        val bounds = listOf(0L) + clean + durationUs
        return bounds.zipWithNext { a, b -> listOf(TimeRange(a, b)) }
    }

    private fun selection(durationUs: Long, startUs: Long, endUs: Long): TimeRange {
        val s = startUs.coerceIn(0, durationUs)
        val e = endUs.coerceIn(0, durationUs)
        if (e <= s) throw PlanException.InvalidSelection("The end of the selection must be after its start.")
        if (e - s < MIN_CLIP_US) throw PlanException.TooShort()
        return TimeRange(s, e)
    }

    private fun cutCenter(durationUs: Long, mode: SplitMode.CutCenter): List<List<TimeRange>> {
        val removed = selection(durationUs, mode.startUs, mode.endUs)
        val parts = listOf(TimeRange(0, removed.startUs), TimeRange(removed.endUs, durationUs))
            .filter { it.durationUs >= MIN_CLIP_US }
        if (parts.isEmpty()) throw PlanException.InvalidSelection("Nothing would be left after removing the selection.")
        return if (mode.twoClips) parts.map { listOf(it) } else listOf(parts)
    }

    /** Clip count without building the list (cheap, for summaries such as "235 Clips"). */
    fun countClips(durationUs: Long, mode: SplitMode, sourceSizeBytes: Long = 0L): Int =
        try { plan(durationUs, mode, sourceSizeBytes).size } catch (e: PlanException) { 0 }

    /** Number of clips for a fixed length, same rule as [byDuration]. */
    fun countByDuration(durationUs: Long, clipUs: Long): Int {
        if (clipUs >= durationUs) return 1
        val full = (durationUs / clipUs).toInt()
        val rem = durationUs - full * clipUs
        return when {
            rem == 0L -> full
            rem < MERGE_TAIL_US -> full
            else -> full + 1
        }
    }
}
