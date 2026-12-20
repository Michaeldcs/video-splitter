package com.videosplitter.app.ui.folders

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.videosplitter.app.data.ClipEntity
import com.videosplitter.app.data.JobKind
import com.videosplitter.app.data.StatusItemEntity
import com.videosplitter.app.data.StatusItemKind
import com.videosplitter.app.data.audioOptions
import com.videosplitter.app.ui.components.VideoFrame
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.components.rememberExportPermissionGate
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.app.util.openExternally
import com.videosplitter.app.util.shareAll
import com.videosplitter.app.util.shareOne
import com.videosplitter.app.util.shareStatus
import com.videosplitter.core.Formatters
import com.videosplitter.core.JobStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FolderDetailScreen(jobId: Long, onBack: () -> Unit) {
    val vm: FolderDetailViewModel = viewModel(
        key = "folder$jobId",
        factory = remember(jobId) { viewModelFactory { initializer { FolderDetailViewModel(jobId) } } },
    )
    val job by vm.job.collectAsStateWithLifecycle()
    val clips by vm.clips.collectAsStateWithLifecycle()
    val statusItems by vm.statusItems.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isAudio = job?.kind == JobKind.AUDIO
    val mime = if (isAudio) job?.audioOptions()?.format?.mimeType ?: "audio/*" else "video/mp4"
    val clipsById = remember(clips) { clips.associateBy { it.id } }
    val permissionGate = rememberExportPermissionGate()

    fun resolveUri(item: StatusItemEntity): Uri? = when (item.kind) {
        StatusItemKind.CLIP -> item.clipId?.let { clipsById[it] }?.takeIf { it.done }?.uri?.let(Uri::parse)
        StatusItemKind.IMAGE, StatusItemKind.VIDEO -> item.uri?.let(Uri::parse)
        StatusItemKind.TEXT -> null
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(100),
    ) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        vm.importFromGallery(context, uris)
    }
    fun importFromGallery() {
        importLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    var textDialogItem by remember { mutableStateOf<StatusItemEntity?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = VsColors.Text,
                modifier = Modifier.iosClickable(pressedScale = 0.85f, onClick = onBack).padding(8.dp).size(26.dp),
            )
            val j = job
            Text(
                buildAnnotatedString {
                    append(j?.label ?: "")
                    withStyle(SpanStyle(color = VsColors.TextTertiary, fontSize = 14.sp)) {
                        if (j != null) {
                            val count = if (isAudio) j.totalClips else statusItems.size
                            append(" • ${Formatters.compact(j.durationUs)} ($count ${if (isAudio) "Files" else "Itens"})")
                        }
                    }
                },
                color = VsColors.Text, fontSize = 20.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            Row(
                Modifier.iosClickable {
                    if (isAudio) {
                        shareAll(context, clips.filter { it.done && it.uri != null }.map { Uri.parse(it.uri) }, mime)
                    } else {
                        shareStatus(context, statusItems, job?.statusType ?: "WHATSAPP", ::resolveUri)
                    }
                }.glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (isAudio) "Share All" else "Compartilhar Status", color = VsColors.Text, fontSize = 15.sp)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.IosShare, null, tint = VsColors.Yellow, modifier = Modifier.size(18.dp))
            }
        }
        job?.let { j ->
            Text(
                "Saved in ${if (isAudio) "Music" else "Movies"}/Video Splitter/${j.folderName}",
                color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
            )
        }

        if (isAudio) {
            LazyColumn(
                Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(clips, key = { _, it -> it.id }) { _, clip ->
                    ClipRow(
                        clip, total = clips.size, isAudio = true,
                        running = job?.status == JobStatus.RUNNING,
                        onClick = { clip.uri?.let { openExternally(context, Uri.parse(it), mime) } },
                        onShare = { clip.uri?.let { shareOne(context, Uri.parse(it), mime, "Share audio ${clip.clipIndex}") } },
                    )
                }
                if (clips.isEmpty()) {
                    item {
                        Text(
                            if (job?.status?.isActive == true) "Preparing clips…" else "No clips in this folder.",
                            color = VsColors.TextSecondary, modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            return@Column
        }

        // Tipo de Status + Agendar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusTypeDropdown(job?.statusType ?: "WHATSAPP") { vm.setStatusType(it) }
            Spacer(Modifier.weight(1f))
            val scheduledAt = job?.scheduledAt
            Row(
                Modifier.iosClickable {
                    if (scheduledAt != null) {
                        vm.cancelSchedule(context)
                        Toast.makeText(context, "Agendamento cancelado", Toast.LENGTH_SHORT).show()
                    } else {
                        pickSchedule(context) { at ->
                            permissionGate { vm.schedule(context, at) }
                            Toast.makeText(context, "Agendado: ${formatSchedule(at)} — alarme e lembrete criados", Toast.LENGTH_LONG).show()
                        }
                    }
                }.glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Schedule, null, tint = VsColors.Yellow, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (scheduledAt != null) "Agendado: ${formatSchedule(scheduledAt)} ✕" else "Agendar",
                    color = VsColors.Text, fontSize = 14.sp,
                )
            }
        }
        Text(
            "Arrasta pelo ⋮⋮ pra mudar a ordem. Compartilha na ordem da lista.",
            color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, bottom = 2.dp),
        )

        StatusSequenceList(
            items = statusItems,
            clipsById = clipsById,
            running = job?.status?.isActive == true,
            onReorder = { vm.reorder(it) },
            onImport = ::importFromGallery,
            onWriteText = { textDialogItem = null; showTextDialog = true },
            onEditText = { textDialogItem = it; showTextDialog = true },
            onRemove = { vm.removeItem(it) },
            onOpen = { item ->
                resolveUri(item)?.let { uri ->
                    openExternally(context, uri, if (item.kind == StatusItemKind.IMAGE) "image/*" else "video/*")
                }
            },
            onShareOne = { item ->
                shareStatus(context, listOf(item), job?.statusType ?: "WHATSAPP", ::resolveUri)
            },
        )
    }

    if (showTextDialog) {
        TextStatusDialog(
            initial = textDialogItem?.text ?: "",
            onDismiss = { showTextDialog = false },
            onSave = { text ->
                val item = textDialogItem
                if (item == null) vm.addTextStatus(text) else vm.editTextStatus(item, text)
                showTextDialog = false
            },
        )
    }
}

