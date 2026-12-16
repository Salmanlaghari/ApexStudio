package com.apexstudio.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.timeline.withCurrentTimelineAuthority
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal val Context.projectDataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_projects")

internal class CorruptProjectStoreException(cause: Exception) : IllegalStateException(
    "Saved project data is unreadable; the existing data was preserved and the change was not saved.",
    cause
)

/**
 * Persists [Project]s to DataStore using kotlinx-serialization JSON.
 *
 * The store is a single string key (`projects_json`) holding the
 * full list of projects as one JSON blob. This is intentionally
 * simple — no Room, no KSP, no schema migrations. A small app with
 * a handful of projects doesn't need a relational schema; the
 * editor reads / writes the blob atomically inside one
 * `prefs.edit { }` block so concurrent auto-saves are safe.
 *
 * `loadAll()` is exposed as a suspending Flow for the Home screen
 * to render a live list of saved projects, and as a synchronous
 * `loadAllNow()` for callers that already have a coroutine in
 * scope and want a one-shot read at startup.
 */
class ProjectRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val serializer = ListSerializer(Project.serializer())
    private val key = stringPreferencesKey("projects_json")

    // Previous valid blob, kept so a corrupt primary write can never
    // take every saved project with it (atomic versioned autosave).
    private val backupKey = stringPreferencesKey("projects_json_backup")

    /** Stream of saved projects, empty list if nothing stored yet. */
    fun loadAll(): Flow<List<Project>> = context.projectDataStore.data.map { prefs ->
        ProjectStoreRecovery.decodeWithFallback(prefs[key], prefs[backupKey]) { raw ->
            runCatching { decodeStrict(raw) }.getOrNull()
        } ?: emptyList()
    }

    /** Synchronous one-shot read for callers that can't suspend. */
    fun loadAllNow(): List<Project> = runBlocking { loadAll().first() }

    /** Look up a single project by id. Returns null if not found. */
    suspend fun findById(projectId: String): Project? =
        loadAll().first().firstOrNull { it.id == projectId }

    /** Insert or replace a project (matched by id). */
    suspend fun saveProject(project: Project) {
        val normalizedProject = project.withCurrentTimelineAuthority()
        context.projectDataStore.edit { prefs ->
            val current = decodeForMutation(prefs[key], prefs[backupKey]).toMutableList()
            val idx = current.indexOfFirst { it.id == normalizedProject.id }
            if (idx >= 0) {
                // The typed-timeline schema migrates independently from legacy
                // composition timing semantics; keep the existing timing marker.
                current[idx] = normalizedProject.copy(timingModelVersion = current[idx].timingModelVersion)
            } else {
                current.add(normalizedProject.copy(timingModelVersion = Project.CURRENT_TIMING_MODEL_VERSION))
            }
            rotateBackup(prefs)
            prefs[key] = json.encodeToString(serializer, current)
        }
    }

    /** Remove a project. No-op if not found. */
    suspend fun deleteProject(projectId: String) {
        context.projectDataStore.edit { prefs ->
            val current = decodeForMutation(prefs[key], prefs[backupKey]).toMutableList()
            current.removeAll { it.id == projectId }
            rotateBackup(prefs)
            prefs[key] = json.encodeToString(serializer, current)
        }
    }

    /**
     * Mutation decode: primary first, backup when the primary blob is
     * corrupt. Only when BOTH are unreadable do we refuse to overwrite
     * (preserving whatever bytes remain for manual recovery).
     */
    private fun decodeForMutation(raw: String?, backupRaw: String?): List<Project> {
        if (raw == null && backupRaw == null) return emptyList()
        return ProjectStoreRecovery.decodeWithFallback(raw, backupRaw) { candidate ->
            runCatching { decodeStrict(candidate) }.getOrNull()
        } ?: throw CorruptProjectStoreException(
            IllegalStateException("Primary and backup project data are both unreadable")
        )
    }

    /** Keep the last valid primary as the backup before overwriting it. */
    private fun rotateBackup(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        val next = ProjectStoreRecovery.nextBackupRaw(prefs[key], prefs[backupKey]) { candidate ->
            runCatching { decodeStrict(candidate) }.getOrNull()
        }
        if (next != null) prefs[backupKey] = next else prefs.remove(backupKey)
    }

    private fun decodeStrict(raw: String?): List<Project> {
        if (raw == null) return emptyList()
        return json.decodeFromString(serializer, raw).map { project ->
            runCatching { project.withCurrentTimelineAuthority() }.getOrDefault(project)
        }
    }

    internal fun decode(raw: String?): List<Project> = if (raw.isNullOrEmpty()) {
        emptyList()
    } else {
        try {
            json.decodeFromString(serializer, raw).map { project ->
                runCatching { project.withCurrentTimelineAuthority() }.getOrDefault(project)
            }
        } catch (e: Exception) {
            // Keep best-effort reads for existing callers; write paths use
            // decodeForMutation() and refuse to overwrite malformed data.
            emptyList()
        }
    }
}
