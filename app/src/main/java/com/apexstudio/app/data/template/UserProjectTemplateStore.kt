package com.apexstudio.app.data.template

import android.content.Context
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.ProjectAudioEffects
import com.apexstudio.app.domain.model.SpeedCurve
import com.apexstudio.app.domain.model.TextOverlay
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One reusable clip slot captured from a user project. */
@Serializable
data class TemplateClipSlot(
    val label: String,
    val type: ClipType = ClipType.VIDEO,
    val durationMs: Long,
    val timelineOffsetMs: Long = 0L,
    val speedMultiplier: Float = 1f,
    val speedCurve: SpeedCurve = SpeedCurve.LINEAR,
    val filterId: String? = null,
    val filterIntensity: Float = 1f,
    val textOverlays: List<TextOverlay> = emptyList(),
)

/** One reusable audio track slot captured from a user project. */
@Serializable
data class TemplateAudioSlot(
    val name: String,
    val volume: Float = 0.75f,
    val isMuted: Boolean = false,
)

/**
 * Full user-authored project template saved in app-private storage.
 *
 * Captures the project's timing, slot structure, speed/filter recipe, text
 * overlays, transitions, and audio effects so applying it produces a fresh,
 * completely editable [Project] whose media slots can be replaced with the
 * user's own clips.
 */
@Serializable
data class UserProjectTemplate(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val resolution: String = "1080P",
    val fps: Int = 30,
    val durationMs: Long,
    val videoAspectRatio: Float? = null,
    val lastTransitionType: String? = null,
    val lastTransitionDurationMs: Long = 500L,
    val clipSlots: List<TemplateClipSlot> = emptyList(),
    val audioSlots: List<TemplateAudioSlot> = emptyList(),
    val audioEffects: ProjectAudioEffects = ProjectAudioEffects(),
)

object UserProjectTemplateStore {
    private const val DIR_NAME = "user_project_templates"
    private const val MAX_TEMPLATES = 50

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private fun storeDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    /** Capture a reusable template snapshot from [project] with a validated [rawName]. */
    fun captureFrom(
        project: Project,
        rawName: String,
        id: String = UUID.randomUUID().toString(),
        nowMs: Long = System.currentTimeMillis(),
    ): UserProjectTemplate {
        val cleanName = rawName.trim().ifBlank { "${project.name.ifBlank { "Untitled" }} Template" }.take(60)
        val slots = project.clips.mapIndexed { idx, clip ->
            val effectiveDuration = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(100L)
            TemplateClipSlot(
                label = clip.name.ifBlank { "Clip ${idx + 1}" },
                type = clip.type,
                durationMs = effectiveDuration,
                timelineOffsetMs = clip.timelineOffsetMs.coerceAtLeast(0L),
                speedMultiplier = clip.speedMultiplier.takeIf { it.isFinite() && it > 0f } ?: 1f,
                speedCurve = clip.speedCurve,
                textOverlays = clip.textOverlays.map { it.copy(id = "tpl_txt_${idx}_${it.id}") },
            )
        }
        val audioSlots = project.audioTracks.map { track ->
            TemplateAudioSlot(
                name = track.name.ifBlank { "Audio" },
                volume = track.volume.coerceIn(0f, 1f),
                isMuted = track.isMuted,
            )
        }
        val totalMs = maxOf(
            project.durationMs.coerceAtLeast(0L),
            slots.maxOfOrNull { it.timelineOffsetMs + it.durationMs } ?: 0L,
        )
        return UserProjectTemplate(
            id = id,
            name = cleanName,
            createdAtMs = nowMs,
            resolution = project.resolution,
            fps = project.fps,
            durationMs = totalMs,
            videoAspectRatio = project.videoAspectRatio,
            lastTransitionType = project.lastTransitionType,
            lastTransitionDurationMs = project.lastTransitionDurationMs,
            clipSlots = slots,
            audioSlots = audioSlots,
            audioEffects = project.audioEffects,
        )
    }

