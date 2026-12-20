package com.videosplitter.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.videosplitter.app.ui.theme.VsColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Haze state of the current screen background, so glass surfaces can blur what is behind them. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

private val GlassStyle = HazeStyle(
    backgroundColor = VsColors.Background,
    tints = listOf(HazeTint(Color.White.copy(alpha = 0.07f))),
    blurRadius = 28.dp,
    noiseFactor = 0.08f,
)

/**
 * Screen background from the mockups: graphite gradient with soft teal and amber glows.
 * The glows are the "content" that glass cards blur (real backdrop blur via Haze on Android 12+,
 * translucent fill fallback below).
 */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val haze = remember { HazeState() }
    Box(modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .hazeSource(haze),
        ) {
            drawRect(Brush.verticalGradient(listOf(VsColors.BackgroundTop, VsColors.Background, VsColors.BackgroundBottom)))
            drawCircle(
                Brush.radialGradient(listOf(VsColors.GlowTeal.copy(alpha = 0.55f), Color.Transparent), center = Offset(size.width * 0.18f, size.height * 0.42f), radius = size.width * 0.75f),
                radius = size.width * 0.75f, center = Offset(size.width * 0.18f, size.height * 0.42f),
            )
            drawCircle(
                Brush.radialGradient(listOf(VsColors.GlowAmber.copy(alpha = 0.40f), Color.Transparent), center = Offset(size.width * 0.86f, size.height * 0.50f), radius = size.width * 0.6f),
                radius = size.width * 0.6f, center = Offset(size.width * 0.86f, size.height * 0.50f),
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF4A5E78).copy(alpha = 0.35f), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 0.1f), radius = size.width * 0.7f),
                radius = size.width * 0.7f, center = Offset(size.width * 0.5f, size.height * 0.1f),
            )
        }
        CompositionLocalProvider(LocalHaze provides haze) { content() }
    }
}

/** Frosted-glass surface: backdrop blur + white tint + hairline highlight border. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), strong: Boolean = false): Modifier = composed {
    val haze = LocalHaze.current
    val base = this.clip(shape)
    val blurred = if (haze != null) base.hazeEffect(state = haze, style = GlassStyle) else base
    blurred
        .background(if (strong) VsColors.GlassStrong else VsColors.Glass, shape)
        .background(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.Transparent)),
            shape,
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(VsColors.GlassHighlight, Color.White.copy(alpha = 0.06f))),
            shape = shape,
        )
}

/** iOS-like press feedback: shrink a little with a soft spring, light haptic on tap. */
fun Modifier.iosClickable(enabled: Boolean = true, pressedScale: Float = 0.96f, haptic: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    val haptics = LocalHapticFeedback.current
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button) {
            if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/**
 * "Glass draggable button": it can be dragged around with rubber-band resistance and springs
 * back to its place with a bouncy iOS spring when released.
 */
fun Modifier.springDraggable(maxDistance: Dp = 28.dp): Modifier = composed {
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val limitPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxDistance.toPx() }
    this
        .offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) }
        .pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    scope.launch { x.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
                    scope.launch { y.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
                },
                onDragCancel = {
                    scope.launch { x.animateTo(0f, spring()) }
                    scope.launch { y.animateTo(0f, spring()) }
                },
            ) { change, drag ->
                change.consume()
                // rubber band: the further it goes, the harder it gets
                fun rubber(current: Float, delta: Float): Float {
                    val t = (kotlin.math.abs(current) / limitPx).coerceIn(0f, 1f)
                    return current + delta * (1f - t * 0.85f)
                }
                scope.launch { x.snapTo(rubber(x.value, drag.x).coerceIn(-limitPx * 1.4f, limitPx * 1.4f)) }
                scope.launch { y.snapTo(rubber(y.value, drag.y).coerceIn(-limitPx * 1.4f, limitPx * 1.4f)) }
            }
        }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val m = if (onClick != null) modifier.iosClickable(onClick = onClick) else modifier
    Box(m.glass(shape).padding(contentPadding), content = content)
}

