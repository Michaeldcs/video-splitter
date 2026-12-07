package com.videosplitter.app.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videosplitter.app.AppGraph
import com.videosplitter.app.BuildConfig
import com.videosplitter.app.R
import com.videosplitter.app.ui.components.GlassCard
import com.videosplitter.app.ui.components.GlassPill
import com.videosplitter.app.ui.components.SectionLabel
import com.videosplitter.app.ui.components.TopBar
import com.videosplitter.app.ui.theme.VsColors
import com.videosplitter.core.Resolution

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val prefs = AppGraph.prefs
    val keep by prefs.keepFinishedOnCancel.collectAsState()
    val res by prefs.defaultResolution.collectAsState()

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Settings", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.app_logo), null, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Video Splitter", color = VsColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = VsColors.TextSecondary, fontSize = 14.sp)
                        Text("Free. No ads, no subscriptions, no account.", color = VsColors.Yellow, fontSize = 13.sp)
                    }
                }
            }

            SectionLabel("Default resolution", Modifier.padding(top = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Resolution.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { r -> GlassPill(r.label, r.label == res, Modifier.weight(1f)) { prefs.setDefaultResolution(r.label) } }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Keep finished clips on cancel", color = VsColors.Text, fontSize = 16.sp)
                        Text("Used by the Cancel button on the notification", color = VsColors.TextTertiary, fontSize = 12.sp)
                    }
                    Switch(keep, prefs::setKeepFinished, colors = SwitchDefaults.colors(checkedTrackColor = VsColors.Success, checkedThumbColor = Color.White))
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Where files are saved", color = VsColors.Text, fontSize = 16.sp)
                    Text("Video clips: Movies/Video Splitter/<video name>\nAudio: Music/Video Splitter/<video name> (Audio)", color = VsColors.TextSecondary, fontSize = 13.sp)
                    Text("Splitting runs in the background: you can leave the app while it works.", color = VsColors.TextTertiary, fontSize = 12.sp)
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Open-source libraries", color = VsColors.Text, fontSize = 16.sp)
                    Text(
                        "AndroidX (Compose, Room, WorkManager, Navigation, Media3 ExoPlayer/Transformer) — Apache 2.0\n" +
                            "Haze (glass blur) by Chris Banes — Apache 2.0\n" +
                            "jump3r (Java port of LAME, MP3 encoder) — LGPL 2.1\n" +
                            "Kotlin & kotlinx.coroutines — Apache 2.0",
                        color = VsColors.TextSecondary, fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
