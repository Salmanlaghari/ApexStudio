package com.apexstudio.app.data.repository

import com.apexstudio.app.domain.model.Project
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * `.apexproj` project files (Beyond-Nova Phase 2): a ZIP holding
 * - `project.json`  — the full [Project] in the same kotlinx JSON the
 *   DataStore uses, so an exported project re-imports losslessly, and
 * - `manifest.json` — format tag, version, project name and the list
 *   of media references the project points at.
 *
 * Media is REFERENCED, never embedded (project files stay small and
 * shareable). The import result reports every referenced media URI so
 * missing media is surfaced to the user honestly — an imported project
 * whose source files live on another phone opens with its structure,
 * text, markers and edits intact, and the missing clips are listed in
 * the import report instead of failing silently.
 */
object ProjectFileIO {

    const val FORMAT = "apexproj"
    const val VERSION = 1

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class Manifest(
        val format: String = FORMAT,
        val version: Int = VERSION,
        val app: String = "ApexStudio",
        val projectId: String = "",
        val projectName: String = "",
        val exportedAtMs: Long = 0L,
        val mediaRefs: List<String> = emptyList()
    )

    /** Every external media reference a project depends on. */
    fun mediaRefsOf(project: Project): List<String> =
        (project.clips.map { it.uri } + project.audioTracks.map { it.uri })
            .filter { it.isNotBlank() }
            .distinct()

    fun writeZip(project: Project, out: OutputStream) {
        val manifest = Manifest(
            projectId = project.id,
            projectName = project.name,
            exportedAtMs = System.currentTimeMillis(),
            mediaRefs = mediaRefsOf(project)
        )
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(json.encodeToString(Manifest.serializer(), manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(json.encodeToString(Project.serializer(), project).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    sealed class ImportResult {
        data class Ok(val project: Project, val mediaRefs: List<String>) : ImportResult()
        data class Error(val reason: String) : ImportResult()
    }

    /**
     * Parses an `.apexproj` stream. On success the project is returned
     * with a FRESH id (import always creates a new project, never
     * overwrites) and a refreshed edit timestamp.
     */
    fun readZip(input: InputStream): ImportResult {
        var manifestText: String? = null
        var projectText: String? = null
        try {
            ZipInputStream(input).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "manifest.json" -> manifestText = zip.readBytes().toString(Charsets.UTF_8)
                        "project.json" -> projectText = zip.readBytes().toString(Charsets.UTF_8)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            return ImportResult.Error("Not a valid .apexproj file")
        }
        val mText = manifestText ?: return ImportResult.Error("Missing manifest — not an .apexproj file")
        val pText = projectText ?: return ImportResult.Error("Missing project data")
        val manifest = try {
            json.decodeFromString(Manifest.serializer(), mText)
        } catch (e: Exception) {
            return ImportResult.Error("Corrupt manifest")
        }
        if (manifest.format != FORMAT) return ImportResult.Error("Not an ApexStudio project file")
        if (manifest.version > VERSION) {
            return ImportResult.Error("Project file version ${manifest.version} is newer than this app supports")
        }
        val project = try {
            json.decodeFromString(Project.serializer(), pText)
        } catch (e: Exception) {
            return ImportResult.Error("Corrupt project data")
        }
        val imported = project.copy(
            id = UUID.randomUUID().toString(),
            lastEditedMs = System.currentTimeMillis()
        )
        return ImportResult.Ok(imported, mediaRefsOf(imported))
    }
}
