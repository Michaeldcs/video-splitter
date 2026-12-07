package com.videosplitter.app.ui.split

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.videosplitter.app.engine.OverlayRenderer
import com.videosplitter.app.ui.components.GlassPill
import com.videosplitter.app.ui.components.TextAction
import com.videosplitter.app.ui.components.YellowButton
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.core.CropHandle
import com.videosplitter.core.CropMath
import com.videosplitter.core.CropRatio
import com.videosplitter.core.CropRect
import com.videosplitter.core.ImageLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Full-screen crop for a photo or logo layer: drag inside the box to move it, drag a corner to
 * resize, pick a ratio (Free, 1:1, 4:3, 3:4, 16:9, 9:16). The crop is stored on the layer (the
 * imported image is kept whole), so it can be changed again later from the Edit card.
 */
@Composable
fun CropDialog(layer: ImageLayer, onDismiss: () -> Unit, onApply: (CropRect) -> Unit) {
    val bitmap by produceState<Bitmap?>(null, layer.path) {
        value = withContext(Dispatchers.IO) { OverlayRenderer.decodeScaled(layer.path, 1600, 1600) }
    }
    var crop by remember(layer.id) { mutableStateOf(layer.crop) }
    var ratio by remember(layer.id) { mutableStateOf(CropRatio.FREE) }
    val aspect = layer.aspect.takeIf { it > 0f } ?: 1f

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF101114)).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextAction("Cancel", onClick = onDismiss)
                Text(
                    if (layer.isLogo) "Crop logo" else "Crop photo", color = VsColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                TextAction("Reset", color = VsColors.Yellow) { crop = CropRect.FULL; ratio = CropRatio.FREE }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                val bmp = bitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = VsColors.Yellow)
                } else {
                    CropArea(bmp, aspect, crop, ratio.ratio, maxWidth.value, maxHeight.value) { crop = it }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CropRatio.entries.forEach { r ->
                    GlassPill(r.label, ratio == r) { ratio = r; crop = CropMath.centered(r.ratio, aspect) }
                }
            }
            Box(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                YellowButton("DONE") { onApply(crop) }
            }
        }
    }
}

@Composable
private fun CropArea(bmp: Bitmap, aspect: Float, crop: CropRect, ratio: Float?, maxWdp: Float, maxHdp: Float, onChange: (CropRect) -> Unit) {
    val image = remember(bmp) { bmp.asImageBitmap() }
    val current by rememberUpdatedState(crop)
    val change by rememberUpdatedState(onChange)
    val ratioNow by rememberUpdatedState(ratio)
    Canvas(
        Modifier.fillMaxSize().pointerInput(aspect) {
            awaitEachGesture {
                val down = awaitFirstDown()
                // image rect inside the canvas (fit)
                val (iw, ih) = fit(size.width.toFloat(), size.height.toFloat(), aspect)
                val ox = (size.width - iw) / 2f; val oy = (size.height - ih) / 2f
                val c = current
                val corners = mapOf(
                    CropHandle.TOP_LEFT to Offset(ox + c.left * iw, oy + c.top * ih),
                    CropHandle.TOP_RIGHT to Offset(ox + c.right * iw, oy + c.top * ih),
                    CropHandle.BOTTOM_LEFT to Offset(ox + c.left * iw, oy + c.bottom * ih),
                    CropHandle.BOTTOM_RIGHT to Offset(ox + c.right * iw, oy + c.bottom * ih),
                )
                val grab = 30.dp.toPx()
                val handle = corners.minByOrNull { (it.value - down.position).getDistance() }
                    ?.takeIf { (it.value - down.position).getDistance() <= grab }?.key
                    ?: run {
                        val inside = down.position.x in (ox + c.left * iw)..(ox + c.right * iw) && down.position.y in (oy + c.top * ih)..(oy + c.bottom * ih)
                        if (inside) CropHandle.MOVE else null
                    }
                    ?: return@awaitEachGesture
                down.consume()
                var last = down.position
                while (true) {
                    val event = awaitPointerEvent()
                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    val d = ch.position - last
                    last = ch.position
                    change(CropMath.drag(current, handle, d.x / iw, d.y / ih, ratioNow, aspect))
                    ch.consume()
                }
            }
        },
    ) {
        val (iw, ih) = fit(size.width, size.height, aspect)
        val ox = (size.width - iw) / 2f; val oy = (size.height - ih) / 2f
        // checkerboard-ish dark backdrop so transparent logos are visible
        drawRect(Color(0xFF2A2D33), Offset(ox, oy), Size(iw, ih))
        drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset(ox.roundToInt(), oy.roundToInt()), IntSize(iw.roundToInt(), ih.roundToInt()))
        val l = ox + crop.left * iw; val t = oy + crop.top * ih; val r = ox + crop.right * iw; val b = oy + crop.bottom * ih
        val shade = Color.Black.copy(alpha = 0.6f)
        drawRect(shade, Offset(ox, oy), Size(iw, t - oy))
        drawRect(shade, Offset(ox, b), Size(iw, oy + ih - b))
        drawRect(shade, Offset(ox, t), Size(l - ox, b - t))
        drawRect(shade, Offset(r, t), Size(ox + iw - r, b - t))
        // rule-of-thirds grid + frame
        val grid = Color.White.copy(alpha = 0.35f)
        for (i in 1..2) {
            drawLine(grid, Offset(l + (r - l) * i / 3f, t), Offset(l + (r - l) * i / 3f, b), strokeWidth = 1.dp.toPx())
            drawLine(grid, Offset(l, t + (b - t) * i / 3f), Offset(r, t + (b - t) * i / 3f), strokeWidth = 1.dp.toPx())
        }
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 2.dp.toPx()))
        val k = 18.dp.toPx(); val w = 4.dp.toPx()
        for ((cx, cy, sx, sy) in listOf(Quad(l, t, 1f, 1f), Quad(r, t, -1f, 1f), Quad(l, b, 1f, -1f), Quad(r, b, -1f, -1f))) {
            drawLine(VsColors.Yellow, Offset(cx, cy), Offset(cx + k * sx, cy), strokeWidth = w)
            drawLine(VsColors.Yellow, Offset(cx, cy), Offset(cx, cy + k * sy), strokeWidth = w)
        }
    }
}

private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

private fun fit(w: Float, h: Float, aspect: Float): Pair<Float, Float> =
    if (w / h > aspect) (h * aspect) to h else w to (w / aspect)
