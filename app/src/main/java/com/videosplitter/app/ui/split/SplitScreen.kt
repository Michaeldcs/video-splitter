package com.videosplitter.app.ui.split

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videosplitter.app.data.ModeType
import com.videosplitter.app.engine.OverlayRenderer
import com.videosplitter.app.ui.components.GlassPill
import com.videosplitter.app.ui.components.GlassSegmented
import com.videosplitter.app.ui.components.RoundToolButton
import com.videosplitter.app.ui.components.TextAction
import com.videosplitter.app.ui.components.TopBar
import com.videosplitter.app.ui.components.VideoOnly
import com.videosplitter.app.ui.components.YellowButton
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.components.rememberExportPermissionGate
import com.videosplitter.app.ui.components.rememberMultiVideoPicker
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.core.EmojiLayer
import com.videosplitter.core.Formatters
import com.videosplitter.core.ImageLayer
import com.videosplitter.core.LayerGeometry
import com.videosplitter.core.Resolution
import com.videosplitter.core.ShapePaths
import com.videosplitter.core.TextFont
import com.videosplitter.core.TextLayer
import com.videosplitter.core.TextShape
import com.videosplitter.core.VideoEffect
import kotlin.math.roundToInt

@Composable
fun SplitScreen(
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onExported: () -> Unit,
    vm: SplitViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val controller = remember { PreviewController() }
    val picker = rememberMultiVideoPicker { vm.addVideos(it) }
    val gate = rememberExportPermissionGate()
    var showOptions by remember { mutableStateOf(false) }
    var showCustom by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (state.videos.isEmpty() && !state.loading) picker.launch(VideoOnly)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(
            title = "Video Splitter",
            onSettings = onSettings,
            trailing = null,
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VideoPreview(
                state, controller,
                onSelectLayer = vm::selectLayer,
                onTransformLayer = vm::transformLayer,
                onHandleLayer = vm::handleTransform,
                onBeginGesture = vm::beginLayerGesture,
                onUndo = vm::undo,
                onUndoAll = vm::undoAll,
            )
            AnimatedVisibility(
                visible = state.selectedLayer != null,
                enter = fadeIn(tween(200)) + expandVertically(tween(260)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(220)),
            ) { LayerEditorCard(state, vm) }
            VideoStrip(
                videos = state.videos,
                selected = state.selected,
                onSelect = vm::select,
                onRemove = vm::removeVideo,
                onAdd = { picker.launch(VideoOnly) },
            )
            state.current?.let { v ->
                Filmstrip(
                    video = v,
                    plans = state.currentPlans,
                    state = state,
                    controller = controller,
                    onLongPress = { t ->
                        if (state.mode != ModeType.CUSTOM_POINTS) vm.setMode(ModeType.CUSTOM_POINTS)
                        val tolerance = (v.durationUs / 60).coerceAtLeast(500_000)
                        val before = state.selectionFor(v).customPointsUs.size
                        vm.removeSplitPointNear(t, tolerance)
                        if (vm.state.value.selectionFor(v).customPointsUs.size == before) vm.addSplitPoint(t)
                    },
                    onRangeChange = vm::setRange,
                )
                Text(state.splitInfo, color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
            }

            // Legenda / Figurinha-Emoji / Efeitos / Ajustes (labels as in the mockup)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundToolButton("Legenda", state.tool == Tool.SUBTITLE, onClick = { vm.setTool(Tool.SUBTITLE) }) {
                    Text("Aa", color = VsColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                }
                RoundToolButton("Figurinha/Emoji", state.tool == Tool.EMOJI, onClick = { vm.setTool(Tool.EMOJI) }) {
                    Text(state.layers.filterIsInstance<EmojiLayer>().lastOrNull()?.emoji ?: "😊", fontSize = 28.sp)
                }
                RoundToolButton("Efeitos", state.tool == Tool.EFFECTS, onClick = { vm.setTool(Tool.EFFECTS) }) {
                    Icon(Icons.Filled.AutoFixHigh, null, tint = VsColors.Text, modifier = Modifier.size(28.dp))
                }
                RoundToolButton("Ajustes", state.tool == Tool.ADJUST, onClick = { vm.setTool(Tool.ADJUST) }) {
                    Icon(Icons.Filled.Tune, null, tint = VsColors.Text, modifier = Modifier.size(28.dp))
                }
            }

            // No panel until a tool is tapped; tapping the same tool again closes it.
            AnimatedContent(
                targetState = state.tool,
                transitionSpec = { (fadeIn(tween(220)) + expandVertically(tween(260))) togetherWith (fadeOut(tween(160)) + shrinkVertically(tween(220))) },
                label = "tool",
            ) { tool ->
                if (tool != null) {
                    Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(12.dp)) {
                        when (tool) {
                            Tool.SUBTITLE -> SubtitlePanel(state, vm)
                            Tool.EMOJI -> EmojiPanel(state, vm)
                            Tool.EFFECTS -> EffectsPanel(state, vm)
                            Tool.ADJUST -> AdjustPanel(state, vm)
                        }
                    }
                } else {
                    Spacer(Modifier.fillMaxWidth().height(0.dp))
                }
            }

            // 15s / 30s / 60s / Custom
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isDuration = state.mode == ModeType.DURATION
                listOf(15.0, 30.0, 60.0).forEach { s ->
                    GlassPill("${s.toInt()}s", isDuration && state.durationSeconds == s, Modifier.weight(1f)) { vm.setDurationPill(s) }
                }
                val custom = isDuration && state.durationSeconds !in listOf(15.0, 30.0, 60.0)
                GlassPill(if (custom) Formatters.clipLength((state.durationSeconds * 1_000_000).toLong()) else "Custom", custom, Modifier.weight(1.3f)) { showCustom = true }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Batch Queue (${state.videos.size})", color = VsColors.TextTertiary, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
                Row(
                    Modifier.iosClickable { showOptions = true }.glass(RoundedCornerShape(50)).padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${state.modeLabel} • ${state.resolution.label}", color = VsColors.Text, fontSize = 13.sp)
                    Icon(Icons.Filled.ExpandMore, null, tint = VsColors.Yellow, modifier = Modifier.size(20.dp))
                }
            }
            Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(state.batchSummary, color = VsColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
            if (state.needsReencode) {
                Text(
                    "Re-encoding: frame-exact cuts with your text, effects or size. Original resolution with nothing added is a fast lossless copy.",
                    color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            state.error?.let {
                Text(it, color = VsColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp).iosClickable(haptic = false) { vm.clearError() })
            }
            YellowButton(
                text = if (state.videos.size > 1) "SPLIT & EXPORT ALL" else "SPLIT & EXPORT",
                enabled = state.videos.isNotEmpty() && !state.exporting && state.totalClips > 0,
            ) { gate { vm.export(onExported) } }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextAction("Cancel", onClick = onBack) }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showOptions) SplitOptionsSheet(state, vm, controller) { showOptions = false }
    if (showCustom) CustomDurationDialog(state.durationSeconds, onDismiss = { showCustom = false }) { vm.setDurationPill(it); showCustom = false }
}

