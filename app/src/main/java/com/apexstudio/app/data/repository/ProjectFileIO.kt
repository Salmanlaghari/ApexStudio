package com.apexstudio.app.data.repository

import com.apexstudio.app.domain.model.Project
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    private const val MANIFEST_CAP_BYTES = 256 * 1024
    private const val PROJECT_CAP_BYTES = 32 * 1024 * 1024
    private const val MAX_ENTRIES = 32

    /** Reads one zip entry with a hard size cap (zip-bomb defence). */
    private fun readEntryBounded(zip: ZipInputStream, capBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = zip.read(chunk)
            if (n < 0) break
            total += n
            if (total > capBytes) throw IllegalStateException("zip entry exceeds size limit")
            out.write(chunk, 0, n)
        }
        return out.toByteArray()
    }

    fun readZip(input: InputStream): ImportResult {
        var manifestText: String? = null
        var projectText: String? = null
        try {
            ZipInputStream(input).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                var entryCount = 0
                while (entry != null) {
                    if (++entryCount > MAX_ENTRIES) throw IllegalStateException("too many zip entries")
                    when (entry.name) {
                        "manifest.json" -> manifestText = readEntryBounded(zip, MANIFEST_CAP_BYTES).toString(Charsets.UTF_8)
                        "project.json" -> projectText = readEntryBounded(zip, PROJECT_CAP_BYTES).toString(Charsets.UTF_8)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: IllegalStateException) {
            return ImportResult.Error("Project file is too large")
        } catch (e: Exception) {
            return ImportResult.Error("Not a valid .apexproj file")
        }
        val mText = manifestText ?: return ImportResult.Error("Missing manifest — not an .apexproj file")
        val pText = projectText ?: return ImportResult.Error("Missing project data")
        // Envelope fields must be present, not defaulted (same rule as
        // .apexpreset): a manifest of {} is not a project file.
        val manifestRoot = try {
            json.parseToJsonElement(mText) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return ImportResult.Error("Corrupt manifest")
        if ((manifestRoot["format"] as? JsonPrimitive)?.content != FORMAT) {
            return ImportResult.Error("Not an ApexStudio project file")
        }
        val manifestVersion = (manifestRoot["version"] as? JsonPrimitive)?.content?.toIntOrNull()
            ?: return ImportResult.Error("Project file has no version")
        if (manifestVersion < 1) return ImportResult.Error("Invalid project file version $manifestVersion")
        if (manifestVersion > VERSION) {
            return ImportResult.Error("Project file version $manifestVersion is newer than this app supports")
        }
        val manifest = try {
            json.decodeFromString(Manifest.serializer(), mText)
        } catch (e: Exception) {
            return ImportResult.Error("Corrupt manifest")
        }
        val project = try {
            json.decodeFromString(Project.serializer(), pText)
        } catch (e: Exception) {
            return ImportResult.Error("Corrupt project data")
        }
        // Cross-check: the manifest must describe THIS project payload.
        if (manifest.projectId != project.id) {
            return ImportResult.Error("Manifest does not match the project data")
        }
        if (manifest.mediaRefs.toSet() != mediaRefsOf(project).toSet()) {
            return ImportResult.Error("Manifest media list does not match the project data")
        }
        val imported = project.copy(
            id = UUID.randomUUID().toString(),
            lastEditedMs = System.currentTimeMillis()
        )
        return ImportResult.Ok(imported, mediaRefsOf(imported))
    }
}
