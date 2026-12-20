package com.videosplitter.app.data

import android.content.Context

data class Draft(
    val id: Long, val timeMs: Long, val uri: String, val title: String,
    val pointsUs: List<Long>, val deleted: Set<Int>, val insertions: String,
    val durationSeconds: Double,
)

/** Rascunhos: saved edits, so leaving the app never loses the work. */
object Drafts {
    private fun prefs(c: Context) = c.getSharedPreferences("drafts", Context.MODE_PRIVATE)

    fun list(c: Context): List<Draft> =
        prefs(c).getString("all", "").orEmpty().lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 8) null else Draft(
                id = p[0].toLongOrNull() ?: return@mapNotNull null,
                timeMs = p[1].toLongOrNull() ?: 0L,
                uri = p[2], title = p[3],
                pointsUs = p[4].split(",").mapNotNull { it.toLongOrNull() },
                deleted = p[5].split(",").mapNotNull { it.toIntOrNull() }.toSet(),
                insertions = p[6],
                durationSeconds = p[7].toDoubleOrNull() ?: 30.0,
            )
        }.sortedByDescending { it.timeMs }

    fun save(c: Context, d: Draft) {
        val all = list(c).filter { it.uri != d.uri } + d
        prefs(c).edit().putString("all", all.joinToString("\n") { x ->
            listOf(
                x.id.toString(), x.timeMs.toString(), x.uri,
                x.title.replace("\t", " ").replace("\n", " "),
                x.pointsUs.joinToString(","), x.deleted.joinToString(","),
                x.insertions.replace("\t", " ").replace("\n", " "),
                x.durationSeconds.toString(),
            ).joinToString("\t")
        }).apply()
    }

    fun delete(c: Context, id: Long) {
        val all = list(c).filter { it.id != id }
        prefs(c).edit().putString("all", all.joinToString("\n") { x ->
            listOf(x.id.toString(), x.timeMs.toString(), x.uri, x.title,
                x.pointsUs.joinToString(","), x.deleted.joinToString(","), x.insertions,
                x.durationSeconds.toString()).joinToString("\t")
        }).apply()
    }
}
