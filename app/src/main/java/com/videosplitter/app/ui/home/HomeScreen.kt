package com.videosplitter.app.ui.home

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videosplitter.app.AppGraph
import com.videosplitter.app.ui.components.GlassCard
import com.videosplitter.app.ui.components.GlassRow
import com.videosplitter.app.ui.components.ProgressRing
import com.videosplitter.app.ui.components.TopBar
import com.videosplitter.app.ui.components.VideoFileTypes
import com.videosplitter.app.ui.components.VideoFrame
import com.videosplitter.app.ui.components.VideoOnly
import com.videosplitter.app.ui.components.YellowChevron
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.components.rememberMultiVideoFilePicker
import com.videosplitter.app.ui.components.rememberMultiVideoPicker
import com.videosplitter.app.ui.components.rememberSingleVideoFilePicker
import com.videosplitter.app.ui.components.rememberSingleVideoPicker
import com.videosplitter.app.ui.theme.VsColors
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onSplit: () -> Unit,
    onAudio: () -> Unit,
    onFolders: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onSettings: () -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val pickForSplit = rememberMultiVideoPicker { uris ->
        AppGraph.pendingSelection.value = uris
        onSplit()
    }
    val pickForAudio = rememberSingleVideoPicker { uri ->
        AppGraph.pendingSelection.value = listOf(uri)
        onAudio()
    }
    val pickFilesForSplit = rememberMultiVideoFilePicker { uris ->
        AppGraph.pendingSelection.value = uris
        onSplit()
    }
    val pickFileForAudio = rememberSingleVideoFilePicker { uri ->
        AppGraph.pendingSelection.value = listOf(uri)
        onAudio()
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Video Splitter", onSettings = onSettings)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BigActionCard(
                    title = "Split / Cut Video",
                    subtitle = "Import from Gallery",
                    modifier = Modifier.weight(1f),
                    onClick = { pickForSplit.launch(VideoOnly) },
                ) {
                    Icon(Icons.Filled.VideoCall, contentDescription = null, tint = VsColors.Yellow, modifier = Modifier.size(84.dp))
                }
                BigActionCard(
                    title = "Video to Audio",
                    subtitle = "Extract Audio",
                    modifier = Modifier.weight(1f),
                    onClick = { pickForAudio.launch(VideoOnly) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = VsColors.Yellow, modifier = Modifier.size(58.dp))
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = VsColors.Yellow, modifier = Modifier.size(52.dp).offset(x = (-10).dp))
                    }
                }
            }

            GlassRow(onClick = { pickForSplit.launch(VideoOnly) }) {
                Text("Multi-Video Batch Processing", color = VsColors.Text, fontSize = 19.sp, modifier = Modifier.weight(1f))
                YellowChevron()
            }

            GlassRow(onClick = { pickFilesForSplit.launch(VideoFileTypes) }) {
                Column(Modifier.weight(1f)) {
                    Text("📁 Buscar nos arquivos do telefone", color = VsColors.Text, fontSize = 19.sp)
                    Text("Downloads e pastas • filmes longos", color = VsColors.TextTertiary, fontSize = 14.sp)
                }
                YellowChevron()
            }

            GlassRow(onClick = { pickFileForAudio.launch(VideoFileTypes) }) {
                Column(Modifier.weight(1f)) {
                    Text("📁 Arquivos para extrair áudio", color = VsColors.Text, fontSize = 19.sp)
                    Text("Escolher direto das pastas do telefone", color = VsColors.TextTertiary, fontSize = 14.sp)
                }
                YellowChevron()
            }

            // Export Queue: only while exporting; at 100% it stays ~5 s, then slides away.
            LaunchedEffect(state.showQueueCard, state.hasActive, state.batchFinishedAt) {
                if (state.showQueueCard && !state.hasActive && state.batchFinishedAt > 0L) {
                    delay(5_000)
                    vm.dismissQueueCard(state.batchFinishedAt)
                }
            }
            AnimatedVisibility(
                visible = state.showQueueCard,
                enter = fadeIn(tween(250)) + expandVertically(tween(300)),
                exit = fadeOut(tween(300)) + shrinkVertically(tween(350)),
            ) {
            GlassCard(onClick = onFolders, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(state.queueFraction)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            buildAnnotatedString {
                                append("Export Queue ")
                                withStyle(SpanStyle(color = VsColors.TextTertiary)) {
                                    val n = state.queue.size
                                    append(if (n == 1) "(1 Video)" else "($n Videos)")
                                }
                            },
                            color = VsColors.Text, fontSize = 19.sp,
                        )
                        Text(state.currentLine, color = VsColors.Text, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
                        Text(state.completingLine, color = VsColors.TextTertiary, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            }

            // Rascunhos salvos
            val draftContext = androidx.compose.ui.platform.LocalContext.current
            var drafts by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(com.videosplitter.app.data.Drafts.list(draftContext))
            }
            if (drafts.isNotEmpty()) {
                Text("📝 Rascunhos", color = VsColors.Text, fontSize = 19.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                drafts.forEach { d ->
                    GlassCard(onClick = {
                        AppGraph.pendingDraft.value = d
                        onSplit()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.title, color = VsColors.Text, fontSize = 16.sp, maxLines = 1)
                                Text(
                                    "${d.pointsUs.size + 1} partes • " +
                                        java.text.SimpleDateFormat("dd/MM HH:mm").format(java.util.Date(d.timeMs)),
                                    color = VsColors.TextTertiary, fontSize = 13.sp,
                                )
                            }
                            Text("▶ Abrir", color = VsColors.Yellow, fontSize = 14.sp)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                "↗ Compartilhar", color = VsColors.Text, fontSize = 14.sp,
                                modifier = Modifier.iosClickable {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "video/*"
                                        putExtra(android.content.Intent.EXTRA_STREAM, Uri.parse(d.uri))
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    draftContext.startActivity(android.content.Intent.createChooser(send, "Compartilhar"))
                                },
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                "🗑 Deletar", color = Color(0xFFFF453A), fontSize = 14.sp,
                                modifier = Modifier.iosClickable {
                                    com.videosplitter.app.data.Drafts.delete(draftContext, d.id)
                                    drafts = com.videosplitter.app.data.Drafts.list(draftContext)
                                },
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("All Projects & Folders", color = VsColors.Text, fontSize = 19.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
                Row(
                    Modifier
                        .iosClickable(onClick = onFolders)
                        .glass(RoundedCornerShape(50))
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("View All Folders", color = VsColors.Text, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    YellowChevron(24.dp)
                }
            }

            GlassCard(onClick = onFolders, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = VsColors.Yellow, modifier = Modifier.size(76.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Project Folders", color = VsColors.Text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Explore all processed video\n& audio splits • ${state.folderCount} ${if (state.folderCount == 1) "Folder" else "Folders"}",
                                color = VsColors.TextTertiary, fontSize = 15.sp,
                            )
                        }
                    }
                    if (state.latestClips.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.latestClips.forEach { clip ->
                                StackedThumb(clip.uri?.let(Uri::parse), onClick = { onOpenFolder(clip.jobId) })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun BigActionCard(
    title: String,
    subtitle: String,
    modifier: Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    GlassCard(modifier = modifier.aspectRatio(0.88f), onClick = onClick) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.height(96.dp), contentAlignment = Alignment.Center) { icon() }
            Spacer(Modifier.height(12.dp))
            Text(title, color = VsColors.Text, fontSize = 18.sp, maxLines = 1)
            Text(subtitle, color = VsColors.TextTertiary, fontSize = 14.sp, maxLines = 1)
        }
    }
}

/** A clip thumbnail drawn like a small stack of photos. */
@Composable
private fun StackedThumb(uri: Uri?, onClick: () -> Unit) {
    Box(Modifier.width(96.dp).height(66.dp).iosClickable(onClick = onClick)) {
        Box(
            Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.10f)),
        )
        Box(
            Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.16f)),
        )
        VideoFrame(
            uri, -1L,
            Modifier.padding(top = 8.dp).fillMaxSize().clip(RoundedCornerShape(8.dp)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(8.dp)),
        )
    }
}
