package com.videosplitter.app.ui.split

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videosplitter.app.AppGraph
import com.videosplitter.app.data.ModeType
import com.videosplitter.app.data.PerVideoSelection
import com.videosplitter.app.data.SplitSettings
import com.videosplitter.app.media.OverlayImages
import com.videosplitter.app.media.VideoInfo
import com.videosplitter.app.media.VideoProbe
import com.videosplitter.core.ClipPlan
import com.videosplitter.core.CropMath
import com.videosplitter.core.CropRect
import com.videosplitter.core.EmojiLayer
import com.videosplitter.core.ImageLayer
import com.videosplitter.core.LayerCodec
import com.videosplitter.core.NumberLayer
import com.videosplitter.core.OverlayLayer
import com.videosplitter.core.PlanException
import com.videosplitter.core.QueueMath
import com.videosplitter.core.Resolution
import com.videosplitter.core.SplitMode
import com.videosplitter.core.SplitPlanner
import com.videosplitter.core.TextFont
import com.videosplitter.core.TextLayer
import com.videosplitter.core.TextFx
import com.videosplitter.core.TextShape
import com.videosplitter.core.TextTheme
import com.videosplitter.core.UndoHistory
import com.videosplitter.core.VideoEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class Tool { SUBTITLE, EMOJI, EFFECTS, ADJUST, NUMBER }

/** Photo/video inserted between cut parts (the "+" on the timeline). */
data class TimelineInsertion(val afterPart: Int, val uri: String, val isVideo: Boolean, val text: String = "") {
    val isText: Boolean get() = text.isNotBlank()
    fun encode() = if (isText) "$afterPart|TEXT|${text.replace('|', ' ').replace(';', ',')}"
        else "$afterPart|${if (isVideo) "VIDEO" else "IMAGE"}|$uri"
}