// ------------------------------------------------------------------ tool panels

private val textColors = listOf(0xFFFFFFFF, 0xFFFFD60A, 0xFF000000, 0xFFFF453A, 0xFFFF9F0A, 0xFF30D158, 0xFF64D2FF, 0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F).map { it.toInt() }
private val shapeColors = listOf(0x99000000, 0xE6000000, 0xFFFFFFFF, 0xFFFFD60A, 0xFFFF453A, 0xFFFF375F, 0xFF30D158, 0xFF0A84FF, 0xFFBF5AF2, 0x66FFFFFF).map { it.toInt() }

/** Compose font for a chip label, from the same Android typeface the export uses. */
private fun composeFont(f: TextFont): FontFamily = FontFamily(ComposeTypeface(OverlayRenderer.typefaceFor(f)))

@Composable
private fun PanelTitle(text: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = VsColors.TextSecondary, fontSize = 15.sp, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** Swatch row; [selected] gets a yellow ring. */
@Composable
private fun Swatches(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { c ->
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .background(Color(c))
                    .border(if (c == selected) 2.5.dp else 1.dp, if (c == selected) VsColors.Yellow else Color.White.copy(alpha = 0.3f), CircleShape)
                    .iosClickable { onPick(c) },
            )
        }
    }
}

/**
 * Editor for the selected layer (text, emoji/sticker, photo or logo), right under the video:
 * Size, Opacity and Rotation sliders, plus duplicate, bring to front and delete.
 */
