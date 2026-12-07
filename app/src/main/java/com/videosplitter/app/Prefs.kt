package com.videosplitter.app

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** User settings (SharedPreferences, observable). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _keepFinished = MutableStateFlow(sp.getBoolean(KEY_KEEP, true))
    /** On cancel, keep the clips that were already finished. */
    val keepFinishedOnCancel: StateFlow<Boolean> = _keepFinished

    private val _defaultResolution = MutableStateFlow(sp.getString(KEY_RES, "Original") ?: "Original")
    val defaultResolution: StateFlow<String> = _defaultResolution

    private val _haptics = MutableStateFlow(sp.getBoolean(KEY_HAPTICS, true))
    val haptics: StateFlow<Boolean> = _haptics

    private val _queueCardSeen = MutableStateFlow(sp.getLong(KEY_QUEUE_SEEN, 0L))
    /** finishedAt of the last export batch whose "100%" card was already shown on Home. */
    val queueCardSeenUntil: StateFlow<Long> = _queueCardSeen
    fun setQueueCardSeenUntil(v: Long) { sp.edit { putLong(KEY_QUEUE_SEEN, v) }; _queueCardSeen.value = v }

    fun setKeepFinished(v: Boolean) { sp.edit { putBoolean(KEY_KEEP, v) }; _keepFinished.value = v }
    fun setDefaultResolution(v: String) { sp.edit { putString(KEY_RES, v) }; _defaultResolution.value = v }
    fun setHaptics(v: Boolean) { sp.edit { putBoolean(KEY_HAPTICS, v) }; _haptics.value = v }

    private companion object {
        const val KEY_KEEP = "keep_finished"
        const val KEY_RES = "default_resolution"
        const val KEY_HAPTICS = "haptics"
        const val KEY_QUEUE_SEEN = "queue_card_seen_until"
    }
}
