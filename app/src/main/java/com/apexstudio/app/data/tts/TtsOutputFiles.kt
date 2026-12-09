package com.apexstudio.app.data.tts

import java.io.File

/**
 * Storage layout for generated voiceovers: always under filesDir
 * (never cacheDir — cache eviction would silently break timeline
 * references), in a per-project subdirectory so a future project
 * delete can remove them with one deleteRecursively().
 */
object TtsOutputFiles {

    const val ROOT_DIR_NAME = "tts_voiceovers"

    /** Project ids are user/UUID strings; keep only filesystem-safe chars. */
    fun sanitizeProjectId(raw: String?): String {
        val cleaned = raw?.replace(Regex("[^A-Za-z0-9_-]"), "_")?.trim('_').orEmpty()
        return cleaned
    }

    fun directory(filesDir: File, projectId: String?): File {
        val root = File(filesDir, ROOT_DIR_NAME)
        val sanitized = sanitizeProjectId(projectId)
        return if (sanitized.isEmpty()) root else File(root, sanitized)
    }

    /** Unique, user-text-free file name: no collisions on regenerate. */
    fun newFile(dir: File, nowMs: Long, uniqueSuffix: String): File =
        File(dir, "tts_${nowMs}_$uniqueSuffix.wav")
}