@Composable
private fun StatusTypeDropdown(current: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val options = listOf(
        "WHATSAPP" to "WhatsApp Status",
        "WHATSAPP_BUSINESS" to "WhatsApp Business",
        "OTHER" to "Outros apps",
    )
    Box {
        Row(
            Modifier.iosClickable { open = true }.glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("✨ Tipo de Status: ${options.firstOrNull { it.first == current }?.second ?: "WhatsApp Status"}", color = VsColors.Text, fontSize = 14.sp)
            Icon(Icons.Filled.ArrowDropDown, null, tint = VsColors.Text, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(value) })
            }
        }
    }
}

@Composable
private fun StatusSequenceList(
    items: List<StatusItemEntity>,
    clipsById: Map<Long, ClipEntity>,
    running: Boolean,
    onReorder: (List<Long>) -> Unit,
    onImport: () -> Unit,
    onWriteText: () -> Unit,
    onEditText: (StatusItemEntity) -> Unit,
    onRemove: (StatusItemEntity) -> Unit,
    onOpen: (StatusItemEntity) -> Unit,
    onShareOne: (StatusItemEntity) -> Unit,
) {
    var localItems by remember(items) { mutableStateOf(items) }
    val latestItems by rememberUpdatedState(localItems)
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<Long, Int>() }
    val spacingPx = with(LocalDensity.current) { 10.dp.toPx() }

    LazyColumn(
        Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "import-top") {
            DashedActionButton(Icons.Filled.Image, "Importar da Galeria (Foto ou Vídeo)", onImport)
        }
        itemsIndexed(localItems, key = { _, it -> it.id }) { index, item ->
            val isDragging = draggingId == item.id
            Box(
                Modifier
                    .zIndex(if (isDragging) 2f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffset.roundToInt() else 0) }
                    .onGloballyPositioned { itemHeights[item.id] = it.size.height },
            ) {
                StatusItemRow(
                    item = item,
                    position = index + 1,
                    total = localItems.size,
                    clip = item.clipId?.let { clipsById[it] },
                    running = running,
                    dragging = isDragging,
                    dragHandleModifier = Modifier.pointerInput(item.id) {
                        detectDragGestures(
                            onDragStart = { draggingId = item.id; dragOffset = 0f },
                            onDragEnd = {
                                onReorder(latestItems.map { it.id })
                                draggingId = null
                                dragOffset = 0f
                            },
                            onDragCancel = {
                                onReorder(latestItems.map { it.id })
                                draggingId = null
                                dragOffset = 0f
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            dragOffset += dragAmount.y
                            val current = latestItems
                            val from = current.indexOfFirst { it.id == item.id }
                            if (from >= 0) {
                                val rowH = (itemHeights[item.id] ?: 220) + spacingPx
                                val shift = (dragOffset / rowH).roundToInt()
                                val to = (from + shift).coerceIn(0, current.lastIndex)
                                if (to != from) {
                                    val moved = current.toMutableList()
                                    moved.add(to, moved.removeAt(from))
                                    localItems = moved
                                    dragOffset -= (to - from) * rowH
                                }
                            }
                        }
                    },
                    onClick = { if (item.kind == StatusItemKind.TEXT) onEditText(item) else onOpen(item) },
                    onShare = { onShareOne(item) },
                    onRemove = { onRemove(item) },
                )
            }
        }
        if (localItems.isEmpty()) {
            item(key = "empty") {
                Text(
                    if (running) "Preparando os clipes…" else "Nenhum item ainda. Importa uma foto/vídeo ou escreve um status.",
                    color = VsColors.TextSecondary, modifier = Modifier.padding(24.dp),
                )
            }
        }
        item(key = "import-bottom") {
            DashedActionButton(Icons.Filled.Add, "Importar mais da Galeria (Foto ou Vídeo)", onImport)
        }
        item(key = "write-text") {
            DashedActionButton(Icons.Filled.Create, "Escrever Status (Texto)", onWriteText)
        }
        item(key = "bottom-space") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DashedActionButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().iosClickable(onClick = onClick).glass(RoundedCornerShape(16.dp)).padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = VsColors.Yellow, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = VsColors.Text, fontSize = 15.sp)
    }
}

