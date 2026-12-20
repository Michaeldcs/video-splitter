package com.videosplitter.app.ui.split

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbMatrix
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.videosplitter.app.engine.OverlayRenderer
import com.videosplitter.app.media.VideoInfo
import com.videosplitter.app.ui.components.GlassPill
import com.videosplitter.app.ui.components.VideoFrame
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.core.ClipPlan
import com.videosplitter.core.LayerGeometry
import com.videosplitter.core.ColorMatrices
import com.videosplitter.core.Formatters
import com.videosplitter.core.VideoEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/** Shared player controller so the timeline can seek the preview. */
class PreviewController {
    var player: ExoPlayer? = null
    var positionUs by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    fun seekTo(us: Long) { player?.seekTo(us / 1000); positionUs = us }
    fun toggle() { player?.let { if (it.isPlaying) it.pause() else it.play() } }
}

/**
 * Video preview (Media3 ExoPlayer) with the text / emoji / photo / logo layers and the clip-number
 * circle drawn live on top (draggable and pinch-to-resize), the colour look applied through ExoPlayer video effects, a centre pause button and
 * a bottom scrubber, as in the Split mockup.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPreview(
    state: SplitUiState,
    controller: PreviewController,
    modifier: Modifier = Modifier,
    onSelectLayer: (String?) -> Unit = {},
    onTransformLayer: (id: String, dx: Float, dy: Float, zoom: Float, rotation: Float) -> Unit = { _, _, _, _, _ -> },
    onHandleLayer: (id: String, zoom: Float, deltaDegrees: Float) -> Unit = { _, _, _ -> },
    onBeginGesture: () -> Unit = {},
    onUndo: () -> Unit = {},
    onUndoAll: () -> Unit = {},
) {
    val context = LocalContext.current
    val video = state.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE }
    }
    DisposableEffect(Unit) {
        controller.player = player
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { controller.playing = isPlaying }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release(); controller.player = null }
    }
    LaunchedEffect(video?.uri) {
        if (video != null) {
            player.setMediaItem(MediaItem.fromUri(video.uri))
            player.prepare()
            player.playWhenReady = false
            controller.positionUs = 0
        }
    }
    // Live colour preview with the same Media3 effects the export uses.
    LaunchedEffect(state.effect, state.brightness, state.contrast, state.saturation) {
        val effects = ArrayList<Effect>()
        if (state.effect != VideoEffect.NONE) {
            val m = ColorMatrices.forEffect(state.effect)
            effects += RgbMatrix { _, _ -> m }
        }
        if (state.brightness != 0f) effects += Brightness(state.brightness)
        if (state.contrast != 0f) effects += Contrast(state.contrast)
        if (state.saturation != 0f) effects += HslAdjustment.Builder().adjustSaturation(state.saturation).build()
        runCatching { player.setVideoEffects(effects) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            controller.positionUs = player.currentPosition * 1000
            // Deleted parts never play: jump straight past them.
            val deleted = state.current?.let { state.deletedFor(it) }.orEmpty()
            if (player.isPlaying && deleted.isNotEmpty()) {
                val plan = state.currentPlans.firstOrNull {
                    it.index in deleted && controller.positionUs in it.startUs until it.endUs
                }
                if (plan != null) controller.seekTo(plan.endUs)
            }
            delay(150)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 8.2f)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.Black),
    ) {
        if (video == null) {
            Text("Add a video to start", color = VsColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
        } else {
            // CapCut-style In animation on the preview, driven by the playhead.
            val animDurUs = (state.videoAnimSeconds * 1_000_000).toLong().coerceAtLeast(1)
            val animP = (controller.positionUs.toFloat() / animDurUs).coerceIn(0f, 1f)
            val anim = state.videoAnim
            val ease = 1f - (1f - animP) * (1f - animP)
            var aScale = 1f; var aAlpha = 1f; var aTx = 0f; var aTy = 0f; var aRot = 0f
            if (anim != com.videosplitter.core.VideoAnim.NONE && animP < 1f) {
                when (anim) {
                    com.videosplitter.core.VideoAnim.FADE_IN,
                    com.videosplitter.core.VideoAnim.MONO_FADE,
                    com.videosplitter.core.VideoAnim.SOFT_AWAKENING,
                    com.videosplitter.core.VideoAnim.EDGE_FADE -> aAlpha = ease
                    com.videosplitter.core.VideoAnim.ZOOM_IN,
                    com.videosplitter.core.VideoAnim.FOCUS_SNAP -> { aScale = 1.6f - 0.6f * ease; aAlpha = ease }
                    com.videosplitter.core.VideoAnim.POP_IN -> aScale = 0.4f + 0.6f * ease
                    com.videosplitter.core.VideoAnim.PULSE -> aScale = 1f + kotlin.math.sin(animP * Math.PI * 4).toFloat() * 0.08f * (1f - animP)
                    com.videosplitter.core.VideoAnim.SLIDE_UP,
                    com.videosplitter.core.VideoAnim.FLASHY_LIFT -> { aTy = (1f - ease) * 220f; aAlpha = ease }
                    com.videosplitter.core.VideoAnim.SLIDE_LEFT,
                    com.videosplitter.core.VideoAnim.LEFT_CRASH -> { aTx = -(1f - ease) * 320f; aAlpha = ease }
                    com.videosplitter.core.VideoAnim.RIGHT_CRASH -> { aTx = (1f - ease) * 320f; aAlpha = ease }
                    com.videosplitter.core.VideoAnim.SPIN_IN -> { aRot = (1f - ease) * 360f; aScale = 0.5f + 0.5f * ease; aAlpha = ease }
                    com.videosplitter.core.VideoAnim.FLIP_IN,
                    com.videosplitter.core.VideoAnim.TILT_IN -> { aRot = (1f - ease) * 24f; aScale = 0.8f + 0.2f * ease }
                    com.videosplitter.core.VideoAnim.SHAKE_IN,
                    com.videosplitter.core.VideoAnim.ROCK_VERTICALLY,
                    com.videosplitter.core.VideoAnim.GLITCH_IN,
                    com.videosplitter.core.VideoAnim.RGB_SPLIT -> {
                        aTx = kotlin.math.sin(animP * Math.PI * 18).toFloat() * 22f * (1f - animP)
                        aTy = kotlin.math.cos(animP * Math.PI * 14).toFloat() * 14f * (1f - animP)
                    }
                    com.videosplitter.core.VideoAnim.STORM_FLASH,
                    com.videosplitter.core.VideoAnim.GOLDEN_FLASH,
                    com.videosplitter.core.VideoAnim.LIGHT_LEAK -> aAlpha = if ((animP * 6).toInt() % 2 == 0) 1f else 0.35f
                    com.videosplitter.core.VideoAnim.INK_DROP,
                    com.videosplitter.core.VideoAnim.INK_MASK,
                    com.videosplitter.core.VideoAnim.CIRCLE_OPEN -> { aScale = 0.25f + 0.75f * ease; aAlpha = ease }
                    com.videosplitter.core.VideoAnim.FROSTY_FOCUS,
                    com.videosplitter.core.VideoAnim.BOKEH,
                    com.videosplitter.core.VideoAnim.FOG_BOKEH -> { aScale = 1.25f - 0.25f * ease; aAlpha = 0.45f + 0.55f * ease }
                    com.videosplitter.core.VideoAnim.STRIP_WIPE -> { aTx = -(1f - ease) * 420f }
                    else -> Unit
                }
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        this.player = player
                    }
                },
                modifier = Modifier.fillMaxSize().graphicsLayer(
                    scaleX = aScale, scaleY = aScale, alpha = aAlpha,
                    translationX = aTx, translationY = aTy, rotationZ = aRot,
                ),
            )
            LayerOverlay(state, controller, onSelectLayer, onTransformLayer, onHandleLayer, onBeginGesture)
            // Inserted photo/video/text shows in the preview when playback reaches its point.
            val activeInsertion = state.insertionsFor(video).firstOrNull { ins ->
                val boundary = state.currentPlans.firstOrNull { it.index == ins.afterPart }?.endUs
                    ?: state.currentPlans.getOrNull(ins.afterPart - 1)?.endUs
                boundary != null && controller.positionUs >= boundary - 200_000 &&
                    controller.positionUs < boundary + 3_000_000
            }
            if (activeInsertion != null) {
                // Full screen, original size/aspect (vertical stays vertical), no label.
                Box(
                    Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        activeInsertion.isText -> Box(
                            Modifier.fillMaxSize().background(Color(0xFFF7F1E6)).padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                activeInsertion.text, color = Color(0xFF3A2A1A),
                                fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            )
                        }
                        activeInsertion.isVideo -> VideoFrame(
                            Uri.parse(activeInsertion.uri),
                            (controller.positionUs - (state.currentPlans.firstOrNull { it.index == activeInsertion.afterPart }?.endUs ?: 0L)).coerceAtLeast(0),
                            Modifier.fillMaxSize(), widthPx = 720,
                        )
                        else -> {
                            val bmp = remember(activeInsertion.uri) {
                                runCatching {
                                    context.contentResolver.openInputStream(Uri.parse(activeInsertion.uri))?.use {
                                        android.graphics.BitmapFactory.decodeStream(it)
                                    }
                                }.getOrNull()
                            }
                            if (bmp != null) {
                                androidx.compose.foundation.Image(
                                    bmp.asImageBitmap(), null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                )
                            }
                        }
                    }
                }
            }
            // While a layer is selected the controls step aside so every spot of the frame can be dragged.
            val editing = state.selectedLayerId != null
            Row(
                Modifier.align(Alignment.TopEnd).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                if (state.undoSteps > 0 || state.layers.isNotEmpty()) UndoButton(state.undoSteps, onUndo, onUndoAll)
                if (editing) {
                    Text(
                        "Done", color = VsColors.OnYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(VsColors.Yellow).iosClickable { onSelectLayer(null) }.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            if (!editing) {
                // centre play / pause
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .iosClickable(pressedScale = 0.88f) { controller.toggle() }
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (controller.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(38.dp))
                }
                // bottom scrubber
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (controller.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White,
                        modifier = Modifier.size(22.dp).iosClickable { controller.toggle() },
                    )
                    var dragging by remember { mutableStateOf(false) }
                    var dragValue by remember { mutableFloatStateOf(0f) }
                    val dur = video.durationUs.coerceAtLeast(1)
                    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    // Yellow marks where something was inserted/changed; video stays whole.
                    state.insertionsFor(video).forEach { ins ->
                        val boundary = state.currentPlans.firstOrNull { it.index == ins.afterPart }?.endUs
                        if (boundary != null) {
                            BoxWithConstraints(Modifier.fillMaxWidth().height(4.dp).align(Alignment.Center)) {
                                Box(
                                    Modifier.offset(x = maxWidth * (boundary.toFloat() / dur) - 7.dp)
                                        .width(14.dp).height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)).background(VsColors.Yellow),
                                )
                            }
                        }
                    }
                    Slider(
                        value = if (dragging) dragValue else (controller.positionUs.toFloat() / dur).coerceIn(0f, 1f),
                        onValueChange = { dragging = true; dragValue = it },
                        onValueChangeFinished = { controller.seekTo((dragValue * dur).toLong()); dragging = false },
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    }
                    Text(
                        "${Formatters.clock(controller.positionUs)} · ${Formatters.clock(video.durationUs)}",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

/**
 * Live, draggable preview of what will be burnt into the clips. The layers are drawn by the same
 * [OverlayRenderer] code as the export, on a frame with the video's own aspect ratio, so positions
 * and sizes match the exported clips exactly.
 */
