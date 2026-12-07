package com.videosplitter.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.videosplitter.app.AppGraph
import com.videosplitter.app.ui.audio.ExtractAudioScreen
import com.videosplitter.app.ui.components.GlassBackground
import com.videosplitter.app.ui.folders.ExportFoldersScreen
import com.videosplitter.app.ui.folders.FolderDetailScreen
import com.videosplitter.app.ui.home.HomeScreen
import com.videosplitter.app.ui.nav.IosTransitions
import com.videosplitter.app.ui.settings.SettingsScreen
import com.videosplitter.app.ui.splash.LaunchSplash
import com.videosplitter.app.ui.split.SplitScreen

object Routes {
    const val HOME = "home"
    const val SPLIT = "split"
    const val AUDIO = "audio"
    const val FOLDERS = "folders"
    const val FOLDER = "folder/{id}"
    const val SETTINGS = "settings"
    fun folder(id: Long) = "folder/$id"
}

@Composable
fun VideoSplitterRoot(showSplash: Boolean) {
    var splashVisible by rememberSaveable { mutableStateOf(showSplash) }
    val homeScale = remember { Animatable(if (showSplash) 0.92f else 1f) }
    val homeAlpha = remember { Animatable(if (showSplash) 0f else 1f) }
    val nav = rememberNavController()

    // Notification taps and "share to Video Splitter".
    val openJob by AppGraph.pendingOpenJob.collectAsState()
    val shared by AppGraph.sharedIntoApp.collectAsState()
    LaunchedEffect(openJob) {
        val id = openJob ?: return@LaunchedEffect
        AppGraph.pendingOpenJob.value = null
        nav.navigate(if (id > 0) Routes.folder(id) else Routes.FOLDERS) { launchSingleTop = true }
    }
    LaunchedEffect(shared) {
        if (shared) {
            AppGraph.sharedIntoApp.value = false
            nav.navigate(Routes.SPLIT) { launchSingleTop = true }
        }
    }

    GlassBackground {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = homeScale.value; scaleY = homeScale.value; alpha = homeAlpha.value },
        ) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                enterTransition = IosTransitions.push,
                exitTransition = IosTransitions.pushExit,
                popEnterTransition = IosTransitions.popEnter,
                popExitTransition = IosTransitions.popExit,
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onSplit = { nav.navigate(Routes.SPLIT) },
                        onAudio = { nav.navigate(Routes.AUDIO) },
                        onFolders = { nav.navigate(Routes.FOLDERS) },
                        onOpenFolder = { nav.navigate(Routes.folder(it)) },
                        onSettings = { nav.navigate(Routes.SETTINGS) },
                    )
                }
                composable(Routes.SPLIT) {
                    SplitScreen(
                        onBack = { nav.popBackStack() },
                        onSettings = { nav.navigate(Routes.SETTINGS) },
                        onExported = {
                            nav.navigate(Routes.FOLDERS) { popUpTo(Routes.HOME) }
                        },
                    )
                }
                composable(Routes.AUDIO) {
                    ExtractAudioScreen(
                        onBack = { nav.popBackStack() },
                        onSettings = { nav.navigate(Routes.SETTINGS) },
                        onExported = { id -> nav.navigate(Routes.folder(id)) { popUpTo(Routes.HOME) } },
                    )
                }
                composable(Routes.FOLDERS) {
                    ExportFoldersScreen(
                        onBack = { nav.popBackStack() },
                        onSettings = { nav.navigate(Routes.SETTINGS) },
                        onOpen = { nav.navigate(Routes.folder(it)) },
                    )
                }
                composable(Routes.FOLDER, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    FolderDetailScreen(jobId = entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(onBack = { nav.popBackStack() })
                }
            }
        }
        if (splashVisible) {
            LaunchSplash(onFinished = { splashVisible = false })
        }
    }
    LaunchedEffect(Unit) {
        if (homeAlpha.value < 1f) {
            // Home zooms in while the splash logo zooms out (starts a little before it ends).
            kotlinx.coroutines.delay(950)
            kotlinx.coroutines.coroutineScope {
                kotlinx.coroutines.launch { homeScale.animateTo(1f, tween(560, easing = IosTransitions.IosEase)) }
                kotlinx.coroutines.launch { homeAlpha.animateTo(1f, tween(460)) }
            }
        }
    }
}
