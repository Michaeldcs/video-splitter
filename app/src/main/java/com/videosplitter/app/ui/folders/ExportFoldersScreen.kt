package com.videosplitter.app.ui.folders

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videosplitter.app.data.ExportJobEntity
import com.videosplitter.app.ui.components.TopBar
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.core.Formatters
import com.videosplitter.core.JobStatus
import com.videosplitter.core.QueueMath

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExportFoldersScreen(
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (Long) -> Unit,
    vm: FoldersViewModel = viewModel(),
) {
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<ExportJobEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Export Folders", onBack = onBack, onSettings = onSettings)
        if (jobs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No folders yet.\nSplit a video or extract audio to see it here.", color = VsColors.TextSecondary, fontSize = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(jobs, key = { it.id }) { job ->
                    FolderRow(job, modifier = Modifier.animateItem(), onClick = { onOpen(job.id) }, onLongClick = { menuFor = job })
                }
            }
        }
    }

    menuFor?.let { job -> FolderMenu(job, vm, onDismiss = { menuFor = null }, onOpen = { onOpen(job.id) }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(job: ExportJobEntity, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val p = job.toProgress()
    val running = job.status == JobStatus.RUNNING
    val fraction by animateFloatAsState(if (running) p.fraction else 0f, tween(500), label = "fill")
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .glass(shape)
            .animateContentSize(),
    ) {
        if (running) {
            // lighter glass fill showing the export progress, like the mockup
            Box(
                Modifier.matchParentSize().drawBehind {
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.22f))),
                        size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
                    )
                },
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(job.label, color = VsColors.Text, fontSize = 24.sp)
                val subtitle = when {
                    job.status == JobStatus.RUNNING -> "(${p.totalClips} Clips) - Exporting..."
                    job.status == JobStatus.FAILED -> "Failed - ${job.errorMessage ?: "tap and hold for options"}"
                    else -> QueueMath.folderSubtitle(p)
                }
                Text(
                    subtitle + if (job.status == JobStatus.COMPLETED) " ✅" else "",
                    color = if (job.status == JobStatus.FAILED) VsColors.Danger else VsColors.TextSecondary,
                    fontSize = 16.sp, maxLines = 2,
                )
                Text(job.displayName, color = VsColors.TextTertiary, fontSize = 12.sp, maxLines = 1)
            }
            if (running) Text(Formatters.percent(p.fraction), color = VsColors.Text, fontSize = 18.sp)
        }
    }
}

@Composable
private fun FolderMenu(job: ExportJobEntity, vm: FoldersViewModel, onDismiss: () -> Unit, onOpen: () -> Unit) {
    var confirmCancel by remember { mutableStateOf(false) }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = Color(0xFF2A2D34),
            title = { Text("Cancel ${job.label}?", color = VsColors.Text) },
            text = { Text("Keep the clips that are already finished?", color = VsColors.TextSecondary) },
            confirmButton = { TextButton(onClick = { vm.cancel(job.id, keepFinished = true); onDismiss() }) { Text("Keep finished", color = VsColors.Yellow) } },
            dismissButton = { TextButton(onClick = { vm.cancel(job.id, keepFinished = false); onDismiss() }) { Text("Delete all", color = VsColors.Danger) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF2A2D34),
        title = { Text(job.label, color = VsColors.Text) },
        text = {
            Column {
                MenuItem("Open") { onOpen(); onDismiss() }
                if (job.status.isActive) MenuItem("Cancel export") { confirmCancel = true }
                if (job.status == JobStatus.FAILED || job.status == JobStatus.CANCELLED) MenuItem("Retry (finished clips are kept)") { vm.retry(job.id); onDismiss() }
                MenuItem("Delete folder and files", VsColors.Danger) { vm.delete(job.id); onDismiss() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = VsColors.TextSecondary) } },
    )
}

@Composable
private fun MenuItem(text: String, color: Color = VsColors.Text, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, color = color, fontSize = 16.sp, modifier = Modifier.fillMaxWidth())
    }
}
