package com.videosplitter.app.ui.audio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videosplitter.app.ui.components.GlassCard
import com.videosplitter.app.ui.components.GlassPill
import com.videosplitter.app.ui.components.GlassSegmented
import com.videosplitter.app.ui.components.SectionLabel
import com.videosplitter.app.ui.components.TextAction
import com.videosplitter.app.ui.components.TopBar
import com.videosplitter.app.ui.components.VideoFileTypes
import com.videosplitter.app.ui.components.VideoFrame
import com.videosplitter.app.ui.components.VideoOnly
import com.videosplitter.app.ui.components.YellowButton
import com.videosplitter.app.ui.components.glass
import com.videosplitter.app.ui.components.iosClickable
import com.videosplitter.app.ui.components.rememberExportPermissionGate
import com.videosplitter.app.ui.components.rememberSingleVideoFilePicker
import com.videosplitter.app.ui.components.rememberSingleVideoPicker
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.app.util.openExternally
import com.videosplitter.core.AudioFormat
import com.videosplitter.core.AudioQuality
import com.videosplitter.core.Formatters

@Composable
fun ExtractAudioScreen(
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onExported: (Long) -> Unit,
    vm: ExtractAudioViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberSingleVideoPicker { vm.setVideo(it) }
    val filePicker = rememberSingleVideoFilePicker { vm.setVideo(it) }
    val gate = rememberExportPermissionGate()

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Extract Audio", subtitle = "Video to ${state.format.label}", onBack = onBack, onSettings = onSettings)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPill("🖼 Galeria", false, Modifier.weight(1f)) { picker.launch(VideoOnly) }
                GlassPill("📁 Arquivos do telefone", true, Modifier.weight(1.35f)) { filePicker.launch(VideoFileTypes) }
            }
            // Selected video card (tap to choose another)
            GlassCard(onClick = { picker.launch(VideoOnly) }, modifier = Modifier.fillMaxWidth()) {
                val v = state.video
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(150.dp).height(96.dp).clip(RoundedCornerShape(14.dp))) {
                            VideoFrame(v?.uri, (v?.durationUs ?: 0L) / 3, Modifier.fillMaxSize())
                            if (v != null) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp).clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.5f)).iosClickable { openExternally(context, v.uri, "video/*") },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                            }
                            if (state.loading) CircularProgressIndicator(color = VsColors.Yellow, modifier = Modifier.align(Alignment.Center).size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Selected:", color = VsColors.TextTertiary, fontSize = 15.sp)
                            Text(
                                if (v == null) "Tap to choose" else "Video 1 • ${Formatters.compact(v.durationUs)}",
                                color = VsColors.Text, fontSize = 20.sp, maxLines = 1,
                            )
                            if (v != null) Text(Formatters.size(v.sizeBytes), color = VsColors.TextTertiary, fontSize = 15.sp)
                        }
                    }
                    if (v != null) {
                        Text(
                            "Duration: ${Formatters.longDuration(v.durationUs)}",
                            color = VsColors.TextSecondary, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }

            SectionLabel("Output Format", Modifier.padding(top = 6.dp))
            GlassSegmented(AudioFormat.entries, state.format, { it.label }) { vm.setFormat(it) }

            SectionLabel("Audio Quality", Modifier.padding(top = 4.dp))
            GlassSegmented(
                AudioQuality.entries, state.quality, { it.label },
                sublabel = { if (it == AudioQuality.K320) "(High Quality)" else null },
                enabled = state.format != AudioFormat.WAV,
            ) { vm.setQuality(it) }
            if (state.format == AudioFormat.WAV) {
                Text("WAV is uncompressed (16-bit PCM), so the quality setting is not used.", color = VsColors.TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
            }

            SectionLabel("Split & Crop Options (Optional)", Modifier.padding(top = 4.dp))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SegmentChoice("Extract whole audio", !state.splitIntoSegments, Modifier.weight(1f)) { vm.setSplit(false) }
                    SegmentChoice("Split into segments", state.splitIntoSegments, Modifier.weight(1f)) { vm.setSplit(true) }
                }
                AnimatedVisibility(state.splitIntoSegments) {
                    Row(
                        Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Interval: ", color = VsColors.TextSecondary, fontSize = 17.sp)
                        Text(Formatters.clipLength(state.intervalSeconds * 1_000_000L), color = VsColors.Text, fontSize = 17.sp)
                        Column(Modifier.padding(start = 8.dp)) {
                            Icon(Icons.Filled.KeyboardArrowUp, "Longer", tint = VsColors.TextSecondary, modifier = Modifier.size(22.dp).iosClickable { vm.intervalUp() })
                            Icon(Icons.Filled.KeyboardArrowDown, "Shorter", tint = VsColors.TextSecondary, modifier = Modifier.size(22.dp).iosClickable { vm.intervalDown() })
                        }
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
                Column {
                    Text("Estimate Output:", color = VsColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    val e = state.estimate
                    Text(
                        if (e == null) "Choose a video" else {
                            val clips = if (e.clipCount == 1) "1 Audio File" else "${e.clipCount} Audio Clips"
                            "$clips • ~${Formatters.size(e.totalBytes)} total"
                        },
                        color = VsColors.TextSecondary, fontSize = 18.sp,
                    )
                }
            }
            state.error?.let { Text(it, color = VsColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp)) }
            Spacer(Modifier.height(4.dp))
            YellowButton("EXTRACT AUDIO", enabled = state.video?.hasAudio == true && !state.exporting) {
                gate { vm.export(onExported) }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextAction("Cancel", color = VsColors.Yellow, onClick = onBack) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SegmentChoice(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .iosClickable(onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) VsColors.Text else VsColors.TextSecondary, fontSize = 16.sp, maxLines = 1)
    }
}
