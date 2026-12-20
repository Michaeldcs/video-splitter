package com.videosplitter.app.ui.split

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.material.icons.filled.Crop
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
import com.videosplitter.app.ui.components.VideoFileTypes
import com.videosplitter.app.ui.components.VideoFrame
import com.videosplitter.app.ui.components.VideoOnly
import com.videosplitter.app.ui.components.YellowButton
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.components.rememberExportPermissionGate
import com.videosplitter.app.ui.components.rememberMultiVideoFilePicker
import com.videosplitter.app.ui.components.rememberMultiVideoPicker
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.core.ClipNumbering
import com.videosplitter.core.EmojiLayer
import com.videosplitter.core.Formatters
import com.videosplitter.core.ImageLayer
import com.videosplitter.core.LayerGeometry
import com.videosplitter.core.Resolution
import com.videosplitter.core.ShapePaths
import com.videosplitter.core.TextFont
import com.videosplitter.core.NumberLayer
import com.videosplitter.core.TextFx
import com.videosplitter.core.TextLayer
import com.videosplitter.core.TextTheme
import com.videosplitter.core.TextShape
import com.videosplitter.core.VideoEffect
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
    val filePicker = rememberMultiVideoFilePicker { vm.addVideos(it) }
    val gate = rememberExportPermissionGate()
    var showOptions by remember { mutableStateOf(false) }
    var showCustom by remember { mutableStateOf(false) }
    // "+" between parts: which boundary is being edited, and its import pickers.
    var plusAfterPart by remember { mutableStateOf<Int?>(null) }
    var textInsertAfter by remember { mutableStateOf<Int?>(null) }
    var showTools by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    // Back / sair: pergunta antes, pra não perder a edição sem querer.
    androidx.activity.compose.BackHandler { if (state.videos.isNotEmpty()) showLeaveDialog = true else onBack() }
    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Sair da edição?") },
            text = { Text("Salvar como rascunho guarda os cortes pra continuar depois, em Rascunhos na tela inicial.") },
            confirmButton = {
                TextButton(onClick = { vm.saveDraft(); showLeaveDialog = false; onBack() }) {
                    Text("💾 Salvar como rascunho")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showLeaveDialog = false }) { Text("Continuar editando") }
                    TextButton(onClick = { showLeaveDialog = false; onBack() }) { Text("Voltar sem salvar") }
                }
            },
        )
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun persist(uri: android.net.Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    val insertVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val after = plusAfterPart
        if (uri != null && after != null) { persist(uri); vm.addInsertion(after, uri, isVideo = true) }
        plusAfterPart = null
    }
    val insertPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val after = plusAfterPart
        if (uri != null && after != null) { persist(uri); vm.addInsertion(after, uri, isVideo = false) }
        plusAfterPart = null
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(
            title = "Video Splitter",
            onSettings = onSettings,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("↩", color = if (state.undoSteps > 0) VsColors.Text else VsColors.TextTertiary, fontSize = 22.sp,
                        modifier = Modifier.iosClickable { vm.undo() }.padding(horizontal = 6.dp))
                    Text("↪", color = VsColors.Text, fontSize = 22.sp,
                        modifier = Modifier.iosClickable { vm.redo() }.padding(horizontal = 6.dp))
                }
            },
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPill("🖼 Galeria", false, Modifier.weight(1f)) { picker.launch(VideoOnly) }
                GlassPill("📁 Arquivos", true, Modifier.weight(1.1f)) { filePicker.launch(VideoFileTypes) }
            }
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
                    deletedParts = state.deletedFor(v),
                    selectedPart = state.selectedPart,
                    onTapPart = vm::selectPart,
                    insertions = state.insertionsFor(v),
                    dismissedPlus = state.dismissedPlusFor(v),
                    onTapPlus = { plusAfterPart = it },
                    onMoveEdge = vm::moveSegmentEdge,
                    onTapSegment = vm::selectRangeSegment,
                    onDivide = { vm.cutHere(controller.positionUs) },
                    onJoinAt = vm::joinAt,
                )
                Text(
                    if (!state.cutSelected) "Vídeo limpo, sem corte. Toca em 30s, 60s, 90s ou Aparar pra aparecerem as partes."
                    else state.splitInfo + if (state.deletedFor(v).isNotEmpty()) " • ${state.deletedFor(v).size} parte(s) apagada(s)" else "",
                    color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp),
                )
                // Parts side by side with + between them, like the reference.
                if (state.cutSelected && !state.usesRangeHandles && state.currentPlans.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        state.currentPlans.filter { it.index !in state.deletedFor(v) }.forEach { plan ->
                            val deleted = plan.index in state.deletedFor(v)
                            Column(
                                Modifier.width(104.dp)
                                    .border(
                                        if (state.selectedPart == plan.index) 2.5.dp else 1.dp,
                                        if (state.selectedPart == plan.index) VsColors.Yellow else Color.White.copy(alpha = 0.18f),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clip(RoundedCornerShape(12.dp))
                                    .iosClickable { vm.selectPart(plan.index); controller.seekTo(plan.startUs) },
                            ) {
                                Box {
                                    VideoFrame(v.uri, plan.startUs + plan.durationUs / 2, Modifier.fillMaxWidth().height(58.dp), widthPx = 220)
                                    if (deleted) {
                                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
                                            Text("✕", color = Color(0xFFFF453A), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    "${Formatters.clock(plan.startUs)} - ${Formatters.clock(plan.endUs)}",
                                    color = VsColors.Text, fontSize = 11.sp, maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                            state.insertionsFor(v).filter { it.afterPart == plan.index }.forEach { ins ->
                                Column(
                                    Modifier.width(104.dp).border(1.dp, VsColors.Yellow.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))
                                        .padding(8.dp),
                                ) {
                                    Text(
                                        when { ins.isText -> "✏️ Texto"; ins.isVideo -> "🎬 Vídeo"; else -> "🖼 Foto" },
                                        color = VsColors.Text, fontSize = 13.sp, maxLines = 1,
                                    )
                                    if (ins.isText) Text(
                                        ins.text,
                                        color = VsColors.TextSecondary, fontSize = 11.sp, maxLines = 1,
                                    )
                                    Text(
                                        "🗑 Excluir", color = Color(0xFFFF453A), fontSize = 12.sp,
                                        modifier = Modifier.iosClickable { vm.removeInsertion(ins) }.padding(top = 4.dp),
                                    )
                                }
                            }
                            if (plan.index < state.currentPlans.size && !state.hideAllPlus && plan.index !in state.dismissedPlusFor(v)) {
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape).border(1.5.dp, VsColors.Yellow, CircleShape)
                                        .iosClickable { plusAfterPart = plan.index },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("+", color = VsColors.Yellow, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Text(
                        "Vídeo dividido em ${state.currentPlans.size} partes. Toque em + para inserir mídia entre as partes.",
                        color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp),
                    )
                }
                // Selected cut part: delete it (it will not be exported/posted) or restore it.
                val selPart = state.selectedPart
                if (state.cutSelected && selPart != null && !state.usesRangeHandles) {
                    val plan = state.currentPlans.firstOrNull { it.index == selPart }
                    val deleted = selPart in state.deletedFor(v)
                    Row(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Parte $selPart" + (plan?.let { " • ${Formatters.clipLength(it.durationUs)}" } ?: "") +
                                if (deleted) " (apagada)" else "",
                            color = VsColors.Text, fontSize = 14.sp, modifier = Modifier.weight(1f),
                        )
                        GlassPill(if (deleted) "↩ Restaurar" else "🗑 Excluir Parte Selecionada", !deleted) { vm.toggleDeleteSelectedPart() }
                    }
                    GlassPill("🗑 Excluir as Laterais (manter selecionada)", false, Modifier.fillMaxWidth()) { vm.keepSelectedOnly() }
                }
                // Aparar segments: tap left/middle/right, then delete the selected one.
                if (state.cutSelected && state.usesRangeHandles) {
                    Row(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            when (state.rangeSegment) {
                                0 -> "Pedaço da esquerda selecionado"
                                2 -> "Pedaço da direita selecionado"
                                else -> "Pedaço do meio selecionado"
                            },
                            color = VsColors.Text, fontSize = 14.sp, modifier = Modifier.weight(1f),
                        )
                        GlassPill("🗑 Apagar este pedaço", true) { vm.deleteRangeSegment() }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPill("✂️ Aparar", state.cutSelected && state.mode == ModeType.TRIM, Modifier.weight(1f)) { vm.trimMode() }
                    GlassPill("✨ Efeitos", state.tool == Tool.EFFECTS, Modifier.weight(1f)) { showTools = true; vm.setTool(Tool.EFFECTS) }
                    GlassPill(if (state.hideAllPlus) "Mostrar os +" else "🗑 Remover todos os +", state.hideAllPlus, Modifier.weight(1.4f)) { vm.toggleHideAllPlus() }
                }
                Text(
                    "Posiciona a barra branca e toca em Dividir: o vídeo separa dali em partes, com um + entre elas.",
                    color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp),
                )
                if (state.cutSelected && state.mode == ModeType.TRIM) Text("Arraste as alças amarelas: só esse pedaço é salvo. Toca em Aparar de novo pra limpar.", color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                if (state.cutSelected && state.mode == ModeType.CUT_CENTER && !state.twoClips) Text("Arraste as alças no pedaço que quer tirar: o antes e o depois são juntados automaticamente num vídeo só.", color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
            }

            GlassPill(
                if (showTools) "✨ Ferramentas de Edição ▾" else "✨ Ferramentas de Edição ▸",
                showTools, Modifier.fillMaxWidth(),
            ) { showTools = !showTools }
            AnimatedVisibility(
                visible = showTools,
                enter = fadeIn(tween(200)) + expandVertically(tween(300)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(240)),
            ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Legenda / Figurinha-Emoji / Efeitos / Ajustes (labels as in the mockup) + Numerar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                val b = 56.dp
                RoundToolButton("Legenda", state.tool == Tool.SUBTITLE, size = b, onClick = { vm.setTool(Tool.SUBTITLE) }) {
                    Text("Aa", color = VsColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                }
                RoundToolButton("Figurinha/Emoji", state.tool == Tool.EMOJI, size = b, onClick = { vm.setTool(Tool.EMOJI) }) {
                    Text(state.layers.filterIsInstance<EmojiLayer>().lastOrNull()?.emoji ?: "😊", fontSize = 25.sp)
                }
                RoundToolButton("Efeitos", state.tool == Tool.EFFECTS, size = b, onClick = { vm.setTool(Tool.EFFECTS) }) {
                    Icon(Icons.Filled.AutoFixHigh, null, tint = VsColors.Text, modifier = Modifier.size(26.dp))
                }
                RoundToolButton("Ajustes", state.tool == Tool.ADJUST, size = b, onClick = { vm.setTool(Tool.ADJUST) }) {
                    Icon(Icons.Filled.Tune, null, tint = VsColors.Text, modifier = Modifier.size(26.dp))
                }
                RoundToolButton("Numerar", state.tool == Tool.NUMBER, size = b, onClick = { vm.setTool(Tool.NUMBER) }) {
                    // "1 2 3" badge so it reads as numbering at a glance
                    Text(
                        "123", color = if (state.numberLayer != null) VsColors.Yellow else VsColors.Text,
                        fontSize = 17.sp, fontWeight = FontWeight.Black,
                    )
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
                            Tool.NUMBER -> NumberPanel(state, vm)
                        }
                    }
                } else {
                    Spacer(Modifier.fillMaxWidth().height(0.dp))
                }
            }
            }
            }

            // 15s / 30s / 60s / 90s (WhatsApp Status) / Custom
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isDuration = state.cutSelected && state.mode == ModeType.DURATION
                listOf(15.0, 30.0, 60.0, 90.0).forEach { s ->
                    GlassPill("${s.toInt()}s", isDuration && state.durationSeconds == s, Modifier.weight(1f)) { vm.setDurationPill(s) }
                }
                val custom = isDuration && state.durationSeconds !in listOf(15.0, 30.0, 60.0, 90.0)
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
                text = when {
                    !state.cutSelected -> "ESCOLHE 30s / 60s / 90s OU APARAR"
                    state.videos.size > 1 -> "SPLIT & EXPORT ALL"
                    else -> "SPLIT & EXPORT"
                },
                enabled = state.videos.isNotEmpty() && !state.exporting && state.totalClips > 0,
            ) { gate { vm.export(onExported) } }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextAction("Cancel", onClick = { if (state.videos.isNotEmpty()) showLeaveDialog = true else onBack() })
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    plusAfterPart?.let { after ->
        ModalBottomSheet(onDismissRequest = { plusAfterPart = null }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("Inserir Mídia no Meio", color = VsColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    insertPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("🖼  Importar Foto", fontSize = 17.sp) }
                TextButton(onClick = {
                    insertVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }) { Text("🎬  Importar Vídeo", fontSize = 17.sp) }
                TextButton(onClick = { textInsertAfter = after; plusAfterPart = null }) {
                    Text("✏️  Escrever / Texto", fontSize = 17.sp)
                }
                TextButton(onClick = { vm.dismissPlus(after); plusAfterPart = null }) {
                    Text("🗑  Remover este +", fontSize = 17.sp, color = Color(0xFFFF453A))
                }
            }
        }
    }
    textInsertAfter?.let { after ->
        CollageScreen(
            onCancel = { textInsertAfter = null },
            onInsert = { text, videoUri ->
                if (text.isNotBlank()) vm.addTextInsertion(after, text)
                if (videoUri != null) vm.addInsertion(after, videoUri, isVideo = true)
                textInsertAfter = null
            },
        )
    }
    state.cropLayer?.let { layer -> CropDialog(layer, onDismiss = vm::closeCrop, onApply = { c -> vm.applyCrop(layer.id, c) }) }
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
        is NumberLayer -> "Number"
    }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Edit $kind", color = VsColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (l is ImageLayer) {
                Icon(Icons.Filled.Crop, "Crop", tint = VsColors.Yellow, modifier = Modifier.padding(end = 16.dp).size(24.dp).iosClickable { vm.openCrop(l.id) })
            }
            if (l !is NumberLayer) Icon(Icons.Filled.ContentCopy, "Duplicate", tint = VsColors.Text, modifier = Modifier.size(24.dp).iosClickable { vm.duplicateSelectedLayer() })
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
                is NumberLayer -> "# " + ClipNumbering.label(l.template, 1)
            }
            GlassPill(label, l.id == state.selectedLayerId) { vm.selectLayer(if (l.id == state.selectedLayerId) null else l.id) }
        }
    }
}

