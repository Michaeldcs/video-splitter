package com.videosplitter.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videosplitter.app.media.Thumbnails
import com.videosplitter.app.ui.theme.VsColors

/** Centered iOS navigation bar: optional back chevron, title (+ subtitle), gear. */
@Composable
fun TopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(if (subtitle != null) 64.dp else 56.dp)
            .padding(horizontal = 12.dp),
    ) {
        if (onBack != null) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = VsColors.Text,
                modifier = Modifier.align(Alignment.CenterStart).iosClickable(pressedScale = 0.85f, onClick = onBack).padding(8.dp).size(26.dp),
            )
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = VsColors.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = VsColors.TextTertiary, fontSize = 14.sp, maxLines = 1)
        }
        Box(Modifier.align(Alignment.CenterEnd)) {
            when {
                trailing != null -> trailing()
                onSettings != null -> Icon(
                    Icons.Outlined.Settings, contentDescription = "Settings", tint = VsColors.TextSecondary,
                    modifier = Modifier.iosClickable(pressedScale = 0.85f, onClick = onSettings).padding(8.dp).size(26.dp),
                )
            }
        }
    }
}

/** Yellow progress ring with the percentage inside (Export Queue card). */
@Composable
fun ProgressRing(fraction: Float, modifier: Modifier = Modifier, size: Dp = 74.dp, stroke: Dp = 6.dp) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w))
            drawArc(VsColors.Yellow, -90f, 360f * animated, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("${(animated * 100).toInt()}%", color = VsColors.Yellow, fontSize = 19.sp, fontWeight = FontWeight.Medium)
    }
}

/** Async video frame. [timeUs] < 0 loads the thumbnail of a finished file instead. */
@Composable
fun VideoFrame(uri: Uri?, timeUs: Long, modifier: Modifier = Modifier, widthPx: Int = 320) {
    val context = LocalContext.current
    var bmp by remember(uri, timeUs) { mutableStateOf<Bitmap?>(uri?.let { Thumbnails.cached(it, timeUs, widthPx) }) }
    LaunchedEffect(uri, timeUs) {
        if (uri != null && bmp == null) {
            bmp = if (timeUs < 0) Thumbnails.ofFile(context, uri, widthPx) else Thumbnails.frame(context, uri, timeUs, widthPx)
        }
    }
    Box(modifier.background(Color(0xFF2A2E35))) {
        bmp?.let {
            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun dpToPx(dp: Dp): Float = with(LocalDensity.current) { dp.toPx() }