@Composable
private fun LayerOverlay(
    state: SplitUiState,
    controller: PreviewController,
    onSelect: (String?) -> Unit,
    onTransform: (String, Float, Float, Float, Float) -> Unit,
    onHandle: (String, Float, Float) -> Unit,
    onBeginGesture: () -> Unit,
) {
    val v = state.current ?: return
    val dispW = if (v.rotation % 180 == 0) v.width else v.height
    val dispH = if (v.rotation % 180 == 0) v.height else v.width
    val aspect = if (dispW > 0 && dispH > 0) dispW.toFloat() / dispH else 16f / 9f
    val images = remember { PreviewImages() }
    val layers by rememberUpdatedState(state.layers)
    val select by rememberUpdatedState(onSelect)
    val transform by rememberUpdatedState(onTransform)
    val begin by rememberUpdatedState(onBeginGesture)
    val handle by rememberUpdatedState(onHandle)
    val selectedNow by rememberUpdatedState(state.selectedLayer)
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val fw = if (boxW / boxH > aspect) boxH * aspect else boxW
        val fh = if (boxW / boxH > aspect) boxH else boxW / aspect
        val left = (boxW - fw) / 2f
        val top = (boxH - fh) / 2f
        val frameW = fw.roundToInt().coerceAtLeast(1)
        val frameH = fh.roundToInt().coerceAtLeast(1)
        val slop = with(density) { 10.dp.toPx() }
        val selectedId = state.selectedLayerId
        val counter = state.clipSequence

        Canvas(
            Modifier.fillMaxSize().pointerInput(frameW, frameH) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val p = down.position - Offset(left, top)
                    val handleRadius = 26.dp.toPx()

                    // 1) Corner handle of the selected layer: drag it to resize and rotate.
                    val sel = selectedNow
                    if (sel != null) {
                        val r = OverlayRenderer.bounds(frameW, frameH, sel)
                        val (hx, hy) = LayerGeometry.handlePoint(r, sel.rotation)
                        if ((p - Offset(hx, hy)).getDistance() <= handleRadius) {
                            down.consume()
                            begin()
                            val centre = Offset(r.centerX, r.centerY)
                            var prev = p - centre
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val now = ch.position - Offset(left, top) - centre
                                val d0 = prev.getDistance(); val d1 = now.getDistance()
                                if (d0 > 4f && d1 > 4f) {
                                    val delta = Math.toDegrees((atan2(now.y, now.x) - atan2(prev.y, prev.x)).toDouble()).toFloat()
                                    val turn = if (delta > 180f) delta - 360f else if (delta < -180f) delta + 360f else delta
                                    handle(sel.id, d1 / d0, turn)
                                }
                                prev = now
                                ch.consume()
                            }
                            return@awaitEachGesture
                        }
                    }

                    // 2) A layer: drag to move, pinch to resize, twist with two fingers to rotate.
                    val hit = layers.lastOrNull { l ->
                        LayerGeometry.hit(OverlayRenderer.bounds(frameW, frameH, l), l.rotation, p.x, p.y, slop)
                    }
                    if (hit == null) {
                        if (waitForUpOrCancellation() != null) select(null)
                        return@awaitEachGesture
                    }
                    down.consume()
                    select(hit.id)
                    begin() // the whole drag / pinch is one undo step
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        val turn = event.calculateRotation()
                        if (pan != Offset.Zero || zoom != 1f || turn != 0f) transform(hit.id, pan.x / frameW, pan.y / frameH, zoom, turn)
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        ) {
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                nc.save()
                nc.translate(left, top)
                nc.clipRect(0f, 0f, fw, fh)
                // Timed text/number: visible only in the first chosen seconds of the current clip.
                // The selected layer stays visible so it can still be dragged/edited.
                val pos = controller.positionUs
                val clipNo = state.selectedPart ?: state.currentPlans.firstOrNull { plan -> plan.ranges.any { pos in it.startUs until it.endUs } }?.index ?: 1
                var elapsedInClip = 0L
                for (plan in state.currentPlans) {
                    var acc = 0L
                    var found = false
                    for (r in plan.ranges) {
                        if (pos in r.startUs until r.endUs) { elapsedInClip = acc + (pos - r.startUs); found = true; break }
                        acc += r.durationUs
                    }
                    if (found) break
                }
                state.layers.forEach { layer ->
                    if (layer.id == selectedId || OverlayRenderer.visibleAt(layer, elapsedInClip)) {
                        runCatching { OverlayRenderer.drawLayer(nc, frameW, frameH, layer, images, clipNumber = clipNo) }
                    }
                }
                if (counter) OverlayRenderer.drawCounter(nc, frameW, frameH, clipNo)
                nc.restore()
            }
            state.layers.firstOrNull { it.id == selectedId }?.let { l ->
                val r = OverlayRenderer.bounds(frameW, frameH, l)
                // Dashed frame turned with the layer, plus the resize/rotate handle on its corner.
                rotate(l.rotation, pivot = Offset(left + r.centerX, top + r.centerY)) {
                    drawRoundRect(
                        color = VsColors.Yellow,
                        topLeft = Offset(left + r.left - 4f, top + r.top - 4f),
                        size = androidx.compose.ui.geometry.Size(r.width + 8f, r.height + 8f),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }
                val (hx, hy) = LayerGeometry.handlePoint(r, l.rotation)
                val hc = Offset(left + hx, top + hy)
                val hr = 11.dp.toPx()
                drawCircle(Color.Black.copy(alpha = 0.35f), hr + 2.dp.toPx(), hc)
                drawCircle(VsColors.Yellow, hr, hc)
                // little "turn" arrow inside the handle
                drawArc(
                    color = VsColors.OnYellow, startAngle = -60f, sweepAngle = 260f, useCenter = false,
                    topLeft = hc - Offset(hr * 0.55f, hr * 0.55f), size = androidx.compose.ui.geometry.Size(hr * 1.1f, hr * 1.1f),
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            }
        }
    }
}