/** "Aparece por X segundos e some" for the selected text/number (0 = sempre). */
@Composable
private fun ShowSecondsControls(seconds: Double, vm: SplitViewModel) {
    Text(
        if (seconds <= 0.0) "⏱ Aparece o tempo todo" else "⏱ Aparece por ${seconds.toInt()}s e some",
        color = VsColors.Yellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GlassPill("Sempre", seconds <= 0.0) { vm.setShowSeconds(0.0) }
        listOf(2, 3, 5, 10, 15).forEach { sec ->
            GlassPill("${sec}s", seconds.toInt() == sec) { vm.setShowSeconds(sec.toDouble()) }
        }
        GlassPill("−", false) { vm.setShowSeconds((seconds.toInt() - 1).coerceAtLeast(0).toDouble()) }
        GlassPill("+", false) { vm.setShowSeconds((seconds.toInt() + 1).coerceAtMost(90).toDouble()) }
    }
    Text(
        "Vale no começo de cada parte: ex. 3s mostra “parte 1”, depois some.",
        color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun SubtitlePanel(state: SplitUiState, vm: SplitViewModel) {
    val sel = state.selectedText
    val style = sel ?: state.textStyle
    Column {
        PanelTitle("Text & Subtitles") {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (sel != null) Text("🗑 Apagar texto", color = Color(0xFFFF453A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.iosClickable { vm.deleteSelectedLayer() })
                Text("+ Add text", color = VsColors.Yellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.iosClickable { vm.addTextLayer() })
            }
        }
        LayerChips(state, vm)
        StyledTextPreview(style, sel?.text?.ifBlank { null } ?: "oi")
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
            if (!sel?.text.isNullOrEmpty()) {
                Text(
                    "✕", color = VsColors.TextSecondary, fontSize = 18.sp,
                    modifier = Modifier.iosClickable { vm.setText("") }.padding(start = 8.dp),
                )
            }
        }
        if (sel != null) ShowSecondsControls(sel.showSeconds, vm)
        TextLookControls(style, vm)
    }
}

/**
 * Number tool: one number layer for the whole video; every clip gets its own value.
 * The user can type "1", "parte 2", "continuação 1"… and pick the same looks as text.
 */
@Composable
private fun NumberPanel(state: SplitUiState, vm: SplitViewModel) {
    val n = state.numberLayer
    val clips = state.currentPlans.size
    LaunchedEffect(n?.id) { if (n != null && state.selectedLayerId != n.id) vm.selectLayer(n.id) }
    Column {
        PanelTitle("Number all clips") {
            if (n != null) Text("Remove", color = VsColors.Danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.iosClickable { vm.removeNumbering() })
        }
        if (n == null) {
            YellowButton("NUMBER ALL CLIPS") { vm.numberAllClips() }
            return@Column
        }
        StyledTextPreview(n.asTextFor(1), ClipNumbering.label(n.template.ifBlank { "parte 1" }, 1))
        Text("Number text", color = VsColors.TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = n.template,
                onValueChange = vm::setNumberTemplate,
                singleLine = true,
                cursorBrush = SolidColor(VsColors.Yellow),
                textStyle = TextStyle(color = VsColors.Text, fontSize = 17.sp, fontFamily = composeFont(n.font)),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (n.template.isEmpty()) Text("1, parte 2, continuação 1…", color = VsColors.TextTertiary, fontSize = 17.sp)
                    inner()
                },
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("1", "01", "#1", "Part 1", "parte 1", "Clip 1").forEach { t ->
                GlassPill(t, n.template == t) { vm.setNumberTemplate(t) }
            }
        }
        Text(
            if (clips > 0) "$clips clips: ${ClipNumbering.preview(n.template, clips)}" else ClipNumbering.preview(n.template, 3),
            color = VsColors.Yellow, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
        Text(
            "The number in your text counts up on each clip. Drag it on the video to any corner.",
            color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
        ShowSecondsControls(n.showSeconds, vm)
        TextLookControls(n.asTextFor(1), vm)
    }
}

private val outlineColors = listOf(0, 0xFF000000, 0xFFFFFFFF, 0xFFFFD60A, 0xFFFF2D95, 0xFF0A84FF).map { it.toInt() }
private val glowColors = listOf(0, 0xFF00E5FF, 0xFFFF2D95, 0xFFFFD60A, 0xFF30D158, 0xFFBF5AF2, 0xFFFFFFFF).map { it.toInt() }
private val gradientColors = listOf(0, 0xFFC98A00, 0xFFFF2A00, 0xFF8A5CFF, 0xFF0A84FF, 0xFF30D158, 0xFFFF375F).map { it.toInt() }

/**
 * Live preview of exactly how the typed word will look: font, colour/gradient,
 * outline, glow, shape and letter animation, on a dark box like the video.
 */
@Composable
private fun StyledTextPreview(style: TextLayer, rawText: String) {
    val text = if (style.fx.upper) rawText.uppercase() else rawText
    val transition = rememberInfiniteTransition(label = "letterAnim")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val shown = if (style.fx.anim == 4 && text.isNotEmpty()) {
        val chars = ((phase * (text.length + 2)).toInt()).coerceIn(1, text.length)
        text.take(chars)
    } else text
    val offsetY = when (style.fx.anim) {
        1 -> -kotlin.math.abs(kotlin.math.sin(phase * Math.PI * 2)) * 14.0
        2 -> kotlin.math.sin(phase * Math.PI * 2) * 7.0
        6 -> kotlin.math.sin(phase * Math.PI * 24) * 3.0
        else -> 0.0
    }
    val offsetX = when (style.fx.anim) {
        6 -> kotlin.math.cos(phase * Math.PI * 24) * 3.0
        8 -> (phase * 2 - 1) * 60.0
        else -> 0.0
    }
    val scale = when (style.fx.anim) {
        3 -> 1f + (kotlin.math.sin(phase * Math.PI) * 0.22).toFloat()
        7 -> 0.7f + phase * 0.6f
        else -> 1f
    }
    val rotation = when (style.fx.anim) {
        2 -> (kotlin.math.sin(phase * Math.PI * 2) * 4).toFloat()
        5 -> phase * 360f
        else -> 0f
    }
    val rainbow = listOf(
        Color(0xFFFF375F), Color(0xFFFF9500), Color(0xFFFFD60A),
        Color(0xFF30D158), Color(0xFF0A84FF), Color(0xFFBF5AF2),
    )[(phase * 6).toInt().coerceIn(0, 5)]
    Box(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF101216)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .height(92.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (style.fx.anim == 3) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f; val cy = size.height / 2f
                val burstColor = if (style.fx.glow != 0) Color(style.fx.glow) else VsColors.Yellow
                for (i in 0 until 12) {
                    val ang = i * Math.PI / 6.0
                    val r1 = 46f + phase * 70f; val r2 = r1 + 26f
                    drawLine(
                        burstColor.copy(alpha = 1f - phase),
                        androidx.compose.ui.geometry.Offset(cx + (kotlin.math.cos(ang) * r1).toFloat(), cy + (kotlin.math.sin(ang) * r1).toFloat()),
                        androidx.compose.ui.geometry.Offset(cx + (kotlin.math.cos(ang) * r2).toFloat(), cy + (kotlin.math.sin(ang) * r2).toFloat()),
                        strokeWidth = 5f, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        }
        Box(
            Modifier
                .offset(x = offsetX.dp, y = offsetY.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale, rotationZ = rotation)
                .clip(RoundedCornerShape(50))
                .background(if (style.shape != com.videosplitter.core.TextShape.NONE) Color(style.shapeColor) else Color.Transparent)
                .padding(horizontal = 22.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val brush = if (style.fx.gradientTo != 0) {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(style.color), Color(style.fx.gradientTo)))
            } else null
            // Outline pass behind, glow via shadow, then the fill.
            val shadow = when {
                style.fx.glow != 0 -> androidx.compose.ui.graphics.Shadow(Color(style.fx.glow), blurRadius = 26f)
                style.fx.shadow -> androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f), offset = androidx.compose.ui.geometry.Offset(2f, 4f), blurRadius = 8f)
                else -> null
            }
            if (style.fx.outline != 0) {
                Text(
                    shown, fontFamily = composeFont(style.font), fontSize = 34.sp, maxLines = 2,
                    style = TextStyle.Default.merge(
                        androidx.compose.ui.text.SpanStyle(
                            color = Color(style.fx.outline),
                            drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 7f),
                        ),
                    ),
                )
            }
            Text(
                shown, fontFamily = composeFont(style.font), fontSize = 34.sp, maxLines = 2,
                style = TextStyle.Default.merge(
                    if (style.fx.anim == 9) androidx.compose.ui.text.SpanStyle(color = rainbow, shadow = shadow)
                    else if (brush != null) androidx.compose.ui.text.SpanStyle(brush = brush, shadow = shadow)
                    else androidx.compose.ui.text.SpanStyle(color = Color(style.color), shadow = shadow),
                ),
            )
        }
        Text(
            "É assim que vai ficar", color = VsColors.TextTertiary, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
        )
    }
}

