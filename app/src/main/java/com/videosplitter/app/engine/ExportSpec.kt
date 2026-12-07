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
    /** 1-based number shown in the circle at the top, or null when the counter is off. */
    val clipNumber: Int? = null,
) {
    val isEmpty: Boolean get() = layers.isEmpty() && clipNumber == null
}

data class LookSpec(
    val effect: VideoEffect = VideoEffect.NONE,
    val adjustments: Adjustments = Adjustments(),
) {
    val isNeutral: Boolean get() = effect == VideoEffect.NONE && adjustments.isNeutral
}
