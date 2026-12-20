package com.videosplitter.core

/**
 * Colour looks for the "Efeitos" (effects) button. Each look is a 4x4 RGBA matrix in
 * column-major order, the layout Media3's RgbMatrix expects (applied to linear RGB in 0..1).
 */
enum class VideoEffect(val label: String) {
    NONE("Original"),
    MONO("B&W"),
    SEPIA("Sepia"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    FADE("Fade"),
    CINEMA("Cinema"),
    DRAMATIC("Dramático"),
    SUNSET("Pôr do sol"),
    OCEAN("Oceano"),
    ROSE("Rosé"),
    GOLDEN("Dourado"),
    NOIR("Noir"),
    RETRO("Retrô"),
    CYBER("Cyber"),
    PASTEL("Pastel"),
    VHS("VHS"),
    DREAM("Sonho"),
    MOODY("Moody"),
    TEAL_ORANGE("Teal & Laranja"),
    BLEACH("Bleach"),
    INFRARED("Infravermelho"),
    DUOTONE("Duotone"),
    FADED_FILM("Filme antigo"),
    POP("Pop"),
    MINT("Menta"),
    LAVENDER("Lavanda"),
    CHERRY("Cereja");
}

/** CapCut-style video animations (In), grouped by category like the reference. */
enum class VideoAnim(val label: String, val category: String) {
    NONE("None", "Trending"),
    INK_DROP("Ink Drop-In", "Trending"),
    FROSTY_FOCUS("Frosty Focus-In", "Trending"),
    MONO_FADE("Mono Fade", "Trending"),
    BOKEH("Bokeh", "Light"),
    FOG_BOKEH("Fog Bokeh", "Light"),
    SOFT_AWAKENING("Soft Awakening", "Basic"),
    EDGE_FADE("Edge Fade-In", "Basic"),
    ZOOM_IN("Zoom 1", "Basic"),
    PULSE("Pulse", "Basic"),
    FADE_IN("Fade-In", "Basic"),
    SLIDE_UP("Slide Up", "Basic"),
    SLIDE_LEFT("Slide Left", "Basic"),
    POP_IN("Pop-In", "Basic"),
    SPIN_IN("Spin-In", "3D"),
    FLIP_IN("Flip-In", "3D"),
    TILT_IN("Tilt-In", "3D"),
    GLITCH_IN("Glitch-In", "Glitch"),
    RGB_SPLIT("RGB Split", "Glitch"),
    SHAKE_IN("Shake-In", "Vibration"),
    ROCK_VERTICALLY("Rock Vertically", "Vibration"),
    FLASHY_LIFT("Flashy Lift-In", "Vibration"),
    FOCUS_SNAP("Focus Snap", "Vibration"),
    STORM_FLASH("Storm Flash", "Vibration"),
    LEFT_CRASH("Leftward Crash-In", "Vibration"),
    RIGHT_CRASH("Rightward Crash-In", "Vibration"),
    STRIP_WIPE("Strip Wipe In", "Mask"),
    CIRCLE_OPEN("Circle Open", "Mask"),
    INK_MASK("Ink Mask", "Mask"),
    LIGHT_LEAK("Light Leak", "Light"),
    GOLDEN_FLASH("Golden Flash", "Light"),
}

object ColorMatrices {

    /** Row-major 3x3 colour transform plus nothing else; converted to column-major 4x4. */
    private fun fromRows(r: FloatArray, g: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        r[0], g[0], b[0], 0f,
        r[1], g[1], b[1], 0f,
        r[2], g[2], b[2], 0f,
        0f, 0f, 0f, 1f,
    )

    fun identity(): FloatArray = fromRows(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, 0f, 1f))

    /** Saturation matrix (s = 0 grey, 1 unchanged, >1 more colourful), Rec.709 luma weights. */
    fun saturation(s: Float): FloatArray {
        val lr = 0.2126f; val lg = 0.7152f; val lb = 0.0722f
        val ir = (1 - s) * lr; val ig = (1 - s) * lg; val ib = (1 - s) * lb
        return fromRows(
            floatArrayOf(ir + s, ig, ib),
            floatArrayOf(ir, ig + s, ib),
            floatArrayOf(ir, ig, ib + s),
        )
    }

