package com.videosplitter.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Keeps read access to picked videos so the background export still works after a restart. */
fun persistRead(context: Context, uris: List<Uri>) {
    uris.forEach { uri ->
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
}

val VideoOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)

/** System photo picker (no storage permission needed), several videos at once. */
@Composable
fun rememberMultiVideoPicker(onPicked: (List<Uri>) -> Unit): ManagedActivityResultLauncher<PickVisualMediaRequest, List<Uri>> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) {
            persistRead(context, uris)
            onPicked(uris)
        }
    }
}

@Composable
fun rememberSingleVideoPicker(onPicked: (Uri) -> Unit): ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            persistRead(context, listOf(uri))
            onPicked(uri)
        }
    }
}
