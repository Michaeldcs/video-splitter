package com.videosplitter.core

/** Output format chosen on the Extract Audio screen. */
enum class AudioFormat(val label: String, val extension: String, val mimeType: String, val lossless: Boolean) {
    MP3("MP3", "mp3", "audio/mpeg", false),
    M4A("M4A", "m4a", "audio/mp4", false),
    WAV("WAV", "wav", "audio/wav", true);
}

/** Audio bitrate choice (ignored for WAV, which is uncompressed PCM). */
enum class AudioQuality(val kbps: Int, val label: String) {
    K128(128, "128 kbps"),
    K256(256, "256 kbps"),
    K320(320, "320 kbps");

    val bitsPerSecond: Int get() = kbps * 1000
}

/** Whole audio, or split into segments of [intervalSeconds]. */
sealed interface AudioSplit {
    data object Whole : AudioSplit
    data class Segments(val intervalSeconds: Int) : AudioSplit {
        init { require(intervalSeconds >= 1) }
    }
}

data class AudioOptions(
    val format: AudioFormat = AudioFormat.MP3,
    val quality: AudioQuality = AudioQuality.K256,
    val split: AudioSplit = AudioSplit.Whole,
)

data class AudioEstimate(val clipCount: Int, val totalBytes: Long)

object AudioMath {
    const val MIN_INTERVAL_S = 5
    const val MAX_INTERVAL_S = 3600

    /** Interval steps used by the up/down stepper on the Extract Audio screen. */
    val INTERVAL_STEPS = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120, 180, 300, 600, 900, 1800, 3600)

    fun nextInterval(current: Int): Int = INTERVAL_STEPS.firstOrNull { it > current } ?: INTERVAL_STEPS.last()
    fun previousInterval(current: Int): Int = INTERVAL_STEPS.lastOrNull { it < current } ?: INTERVAL_STEPS.first()

    /** Time ranges of each audio file. */
    fun segments(durationUs: Long, split: AudioSplit): List<TimeRange> = when (split) {
        AudioSplit.Whole -> listOf(TimeRange(0, durationUs))
        is AudioSplit.Segments -> SplitPlanner.byDuration(durationUs, split.intervalSeconds * 1_000_000L).map { it.single() }
    }

    /** Output bytes per second of audio. */
    fun bytesPerSecond(options: AudioOptions, sampleRate: Int = 44_100, channels: Int = 2): Double = when (options.format) {
        AudioFormat.WAV -> sampleRate.toDouble() * minOf(channels, 2) * 2 // 16-bit PCM
        else -> options.quality.bitsPerSecond / 8.0
    }

    fun estimate(durationUs: Long, options: AudioOptions, sampleRate: Int = 44_100, channels: Int = 2): AudioEstimate {
        val count = segments(durationUs, options.split).size
        val seconds = durationUs / 1_000_000.0
        val header = when (options.format) {
            AudioFormat.WAV -> WavHeader.SIZE.toLong()
            AudioFormat.M4A -> 1_024L
            AudioFormat.MP3 -> 0L
        }
        val bytes = (seconds * bytesPerSecond(options, sampleRate, channels)).toLong() + header * count
        return AudioEstimate(count, bytes)
    }

    /**
     * MP3 output sample rate. MPEG-1 Layer III (32/44.1/48 kHz) is needed for bitrates above
     * 160 kbps, so low-rate sources are resampled to 44.1 kHz in that case.
     */
    fun mp3OutputSampleRate(inputSampleRate: Int, kbps: Int): Int {
        val mpeg1 = setOf(32_000, 44_100, 48_000)
        return when {
            inputSampleRate in mpeg1 -> inputSampleRate
            kbps > 160 -> 44_100
            inputSampleRate in setOf(16_000, 22_050, 24_000, 8_000, 11_025, 12_000) -> inputSampleRate
            else -> 44_100
        }
    }

    /** AAC encoders on phones commonly cap at about 320 kbps for stereo and lower for mono. */
    fun aacBitrate(kbps: Int, channels: Int): Int {
        val cap = if (channels <= 1) 192_000 else 320_000
        return minOf(kbps * 1000, cap)
    }
}