    fun forEffect(effect: VideoEffect): FloatArray = when (effect) {
        VideoEffect.NONE -> identity()
        VideoEffect.MONO -> saturation(0f)
        VideoEffect.SEPIA -> fromRows(
            floatArrayOf(0.393f, 0.769f, 0.189f),
            floatArrayOf(0.349f, 0.686f, 0.168f),
            floatArrayOf(0.272f, 0.534f, 0.131f),
        )
        VideoEffect.VIVID -> saturation(1.45f)
        VideoEffect.WARM -> fromRows(floatArrayOf(1.10f, 0f, 0f), floatArrayOf(0f, 1.02f, 0f), floatArrayOf(0f, 0f, 0.88f))
        VideoEffect.COOL -> fromRows(floatArrayOf(0.90f, 0f, 0f), floatArrayOf(0f, 1.0f, 0f), floatArrayOf(0f, 0f, 1.12f))
        VideoEffect.FADE -> multiply(saturation(0.6f), fromRows(floatArrayOf(0.9f, 0f, 0f), floatArrayOf(0f, 0.9f, 0f), floatArrayOf(0f, 0f, 0.9f)))
        VideoEffect.CINEMA -> multiply(saturation(0.85f), fromRows(floatArrayOf(0.96f, 0.04f, 0f), floatArrayOf(0f, 1.0f, 0.02f), floatArrayOf(0.02f, 0f, 1.08f)))
        VideoEffect.DRAMATIC -> multiply(saturation(1.25f), fromRows(floatArrayOf(1.12f, 0f, 0f), floatArrayOf(0f, 1.08f, 0f), floatArrayOf(0f, 0f, 1.12f)))
        VideoEffect.SUNSET -> multiply(saturation(1.2f), fromRows(floatArrayOf(1.18f, 0.05f, 0f), floatArrayOf(0.02f, 0.98f, 0f), floatArrayOf(0f, 0f, 0.78f)))
        VideoEffect.OCEAN -> multiply(saturation(1.15f), fromRows(floatArrayOf(0.82f, 0f, 0.05f), floatArrayOf(0f, 1.05f, 0.05f), floatArrayOf(0.05f, 0.05f, 1.18f)))
        VideoEffect.ROSE -> multiply(saturation(1.1f), fromRows(floatArrayOf(1.12f, 0f, 0.04f), floatArrayOf(0.03f, 0.94f, 0.02f), floatArrayOf(0.02f, 0f, 1.05f)))
        VideoEffect.GOLDEN -> multiply(saturation(1.15f), fromRows(floatArrayOf(1.15f, 0.06f, 0f), floatArrayOf(0.02f, 1.04f, 0f), floatArrayOf(0f, 0f, 0.82f)))
        VideoEffect.NOIR -> multiply(saturation(0f), fromRows(floatArrayOf(1.18f, 0f, 0f), floatArrayOf(0f, 1.18f, 0f), floatArrayOf(0f, 0f, 1.18f)))
        VideoEffect.RETRO -> multiply(saturation(0.75f), fromRows(floatArrayOf(1.08f, 0.08f, 0f), floatArrayOf(0.04f, 0.98f, 0.02f), floatArrayOf(0f, 0.04f, 0.85f)))
        VideoEffect.CYBER -> multiply(saturation(1.5f), fromRows(floatArrayOf(1.05f, 0f, 0.12f), floatArrayOf(0f, 1.08f, 0.08f), floatArrayOf(0.12f, 0f, 1.2f)))
        VideoEffect.PASTEL -> multiply(saturation(0.55f), fromRows(floatArrayOf(1.04f, 0.03f, 0.03f), floatArrayOf(0.03f, 1.04f, 0.03f), floatArrayOf(0.03f, 0.03f, 1.06f)))
        VideoEffect.VHS -> multiply(saturation(0.8f), fromRows(floatArrayOf(1.05f, 0.08f, 0.10f), floatArrayOf(0.05f, 0.95f, 0.08f), floatArrayOf(0.12f, 0.05f, 1.10f)))
        VideoEffect.DREAM -> multiply(saturation(0.7f), fromRows(floatArrayOf(1.06f, 0.05f, 0.08f), floatArrayOf(0.03f, 1.02f, 0.05f), floatArrayOf(0.08f, 0.05f, 1.10f)))
        VideoEffect.MOODY -> multiply(saturation(0.65f), fromRows(floatArrayOf(0.88f, 0f, 0.03f), floatArrayOf(0f, 0.92f, 0.03f), floatArrayOf(0.03f, 0f, 1.05f)))
        VideoEffect.TEAL_ORANGE -> multiply(saturation(1.2f), fromRows(floatArrayOf(1.12f, 0.04f, 0f), floatArrayOf(0f, 1.02f, 0.06f), floatArrayOf(0f, 0.10f, 1.08f)))
        VideoEffect.BLEACH -> multiply(saturation(0.35f), fromRows(floatArrayOf(1.15f, 0f, 0f), floatArrayOf(0f, 1.15f, 0f), floatArrayOf(0f, 0f, 1.15f)))
        VideoEffect.INFRARED -> fromRows(floatArrayOf(0.2f, 0.9f, 0.4f), floatArrayOf(0.9f, 0.2f, 0.2f), floatArrayOf(0.3f, 0.3f, 0.9f))
        VideoEffect.DUOTONE -> multiply(saturation(0f), fromRows(floatArrayOf(0.75f, 0.25f, 0.35f), floatArrayOf(0.35f, 0.55f, 0.55f), floatArrayOf(0.85f, 0.45f, 0.25f)))
        VideoEffect.FADED_FILM -> multiply(saturation(0.6f), fromRows(floatArrayOf(1.02f, 0.06f, 0.02f), floatArrayOf(0.04f, 0.96f, 0.03f), floatArrayOf(0.02f, 0.05f, 0.88f)))
        VideoEffect.POP -> multiply(saturation(1.7f), fromRows(floatArrayOf(1.08f, 0f, 0.05f), floatArrayOf(0f, 1.08f, 0f), floatArrayOf(0.05f, 0f, 1.08f)))
        VideoEffect.MINT -> multiply(saturation(0.9f), fromRows(floatArrayOf(0.88f, 0.05f, 0.03f), floatArrayOf(0.03f, 1.10f, 0.05f), floatArrayOf(0.03f, 0.08f, 1.02f)))
        VideoEffect.LAVENDER -> multiply(saturation(0.85f), fromRows(floatArrayOf(1.02f, 0.03f, 0.10f), floatArrayOf(0.03f, 0.95f, 0.08f), floatArrayOf(0.10f, 0.05f, 1.15f)))
        VideoEffect.CHERRY -> multiply(saturation(1.3f), fromRows(floatArrayOf(1.18f, 0f, 0.06f), floatArrayOf(0.04f, 0.90f, 0.02f), floatArrayOf(0.06f, 0f, 1.02f)))
    }