data class SplitUiState(
    val videos: List<VideoInfo> = emptyList(),
    val loading: Boolean = false,
    val selected: Int = 0,
    val mode: ModeType = ModeType.DURATION,
    /**
     * False = clean video, nothing cut yet (the way the screen opens). The cut parts
     * only appear after tapping 15/30/60/90s, Aparar or Juntar; tapping the same
     * button again deselects and the timeline goes clean again.
     */
    val cutSelected: Boolean = false,
    /** Deleted parts per video Uri (plan indexes, 1-based): not exported. */
    val deletedParts: Map<String, Set<Int>> = emptyMap(),
    /** Part tapped on the timeline of the current video (plan index), if any. */
    val selectedPart: Int? = null,
    /** Insertions between parts, per video Uri. */
    val insertions: Map<String, List<TimelineInsertion>> = emptyMap(),
    /** "+" separators the user removed with the trash, per video Uri (afterPart indexes). */
    val dismissedPlus: Map<String, Set<Int>> = emptyMap(),
    /** "Remover todos": hide every "+" separator at once. */
    val hideAllPlus: Boolean = false,
    /** Aparar segments: 0 = left (gray), 1 = middle (selected), 2 = right (gray). */
    val rangeSegment: Int = 1,
    /** Seconds per clip for the Duration mode (pills 15 / 30 / 60 / Custom). */
    val durationSeconds: Double = 30.0,
    val whatsAppSeconds: Int = 60,
    val quantity: Int = 5,
    val fileSizeMb: Int = 16,
    val twoClips: Boolean = true,
    val selections: Map<String, PerVideoSelection> = emptyMap(),
    val resolution: Resolution = Resolution.ORIGINAL,
    val clipSequence: Boolean = false,
    /** Text / emoji / photo / logo layers, bottom to top. Same layers on every clip. */
    val layers: List<OverlayLayer> = emptyList(),
    val selectedLayerId: String? = null,
    /** Style used for the next new text layer (last font/shape/colours picked). */
    val textStyle: TextLayer = TextLayer(id = "", text = ""),
    val importingImage: Boolean = false,
    /** Number of overlay actions that Undo can step back. */
    val undoSteps: Int = 0,
    /** Photo/logo layer whose crop screen is open. */
    val cropLayerId: String? = null,
    val effect: VideoEffect = VideoEffect.NONE,
    val videoAnim: com.videosplitter.core.VideoAnim = com.videosplitter.core.VideoAnim.NONE,
    val videoAnimSeconds: Float = 1.2f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    /** Open tool panel; null = all panels closed (the default). */
    val tool: Tool? = null,
    val exporting: Boolean = false,
    val error: String? = null,
) {
    val current: VideoInfo? get() = videos.getOrNull(selected)
    val selectedLayer: OverlayLayer? get() = layers.firstOrNull { it.id == selectedLayerId }
    val selectedText: TextLayer? get() = selectedLayer as? TextLayer
    val numberLayer: NumberLayer? get() = layers.firstOrNull { it is NumberLayer } as? NumberLayer
    val cropLayer: ImageLayer? get() = layers.firstOrNull { it.id == cropLayerId } as? ImageLayer

    fun selectionFor(v: VideoInfo): PerVideoSelection =
        selections[v.uri.toString()] ?: PerVideoSelection(rangeStartUs = 0, rangeEndUs = v.durationUs)

    fun modeFor(v: VideoInfo): SplitMode {
        val sel = selectionFor(v)
        return when (mode) {
            ModeType.DURATION -> SplitMode.Duration(durationSeconds)
            ModeType.WHATSAPP -> SplitMode.WhatsApp(whatsAppSeconds)
            ModeType.QUANTITY -> SplitMode.Quantity(quantity)
            ModeType.FILE_SIZE -> SplitMode.FileSize(fileSizeMb * 1_000_000L)
            ModeType.CUSTOM_POINTS -> SplitMode.CustomPoints(sel.customPointsUs)
            ModeType.TRIM -> SplitMode.Trim(sel.rangeStartUs, sel.rangeEndUs)
            ModeType.CUT_CENTER -> SplitMode.CutCenter(sel.rangeStartUs, sel.rangeEndUs, twoClips)
        }
    }

    fun plansFor(v: VideoInfo): List<ClipPlan> =
        try { SplitPlanner.plan(v.durationUs, modeFor(v), v.sizeBytes) } catch (e: PlanException) { emptyList() } catch (e: IllegalArgumentException) { emptyList() }

    val currentPlans: List<ClipPlan> get() = current?.let { plansFor(it) } ?: emptyList()
    fun deletedFor(v: VideoInfo): Set<Int> = deletedParts[v.uri.toString()].orEmpty()
    fun insertionsFor(v: VideoInfo): List<TimelineInsertion> = insertions[v.uri.toString()].orEmpty()
    fun dismissedPlusFor(v: VideoInfo): Set<Int> = dismissedPlus[v.uri.toString()].orEmpty()
    /** Clips that will actually be exported (deleted parts left out). */
    val totalClips: Int get() = if (!cutSelected) 0 else videos.sumOf { v ->
        val plans = plansFor(v)
        plans.count { it.index !in deletedFor(v) }
    }
    val batchSummary: String get() = QueueMath.batchSummary(videos.size, totalClips)
    val splitInfo: String get() = QueueMath.splitInfo(currentPlans)

    /** Re-encoding is needed for a new size or anything drawn on the video. */
    val needsReencode: Boolean
        get() = resolution != Resolution.ORIGINAL || layers.isNotEmpty() || clipSequence ||
            effect != VideoEffect.NONE || brightness != 0f || contrast != 0f || saturation != 0f

    val modeLabel: String
        get() = when (mode) {
            ModeType.DURATION -> "Duration"
            ModeType.WHATSAPP -> "WhatsApp ${whatsAppSeconds}s"
            ModeType.QUANTITY -> "$quantity clips"
            ModeType.FILE_SIZE -> "≤ $fileSizeMb MB"
            ModeType.CUSTOM_POINTS -> "Custom Split"
            ModeType.TRIM -> "Trim"
            ModeType.CUT_CENTER -> "Custom Cut"
        }

    val usesRangeHandles: Boolean get() = mode == ModeType.TRIM || mode == ModeType.CUT_CENTER
}

class SplitViewModel : ViewModel() {
    private val _state = MutableStateFlow(SplitUiState(resolution = Resolution.fromLabel(AppGraph.prefs.defaultResolution.value)))
    val state: StateFlow<SplitUiState> = _state

    init {
        val pending = AppGraph.pendingSelection.value
        AppGraph.pendingSelection.value = emptyList()
        if (pending.isNotEmpty()) addVideos(pending)
        AppGraph.pendingDraft.value?.let { d ->
            AppGraph.pendingDraft.value = null
            loadDraft(d)
        }
    }

    /** Salvar como rascunho: cortes, partes apagadas e inserções ficam guardados. */
    var discardOnExit = false
    /** Sair (vermelho) = apagar: não salva e apaga o rascunho desse vídeo. */
    fun discardDraft() {
        discardOnExit = true
        val v = _state.value.current ?: return
        com.videosplitter.app.data.Drafts.list(AppGraph.appContext)
            .filter { it.uri == v.uri.toString() }
            .forEach { com.videosplitter.app.data.Drafts.delete(AppGraph.appContext, it.id) }
    }