/**
 * Curved back arrow. Tap: undo the last overlay action (repeat to go back step by step).
 * Long-press: menu with "Undo all" to remove every change at once.
 */
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UndoButton(steps: Int, onUndo: () -> Unit, onUndoAll: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val enabled = steps > 0
    Box {
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .combinedClickable(
                    enabled = enabled,
                    onClickLabel = "Undo",
                    onLongClickLabel = "Undo all",
                    onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onUndo() },
                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); menu = true },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Undo all ($steps ${if (steps == 1) "step" else "steps"})") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, null) },
                onClick = { menu = false; onUndoAll() },
            )
            DropdownMenuItem(text = { Text("Undo last") }, onClick = { menu = false; onUndo() })
        }
    }
}

/** Photo/logo bitmaps for the preview, decoded once (≤ 1024 px) and kept while the screen lives. */
private class PreviewImages : OverlayRenderer.ImageSource {
    private val cache = HashMap<String, android.graphics.Bitmap?>()
    override fun load(path: String, reqW: Int, reqH: Int): android.graphics.Bitmap? =
        cache.getOrPut(path) { OverlayRenderer.decodeScaled(path, 1024, 1024) }
}

/** Row of batch videos: "Video 1 • 1h" with duration badge, selected one framed in yellow, then "+ Add Video". */
@Composable
fun VideoStrip(
    videos: List<VideoInfo>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        itemsIndexed(videos, key = { _, v -> v.uri.toString() }) { i, v ->
            val isSel = i == selected
            Column {
                Text(
                    "Video ${i + 1} • ${Formatters.compact(v.durationUs)}",
                    color = if (isSel) VsColors.Yellow else VsColors.TextSecondary, fontSize = 13.sp, maxLines = 1,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Box(
                    Modifier
                        .width(112.dp).height(64.dp)
                        .iosClickable { onSelect(i) }
                        .clip(RoundedCornerShape(12.dp))
                        .border(if (isSel) 2.5.dp else 1.dp, if (isSel) VsColors.Yellow else Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
                ) {
                    VideoFrame(v.uri, v.durationUs / 3, Modifier.fillMaxSize())
                    Text(
                        Formatters.clock(v.durationUs), color = Color.White, fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                    )
                    if (videos.size > 1) {
                        Icon(
                            Icons.Filled.Close, contentDescription = "Remove", tint = Color.White,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f)).iosClickable { onRemove(i) }.padding(2.dp),
                        )
                    }
                }
            }
        }
        item {
            Column {
                Text(" ", fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                Column(
                    Modifier.width(112.dp).height(64.dp).iosClickable(onClick = onAdd).glass(RoundedCornerShape(12.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Icon(Icons.Filled.Add, null, tint = VsColors.Yellow, modifier = Modifier.size(22.dp))
                    Text("Add Video", color = VsColors.Yellow, fontSize = 14.sp)
                }
            }
        }
    }
}

/**
 * Two-finger pinch on the timeline, intercepted in the Initial pass so the strip's own
 * one-finger scrolling cannot steal it (that was why pinch did nothing). One finger is
 * left untouched: it still scrolls and taps to seek.
 */
private fun Modifier.pinchZoom(onZoom: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(pass = PointerEventPass.Initial)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                val zoomChange = event.calculateZoom()
                if (zoomChange != 1f && zoomChange > 0f) onZoom(zoomChange)
                event.changes.forEach { it.consume() }
            }
            if (pressed.isEmpty()) break
        }
    }
}

