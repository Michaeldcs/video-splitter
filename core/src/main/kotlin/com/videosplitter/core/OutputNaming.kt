package com.videosplitter.core

/**
 * Output folders and file names. Every source video gets its own folder under
 * Movies/Video Splitter (audio under Music/Video Splitter). Clip files use the
 * "Perform_Split_" prefix described in the study report, followed by the clip number.
 */
object OutputNaming {
    const val APP_FOLDER = "Video Splitter"
    const val SPLIT_PREFIX = "Perform_Split_"
    const val SIZE_PREFIX = "Perform_Split_Size_"
    const val AUDIO_PREFIX = "Audio_"

    private val illegal = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

    /** A safe folder name from the source file name ("My trip.mp4" -> "My trip"). */
    fun folderName(displayName: String, fallback: String = "Video"): String {
        val base = displayName.substringBeforeLast('.', displayName)
        val clean = base.replace(illegal, "_").trim().trim('.').take(60)
        return clean.ifBlank { fallback }
    }

    /** Make [name] unique among [existing] by appending " (2)", " (3)" … */
    fun unique(name: String, existing: Set<String>): String {
        if (name !in existing) return name
        var i = 2
        while ("$name ($i)" in existing) i++
        return "$name ($i)"
    }

    fun clipFileName(index: Int, total: Int, bySize: Boolean = false, extension: String = "mp4"): String {
        val prefix = if (bySize) SIZE_PREFIX else SPLIT_PREFIX
        return prefix + Formatters.clipNumber(index, total) + "." + extension
    }

    fun audioFileName(baseName: String, index: Int, total: Int, format: AudioFormat): String {
        val base = folderName(baseName, "Audio")
        return if (total <= 1) "$base.${format.extension}"
        else "${base}_$AUDIO_PREFIX${Formatters.clipNumber(index, total)}.${format.extension}"
    }

    fun videoRelativePath(folder: String) = "Movies/$APP_FOLDER/$folder"
    fun audioRelativePath(folder: String) = "Music/$APP_FOLDER/$folder"
}