    fun saveDraft(): Boolean {
        if (discardOnExit) return false
        val s = _state.value
        val v = s.current ?: return false
        val points = if (s.mode == ModeType.CUSTOM_POINTS) s.selectionFor(v).customPointsUs
            else s.plansFor(v).map { it.startUs }.filter { it > 0 }
        com.videosplitter.app.data.Drafts.save(
            AppGraph.appContext,
            com.videosplitter.app.data.Draft(
                id = System.currentTimeMillis(), timeMs = System.currentTimeMillis(),
                uri = v.uri.toString(), title = v.displayName.ifBlank { "Vídeo" },
                pointsUs = points, deleted = s.deletedFor(v),
                insertions = s.insertionsFor(v).joinToString(";") { it.encode() },
                durationSeconds = s.durationSeconds,
            ),
        )
        return true
    }

    fun loadDraft(d: com.videosplitter.app.data.Draft) {
        val uri = Uri.parse(d.uri)
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { VideoProbe.probe(AppGraph.appContext, uri) }
            if (info.durationUs <= 0) return@launch
            val ins = d.insertions.split(";").filter { it.isNotBlank() }.mapNotNull { part ->
                val p = part.split("|", limit = 3)
                if (p.size < 3) null else TimelineInsertion(
                    afterPart = p[0].toIntOrNull() ?: return@mapNotNull null,
                    uri = if (p[1] == "TEXT") "" else p[2],
                    isVideo = p[1] == "VIDEO",
                    text = if (p[1] == "TEXT") p[2] else "",
                )
            }
            _state.update { s ->
                s.copy(
                    videos = listOf(info), selected = 0,
                    mode = ModeType.CUSTOM_POINTS, cutSelected = d.pointsUs.isNotEmpty(),
                    durationSeconds = d.durationSeconds,
                    selections = mapOf(d.uri to PerVideoSelection(
                        rangeStartUs = 0, rangeEndUs = info.durationUs, customPointsUs = d.pointsUs,
                    )),
                    deletedParts = mapOf(d.uri to d.deleted),
                    insertions = mapOf(d.uri to ins),
                )
            }
        }
    }

    fun addVideos(uris: List<Uri>) {
        val known = _state.value.videos.map { it.uri }.toSet()
        val fresh = uris.filter { it !in known }
        if (fresh.isEmpty()) return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            val infos = withContext(Dispatchers.IO) { fresh.map { VideoProbe.probe(AppGraph.appContext, it) } }
                .filter { it.durationUs > 0 }
            _state.update { s ->
                s.copy(
                    videos = s.videos + infos,
                    loading = false,
                    error = if (infos.size < fresh.size) "Some files could not be read as video." else null,
                )
            }
        }
    }

    fun removeVideo(index: Int) = _state.update { s ->
        val list = s.videos.toMutableList().also { if (index in it.indices) it.removeAt(index) }
        s.copy(videos = list, selected = s.selected.coerceIn(0, (list.size - 1).coerceAtLeast(0)))
    }

    fun select(index: Int) = _state.update { it.copy(selected = index) }
    fun closeTool() = _state.update { it.copy(tool = null) }
    /** Tap a tool: opens its panel; tap the same tool again: closes it. */
    fun setTool(tool: Tool) {
        val opening = _state.value.tool != tool
        _state.update { it.copy(tool = if (opening) tool else null) }
        // "Numerar": tapping it numbers all clips right away (and selects the number to edit it).
        if (opening && tool == Tool.NUMBER) numberAllClips()
    }

    /** Tap 15/30/60/90s: cuts appear. Tap the same one again: deselect, clean video. */
    fun setDurationPill(seconds: Double) = _state.update { s ->
        if (s.cutSelected && s.mode == ModeType.DURATION && s.durationSeconds == seconds) {
            s.copy(cutSelected = false, deletedParts = emptyMap(), selectedPart = null)
        } else {
            s.copy(mode = ModeType.DURATION, durationSeconds = seconds, cutSelected = true, deletedParts = emptyMap(), selectedPart = null)
        }
    }
    fun setMode(mode: ModeType) = _state.update { it.copy(mode = mode, cutSelected = true, deletedParts = emptyMap(), selectedPart = null) }
    fun setWhatsApp(seconds: Int) = _state.update { it.copy(mode = ModeType.WHATSAPP, whatsAppSeconds = seconds, cutSelected = true, deletedParts = emptyMap(), selectedPart = null) }

    /** Tap a cut part on the timeline to select it (then delete or restore it). */
    fun selectPart(index: Int?) = _state.update { it.copy(selectedPart = index) }

    private val editUndo = ArrayDeque<Map<String, Set<Int>>>()
    private val editRedo = ArrayDeque<Map<String, Set<Int>>>()

    /** Delete the selected part: it disappears; top ↩ brings it back, ↪ deletes again. */
    fun toggleDeleteSelectedPart() {
        val s = _state.value
        val v = s.current ?: return
        val part = s.selectedPart ?: return
        editUndo.addLast(s.deletedParts); editRedo.clear()
        val key = v.uri.toString()
        val current = s.deletedParts[key].orEmpty()
        val next = if (part in current) current - part else current + part
        _state.value = s.copy(deletedParts = s.deletedParts + (key to next), selectedPart = null)
    }
    fun setQuantity(n: Int) = _state.update { it.copy(quantity = n.coerceIn(1, 999)) }
    fun setFileSize(mb: Int) = _state.update { it.copy(fileSizeMb = mb.coerceIn(1, 4000)) }
    fun setTwoClips(v: Boolean) = _state.update { it.copy(twoClips = v) }
    /** Aparar: save only the range between the yellow handles. Tap again: clean video. */
    fun trimMode() = _state.update { s ->
        if (s.cutSelected && s.mode == ModeType.TRIM) s.copy(cutSelected = false, deletedParts = emptyMap(), selectedPart = null)
        else s.copy(mode = ModeType.TRIM, cutSelected = true, deletedParts = emptyMap(), selectedPart = null)
    }
    /** Juntar partes: remove the selected middle and join before + after into one file. */
    fun joinPartsMode() = _state.update { s ->
        if (s.cutSelected && s.mode == ModeType.CUT_CENTER && !s.twoClips) s.copy(cutSelected = false, deletedParts = emptyMap(), selectedPart = null)
        else s.copy(mode = ModeType.CUT_CENTER, twoClips = false, cutSelected = true, deletedParts = emptyMap(), selectedPart = null)
    }
    fun setResolution(r: Resolution) = _state.update { it.copy(resolution = r) }
    fun setClipSequence(v: Boolean) = _state.update { it.copy(clipSequence = v) }

    // ---------------------------------------------------------------- layers

    private fun newId() = UUID.randomUUID().toString().take(8)

    // Undo history of the layer list. Every add / remove / move / resize / edit is one step;
    // a drag, a slider drag or typing in one text is grouped into a single step.
    private val history = UndoHistory<List<OverlayLayer>>()
    private var gestureCount = 0
    private var gestureKey = "gesture:0"

    /** Applies [block]; if the layers changed, the old list goes into the undo history. */
    private fun mutate(key: String? = null, block: (SplitUiState) -> SplitUiState) {
        val before = _state.value
        val after = block(before)
        if (after.layers != before.layers) history.record(before.layers, key)
        _state.value = after.copy(undoSteps = history.size)
    }

    private fun addLayer(layer: OverlayLayer) = mutate { it.copy(layers = it.layers + layer, selectedLayerId = layer.id) }

    private fun updateLayer(id: String?, key: String? = null, transform: (OverlayLayer) -> OverlayLayer) = mutate(key) { s ->
        if (id == null) s else s.copy(layers = s.layers.map { if (it.id == id) transform(it) else it })
    }

    fun selectLayer(id: String?) {
        history.breakGroup()
        _state.update { it.copy(selectedLayerId = id) }
    }

    // Unified undo/redo snapshot of everything editable.
    private data class Snap(
        val layers: List<OverlayLayer>, val insertions: Map<String, List<TimelineInsertion>>,
        val deletedParts: Map<String, Set<Int>>, val selections: Map<String, PerVideoSelection>,
        val mode: ModeType, val cutSelected: Boolean, val durationSeconds: Double,
        val effect: VideoEffect, val videoAnim: com.videosplitter.core.VideoAnim,
        val dismissedPlus: Map<String, Set<Int>>, val hideAllPlus: Boolean,
    )
    private fun snapOf(s: SplitUiState) = Snap(
        s.layers, s.insertions, s.deletedParts, s.selections, s.mode, s.cutSelected,
        s.durationSeconds, s.effect, s.videoAnim, s.dismissedPlus, s.hideAllPlus,
    )
    private val snapUndo = ArrayDeque<Snap>()
    private val snapRedo = ArrayDeque<Snap>()
    private var restoring = false
    private var lastSnap: Snap? = null
    private var lastSnapAt = 0L

    init {
        viewModelScope.launch {
            _state.collect { s ->
                if (restoring || s.videos.isEmpty()) { lastSnap = snapOf(s); return@collect }
                val cur = snapOf(s)
                val prev = lastSnap
                if (prev != null && prev != cur) {
                    val now = System.currentTimeMillis()
                    // Group rapid changes (drag/slider/typing) into one step.
                    if (now - lastSnapAt > 700 || snapUndo.isEmpty()) {
                        snapUndo.addLast(prev)
                        if (snapUndo.size > 60) snapUndo.removeFirst()
                        snapRedo.clear()
                    }
                    lastSnapAt = now
                }
                lastSnap = cur
            }
        }
    }

    private fun applySnap(snap: Snap) {
        restoring = true
        _state.update { s ->
            s.copy(
                layers = snap.layers, insertions = snap.insertions,
                deletedParts = snap.deletedParts, selections = snap.selections,
                mode = snap.mode, cutSelected = snap.cutSelected,
                durationSeconds = snap.durationSeconds, effect = snap.effect,
                videoAnim = snap.videoAnim, dismissedPlus = snap.dismissedPlus,
                hideAllPlus = snap.hideAllPlus, selectedPart = null, selectedLayerId = null,
            )
        }
        lastSnap = snap
        restoring = false
    }

    /** ↩ removes the last thing done, one by one. ↪ brings it back. */
    fun undo() {
        if (snapUndo.isNotEmpty()) {
            snapRedo.addLast(snapOf(_state.value))
            applySnap(snapUndo.removeLast())
        }
    }

    fun redo() {
        if (snapRedo.isNotEmpty()) {
            snapUndo.addLast(snapOf(_state.value))
            applySnap(snapRedo.removeLast())
        }
    }

    /** Undo button long-press / "Undo all": back to the layers before the first change. */
    fun undoAll() = restore(history.undoAll())

    private fun restore(layers: List<OverlayLayer>?) {
        if (layers == null) return
        _state.update { s ->
            s.copy(
                layers = layers,
                selectedLayerId = s.selectedLayerId?.takeIf { id -> layers.any { it.id == id } },
                undoSteps = history.size,
            )
        }
    }

    /** Called when a finger lands on a layer: the whole drag/pinch becomes one undo step. */
    fun beginLayerGesture() {
        history.breakGroup()
        gestureKey = "gesture:${++gestureCount}"
    }

    /** End of a slider drag. */
    fun endLayerEdit() = history.breakGroup()

    /** Adds a text layer with the current style, or edits the selected one. */
    fun setText(text: String) {
        val t = text.take(140)
        val sel = _state.value.selectedText
        if (sel != null) updateLayer(sel.id, key = "text:${sel.id}") { (it as TextLayer).copy(text = t) }
        else if (t.isNotEmpty()) addLayer(_state.value.textStyle.copy(id = newId(), text = t))
    }

    fun addTextLayer() {
        val st = _state.value.textStyle
        // New texts appear a little above the previous one so they don't stack exactly.
        val count = _state.value.layers.count { it is TextLayer }
        addLayer(st.copy(id = newId(), text = "Your text", y = (0.82f - 0.12f * (count % 5)).coerceAtLeast(0.2f)))
    }

    /** Style change for the selected text, or the selected number (same look options). */
    private fun styleText(transform: (TextLayer) -> TextLayer) {
        val sel = _state.value.selectedLayer
        if (sel is NumberLayer) {
            updateLayer(sel.id) { n ->
                n as NumberLayer
                val t = transform(n.asTextFor(1))
                n.copy(font = t.font, color = t.color, shape = t.shape, shapeColor = t.shapeColor, fx = t.fx)
            }
            return
        }
        _state.update { it.copy(textStyle = transform(it.textStyle)) }
        updateLayer(_state.value.selectedText?.id) { transform(it as TextLayer) }
    }

    fun setFont(f: TextFont) = styleText { it.copy(font = f) }
    fun setShape(sh: TextShape) = styleText { it.copy(shape = sh) }
    fun setTextColor(c: Int) = styleText { it.copy(color = c) }
    fun setShapeColor(c: Int) = styleText { it.copy(shapeColor = c) }
    fun setFx(transform: (TextFx) -> TextFx) = styleText { it.copy(fx = transform(it.fx)) }
    fun applyTheme(t: TextTheme) = styleText { it.withTheme(t) }

    // ---------------------------------------------------------------- numbering

    /** Adds the clip number (one per video, shown on every clip with its own number) and selects it. */
    fun numberAllClips() {
        val existing = _state.value.numberLayer
        if (existing != null) { selectLayer(existing.id); return }
        addLayer(NumberLayer(newId()))
    }

    /** "1" -> 1, 2, 3…; "parte 2" -> parte 2, parte 3… (the number in the text counts up). */
    fun setNumberTemplate(text: String) {
        val n = _state.value.numberLayer ?: return
        updateLayer(n.id, key = "number:${n.id}") { (it as NumberLayer).copy(template = text.take(40)) }
    }

    /** How long the selected text/number stays on screen at the start of each clip (0 = always). */
    fun setShowSeconds(seconds: Double) {
        val sel = _state.value.selectedLayer ?: return
        val v = seconds.coerceIn(0.0, 90.0)
        updateLayer(sel.id) { l ->
            when (l) {
                is TextLayer -> l.copy(showSeconds = v)
                is NumberLayer -> l.copy(showSeconds = v)
                else -> l
            }
        }
    }

    fun removeNumbering() = mutate { s ->
        s.copy(layers = s.layers.filterNot { it is NumberLayer }, selectedLayerId = s.selectedLayerId?.takeIf { id -> s.layers.none { it.id == id && it is NumberLayer } })
    }

    // ---------------------------------------------------------------- crop

    fun openCrop(id: String) = _state.update { it.copy(cropLayerId = id) }
    fun closeCrop() = _state.update { it.copy(cropLayerId = null) }

    fun applyCrop(id: String, crop: CropRect) {
        updateLayer(id) { (it as? ImageLayer)?.copy(crop = CropMath.sanitize(crop)) ?: it }
        closeCrop()
    }

    fun addEmoji(e: String) {
        val n = _state.value.layers.count { it is EmojiLayer }
        addLayer(EmojiLayer(newId(), e, x = (0.85f - 0.14f * (n % 5)).coerceAtLeast(0.15f), y = 0.18f))
    }

    /** Imports a photo or transparent PNG logo from the gallery as a new layer. */
    fun addImage(uri: Uri, isLogo: Boolean) {
        _state.update { it.copy(importingImage = true) }
        viewModelScope.launch {
            val imported = OverlayImages.import(AppGraph.appContext, uri, isLogo)
            _state.update { it.copy(importingImage = false, error = if (imported == null) "That image could not be opened." else it.error) }
            if (imported != null) {
                val layer = ImageLayer(newId(), imported.path, isLogo, imported.aspect)
                addLayer(layer)
                openCrop(layer.id) // crop before placing (Done keeps the whole image)
            }
        }
    }

    /** Drag / pinch from the preview: [dx], [dy] are fractions of the frame. */
    fun transformLayer(id: String, dx: Float, dy: Float, zoom: Float, rotation: Float = 0f) = updateLayer(id, key = gestureKey) { l ->
        l.moved(l.x + dx, l.y + dy)
            .let { if (zoom != 1f) it.scaled(it.scale * zoom) else it }
            .let { if (rotation != 0f) it.rotated(it.rotation + rotation) else it }
    }

    fun setLayerScale(scale: Float) = _state.value.selectedLayerId.let { id ->
        updateLayer(id, key = "scale:$id") { it.scaled(scale) }
    }

    fun setLayerOpacity(opacity: Float) = _state.value.selectedLayerId.let { id ->
        updateLayer(id, key = "opacity:$id") { it.withOpacity(opacity) }
    }

    fun setLayerRotation(degrees: Float) = _state.value.selectedLayerId.let { id ->
        updateLayer(id, key = "rotate:$id") { it.rotated(degrees) }
    }

    /** Corner handle drag: scale and turn together around the layer's centre (one undo step per drag). */
    fun handleTransform(id: String, zoom: Float, deltaDegrees: Float) = updateLayer(id, key = gestureKey) { l ->
        l.scaled(l.scale * zoom).rotated(l.rotation + deltaDegrees)
    }

    /** Puts a copy of the selected layer slightly offset and selects it. */
    fun duplicateSelectedLayer() {
        val l = _state.value.selectedLayer ?: return
        val id = newId()
        val copy = when (l) {
            is TextLayer -> l.copy(id = id)
            is EmojiLayer -> l.copy(id = id)
            is ImageLayer -> l.copy(id = id)
            is NumberLayer -> return // one number per video
        }.moved(l.x + 0.05f, l.y + 0.05f)
        addLayer(copy)
    }

    fun deleteSelectedLayer() = mutate { s ->
        s.copy(layers = s.layers.filterNot { it.id == s.selectedLayerId }, selectedLayerId = null)
    }

    /** Moves the selected layer to the top of the stack. */
    fun bringToFront() = mutate { s ->
        val l = s.selectedLayer ?: return@mutate s
        s.copy(layers = s.layers.filterNot { it.id == l.id } + l)
    }

    fun setVideoAnim(a: com.videosplitter.core.VideoAnim) = _state.update { it.copy(videoAnim = a) }
    fun setVideoAnimSeconds(s: Float) = _state.update { it.copy(videoAnimSeconds = s.coerceIn(0.3f, 3f)) }

    fun setEffect(e: VideoEffect) = _state.update { it.copy(effect = e) }
    fun setAdjustments(b: Float? = null, c: Float? = null, s: Float? = null) = _state.update {
        it.copy(brightness = b ?: it.brightness, contrast = c ?: it.contrast, saturation = s ?: it.saturation)
    }
    fun resetAdjustments() = _state.update { it.copy(brightness = 0f, contrast = 0f, saturation = 0f) }

    private fun updateSelection(transform: (VideoInfo, PerVideoSelection) -> PerVideoSelection) = _state.update { s ->
        val v = s.current ?: return@update s
        s.copy(selections = s.selections + (v.uri.toString() to transform(v, s.selectionFor(v))))
    }

    /** "Add Split Point" at the playhead (Custom Split). */
    fun addSplitPoint(timeUs: Long) = updateSelection { v, sel ->
        if (timeUs <= 0 || timeUs >= v.durationUs) sel
        else sel.copy(customPointsUs = (sel.customPointsUs + timeUs).distinct().sorted())
    }

    fun removeSplitPointNear(timeUs: Long, toleranceUs: Long) = updateSelection { _, sel ->
        val nearest = sel.customPointsUs.minByOrNull { kotlin.math.abs(it - timeUs) }
        if (nearest != null && kotlin.math.abs(nearest - timeUs) <= toleranceUs) sel.copy(customPointsUs = sel.customPointsUs - nearest) else sel
    }

    fun clearSplitPoints() = updateSelection { _, sel -> sel.copy(customPointsUs = emptyList()) }

    /** "−" between parts: join them again by removing that cut point. */
    fun joinAt(boundaryUs: Long) = _state.update { s ->
        val v = s.current ?: return@update s
        val bounds = s.plansFor(v).map { it.startUs }.filter { it > 0 }
        val points = bounds.filter { kotlin.math.abs(it - boundaryUs) > 1_000_000 }
        val sel = s.selectionFor(v).copy(customPointsUs = points)
        s.copy(
            mode = ModeType.CUSTOM_POINTS, cutSelected = points.isNotEmpty(),
            selections = s.selections + (v.uri.toString() to sel),
            deletedParts = emptyMap(), selectedPart = null,
        )
    }

    /**
     * "Cortar aqui": cut at the playhead, as many times as wanted. Existing parts
     * (30/60/90s) become fixed cut points and the new cut is added between them.
     */
    fun cutHere(timeUs: Long) = _state.update { s ->
        val v = s.current ?: return@update s
        if (timeUs <= 500_000 || timeUs >= v.durationUs - 500_000) return@update s
        val bounds = if (s.cutSelected && !s.usesRangeHandles) {
            s.plansFor(v).map { it.startUs }.filter { it > 0 }
        } else emptyList()
        val points = (bounds + timeUs).distinct().sorted()
        val sel = s.selectionFor(v).copy(customPointsUs = points)
        s.copy(
            mode = ModeType.CUSTOM_POINTS, cutSelected = true,
            selections = s.selections + (v.uri.toString() to sel),
            deletedParts = emptyMap(),
        )
    }

    /**
     * Dragging a selected part's edge shrinks/grows that part (like CapCut): the
     * shared cut point moves, converting 30/60/90s parts into fixed cut points.
     */
    fun moveSegmentEdge(partIndex: Int, isStart: Boolean, deltaUs: Long) = _state.update { s ->
        val v = s.current ?: return@update s
        if (!s.cutSelected || s.usesRangeHandles) return@update s
        val plans = s.plansFor(v)
        val plan = plans.firstOrNull { it.index == partIndex } ?: return@update s
        val edge = if (isStart) plan.startUs else plan.endUs
        if (edge <= 0 || edge >= v.durationUs) return@update s
        val points = plans.map { it.startUs }.filter { it > 0 }.toMutableList()
        val i = points.indexOf(edge)
        if (i < 0) return@update s
        val minGap = 1_000_000L
        val lo = (points.getOrNull(i - 1) ?: 0L) + minGap
        val hi = (points.getOrNull(i + 1) ?: v.durationUs) - minGap
        points[i] = (edge + deltaUs).coerceIn(lo, hi)
        val sel = s.selectionFor(v).copy(customPointsUs = points.distinct().sorted())
        s.copy(
            mode = ModeType.CUSTOM_POINTS,
            selections = s.selections + (v.uri.toString() to sel),
        )
    }

    /** "+" between parts: insert a photo/video from the gallery at that spot. */
    fun addInsertion(afterPart: Int, uri: Uri, isVideo: Boolean) = _state.update { s ->
        val v = s.current ?: return@update s
        val key = v.uri.toString()
        val list = s.insertions[key].orEmpty() + TimelineInsertion(afterPart, uri.toString(), isVideo)
        s.copy(insertions = s.insertions + (key to list))
    }

    /** "+" popup > Escrever/Texto: a written card inserted between the parts. */
    fun addTextInsertion(afterPart: Int, text: String) = _state.update { s ->
        val v = s.current ?: return@update s
        val t = text.trim()
        if (t.isEmpty()) return@update s
        val key = v.uri.toString()
        val list = s.insertions[key].orEmpty() + TimelineInsertion(afterPart, "", isVideo = false, text = t)
        s.copy(insertions = s.insertions + (key to list))
    }

    fun removeInsertion(insertion: TimelineInsertion) = _state.update { s ->
        val v = s.current ?: return@update s
        val key = v.uri.toString()
        s.copy(insertions = s.insertions + (key to s.insertions[key].orEmpty().filterNot { it == insertion }))
    }

    /** Excluir as Laterais: keep only the selected part/segment, delete everything around it. */
    fun keepSelectedOnly() = _state.update { s ->
        val v = s.current ?: return@update s
        val sel = s.selectionFor(v)
        if (s.usesRangeHandles) {
            val start = sel.rangeStartUs
            val end = if (sel.rangeEndUs > 0) sel.rangeEndUs else v.durationUs
            s.copy(
                mode = ModeType.TRIM, cutSelected = true,
                selections = s.selections + (v.uri.toString() to sel.copy(rangeStartUs = start, rangeEndUs = end)),
            )
        } else {
            val plan = s.currentPlans.firstOrNull { it.index == s.selectedPart } ?: return@update s
            s.copy(
                mode = ModeType.TRIM, cutSelected = true, selectedPart = null,
                selections = s.selections + (v.uri.toString() to sel.copy(rangeStartUs = plan.startUs, rangeEndUs = plan.endUs)),
            )
        }
    }

    fun toggleHideAllPlus() = _state.update { it.copy(hideAllPlus = !it.hideAllPlus) }

    fun selectRangeSegment(segment: Int) = _state.update { it.copy(rangeSegment = segment) }

    /**
     * Delete the tapped Aparar segment; the other two join:
     * middle deleted -> sides join with a "+" in the middle (insert photo/video there);
     * left deleted -> video starts at the middle; right deleted -> video ends at the middle.
     */
    fun deleteRangeSegment() = _state.update { s ->
        val v = s.current ?: return@update s
        val sel = s.selectionFor(v)
        val start = sel.rangeStartUs
        val end = if (sel.rangeEndUs > 0) sel.rangeEndUs else v.durationUs
        when (s.rangeSegment) {
            0 -> s.copy(
                mode = ModeType.TRIM, cutSelected = true,
                selections = s.selections + (v.uri.toString() to sel.copy(rangeStartUs = start, rangeEndUs = v.durationUs)),
            )
            2 -> s.copy(
                mode = ModeType.TRIM, cutSelected = true,
                selections = s.selections + (v.uri.toString() to sel.copy(rangeStartUs = 0, rangeEndUs = end)),
            )
            else -> s.copy(
                mode = ModeType.CUT_CENTER, twoClips = false, cutSelected = true, hideAllPlus = false,
            )
        }
    }

    /** Trash on the "+": that separator disappears and the parts stay straight/jointed. */
    fun dismissPlus(afterPart: Int) = _state.update { s ->
        val v = s.current ?: return@update s
        val key = v.uri.toString()
        s.copy(dismissedPlus = s.dismissedPlus + (key to (s.dismissedPlus[key].orEmpty() + afterPart)))
    }

    fun setRange(startUs: Long, endUs: Long) = updateSelection { v, sel ->
        val s = startUs.coerceIn(0, v.durationUs)
        val e = endUs.coerceIn(0, v.durationUs)
        sel.copy(rangeStartUs = minOf(s, e), rangeEndUs = maxOf(s, e))
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun export(onDone: () -> Unit) {
        val s = _state.value
        if (s.videos.isEmpty() || s.exporting) return
        if (!s.cutSelected) {
            _state.update { it.copy(error = "Escolhe 30s, 60s, 90s ou Aparar primeiro: aí as partes cortadas aparecem.") }
            return
        }
        val empty = s.videos.filter { v -> s.plansFor(v).none { it.index !in s.deletedFor(v) } }
        if (empty.isNotEmpty()) {
            _state.update { it.copy(error = "Check the split settings: ${empty.first().displayName} would give no clips.") }
            return
        }
        _state.update { it.copy(exporting = true) }
        viewModelScope.launch {
            val settings = SplitSettings(
                modeType = s.mode,
                modeValue = when (s.mode) {
                    ModeType.DURATION -> s.durationSeconds
                    ModeType.WHATSAPP -> s.whatsAppSeconds.toDouble()
                    ModeType.QUANTITY -> s.quantity.toDouble()
                    ModeType.FILE_SIZE -> s.fileSizeMb * 1_000_000.0
                    else -> 0.0
                },
                resolution = s.resolution.label,
                clipSequence = s.clipSequence,
                layers = LayerCodec.encode(s.layers.filterNot { it is TextLayer && it.text.isBlank() }),
                effect = s.effect.name,
                brightness = s.brightness,
                contrast = s.contrast,
                saturation = s.saturation,
                twoClips = s.twoClips,
            )
            val selections = s.videos.associate { v ->
                v.uri.toString() to s.selectionFor(v).copy(
                    deletedParts = s.deletedFor(v),
                    insertions = s.insertionsFor(v).joinToString(";") { it.encode() },
                )
            }
            AppGraph.repository.enqueueSplit(s.videos, settings, selections)
            _state.update { it.copy(exporting = false) }
            onDone()
        }
    }
}