/**
 * Filmstrip timeline with split markers.
 * Split modes: a scrollable strip where one clip fills about a third of the width; yellow
 * markers show every cut, with times underneath. Long-press adds / removes a Custom Split point.
 * Trim / Custom Cut: the whole video fits the width and two yellow handles select the range.
 */
@Composable
fun Filmstrip(
    video: VideoInfo,
    plans: List<ClipPlan>,
    state: SplitUiState,
    controller: PreviewController,
    onLongPress: (Long) -> Unit,
    onRangeChange: (Long, Long) -> Unit,
    deletedParts: Set<Int> = emptySet(),
    selectedPart: Int? = null,
    onTapPart: (Int) -> Unit = {},
    insertions: List<TimelineInsertion> = emptyList(),
    dismissedPlus: Set<Int> = emptySet(),
    onTapPlus: (Int) -> Unit = {},
    onMoveEdge: (Int, Boolean, Long) -> Unit = { _, _, _ -> },
    onTapSegment: (Int) -> Unit = {},
    onDivide: () -> Unit = {},
    onJoinAt: (Long) -> Unit = {},
) {
    var zoom by remember(video.uri) { mutableFloatStateOf(0.7f) }
    var jump by remember(video.uri) { mutableStateOf(0) } // +n = go to end, -n = go to start
    Column {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPill("Início", false) {
                if (zoom < 1f) zoom = 1f
                controller.seekTo(0L)
                jump = if (jump < 0) jump - 1 else -1
            }
            GlassPill("−", false) { zoom = (zoom / 1.6f).coerceAtLeast(0.04f) }
            Text(
                "${String.format("%.1f", zoom)}x",
                color = VsColors.Text, fontSize = 14.sp, maxLines = 1,
            )
            GlassPill("+", false) { zoom = (zoom * 1.6f).coerceAtMost(16f) }
            GlassPill("✂ Dividir", true, Modifier.weight(1f)) { onDivide() }
            GlassPill("Fim", false) {
                if (zoom < 1f) zoom = 1f
                controller.seekTo((video.durationUs - 1_000_000L).coerceAtLeast(0L))
                jump = if (jump > 0) jump + 1 else 1
            }
        }
        Box(Modifier.pinchZoom { zoomChange -> zoom = (zoom * zoomChange).coerceIn(0.04f, 16f) }) {
            if (state.cutSelected && state.usesRangeHandles) RangeStrip(
                video, state, controller, onRangeChange, zoom, jump,
                onTapSegment = onTapSegment, onTapPlus = onTapPlus,
            )
            else MarkerStrip(
                video, if (state.cutSelected) plans else emptyList(), controller, onLongPress, zoom, jump,
                deletedParts = deletedParts, selectedPart = selectedPart, onTapPart = onTapPart,
                insertions = insertions, onJoinAt = onJoinAt,
                dismissedPlus = if (state.hideAllPlus) plans.map { it.index }.toSet() else dismissedPlus,
                onTapPlus = onTapPlus, onMoveEdge = onMoveEdge,
            )
        }
    }
}