/** Themes, fonts, shapes, effects and colours: shared by the text and number tools. */
@Composable
private fun TextLookControls(style: TextLayer, vm: SplitViewModel) {
    SectionLabel("Themes")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextTheme.entries.forEach { t ->
            val on = style.font == t.font && style.color == t.color && style.fx == t.fx && style.shape == t.shape
            ThemeChip(t, on) { vm.applyTheme(t) }
        }
    }
    SectionLabel("Font")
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
    SectionLabel("Effects")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val fx = style.fx
        EffectChip("Outline", fx.outline) { vm.setFx { it.copy(outline = next(outlineColors, it.outline)) } }
        EffectChip("Shadow", if (fx.shadow) 0xFF000000.toInt() else 0) { vm.setFx { it.copy(shadow = !it.shadow) } }
        EffectChip("Glow", fx.glow) { vm.setFx { it.copy(glow = next(glowColors, it.glow)) } }
        EffectChip("Gradient", fx.gradientTo) { vm.setFx { it.copy(gradientTo = next(gradientColors, it.gradientTo)) } }
        EffectChip("ABC", if (fx.upper) 0xFFFFFFFF.toInt() else 0) { vm.setFx { it.copy(upper = !it.upper) } }
        if (fx != TextFx()) GlassPill("Clear", false) { vm.setFx { TextFx() } }
    }
    Text("Tap an effect again to change its colour, or turn it off.", color = VsColors.TextTertiary, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    SectionLabel("Animação da letra")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            0 to "Parado", 1 to "⬆ Pulando", 2 to "〰 Onda", 3 to "💥 Explosão", 4 to "⌨ Digitando",
            5 to "🌀 Girando", 6 to "📳 Tremendo", 7 to "🔍 Zoom", 8 to "➡ Deslizando", 9 to "🌈 Arco-íris",
        ).forEach { (anim, label) ->
            GlassPill(label, style.fx.anim == anim) { vm.setFx { it.copy(anim = anim) } }
        }
    }
    SectionLabel("Shape")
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
    SectionLabel("Text colour")
    Swatches(textColors, style.color, vm::setTextColor)
    if (style.shape != TextShape.NONE) {
        SectionLabel("Shape colour")
        Swatches(shapeColors, style.shapeColor, vm::setShapeColor)
    }
}