    /**
     * Instantiate [template] as a fresh, fully editable [Project].
     *
     * Media URIs remain empty placeholders unless the caller supplies
     * [replacementUris] matching each slot index; existing project overlays,
     * speeds, timing, and audio effects are carried over with new IDs.
     */
    fun toEditableProject(
        template: UserProjectTemplate,
        replacementUris: List<String> = emptyList(),
        idProvider: () -> String = { UUID.randomUUID().toString() },
        nowMs: Long = System.currentTimeMillis(),
    ): Project {
        val clips = template.clipSlots.mapIndexed { idx, slot ->
            val newClipId = idProvider()
            val uri = replacementUris.getOrNull(idx)?.trim().orEmpty()
            MediaClip(
                id = newClipId,
                name = slot.label,
                uri = uri,
                durationMs = slot.durationMs.coerceAtLeast(100L),
                trimStartMs = 0L,
                trimEndMs = slot.durationMs.coerceAtLeast(100L),
                trackIndex = 0,
                type = slot.type,
                timelineOffsetMs = slot.timelineOffsetMs.coerceAtLeast(0L),
                speedMultiplier = slot.speedMultiplier.takeIf { it.isFinite() && it > 0f } ?: 1f,
                speedCurve = slot.speedCurve,
                textOverlays = slot.textOverlays.map { ov -> ov.copy(id = idProvider()) },
            )
        }
        val audioTracks = template.audioSlots.map { slot ->
            AudioTrack(
                id = idProvider(),
                name = slot.name,
                uri = "",
                volume = slot.volume.coerceIn(0f, 1f),
                isMuted = slot.isMuted,
            )
        }
        val totalMs = maxOf(
            template.durationMs.coerceAtLeast(0L),
            clips.maxOfOrNull { it.timelineOffsetMs + (it.trimEndMs - it.trimStartMs) } ?: 0L,
        )
        return Project(
            id = idProvider(),
            name = template.name,
            durationMs = totalMs,
            resolution = template.resolution,
            fps = template.fps,
            clips = clips,
            audioTracks = audioTracks,
            lastTransitionType = template.lastTransitionType,
            lastTransitionDurationMs = template.lastTransitionDurationMs,
            transitions = emptyList<ClipTransition>(),
            videoAspectRatio = template.videoAspectRatio,
            lastEditedMs = nowMs,
            audioEffects = template.audioEffects,
        )
    }

    fun encode(template: UserProjectTemplate): String =
        json.encodeToString(UserProjectTemplate.serializer(), template)

    fun decode(raw: String): UserProjectTemplate =
        json.decodeFromString(UserProjectTemplate.serializer(), raw)

    fun saveToDir(dir: File, template: UserProjectTemplate): File {
        dir.mkdirs()
        val safeId = template.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank { UUID.randomUUID().toString() }
        val file = File(dir, "$safeId.json")
        file.writeText(encode(template), Charsets.UTF_8)
        // Keep newest MAX_TEMPLATES files to bound disk usage.
        val all = dir.listFiles { f -> f.isFile && f.extension == "json" }?.sortedByDescending { it.lastModified() }.orEmpty()
        all.drop(MAX_TEMPLATES).forEach { it.delete() }
        return file
    }

    fun listFromDir(dir: File): List<UserProjectTemplate> {
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.extension == "json" }
            .orEmpty()
            .mapNotNull { file -> runCatching { decode(file.readText(Charsets.UTF_8)) }.getOrNull() }
            .sortedByDescending { it.createdAtMs }
    }

    fun deleteFromDir(dir: File, templateId: String): Boolean {
        val safeId = templateId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
        val file = File(dir, "$safeId.json")
        return file.exists() && file.delete()
    }

    fun save(context: Context, template: UserProjectTemplate): File = saveToDir(storeDir(context), template)
    fun list(context: Context): List<UserProjectTemplate> = listFromDir(storeDir(context))
    fun delete(context: Context, templateId: String): Boolean = deleteFromDir(storeDir(context), templateId)
}
