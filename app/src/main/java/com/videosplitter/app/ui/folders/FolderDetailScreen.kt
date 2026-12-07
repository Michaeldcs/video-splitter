package com.videosplitter.app.ui.folders

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.videosplitter.app.data.ClipEntity
import com.videosplitter.app.data.JobKind
import com.videosplitter.app.data.audioOptions
import com.videosplitter.app.ui.components.VideoFrame
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.app.util.openExternally
import com.videosplitter.app.util.shareAll
import com.videosplitter.app.util.shareOne
import com.videosplitter.core.Formatters
import com.videosplitter.core.JobStatus

@Composable
fun FolderDetailScreen(jobId: Long, onBack: () -> Unit) {
    val vm: FolderDetailViewModel = viewModel(
        key = "folder$jobId",
        factory = remember(jobId) { viewModelFactory { initializer { FolderDetailViewModel(jobId) } } },
    )
    val job by vm.job.collectAsStateWithLifecycle()
    val clips by vm.clips.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isAudio = job?.kind == JobKind.AUDIO
    val mime = if (isAudio) job?.audioOptions()?.format?.mimeType ?: "audio/*" else "video/mp4"
    val doneUris = clips.filter { it.done && it.uri != null }.map { Uri.parse(it.uri) }

    Column(Modifier.fillMaxSize()) {
        // Header: "< Video 1 • 1h (100 Clips)   [Share All]"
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
                        if (j != null) append(" • ${Formatters.compact(j.durationUs)} (${j.totalClips} ${if (isAudio) "Files" else "Clips"})")
                    }
                },
                color = VsColors.Text, fontSize = 20.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            Row(
                Modifier.iosClickable(enabled = doneUris.isNotEmpty()) { shareAll(context, doneUris, mime) }
                    .glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Share All", color = if (doneUris.isEmpty()) VsColors.TextTertiary else VsColors.Text, fontSize = 15.sp)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.IosShare, null, tint = VsColors.Text, modifier = Modifier.size(18.dp))
            }
        }
        job?.let { j ->
            Text(
                "Saved in ${if (isAudio) "Music" else "Movies"}/Video Splitter/${j.folderName}",
                color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
            )
        }
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(clips, key = { it.id }) { clip ->
                ClipRow(
                    clip, total = clips.size, isAudio = isAudio,
                    running = job?.status == JobStatus.RUNNING,
                    onClick = { clip.uri?.let { openExternally(context, Uri.parse(it), mime) } },
                    onShare = { clip.uri?.let { shareOne(context, Uri.parse(it), mime, if (isAudio) "Share audio ${clip.clipIndex}" else "Share clip ${clip.clipIndex}") } },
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
            // Share just this clip / audio piece (Share All stays at the top).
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