private fun next(cycle: List<Int>, current: Int): Int = cycle[(cycle.indexOf(current).coerceAtLeast(0) + 1) % cycle.size]

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = VsColors.TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp))
}

/** Effect toggle; the dot shows its colour (empty = off). */
@Composable
private fun EffectChip(label: String, color: Int, onClick: () -> Unit) {
    val on = color != 0
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) VsColors.Yellow.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f))
            .border(if (on) 1.5.dp else 0.dp, if (on) VsColors.Yellow else Color.Transparent, RoundedCornerShape(50))
            .iosClickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(12.dp).clip(CircleShape)
                .background(if (on) Color(color) else Color.Transparent)
                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
        )
        Text(label, color = VsColors.Text, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Theme preview chip: "Aa" drawn with the theme's font, colour, outline and glow. */
@Composable
private fun ThemeChip(t: TextTheme, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.iosClickable(onClick = onClick)) {
        Box(
            Modifier.size(width = 64.dp, height = 44.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1B1E24))
                .border(if (selected) 2.dp else 1.dp, if (selected) VsColors.Yellow else Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawIntoCanvas { c ->
                    val preview = TextLayer("p", "Aa", t.font, t.color, t.shape, t.shapeColor, 0.5f, 0.5f, if (t.shape == TextShape.NONE) 3.4f else 2.4f, fx = t.fx)
                    OverlayRenderer.drawLayer(c.nativeCanvas, size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1), preview)
                }
            }
        }
        Text(t.label, color = VsColors.TextTertiary, fontSize = 11.sp, maxLines = 1)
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
  Column {
    val v = state.current
    var tab by remember { mutableStateOf(0) } // 0 filtros, 1 animações
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassPill("Filtros", tab == 0, Modifier.weight(1f)) { tab = 0 }
        GlassPill("Animações", tab == 1, Modifier.weight(1f)) { tab = 1 }
    }
    if (tab == 1) {
        VideoAnimPanel(state, vm)
    } else {
    Spacer(Modifier.height(10.dp))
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

            Row(
                Modifier.fillMaxWidth().iosClickable {
                    onDismiss()
                    if (state.tool != Tool.NUMBER) vm.setTool(Tool.NUMBER)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Clip numbers", color = VsColors.Text, fontSize = 16.sp)
                    Text(
                        if (state.numberLayer != null) "On: ${ClipNumbering.preview(state.numberLayer!!.template, 3)}… (edit in Numerar)" else "Number every clip (1, 2, 3… or \"parte 2\") with the Numerar tool",
                        color = VsColors.TextTertiary, fontSize = 12.sp,
                    )
                }
                Text("Numerar ›", color = VsColors.Yellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
    var text by remember { mutableStateOf(if (current in listOf(15.0, 30.0, 60.0, 90.0)) "" else current.toInt().toString()) }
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

/**
 * "Escrever & Vídeo" collage (Stories-style): white board on the dark theme,
 * draggable text/stickers/hearts, an attached video inside the board, all
 * controls below the board. Inserted between the film parts.
 */
@Composable
private fun CollageScreen(onCancel: () -> Unit, onInsert: (String, android.net.Uri?) -> Unit) {
    var title by remember { mutableStateOf("Momentos Incríveis") }
    var subtitle by remember { mutableStateOf("Melhor dia de todos ❤️🍿") }
    var stickers by remember { mutableStateOf(listOf("❤️", "💖", "✨")) }
    var anim by remember { mutableStateOf(0) }
    var color by remember { mutableStateOf(Color(0xFF5A3A22)) }
    var font by remember { mutableStateOf(com.videosplitter.core.TextFont.CURSIVE_BOLD) }
    var videoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var videoMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            videoUri = uri
        }
        videoMenu = false
    }
    // Draggable offsets for title, subtitle and each sticker.
    var titleOff by remember { mutableStateOf(androidx.compose.ui.geometry.Offset(0f, 0f)) }
    var subOff by remember { mutableStateOf(androidx.compose.ui.geometry.Offset(0f, 0f)) }
    var titleScale by remember { mutableFloatStateOf(1f) }
    var subScale by remember { mutableFloatStateOf(1f) }
    var videoOff by remember { mutableStateOf(androidx.compose.ui.geometry.Offset(0f, 0f)) }
    var videoScale by remember { mutableFloatStateOf(1f) }
    val stickerOffs = remember { mutableStateListOf<androidx.compose.ui.geometry.Offset>() }
    val stickerScales = remember { mutableStateListOf<Float>() }
    var drawing by remember { mutableStateOf(false) }
    val strokes = remember { mutableStateListOf<List<androidx.compose.ui.geometry.Offset>>() }
    // Items can never be lost outside the board.
    fun clampOff(o: androidx.compose.ui.geometry.Offset) = androidx.compose.ui.geometry.Offset(
        o.x.coerceIn(-150f, 150f), o.y.coerceIn(-190f, 190f),
    )
    val transition = rememberInfiniteTransition(label = "collageAnim")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "collagePhase",
    )
    val animScale = when (anim) {
        2 -> 1f + (kotlin.math.sin(phase * Math.PI * 2) * 0.08).toFloat() // pulsar
        else -> 1f
    }
    val animAlpha = if (anim == 1) (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(phase * Math.PI))).toFloat() else 1f // piscar
    val animY = if (anim == 3) (kotlin.math.sin(phase * Math.PI * 2) * 10).toFloat() else 0f // flutuar

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF101216)).padding(horizontal = 16.dp)
                .navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Cancelar", color = VsColors.Text, fontSize = 16.sp, modifier = Modifier.iosClickable(onClick = onCancel))
                Text("Escrever & Vídeo", color = VsColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                GlassPill("Concluir", true) {
                    val composed = (listOf(title, subtitle) + stickers).filter { it.isNotBlank() }.joinToString(" ")
                    onInsert(composed, videoUri)
                }
            }
            // White board: drag items freely; controls stay below, never on top.
            Box(
                Modifier.fillMaxWidth().height(430.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFFF7F1E6)),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        title.ifBlank { "Escreva um título" },
                        color = color, fontFamily = composeFont(font), fontSize = 34.sp, maxLines = 2,
                        modifier = Modifier
                            .offset(x = titleOff.x.dp, y = (titleOff.y + animY).dp)
                            .graphicsLayer(scaleX = animScale * titleScale, scaleY = animScale * titleScale, alpha = animAlpha)
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    titleOff = clampOff(titleOff + pan)
                                    titleScale = (titleScale * zoom).coerceIn(0.4f, 3f)
                                }
                            },
                    )
                    Text(
                        subtitle,
                        color = Color(0xFF5A4632), fontSize = 15.sp, maxLines = 2,
                        modifier = Modifier
                            .offset(x = subOff.x.dp, y = subOff.y.dp)
                            .graphicsLayer(scaleX = subScale, scaleY = subScale)
                            .clip(RoundedCornerShape(6.dp)).background(Color(0xFFEADFC8))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    subOff = clampOff(subOff + pan)
                                    subScale = (subScale * zoom).coerceIn(0.4f, 3f)
                                }
                            },
                    )
                    if (videoUri != null) {
                        Box(
                            Modifier.fillMaxWidth(0.86f).height(150.dp)
                                .offset(x = videoOff.x.dp, y = videoOff.y.dp)
                                .graphicsLayer(scaleX = videoScale, scaleY = videoScale)
                                .clip(RoundedCornerShape(14.dp))
                                .border(3.dp, Color.White, RoundedCornerShape(14.dp))
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        videoOff = clampOff(videoOff + pan)
                                        videoScale = (videoScale * zoom).coerceIn(0.35f, 2.5f)
                                    }
                                },
                        ) {
                            VideoFrame(videoUri, 1_000_000, Modifier.fillMaxSize(), widthPx = 480)
                            Text(
                                "🎬", fontSize = 20.sp,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                                    .iosClickable { videoMenu = !videoMenu }.padding(6.dp),
                            )
                        }
                        if (videoMenu) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassPill("🗑 Apagar vídeo", false) { videoUri = null; videoMenu = false }
                                GlassPill("🔁 Substituir", false) {
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        stickers.forEachIndexed { i, st ->
                            while (stickerOffs.size <= i) stickerOffs.add(androidx.compose.ui.geometry.Offset(0f, 0f))
                            while (stickerScales.size <= i) stickerScales.add(1f)
                            Text(
                                st, fontSize = 30.sp,
                                modifier = Modifier
                                    .offset(x = stickerOffs[i].x.dp, y = (stickerOffs[i].y + animY).dp)
                                    .graphicsLayer(
                                        scaleX = animScale * stickerScales[i],
                                        scaleY = animScale * stickerScales[i], alpha = animAlpha,
                                    )
                                    .pointerInput(i) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            stickerOffs[i] = clampOff(stickerOffs[i] + pan)
                                            stickerScales[i] = (stickerScales[i] * zoom).coerceIn(0.3f, 4f)
                                        }
                                    },
                            )
                        }
                    }
                }
                // Freehand drawing layer (Desenhar): finger draws, colour = chosen colour.
                Canvas(
                    Modifier.fillMaxSize().then(
                        if (drawing) Modifier.pointerInput(color) {
                            detectDragGestures(
                                onDragStart = { strokes.add(listOf(it)) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val last = strokes.lastOrNull()
                                    if (last != null) strokes[strokes.lastIndex] = last + change.position
                                },
                            )
                        } else Modifier,
                    ),
                ) {
                    strokes.forEach { line ->
                        for (i in 1 until line.size) {
                            drawLine(color, line[i - 1], line[i], strokeWidth = 7f,
                                cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (drawing) "Desenhando no quadro com o dedo…" else "Arraste e faça pinça nos itens pra aumentar/diminuir",
                    color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.weight(1f),
                )
                GlassPill("↩ Trazer de volta", false) {
                    titleOff = androidx.compose.ui.geometry.Offset.Zero
                    subOff = androidx.compose.ui.geometry.Offset.Zero
                    videoOff = androidx.compose.ui.geometry.Offset.Zero
                    titleScale = 1f; subScale = 1f; videoScale = 1f
                    for (i in stickerOffs.indices) { stickerOffs[i] = androidx.compose.ui.geometry.Offset.Zero; stickerScales[i] = 1f }
                }
            }
            // Controls below the board.
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Aa Texto (título)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtítulo") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Clássico" to com.videosplitter.core.TextFont.SERIF_BOLD,
                    "Cursivo" to com.videosplitter.core.TextFont.CURSIVE_BOLD,
                    "Neon" to com.videosplitter.core.TextFont.CONDENSED,
                    "Negrito" to com.videosplitter.core.TextFont.BLACK,
                    "Máquina" to com.videosplitter.core.TextFont.SERIF_MONO,
                ).forEach { (label, f) ->
                    GlassPill(label, font == f) { font = f }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFFD60A), Color(0xFFFF7EB9),
                    Color(0xFF0A84FF), Color.White, Color.Black, Color(0xFF5A3A22),
                ).forEach { c ->
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(c)
                            .border(if (color == c) 3.dp else 1.dp, if (color == c) VsColors.Yellow else Color.White.copy(alpha = 0.3f), CircleShape)
                            .iosClickable { color = c },
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("❤️", "💖", "✨", "😍", "🍿", "⭐", "🎉").forEach { st ->
                    GlassPill(st, false) { stickers = stickers + st }
                }
                GlassPill("+ Adicionar", false) { stickers = stickers + "✨" }
                if (stickers.isNotEmpty()) GlassPill("🗑 Tirar figurinha", false) { stickers = stickers.dropLast(1) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassPill("🎬 +Vídeo no quadro", videoUri != null) {
                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                GlassPill("✏️ Desenhar", drawing) { drawing = !drawing }
                if (strokes.isNotEmpty()) GlassPill("🗑 Apagar desenho", false) { strokes.clear() }
                GlassPill("❤️ Corações", false) { stickers = stickers + listOf("❤️", "💖") }
            }
            SectionLabel("Animar")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Parado", 1 to "Piscar", 2 to "Pulsar", 3 to "Flutuar").forEach { (a, label) ->
                    GlassPill(label, anim == a) { anim = a }
                }
            }
            GlassPill("Inserir no Filme ✨", true, Modifier.fillMaxWidth()) {
                val composed = (listOf(title, subtitle) + stickers).filter { it.isNotBlank() }.joinToString(" ")
                onInsert(composed, videoUri)
            }
            Text(
                "Este bloco será inserido entre as partes do filme",
                color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}


