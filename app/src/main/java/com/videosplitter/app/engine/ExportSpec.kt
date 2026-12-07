package com.videosplitter.app.engine

import com.videosplitter.core.Adjustments
import com.videosplitter.core.OverlayLayer
import com.videosplitter.core.VideoEffect

/**
 * Everything burnt into an exported clip: the user's layers (text in shapes, emoji, photos,
 * transparent PNG logos) at their normalised positions, plus the optional clip-number circle.
 */
data class OverlaySpec(
    val layers: List<OverlayLayer> = emptyList(),
    /** 1-based number of the clip being rendered (used by Number layers: "parte 2" -> "parte 3"…). */
    val clipNumber: Int? = null,
    /** Old fixed circle at the top centre (revision 2); the Number tool replaces it. */
    val counterCircle: Boolean = false,
) {
    val isEmpty: Boolean get() = layers.isEmpty() && !counterCircle
}

data class LookSpec(
    val effect: VideoEffect = VideoEffect.NONE,
    val adjustments: Adjustments = Adjustments(),
) {
    val isNeutral: Boolean get() = effect == VideoEffect.NONE && adjustments.isNeutral
}
