package com.videosplitter.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videosplitter.app.R
import com.videosplitter.app.ui.nav.IosTransitions
import com.videosplitter.app.ui.theme.VsColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Launch effect, part 2: after the system icon zooms away, the logo springs in with a yellow
 * glow and the app name, then zooms forward and fades while the home screen scales in behind it.
 */
@Composable
fun LaunchSplash(onFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val screenAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(260)) }
        launch { glow.animateTo(1f, tween(700)) }
        logoScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 260f))
        titleAlpha.animateTo(1f, tween(260))
        delay(260)
        // zoom through the logo into the app
        launch { logoScale.animateTo(2.4f, tween(520, easing = IosTransitions.IosEase)) }
        launch { titleAlpha.animateTo(0f, tween(200)) }
        screenAlpha.animateTo(0f, tween(480, delayMillis = 60, easing = IosTransitions.IosEase))
        onFinished()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screenAlpha.value }
            .drawBehind { drawRect(VsColors.BackgroundBottom) },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(260.dp)
                        .graphicsLayer { alpha = glow.value * logoAlpha.value }
                        .drawBehind {
                            drawCircle(Brush.radialGradient(listOf(VsColors.Yellow.copy(alpha = 0.28f), Color.Transparent)), radius = size.minDimension / 2, center = Offset(size.width / 2, size.height / 2))
                        },
                )
                Image(
                    painter = painterResource(R.drawable.app_logo),
                    contentDescription = "Video Splitter",
                    modifier = Modifier
                        .size(132.dp)
                        .graphicsLayer {
                            scaleX = logoScale.value; scaleY = logoScale.value; alpha = logoAlpha.value
                        },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Video Splitter",
                color = VsColors.Text,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer { alpha = titleAlpha.value; translationY = (1f - titleAlpha.value) * 18f },
            )
        }
    }
}