@Composable
private fun VideoAnimPanel(state: SplitUiState, vm: SplitViewModel) {
    val v = state.current
    val categories = listOf("Trending", "Basic", "Light", "Glitch", "Mask", "3D", "Vibration")
    var category by remember { mutableStateOf("Trending") }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("In", color = VsColors.Yellow, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Out", color = VsColors.TextSecondary, fontSize = 16.sp)
        Text("Combo", color = VsColors.TextSecondary, fontSize = 16.sp)
        Spacer(Modifier.weight(1f))
        Text("✓", color = VsColors.Text, fontSize = 20.sp)
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        categories.forEach { c ->
            Text(
                c,
                color = if (category == c) VsColors.Text else VsColors.TextSecondary,
                fontSize = 15.sp,
                fontWeight = if (category == c) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.iosClickable { category = c },
            )
        }
    }
    val anims = com.videosplitter.core.VideoAnim.entries.filter { it.category == category }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        anims.chunked(4).forEach { rowAnims ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowAnims.forEach { a ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).iosClickable { vm.setVideoAnim(a) },
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp))
                                .border(
                                    if (state.videoAnim == a) 2.5.dp else 1.dp,
                                    if (state.videoAnim == a) VsColors.Yellow else Color.White.copy(alpha = 0.15f),
                                    RoundedCornerShape(10.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (a == com.videosplitter.core.VideoAnim.NONE) {
                                Text("⊘", color = VsColors.TextSecondary, fontSize = 24.sp)
                            } else {
                                VideoFrame(v?.uri, (v?.durationUs ?: 0L) / 3, Modifier.fillMaxSize(), widthPx = 200)
                            }
                        }
                        Text(
                            a.label,
                            color = if (state.videoAnim == a) VsColors.Yellow else VsColors.TextSecondary,
                            fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                repeat(4 - rowAnims.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Text("${"%.1f".format(state.videoAnimSeconds)}s", color = VsColors.Text, fontSize = 14.sp, modifier = Modifier.width(44.dp))
        Slider(
            value = state.videoAnimSeconds,
            onValueChange = vm::setVideoAnimSeconds,
            valueRange = 0.3f..3f,
            colors = SliderDefaults.colors(thumbColor = VsColors.Yellow, activeTrackColor = VsColors.Yellow),
            modifier = Modifier.weight(1f),
        )
    }
    Text(
        "Toca numa animação e dá play: ela roda no começo do vídeo lá em cima.",
        color = VsColors.TextTertiary, fontSize = 12.sp,
    )
}