/** Big yellow call-to-action ("SPLIT & EXPORT ALL", "EXTRACT AUDIO") with a soft glow. */
@Composable
fun YellowButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (enabled) 1f else 0.45f, label = "alpha")
    Box(
        modifier
            .fillMaxWidth()
            .height(58.dp)
            .drawBehind {
                if (enabled) {
                    drawRoundRect(
                        Brush.radialGradient(listOf(VsColors.Yellow.copy(alpha = 0.35f), Color.Transparent), center = center, radius = size.width * 0.6f),
                        topLeft = Offset(-12f, -6f),
                        size = androidx.compose.ui.geometry.Size(size.width + 24f, size.height + 22f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height),
                    )
                }
            }
            .graphicsLayer { this.alpha = alpha }
            .iosClickable(enabled = enabled, onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xFFFFE04A), VsColors.Yellow, VsColors.YellowDeep))),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = VsColors.OnYellow, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
    }
}

/** Plain text button, like iOS "Cancel". */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, color: Color = VsColors.TextSecondary, onClick: () -> Unit) {
    Text(
        text,
        color = color,
        fontSize = 17.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.iosClickable(pressedScale = 0.92f, onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

/** Pill chip, yellow when selected (15s / 30s / 60s / Custom). */
@Composable
fun GlassPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val fg by animateColorAsState(if (selected) VsColors.OnYellow else VsColors.Text, label = "pillText")
    val scale by animateFloatAsState(if (selected) 1.04f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "pillScale")
    // 3D button: raised body, light from above, thick darker bottom edge, soft shadow.
    val body = if (selected) {
        Brush.verticalGradient(listOf(Color(0xFFFFE97A), VsColors.Yellow, Color(0xFFE0A800)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF4A505C), Color(0xFF2E333D), Color(0xFF1B1F27)))
    }
    Column(
        modifier
            .scale(scale)
            .shadow(if (selected) 10.dp else 7.dp, RoundedCornerShape(50), clip = false)
            .iosClickable(onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(body)
            .border(1.dp, if (selected) Color(0xFFFFF3B0) else Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
            .drawBehind {
                // glossy highlight on the top half + dark bottom edge = depth
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)),
                    topLeft = Offset(6f, 3f),
                    size = androidx.compose.ui.geometry.Size(size.width - 12f, size.height * 0.48f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                )
                drawRoundRect(
                    Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(4f, size.height - 7f),
                    size = androidx.compose.ui.geometry.Size(size.width - 8f, 5f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f),
                )
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = fg, fontSize = 17.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        if (subtitle != null) Text(subtitle, color = fg.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
    }
}

/** iOS segmented control on glass (MP3 / M4A / WAV, 128 / 256 / 320 kbps …). */
@Composable
fun <T> GlassSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    sublabel: (T) -> String? = { null },
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(50))
            .padding(4.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { o ->
            GlassPill(
                text = label(o),
                subtitle = sublabel(o),
                selected = o == selected,
                modifier = Modifier.weight(1f),
                onClick = { if (enabled) onSelect(o) },
            )
        }
    }
}

/** Round glass icon button with caption (Legenda / Figurinha-Emoji / Efeitos / Ajustes). */
@Composable
fun RoundToolButton(
    caption: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 62.dp,
    onClick: () -> Unit,
    icon: @Composable BoxScope.() -> Unit,
) {
    val ring by animateColorAsState(if (selected) VsColors.Yellow else Color.White.copy(alpha = 0.18f), label = "ring")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .springDraggable()
                .size(size)
                .shadow(9.dp, CircleShape, clip = false)
                .iosClickable(pressedScale = 0.9f, onClick = onClick)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        if (selected) listOf(Color(0xFFFFE97A), VsColors.Yellow, Color(0xFFD99E00))
                        else listOf(Color(0xFF565E6C), Color(0xFF30363F), Color(0xFF171B22)),
                        center = Offset(0.35f, 0.28f),
                    ),
                )
                .border(1.5.dp, ring, CircleShape)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)),
                        radius = this.size.minDimension * 0.42f,
                        center = Offset(this.size.width * 0.34f, this.size.height * 0.26f),
                    )
                },
            contentAlignment = Alignment.Center,
            content = icon,
        )
        Text(caption, color = if (selected) VsColors.Yellow else VsColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
    }
}

/** Small yellow circle with a chevron, as on the Home rows. */
@Composable
fun YellowChevron(size: Dp = 34.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(VsColors.Yellow), contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = VsColors.OnYellow, modifier = Modifier.size(size * 0.7f))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = VsColors.TextSecondary, fontSize = 15.sp, modifier = modifier.padding(start = 6.dp, bottom = 6.dp))
}

@Composable
fun GlassRow(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val m = if (onClick != null) modifier.iosClickable(onClick = onClick) else modifier
    Row(
        m.fillMaxWidth().glass(RoundedCornerShape(50)).padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