@Composable
private fun MarkerStrip(
    video: VideoInfo, plans: List<ClipPlan>, controller: PreviewController, onLongPress: (Long) -> Unit,
    zoom: Float = 1f, jump: Int = 0,
    deletedParts: Set<Int> = emptySet(), selectedPart: Int? = null, onTapPart: (Int) -> Unit = {},
    insertions: List<TimelineInsertion> = emptyList(), dismissedPlus: Set<Int> = emptySet(),
    onTapPlus: (Int) -> Unit = {}, onMoveEdge: (Int, Boolean, Long) -> Unit = { _, _, _ -> },
    onJoinAt: (Long) -> Unit = {},
) {
    val density = LocalDensity.current
    val duration = video.durationUs.coerceAtLeast(1)
    // No plans = clean video (nothing selected yet): no cut markers at all.
    val bounds = remember(plans) { if (plans.isEmpty()) emptyList() else (plans.map { it.startUs } + duration).distinct().sorted() }
    val typicalClip = plans.firstOrNull()?.durationUs ?: duration
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val viewportPx = with(density) { maxWidth.toPx() }
        // one clip ≈ a third of the screen, but never narrower than the screen in total
        val baseUsPerPx = maxOf(typicalClip / (viewportPx / 3f), 1f).let { minOf(it, duration / viewportPx) }
        // Pinch stretches the strip itself (like CapCut): each cell keeps the same slice
        // of time and gets wider/narrower, so markers and minutes spread apart smoothly.
        val baseCellPx = with(density) { 96.dp.toPx() }
        val cellPx = baseCellPx * zoom.coerceIn(0.04f, 16f)
        val cellUs = (baseCellPx * baseUsPerPx).toLong().coerceAtLeast(1)
        val usPerPx = (cellUs / cellPx).coerceAtLeast(1f)
        val cells = ((duration + cellUs - 1) / cellUs).toInt().coerceAtLeast(1)
        val listState = rememberLazyListState()
        LaunchedEffect(jump) {
            if (jump > 0) listState.animateScrollToItem((cells - 1).coerceAtLeast(0))
            else if (jump < 0) listState.animateScrollToItem(0)
        }
        val onLong by rememberUpdatedState(onLongPress)
        val onTap by rememberUpdatedState(onTapPart)
        val onPlus by rememberUpdatedState(onTapPlus)
        val onEdge by rememberUpdatedState(onMoveEdge)
        val currentPlans by rememberUpdatedState(plans)
        val currentDismissed by rememberUpdatedState(dismissedPlus)
        Column {
            LazyRow(state = listState, modifier = Modifier.fillMaxWidth().height(78.dp)) {
                items(cells) { i ->
                    val startUs = i * cellUs
                    val endUs = minOf(startUs + cellUs, duration)
                    val widthDp = with(density) { ((endUs - startUs) / usPerPx).toDp() }
                    Box(
                        Modifier
                            .width(widthDp)
                            .fillMaxHeight()
                            .pointerInput(startUs) {
                                detectTapGestures(
                                    onTap = { o ->
                                        val t = startUs + (o.x * usPerPx).toLong()
                                        // Tap the "+" between parts to insert photo/video there.
                                        val plus = currentPlans.dropLast(1).firstOrNull { plan ->
                                            plan.index !in currentDismissed &&
                                                kotlin.math.abs(plan.endUs - t) <= 26.dp.toPx() * usPerPx
                                        }
                                        if (plus != null) {
                                            onPlus(plus.index)
                                        } else {
                                            controller.seekTo(t)
                                            // Tap a cut part to select it (delete/restore buttons appear).
                                            currentPlans.firstOrNull { t in it.startUs until it.endUs }?.let { onTap(it.index) }
                                        }
                                    },
                                    onLongPress = { o -> onLong(startUs + (o.x * usPerPx).toLong()) },
                                )
                            }
                            .pointerInput(startUs, usPerPx) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    controller.seekTo((startUs + (change.position.x * usPerPx).toLong()).coerceIn(0, duration))
                                }
                            },
                    ) {
                        val inDeleted = plans.any {
                            it.index in deletedParts && startUs + (endUs - startUs) / 2 in it.startUs until it.endUs
                        }
                        if (!inDeleted) VideoFrame(
                            video.uri, startUs + (endUs - startUs) / 2,
                            Modifier.padding(top = 8.dp).fillMaxWidth().height(46.dp),
                            widthPx = 160,
                        )
                        Canvas(Modifier.fillMaxSize()) {
                            val stripTop = 8.dp.toPx(); val stripBottom = stripTop + 46.dp.toPx()
                            // dark film edges
                            drawRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset(0f, stripTop), size = androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()))
                            drawRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset(0f, stripBottom - 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()))
                            for (b in bounds) {
                                if (b < startUs || b >= endUs && !(b == duration && endUs == duration)) continue
                                val x = ((b - startUs) / usPerPx).coerceIn(0f, size.width)
                                val isEdge = b == 0L || b == duration
                                if (isEdge) {
                                    // yellow pill handles at both ends, like the mockup
                                    val w = 14.dp.toPx(); val h = 30.dp.toPx()
                                    val left = if (b == 0L) x else x - w
                                    drawRoundRect(VsColors.Yellow, topLeft = Offset(left, stripTop + (46.dp.toPx() - h) / 2), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = CornerRadius(w / 2))
                                    drawRect(VsColors.Yellow, topLeft = Offset(if (b == 0L) x else x - 2.dp.toPx(), 0f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), stripBottom + 4.dp.toPx()))
                                } else {
                                    drawRect(VsColors.Yellow, topLeft = Offset(x - 1.5.dp.toPx(), 0f), size = androidx.compose.ui.geometry.Size(3.dp.toPx(), stripBottom + 4.dp.toPx()))
                                }
                            }
                            // deleted parts: dark with a red X; selected part: yellow frame
                            for (plan in plans) {
                                if (plan.endUs <= startUs || plan.startUs >= endUs) continue
                                val x1 = ((plan.startUs - startUs) / usPerPx).coerceIn(0f, size.width)
                                val x2 = ((plan.endUs - startUs) / usPerPx).coerceIn(0f, size.width)
                                if (plan.index in deletedParts) {
                                    // Deleted = gone: empty dark space, no X.
                                    drawRect(Color(0xFF0B0D10), topLeft = Offset(x1, stripTop), size = androidx.compose.ui.geometry.Size(x2 - x1, 46.dp.toPx()))
                                }
                                if (plan.index == selectedPart) {
                                    drawRect(VsColors.Yellow, topLeft = Offset(x1, stripTop - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(x2 - x1, 3.dp.toPx()))
                                    drawRect(VsColors.Yellow, topLeft = Offset(x1, stripBottom), size = androidx.compose.ui.geometry.Size(x2 - x1, 3.dp.toPx()))
                                    drawRect(VsColors.Yellow, topLeft = Offset(x1, stripTop), size = androidx.compose.ui.geometry.Size(3.dp.toPx(), 46.dp.toPx()))
                                    drawRect(VsColors.Yellow, topLeft = Offset(x2 - 3.dp.toPx(), stripTop), size = androidx.compose.ui.geometry.Size(3.dp.toPx(), 46.dp.toPx()))
                                }
                            }
                            // Yellow band where media/text was inserted (change point).
                            for (ins in insertions) {
                                val boundary = plans.firstOrNull { it.index == ins.afterPart }?.endUs ?: continue
                                if (boundary < startUs || boundary >= endUs) continue
                                val x = (boundary - startUs) / usPerPx
                                drawRect(
                                    VsColors.Yellow.copy(alpha = 0.85f),
                                    topLeft = Offset(x - 7.dp.toPx(), stripTop),
                                    size = androidx.compose.ui.geometry.Size(14.dp.toPx(), 46.dp.toPx()),
                                )
                            }
                            // playhead: thick white bar, never disappears
                            val p = controller.positionUs
                            if (p in startUs until endUs) {
                                val x = (p - startUs) / usPerPx
                                drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(x - 3.dp.toPx(), 0f), size = androidx.compose.ui.geometry.Size(6.dp.toPx(), size.height))
                                drawRect(Color.White, topLeft = Offset(x - 2.dp.toPx(), 0f), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height))
                            }
                        }
                        // time labels under markers in this cell
                        // part number at the start of each cut part
                        plans.filter { it.index !in deletedParts && it.startUs in startUs until endUs }.forEach { plan ->
                            val xDp = with(density) { ((plan.startUs - startUs) / usPerPx).toDp() }
                            Text(
                                "${plan.index}", color = if (plan.index in deletedParts) Color(0xFFFF453A) else VsColors.Yellow,
                                fontSize = 11.sp, maxLines = 1,
                                modifier = Modifier.align(Alignment.TopStart).offset(x = xDp + 3.dp, y = 9.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
                            )
                        }
                        // "+" separator between cut parts (bottom only; preview stays whole).
                        // With media inserted there it becomes a small chip with the count.
                        plans.dropLast(1).filter { it.endUs in startUs until endUs && it.index !in dismissedPlus }.forEach { plan ->
                            val xDp = with(density) { ((plan.endUs - startUs) / usPerPx).toDp() }
                            val count = insertions.count { it.afterPart == plan.index }
                            Box(
                                Modifier.align(Alignment.CenterStart).offset(x = xDp - 9.dp)
                                    .size(18.dp).clip(CircleShape)
                                    .background(VsColors.Yellow)
                                    .border(1.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (count > 0) "$count" else "+",
                                    color = Color.Black, fontSize = 12.sp, maxLines = 1,
                                )
                            }
                        }
                        // "−" at each separation (same spot as the + below): tap joins again.
                        plans.dropLast(1).filter { it.endUs in startUs until endUs }.forEach { plan ->
                            val xDp = with(density) { ((plan.endUs - startUs) / usPerPx).toDp() }
                            Box(
                                Modifier.align(Alignment.TopStart).offset(x = xDp - 11.dp, y = (-2).dp)
                                    .size(22.dp).clip(CircleShape)
                                    .background(Color(0xFF2E333D))
                                    .border(1.5.dp, VsColors.Yellow, CircleShape)
                                    .iosClickable { onJoinAt(plan.endUs) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("−", color = VsColors.Yellow, fontSize = 16.sp, maxLines = 1)
                            }
                        }
                        // Drag handles on the selected part's edges: shrink/grow the part.
                        plans.firstOrNull { it.index == selectedPart }?.let { plan ->
                            listOf(true to plan.startUs, false to plan.endUs).forEach { (isStart, edgeUs) ->
                                if (edgeUs in startUs until endUs && edgeUs > 0 && edgeUs < duration) {
                                    val xDp = with(density) { ((edgeUs - startUs) / usPerPx).toDp() }
                                    Box(
                                        Modifier.align(Alignment.TopStart).offset(x = xDp - 10.dp, y = 6.dp)
                                            .width(20.dp).height(50.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(VsColors.Yellow)
                                            .pointerInput(plan.index, isStart, usPerPx) {
                                                detectDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    onEdge(plan.index, isStart, (dragAmount.x * usPerPx).toLong())
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("⋮", color = Color.Black, fontSize = 16.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                        // Ruler: as pinch zoom grows, each cell shows its second/minute.
                        if (zoom >= 1.5f) {
                            Text(
                                Formatters.clock(startUs), color = VsColors.Yellow, fontSize = 10.sp, maxLines = 1,
                                modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                        bounds.filter { (zoom >= 0.25f || it == 0L || it == duration) && (it in startUs until endUs || (it == duration && endUs == duration)) }.forEach { b ->
                            val xDp = with(density) { ((b - startUs) / usPerPx).toDp() }
                            // minute/second number small, centered in its little circle on top
                            Box(
                                Modifier.align(Alignment.TopStart)
                                    .offset(x = xDp - 17.dp, y = (-4).dp)
                                    .size(34.dp).clip(CircleShape)
                                    .background(Color(0xFF2E333D))
                                    .border(1.dp, VsColors.Yellow.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(Formatters.clock(b), color = VsColors.Text, fontSize = 8.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RangeStrip(
    video: VideoInfo, state: SplitUiState, controller: PreviewController, onRangeChange: (Long, Long) -> Unit,
    zoom: Float = 1f, jump: Int = 0,
    onTapSegment: (Int) -> Unit = {}, onTapPlus: (Int) -> Unit = {},
) {
    val sel = state.selectionFor(video)
    val duration = video.durationUs.coerceAtLeast(1)
    val removing = state.mode == com.videosplitter.app.data.ModeType.CUT_CENTER
    var start by remember(video.uri) { mutableLongStateOf(sel.rangeStartUs) }
    var end by remember(video.uri) { mutableLongStateOf(if (sel.rangeEndUs > 0) sel.rangeEndUs else duration) }
    // Deleting a side segment changes the saved range: follow it.
    LaunchedEffect(sel.rangeStartUs, sel.rangeEndUs) {
        start = sel.rangeStartUs
        end = if (sel.rangeEndUs > 0) sel.rangeEndUs else duration
    }
    val scrollState = rememberScrollState()
    LaunchedEffect(jump) {
        if (jump > 0) scrollState.animateScrollTo(scrollState.maxValue)
        else if (jump < 0) scrollState.animateScrollTo(0)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(78.dp)) {
      val effZoom = zoom.coerceAtLeast(1f)
      val contentWidth = maxWidth * effZoom
      Box(Modifier.fillMaxSize().horizontalScroll(scrollState)) {
       Box(Modifier.width(contentWidth).fillMaxHeight()) {
        val widthPx = with(LocalDensity.current) { contentWidth.toPx() }
        val usPerPx = duration / widthPx
        val frames = (8 * effZoom).toInt().coerceIn(8, 64)
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(8.dp))) {
            repeat(frames) { i ->
                VideoFrame(video.uri, duration * (2 * i + 1) / (2 * frames), Modifier.weight(1f).fillMaxHeight(), widthPx = 160)
            }
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(video.uri, start, end, removing, state.hideAllPlus) {
                    detectTapGestures { o ->
                        val t = (o.x * usPerPx).toLong()
                        // "+" in the middle of the removed part: insert photo/video there.
                        if (removing && !state.hideAllPlus && t in start..end) {
                            onTapPlus(1)
                        } else {
                            // Tap left gray / middle / right gray to select that segment.
                            onTapSegment(when { t < start -> 0; t > end -> 2; else -> 1 })
                            controller.seekTo(t.coerceIn(0, duration))
                        }
                    }
                }
                .pointerInput(video.uri) {
                    var dragging = 0 // 1 = start handle, 2 = end handle
                    detectDragGestures(
                        onDragStart = { o ->
                            val t = (o.x * usPerPx).toLong()
                            dragging = if (abs(t - start) < abs(t - end)) 1 else 2
                        },
                        onDragEnd = { onRangeChange(start, end); controller.seekTo(if (dragging == 1) start else end) },
                    ) { change, _ ->
                        change.consume()
                        val t = (change.position.x * usPerPx).toLong().coerceIn(0, duration)
                        if (dragging == 1) start = minOf(t, end - 1_000_000).coerceAtLeast(0)
                        else end = maxOf(t, start + 1_000_000).coerceAtMost(duration)
                    }
                },
        ) {
            val top = 8.dp.toPx(); val h = 46.dp.toPx()
            val xs = start / usPerPx; val xe = end / usPerPx
            val dim = Color.Black.copy(alpha = 0.6f)
            if (removing) {
                drawRect(dim.copy(alpha = 0.7f), topLeft = Offset(xs, top), size = androidx.compose.ui.geometry.Size(xe - xs, h))
            } else {
                drawRect(dim, topLeft = Offset(0f, top), size = androidx.compose.ui.geometry.Size(xs, h))
                drawRect(dim, topLeft = Offset(xe, top), size = androidx.compose.ui.geometry.Size(size.width - xe, h))
            }
            drawRect(VsColors.Yellow, topLeft = Offset(xs, top), size = androidx.compose.ui.geometry.Size(xe - xs, 3.dp.toPx()))
            drawRect(VsColors.Yellow, topLeft = Offset(xs, top + h - 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(xe - xs, 3.dp.toPx()))
            val hw = 14.dp.toPx()
            drawRoundRect(VsColors.Yellow, topLeft = Offset(xs - hw / 2, top - 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(hw, h + 8.dp.toPx()), cornerRadius = CornerRadius(hw / 2))
            drawRoundRect(VsColors.Yellow, topLeft = Offset(xe - hw / 2, top - 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(hw, h + 8.dp.toPx()), cornerRadius = CornerRadius(hw / 2))
            // Selected segment gets the yellow frame (left, middle or right).
            val segX1 = when (state.rangeSegment) { 0 -> 0f; 2 -> xe; else -> xs }
            val segX2 = when (state.rangeSegment) { 0 -> xs; 2 -> size.width; else -> xe }
            drawRect(VsColors.Yellow, topLeft = Offset(segX1, top - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(segX2 - segX1, 3.dp.toPx()))
            drawRect(VsColors.Yellow, topLeft = Offset(segX1, top + h), size = androidx.compose.ui.geometry.Size(segX2 - segX1, 3.dp.toPx()))
            // "+" in the middle of the removed part (sides joined in the preview/export).
            if (removing && !state.hideAllPlus) {
                val cx = (xs + xe) / 2f; val cy = top + h / 2f; val r = 13.dp.toPx()
                drawCircle(Color.White, radius = r, center = Offset(cx, cy))
                drawLine(Color.Black, Offset(cx - r * 0.55f, cy), Offset(cx + r * 0.55f, cy), strokeWidth = 3.dp.toPx())
                drawLine(Color.Black, Offset(cx, cy - r * 0.55f), Offset(cx, cy + r * 0.55f), strokeWidth = 3.dp.toPx())
            }
            val p = controller.positionUs / usPerPx
            drawRect(Color.White, topLeft = Offset(p - 1.dp.toPx(), top - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), h + 4.dp.toPx()))
        }
        Text(Formatters.clock(start), color = VsColors.Yellow, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).offset(x = with(LocalDensity.current) { (start / usPerPx).toDp() }.coerceAtMost(contentWidth - 40.dp)))
        Text(Formatters.clock(end), color = VsColors.Yellow, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).offset(x = with(LocalDensity.current) { (end / usPerPx).toDp() - 30.dp }.coerceAtLeast(0.dp)))
       }
      }
    }
}

/** Colour filter used to preview an effect on small thumbnails (Efeitos panel). */
fun effectColorFilter(effect: VideoEffect): ColorFilter? =
    if (effect == VideoEffect.NONE) null
    else ColorFilter.colorMatrix(ColorMatrix(ColorMatrices.toAndroidColorMatrix(ColorMatrices.forEffect(effect))))