@Composable
private fun LayerEditorCard(state: SplitUiState, vm: SplitViewModel) {
    val l = state.selectedLayer ?: return
    val kind = when (l) {
        is TextLayer -> "Text"
        is EmojiLayer -> "Sticker"
        is ImageLayer -> if (l.isLogo) "Logo" else "Photo"
    }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Edit $kind", color = VsColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ContentCopy, "Duplicate", tint = VsColors.Text, modifier = Modifier.size(24.dp).iosClickable { vm.duplicateSelectedLayer() })
            Icon(Icons.Filled.FlipToFront, "Bring to front", tint = VsColors.Text, modifier = Modifier.padding(start = 16.dp).size(24.dp).iosClickable { vm.bringToFront() })
            Icon(Icons.Filled.Delete, "Delete layer", tint = VsColors.Danger, modifier = Modifier.padding(start = 16.dp).size(24.dp).iosClickable { vm.deleteSelectedLayer() })
        }
        EditorSlider("Size", "${(l.scale * 100).roundToInt()}%", l.scale, LayerGeometry.MIN_SCALE..LayerGeometry.MAX_SCALE, vm::setLayerScale, vm::endLayerEdit)
        EditorSlider("Opacity", "${(l.opacity * 100).roundToInt()}%", l.opacity, LayerGeometry.MIN_OPACITY..1f, vm::setLayerOpacity, vm::endLayerEdit)
        EditorSlider("Rotate", "${l.rotation.roundToInt()}°", l.rotation, -180f..180f, vm::setLayerRotation, vm::endLayerEdit)
        Text(
            "Drag to move · pinch to resize · twist with two fingers or drag the yellow corner handle to rotate. It stays in this spot in every clip.",
            color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun EditorSlider(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = VsColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.width(64.dp))
        Slider(
            value = v.coerceIn(range.start, range.endInclusive), onValueChange = onChange, onValueChangeFinished = onDone,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = VsColors.Yellow, inactiveTrackColor = Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.weight(1f),
        )
        Text(value, color = VsColors.Text, fontSize = 13.sp, modifier = Modifier.width(48.dp).padding(start = 6.dp))
    }
}

/** Chips to pick any layer (handy when one sits under the play controls). */
@Composable
private fun LayerChips(state: SplitUiState, vm: SplitViewModel) {
    if (state.layers.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        state.layers.forEach { l ->
            val label = when (l) {
                is TextLayer -> l.text.ifBlank { "Text" }.take(12)
                is EmojiLayer -> l.emoji
                is ImageLayer -> if (l.isLogo) "Logo" else "Photo"
            }
            GlassPill(label, l.id == state.selectedLayerId) { vm.selectLayer(if (l.id == state.selectedLayerId) null else l.id) }
        }
    }
}

@Composable
private fun SubtitlePanel(state: SplitUiState, vm: SplitViewModel) {
    val sel = state.selectedText
    val style = sel ?: state.textStyle
    Column {
        PanelTitle("Text & Subtitles") {
            Text("+ Add text", color = VsColors.Yellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.iosClickable { vm.addTextLayer() })
        }
        LayerChips(state, vm)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = sel?.text ?: "",
                onValueChange = vm::setText,
                singleLine = false,
                maxLines = 3,
                cursorBrush = SolidColor(VsColors.Yellow),
                textStyle = TextStyle(color = VsColors.Text, fontSize = 17.sp, fontFamily = composeFont(style.font)),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if ((sel?.text ?: "").isEmpty()) Text("Let's start the journey! 🌅✨", color = VsColors.TextTertiary, fontSize = 17.sp)
                    inner()
                },
            )
        }
        Text("Font", color = VsColors.TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextFont.entries.forEach { f ->
                val on = style.font == f
                Text(
                    f.label, fontFamily = composeFont(f), fontSize = 15.sp,
                    color = if (on) VsColors.OnYellow else VsColors.Text,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) VsColors.Yellow else Color.White.copy(alpha = 0.07f))
                        .iosClickable { vm.setFont(f) }.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
        Text("Shape", color = VsColors.TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextShape.entries.forEach { sh ->
                val on = style.shape == sh
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.iosClickable { vm.setShape(sh) }) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (on) VsColors.Yellow.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                            .border(if (on) 2.dp else 0.dp, if (on) VsColors.Yellow else Color.Transparent, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { ShapeIcon(sh, if (on) VsColors.Yellow else Color.White.copy(alpha = 0.85f)) }
                    Text(sh.label, color = VsColors.TextTertiary, fontSize = 11.sp)
                }
            }
        }
        Text("Text colour", color = VsColors.TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp))
        Swatches(textColors, style.color, vm::setTextColor)
        if (style.shape != TextShape.NONE) {
            Text("Shape colour", color = VsColors.TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp))
            Swatches(shapeColors, style.shapeColor, vm::setShapeColor)
        }
    }
}

