package com.videosplitter.app.ui.audio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videosplitter.app.AppGraph
import com.videosplitter.app.media.VideoInfo
import com.videosplitter.app.media.VideoProbe
import com.videosplitter.core.AudioEstimate
import com.videosplitter.core.AudioFormat
import com.videosplitter.core.AudioMath
import com.videosplitter.core.AudioOptions
import com.videosplitter.core.AudioQuality
import com.videosplitter.core.AudioSplit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AudioUiState(
    val video: VideoInfo? = null,
    val loading: Boolean = false,
    val format: AudioFormat = AudioFormat.MP3,
    val quality: AudioQuality = AudioQuality.K256,
    val splitIntoSegments: Boolean = false,
    val intervalSeconds: Int = 60,
    val exporting: Boolean = false,
    val error: String? = null,
) {
    val options: AudioOptions
        get() = AudioOptions(format, quality, if (splitIntoSegments) AudioSplit.Segments(intervalSeconds) else AudioSplit.Whole)

    val estimate: AudioEstimate?
        get() = video?.let { AudioMath.estimate(it.durationUs, options, it.audioSampleRate, it.audioChannels) }
}

class ExtractAudioViewModel : ViewModel() {
    private val _state = MutableStateFlow(AudioUiState())
    val state: StateFlow<AudioUiState> = _state

    init {
        AppGraph.pendingSelection.value.firstOrNull()?.let { setVideo(it) }
        AppGraph.pendingSelection.value = emptyList()
    }

    fun setVideo(uri: Uri) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { VideoProbe.probe(AppGraph.appContext, uri) }
            _state.update {
                it.copy(
                    video = info.takeIf { v -> v.durationUs > 0 },
                    loading = false,
                    error = when {
                        info.durationUs <= 0 -> "This file could not be read as a video."
                        !info.hasAudio -> "This video has no audio track."
                        else -> null
                    },
                )
            }
        }
    }

    fun setFormat(f: AudioFormat) = _state.update { it.copy(format = f) }
    fun setQuality(q: AudioQuality) = _state.update { it.copy(quality = q) }
    fun setSplit(segments: Boolean) = _state.update { it.copy(splitIntoSegments = segments) }
    fun intervalUp() = _state.update { it.copy(intervalSeconds = AudioMath.nextInterval(it.intervalSeconds)) }
    fun intervalDown() = _state.update { it.copy(intervalSeconds = AudioMath.previousInterval(it.intervalSeconds)) }

    fun export(onDone: (Long) -> Unit) {
        val s = _state.value
        val v = s.video ?: return
        if (!v.hasAudio || s.exporting) return
        _state.update { it.copy(exporting = true) }
        viewModelScope.launch {
            val id = AppGraph.repository.enqueueAudio(v, s.options)
            _state.update { it.copy(exporting = false) }
            onDone(id)
        }
    }
}
