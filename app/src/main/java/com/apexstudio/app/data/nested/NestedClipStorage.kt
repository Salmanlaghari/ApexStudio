package com.apexstudio.app.data.nested

import java.io.File

/**
 * Where rendered nested-clip files live for one project, and orphan
 * collection. Mirrors `FreezeFrameStorage`.
 *
 * App-private internal storage: filesDir/projects/<projectId>/nested.
 * Never cacheDir — a cache clear or low-storage eviction must not break
 * saved projects that reference a rendered nest.
 */
object NestedClipStorage {
    const val DIRECTORY_NAME = "nested"

    fun directory(filesDir: File, projectId: String): File =
        File(File(File(filesDir, "projects"), projectId), DIRECTORY_NAME)

    fun renderedFile(directory: File, fileName: String): File = File(directory, fileName)

    /**
     * Deletes files in [directory] whose name is not in
     * [referencedFileNames]. Returns the names of the deleted files.
     * Called on project save; callers include undo/redo snapshots in the
     * referenced set so a redo can still restore its nested clip.
     */
    fun collectOrphans(directory: File, referencedFileNames: Set<String>): List<String> {
        if (!directory.isDirectory) return emptyList()
        val deleted = mutableListOf<String>()
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in referencedFileNames && file.delete()) {
                deleted += file.name
            }
        }
        return deleted
    }
}