/** Small preview of a shape outline, drawn from the same polygons as the export. */
@Composable
private fun ShapeIcon(shape: TextShape, color: Color) {
    Canvas(Modifier.size(30.dp, 24.dp)) {
        if (shape == TextShape.NONE) {
            drawLine(Color.White.copy(alpha = 0.6f), Offset(4f, size.height - 4f), Offset(size.width - 4f, 4f), strokeWidth = 3f)
            return@Canvas
        }
        val square = shape == TextShape.CIRCLE || shape == TextShape.HEART || shape == TextShape.STAR || shape == TextShape.BURST
        val w = if (square) size.height else size.width
        val h = size.height
        val dx = (size.width - w) / 2
        val pts = ShapePaths.outline(shape, w, h)
        val path = Path().apply {
            pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x + dx, y) else lineTo(x + dx, y) }
            close()
        }
        drawPath(path, color)
    }
}

private val emojis = listOf(
    "😊", "😂", "😍", "🥰", "😎", "🤩", "😭", "😡", "🥳", "🤔", "😱", "🙏",
    "🔥", "✨", "💯", "❤️", "💔", "⭐", "🌅", "🌈", "🎉", "🎂", "🎬", "🎵",
    "👍", "👏", "🙌", "💪", "👀", "📍", "🚗", "✈️", "⚽", "🏆", "🍕", "☕",
)