@Composable
private fun StatusItemRow(
    item: StatusItemEntity,
    position: Int,
    total: Int,
    clip: ClipEntity?,
    running: Boolean,
    dragging: Boolean,
    dragHandleModifier: Modifier,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
) {
    val done = when (item.kind) {
        StatusItemKind.CLIP -> clip?.done == true
        else -> true
    }
    Row(
        Modifier.fillMaxWidth()
            .background(if (dragging) Color.White.copy(alpha = 0.10f) else Color.Transparent, RoundedCornerShape(16.dp))
            .iosClickable(onClick = onClick).glass(RoundedCornerShape(16.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Drag handle: six dots, like the reference.
        Box(dragHandleModifier.padding(horizontal = 2.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.DragHandle, "Arrastar pra reordenar", tint = VsColors.TextSecondary, modifier = Modifier.size(22.dp))
        }
        Text(Formatters.clipNumber(position, total), color = VsColors.Text, fontSize = 18.sp, modifier = Modifier.width(36.dp))
        Box(Modifier.width(104.dp).height(62.dp).clip(RoundedCornerShape(10.dp))) {
            when (item.kind) {
                StatusItemKind.CLIP -> VideoFrame(clip?.uri?.let(Uri::parse), -1L, Modifier.fillMaxSize())
                StatusItemKind.VIDEO -> VideoFrame(item.uri?.let(Uri::parse), -1L, Modifier.fillMaxSize())
                StatusItemKind.IMAGE -> GalleryImage(item.uri?.let(Uri::parse), Modifier.fillMaxSize())
                StatusItemKind.TEXT -> Box(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF9333EA)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        item.text.ifBlank { "Escreva um status…" },
                        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp),
                    )
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            when (item.kind) {
                StatusItemKind.CLIP -> {
                    Text(Formatters.clipLength(clip?.durationUs ?: 0), color = VsColors.Text, fontSize = 17.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(item.title.ifBlank { "Clip" }, color = VsColors.Text, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        if (done) Text(Formatters.size(clip?.sizeBytes ?: 0), color = VsColors.TextSecondary, fontSize = 13.sp)
                    }
                }
                StatusItemKind.VIDEO -> {
                    Text(if (item.durationUs > 0) Formatters.clipLength(item.durationUs) else "Vídeo", color = VsColors.Text, fontSize = 17.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(item.title, color = VsColors.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (item.sizeBytes > 0) Text(Formatters.size(item.sizeBytes), color = VsColors.TextSecondary, fontSize = 13.sp)
                    }
                    Text("Vídeo importado (Galeria)", color = VsColors.TextSecondary, fontSize = 12.sp)
                }
                StatusItemKind.IMAGE -> {
                    Text("Imagem importada", color = VsColors.Text, fontSize = 16.sp)
                    Text(item.title, color = VsColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("(Galeria)", color = VsColors.TextSecondary, fontSize = 12.sp)
                }
                StatusItemKind.TEXT -> {
                    Text("Status em texto", color = VsColors.Text, fontSize = 16.sp)
                    Text("Toca pra editar o texto", color = VsColors.TextSecondary, fontSize = 12.sp)
                }
            }
        }
        Box(
            Modifier.padding(start = 6.dp).size(38.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .iosClickable(onClick = onShare),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.IosShare, "Compartilhar este item", tint = VsColors.Yellow, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.padding(start = 6.dp).size(24.dp), contentAlignment = Alignment.Center) {
            if (done) {
                Icon(Icons.Filled.CheckCircle, "Pronto", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
            } else if (running) {
                CircularProgressIndicator(color = VsColors.Yellow, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)))
            }
        }
        Box(
            Modifier.padding(start = 2.dp).size(28.dp).clip(CircleShape).iosClickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, "Remover da lista", tint = VsColors.TextTertiary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun GalleryImage(uri: Uri?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        if (uri != null && bmp == null) {
            bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (bounds.outWidth / sample > 400 || bounds.outHeight / sample > 400) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
            }
        }
    }
    Box(modifier.background(Color(0xFF2A2E35)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.Image, null, tint = VsColors.TextSecondary, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun TextStatusDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escrever Status (Texto)") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Escreva um status…") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onSave(text) }) { Text("Salvar na lista") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

private fun formatSchedule(atMillis: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = atMillis }
    val time = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(target.time)
    val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val isTomorrow = tomorrow.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        tomorrow.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    return when {
        sameDay -> "Hoje às $time"
        isTomorrow -> "Amanhã às $time"
        else -> SimpleDateFormat("dd/MM 'às' HH:mm", Locale("pt", "BR")).format(target.time)
    }
}

private fun pickSchedule(context: android.content.Context, onPicked: (Long) -> Unit) {
    val now = Calendar.getInstance()
    DatePickerDialog(
        context,
        { _, year, month, day ->
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    val target = Calendar.getInstance().apply {
                        set(year, month, day, hour, minute, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (target.timeInMillis <= System.currentTimeMillis()) {
                        Toast.makeText(context, "Esse horário já passou. Escolhe um horário futuro.", Toast.LENGTH_LONG).show()
                    } else {
                        onPicked(target.timeInMillis)
                    }
                },
                now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true,
            ).show()
        },
        now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH),
    ).apply {
        datePicker.minDate = System.currentTimeMillis() - 60_000
        show()
    }
}

@Composable
private fun ClipRow(clip: ClipEntity, total: Int, isAudio: Boolean, running: Boolean, onClick: () -> Unit, onShare: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().iosClickable(enabled = clip.done, onClick = onClick).glass(RoundedCornerShape(16.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Formatters.clipNumber(clip.clipIndex, total), color = VsColors.Text, fontSize = 20.sp, modifier = Modifier.width(40.dp).padding(start = 4.dp))
        Box(Modifier.width(104.dp).height(62.dp).clip(RoundedCornerShape(10.dp))) {
            if (isAudio) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.GraphicEq, null, tint = VsColors.Yellow, modifier = Modifier.size(34.dp))
                }
            } else {
                VideoFrame(clip.uri?.let(Uri::parse), -1L, Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(Formatters.clipLength(clip.durationUs), color = VsColors.Text, fontSize = 18.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${if (isAudio) "Audio" else "Clip"} ${clip.clipIndex}", color = VsColors.Text, fontSize = 18.sp, modifier = Modifier.weight(1f))
                if (clip.done) Text(Formatters.size(clip.sizeBytes), color = VsColors.TextSecondary, fontSize = 14.sp)
            }
        }
        if (clip.done && clip.uri != null) {
            Box(
                Modifier.padding(start = 8.dp).size(38.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .iosClickable(onClick = onShare),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.IosShare, if (isAudio) "Share this audio" else "Share this clip", tint = VsColors.Yellow, modifier = Modifier.size(20.dp))
            }
        }
        Box(Modifier.padding(start = 8.dp, end = 4.dp).size(24.dp), contentAlignment = Alignment.Center) {
            if (clip.done) {
                Icon(Icons.Filled.CheckCircle, "Done", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
            } else if (running) {
                CircularProgressIndicator(color = VsColors.Yellow, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)))
            }
        }
    }
}
