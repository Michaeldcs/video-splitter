package com.videosplitter.app.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.common.OverlaySettings
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import com.videosplitter.core.ColorMatrices
import com.videosplitter.core.Size
import com.videosplitter.core.TimeRange
import com.videosplitter.core.NumberLayer
import com.videosplitter.core.TextLayer
import com.videosplitter.core.VideoEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Re-encoding clip writer, used when the resolution changes or something is drawn on the
 * video (subtitles, emoji, effects, clip numbers). Built on AndroidX Media3 Transformer
 * (Apache 2.0), which drives MediaCodec decode -> GPU effects -> MediaCodec H.264/AAC encode.
 * Cuts are frame-exact on this path.
 */
@OptIn(UnstableApi::class)
class TranscodeEngine(private val context: Context) {

    data class Request(
        val source: Uri,
        val ranges: List<TimeRange>,
        /** Output size as displayed, or null to keep the source size. */
        val outputSize: Size?,
        /** Display size of the source, used for the overlay when [outputSize] is null. */
        val sourceDisplaySize: Size,
        val videoBitrate: Int?,
        val overlay: OverlaySpec,
        val look: LookSpec,
        val hasAudio: Boolean,
    )

    /** Exports to [outFile]. Suspends until done; cancelling the coroutine cancels the export. */
    suspend fun export(request: Request, outFile: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.Main) {
        val effects = buildEffects(request)
        val items = request.ranges.map { r ->
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(r.startUs / 1000)
                .setEndPositionMs(r.endUs / 1000)
                .build()
            val item = MediaItem.Builder().setUri(request.source).setClippingConfiguration(clipping).build()
            EditedMediaItem.Builder(item)
                .setRemoveAudio(!request.hasAudio)
                .setEffects(Effects(emptyList(), effects))
                .build()
        }
        // DefaultEncoderFactory picks the device's hardware H.264 encoder first (software only as fallback).
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .apply {
                request.videoBitrate?.let {
                    setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(it).build())
                }
            }
            .build()

        coroutineScope {
            var transformer: Transformer? = null
            val progressJob = launch {
                val holder = ProgressHolder()
                while (true) {
                    delay(250)
                    val t = transformer ?: continue
                    if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    }
                    val t = Transformer.Builder(context)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(encoderFactory)
                        .addListener(listener)
                        .build()
                    transformer = t
                    if (items.size == 1) {
                        t.start(items.first(), outFile.absolutePath)
                    } else {
                        val composition = Composition.Builder(EditedMediaItemSequence(items)).build()
                        t.start(composition, outFile.absolutePath)
                    }
                    val main = Handler(Looper.getMainLooper())
                    cont.invokeOnCancellation { main.post { runCatching { t.cancel() } } }
                }
                onProgress(1f)
            } finally {
                progressJob.cancel()
            }
        }
    }

    // Layers are identical for every clip of a job: render them (and decode photos/logos) once,
    // then only the clip-number circle is drawn per clip.
    private var baseKey: Any? = null
    private var baseBitmap: android.graphics.Bitmap? = null

    private fun baseLayers(size: Size, overlay: OverlaySpec): android.graphics.Bitmap? {
        if (overlay.layers.isEmpty()) return null
        val key = Triple(size.width, size.height, overlay.layers)
        if (key != baseKey || baseBitmap == null) {
            baseBitmap = OverlayRenderer.renderLayers(size.width, size.height, overlay.copy(clipNumber = null))
            baseKey = key
        }
        return baseBitmap
    }

    private fun buildEffects(r: Request): List<Effect> {
        val list = ArrayList<Effect>()
        r.outputSize?.let { list += Presentation.createForWidthAndHeight(it.width, it.height, Presentation.LAYOUT_SCALE_TO_FIT) }
        if (r.look.effect != VideoEffect.NONE) {
            val m = ColorMatrices.forEffect(r.look.effect)
            list += RgbMatrix { _, _ -> m }
        }
        val adj = r.look.adjustments
        if (adj.brightness != 0f) list += Brightness(adj.brightness.coerceIn(-1f, 1f))
        if (adj.contrast != 0f) list += Contrast(adj.contrast.coerceIn(-1f, 1f))
        if (adj.saturation != 0f) list += HslAdjustment.Builder().adjustSaturation(adj.saturation.coerceIn(-100f, 100f)).build()
        if (!r.overlay.isEmpty) {
            val size = r.outputSize ?: r.sourceDisplaySize
            val timedSeconds = r.overlay.layers.mapNotNull { layer ->
                when (layer) {
                    is TextLayer -> layer.showSeconds.takeIf { it > 0.0 }
                    is NumberLayer -> layer.showSeconds.takeIf { it > 0.0 }
                    else -> null
                }
            }.distinct().sorted()
            val animated = r.overlay.layers.any { layer ->
                when (layer) {
                    is TextLayer -> layer.fx.anim != 0
                    is NumberLayer -> layer.fx.anim != 0
                    else -> false
                }
            }
            val overlay: TextureOverlay = if (animated) {
                // Animated letters: re-render the overlay every 100ms bucket.
                AnimatedBitmapOverlay { elapsedUs ->
                    OverlayRenderer.render(size.width, size.height, r.overlay, elapsedUs = elapsedUs)
                }
            } else if (timedSeconds.isEmpty()) {
                val bitmap = OverlayRenderer.render(size.width, size.height, r.overlay, baseLayers(size, r.overlay))
                BitmapOverlay.createStaticBitmapOverlay(bitmap)
            } else {
                // One pre-rendered bitmap per visibility segment: at each chosen second,
                // that text/number disappears and the next bitmap takes over.
                val startsUs = listOf(0L) + timedSeconds.map { (it * 1_000_000.0).toLong() }
                val segments = startsUs.map { startUs ->
                    startUs to OverlayRenderer.render(size.width, size.height, r.overlay, elapsedUs = startUs)
                }
                TimedBitmapOverlay(segments)
            }
            list += OverlayEffect(ImmutableList.of(overlay))
        }
        return list
    }
}


/** Animated-letter overlay: renders on demand, cached per 100ms bucket. */
@OptIn(UnstableApi::class)
private class AnimatedBitmapOverlay(
    private val render: (Long) -> android.graphics.Bitmap,
) : BitmapOverlay() {
    private val cache = mutableMapOf<Long, android.graphics.Bitmap>()
    override fun getBitmap(presentationTimeUs: Long): android.graphics.Bitmap {
        val bucket = presentationTimeUs / 100_000L
        return cache.getOrPut(bucket) { render(bucket * 100_000L) }
    }
    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
        StaticOverlaySettings.Builder().build()
}

/** Bitmap overlay whose picture changes at chosen presentation times (text/number expiry). */
@OptIn(UnstableApi::class)
private class TimedBitmapOverlay(
    private val segments: List<Pair<Long, android.graphics.Bitmap>>,
) : BitmapOverlay() {
    override fun getBitmap(presentationTimeUs: Long): android.graphics.Bitmap =
        segments.lastOrNull { presentationTimeUs >= it.first }?.second ?: segments.first().second

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
        StaticOverlaySettings.Builder().build()
}