@Composable
private fun EmojiPanel(state: SplitUiState, vm: SplitViewModel) {
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.addImage(it, isLogo = false) } }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.addImage(it, isLogo = true) } }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelTitle("Stickers, photos & logo")
        LayerChips(state, vm)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassPill(if (state.importingImage) "Importing…" else "🖼  Photo", false, Modifier.weight(1f)) { photoPicker.launch(imageOnly) }
            GlassPill("PNG logo", false, Modifier.weight(1f), subtitle = "transparent") { logoPicker.launch(imageOnly) }
        }
        // Tap to add; each tap adds another sticker you can drag anywhere.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            emojis.chunked(12).forEach { row ->
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { e ->
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f)).iosClickable { vm.addEmoji(e) },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 23.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectsPanel(state: SplitUiState, vm: SplitViewModel) {
    val v = state.current
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        VideoEffect.entries.forEach { e ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.iosClickable { vm.setEffect(e) }) {
                Box(
                    Modifier.width(72.dp).height(48.dp).clip(RoundedCornerShape(10.dp))
                        .border(if (state.effect == e) 2.dp else 1.dp, if (state.effect == e) VsColors.Yellow else Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                ) {
                    EffectThumb(v?.uri, v?.durationUs ?: 0L, e)
                }
                Text(e.label, color = if (state.effect == e) VsColors.Yellow else VsColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun EffectThumb(uri: android.net.Uri?, durationUs: Long, effect: VideoEffect) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bmp by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(uri) { if (uri != null) bmp = com.videosplitter.app.media.Thumbnails.frame(context, uri, durationUs / 3, 200) }
    Box(Modifier.fillMaxSize().background(Color(0xFF2A2E35))) {
        bmp?.let {
            androidx.compose.foundation.Image(
                it.asImageBitmap(), null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                colorFilter = effectColorFilter(effect),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AdjustPanel(state: SplitUiState, vm: SplitViewModel) {
    Column {
        AdjustSlider("Brightness", state.brightness, -0.6f..0.6f) { vm.setAdjustments(b = it) }
        AdjustSlider("Contrast", state.contrast, -0.6f..0.6f) { vm.setAdjustments(c = it) }
        AdjustSlider("Saturation", state.saturation / 100f, -1f..1f) { vm.setAdjustments(s = it * 100f) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TextAction("Reset", color = VsColors.Yellow) { vm.resetAdjustments() }
        }
    }
}

@Composable
private fun AdjustSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = VsColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.width(88.dp))
        Slider(
            value = value, onValueChange = { onChange(if (kotlin.math.abs(it) < 0.02f) 0f else it) }, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = VsColors.Yellow, activeTrackColor = VsColors.Yellow, inactiveTrackColor = Color.White.copy(alpha = 0.15f)),
            modifier = Modifier.weight(1f),
        )
        Text("${(value / range.endInclusive * 100).toInt()}", color = VsColors.Text, fontSize = 13.sp, modifier = Modifier.width(36.dp).padding(start = 6.dp))
    }
}

// ------------------------------------------------------------------ options sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitOptionsSheet(state: SplitUiState, vm: SplitViewModel, controller: PreviewController, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color(0xFF24272E), scrimColor = Color.Black.copy(alpha = 0.5f)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Split options", color = VsColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)

            Text("Split mode", color = VsColors.TextSecondary, fontSize = 14.sp)
            val modes = listOf(
                ModeType.DURATION to "Duration", ModeType.WHATSAPP to "WhatsApp", ModeType.QUANTITY to "Quantity",
                ModeType.FILE_SIZE to "File size", ModeType.CUSTOM_POINTS to "Custom Split", ModeType.TRIM to "Trim", ModeType.CUT_CENTER to "Custom Cut",
            )
            FlowPills(modes.map { it.second }, modes.indexOfFirst { it.first == state.mode }) { vm.setMode(modes[it].first) }

            when (state.mode) {
                ModeType.DURATION -> Text("Each clip lasts ${Formatters.clipLength((state.durationSeconds * 1_000_000).toLong())}. Use the 15s / 30s / 60s / Custom pills.", color = VsColors.TextTertiary, fontSize = 13.sp)
                ModeType.WHATSAPP -> GlassSegmented(listOf(60, 90), state.whatsAppSeconds, { "${it}s" }) { vm.setWhatsApp(it) }
                ModeType.QUANTITY -> Stepper("Number of clips", state.quantity, onMinus = { vm.setQuantity(state.quantity - 1) }, onPlus = { vm.setQuantity(state.quantity + 1) })
                ModeType.FILE_SIZE -> Stepper("Max size per clip (MB)", state.fileSizeMb,
                    onMinus = { vm.setFileSize(if (state.fileSizeMb > 10) state.fileSizeMb - 5 else state.fileSizeMb - 1) },
                    onPlus = { vm.setFileSize(if (state.fileSizeMb >= 10) state.fileSizeMb + 5 else state.fileSizeMb + 1) })
                ModeType.CUSTOM_POINTS -> {
                    val points = state.current?.let { state.selectionFor(it).customPointsUs } ?: emptyList()
                    Text(
                        if (points.isEmpty()) "Long-press the filmstrip, or add a point at the playhead." else points.joinToString("  ") { Formatters.clock(it) },
                        color = VsColors.TextTertiary, fontSize = 13.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassPill("Add Split Point", false) { vm.addSplitPoint(controller.positionUs) }
                        GlassPill("Clear", false) { vm.clearSplitPoints() }
                    }
                }
                ModeType.TRIM -> Text("Drag the yellow handles on the filmstrip: only the selected part is saved.", color = VsColors.TextTertiary, fontSize = 13.sp)
                ModeType.CUT_CENTER -> {
                    Text("Drag the handles: the selected part is removed.", color = VsColors.TextTertiary, fontSize = 13.sp)
                    GlassSegmented(listOf(true, false), state.twoClips, { if (it) "Two clips" else "Join into one" }) { vm.setTwoClips(it) }
                }
            }

            Text("Resolution", color = VsColors.TextSecondary, fontSize = 14.sp)
            FlowPills(Resolution.entries.map { it.label }, Resolution.entries.indexOf(state.resolution)) { vm.setResolution(Resolution.entries[it]) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Clip number", color = VsColors.Text, fontSize = 16.sp)
                    Text("Small number in a circle at the top of each clip (1, 2, 3…)", color = VsColors.TextTertiary, fontSize = 12.sp)
                }
                Switch(
                    checked = state.clipSequence, onCheckedChange = vm::setClipSequence,
                    colors = SwitchDefaults.colors(checkedTrackColor = VsColors.Success, checkedThumbColor = Color.White),
                )
            }
            Text(state.splitInfo, color = VsColors.Yellow, fontSize = 14.sp)
        }
    }
}

@Composable
private fun FlowPills(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // simple wrapping rows of up to 4 pills
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.indices.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i -> GlassPill(labels[i], i == selected) { onSelect(i) } }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = VsColors.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        GlassPill("−", false, onClick = onMinus)
        Text("$value", color = VsColors.Yellow, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp))
        GlassPill("+", false, onClick = onPlus)
    }
}

@Composable
private fun CustomDurationDialog(current: Double, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    var text by remember { mutableStateOf(if (current in listOf(15.0, 30.0, 60.0)) "" else current.toInt().toString()) }
    val seconds = parseDuration(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF2A2D34),
        title = { Text("Custom clip length", color = VsColors.Text) },
        text = {
            Column {
                Text("Seconds (e.g. 45) or minutes:seconds (e.g. 2:30)", color = VsColors.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(8) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = seconds != null && seconds >= 1.0, onClick = { seconds?.let(onConfirm) }) { Text("Done", color = VsColors.Yellow) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = VsColors.TextSecondary) } },
    )
}

internal fun parseDuration(text: String): Double? = Formatters.parseDuration(text)
