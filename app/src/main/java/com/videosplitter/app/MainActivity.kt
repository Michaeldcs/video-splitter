package com.videosplitter.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.animation.doOnEnd
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.videosplitter.app.ui.VideoSplitterRoot
import com.videosplitter.app.ui.theme.VideoSplitterTheme
import com.videosplitter.app.work.ExportNotifications

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // Launch effect, part 1: the icon on the system splash zooms up and fades out
        // (iOS-style "open from icon"), revealing the animated logo splash drawn in Compose.
        splash.setOnExitAnimationListener { provider ->
            val ease = PathInterpolator(0.32f, 0.72f, 0f, 1f)
            val icon: View = provider.iconView
            val root: View = provider.view
            val set = AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, 1.6f),
                    ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, 1.6f),
                    ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0f),
                    ObjectAnimator.ofFloat(root, View.ALPHA, 1f, 0f),
                )
                duration = 380
                interpolator = ease
            }
            set.doOnEnd { provider.remove() }
            set.start()
        }
        handleIntent(intent)
        val showSplash = savedInstanceState == null
        setContent {
            VideoSplitterTheme {
                VideoSplitterRoot(showSplash = showSplash)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val jobId = intent.getLongExtra(ExportNotifications.EXTRA_OPEN_JOB, -1L)
        if (jobId > 0) {
            AppGraph.pendingOpenJob.value = jobId
            return
        }
        if (intent.getBooleanExtra(ExportNotifications.EXTRA_OPEN_FOLDERS, false)) {
            AppGraph.pendingOpenJob.value = 0L // 0 = the folder list
            return
        }
        val shared: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        if (shared.isNotEmpty()) {
            shared.forEach { uri ->
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            AppGraph.pendingSelection.value = shared
            AppGraph.sharedIntoApp.value = true
        }
    }
}