    /** Column-major 4x4 multiply: result = a * b (b is applied first). */
    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0 until 4) for (row in 0 until 4) {
            var sum = 0f
            for (k in 0 until 4) sum += a[k * 4 + row] * b[col * 4 + k]
            out[col * 4 + row] = sum
        }
        return out
    }

    /** Applies a column-major matrix to an RGB colour (for tests and the live preview). */
    fun apply(m: FloatArray, rgb: FloatArray): FloatArray = FloatArray(3) { row ->
        (m[0 * 4 + row] * rgb[0] + m[1 * 4 + row] * rgb[1] + m[2 * 4 + row] * rgb[2]).coerceIn(0f, 1f)
    }

    /** Android ColorMatrix (row-major 4x5, 0..255 offsets) for the Compose preview of a look. */
    fun toAndroidColorMatrix(m: FloatArray): FloatArray = floatArrayOf(
        m[0], m[4], m[8], 0f, 0f,
        m[1], m[5], m[9], 0f, 0f,
        m[2], m[6], m[10], 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** "Ajustes" sliders. Ranges match Media3's Brightness/Contrast (-1..1) and HSL saturation (-100..100). */
data class Adjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
) {
    val isNeutral: Boolean get() = brightness == 0f && contrast == 0f && saturation == 0f
}
