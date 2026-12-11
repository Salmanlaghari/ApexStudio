package com.apexstudio.app.data.community

import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.megapack.MegaPresetIO
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * ApexStudio Community — users share templates / effects / colour looks
 * they made, other users download and apply them (Prince, 11 Dec 2026).
 *
 * Safety by construction: an upload is DATA, never code. The payload is
 * exactly one `.apexpreset` envelope (see [MegaPresetIO]) — keyframes,
 * grade deltas and ids of built-in effects. It is validated with the
 * same strict decoder as file import, size-capped, and on download its
 * preset id is rewritten so a community item can never shadow a shipped
 * preset or another import (the #391 rule).
 */
enum class CommunityCategory(val label: String, val mega: MegaCategory?) {
    TEMPLATES("Templates", null),
    EFFECTS("Effects", MegaCategory.EFFECTS),
    COLOUR("Colour", MegaCategory.CCS),
    TEXT("Text", MegaCategory.TEXTS),
    SHAKES("Shakes", MegaCategory.SHAKES),
    TRANSITIONS("Transitions", MegaCategory.TRANSITIONS),
    FRAMES("Frames", MegaCategory.FRAMES);

    companion object {
        fun of(preset: MegaPreset): CommunityCategory = when (preset.category) {
            MegaCategory.EFFECTS -> EFFECTS
            MegaCategory.CCS -> COLOUR
            MegaCategory.TEXTS -> TEXT
            MegaCategory.SHAKES -> SHAKES
            MegaCategory.TRANSITIONS -> TRANSITIONS
            MegaCategory.FRAMES -> FRAMES
        }
        fun fromName(name: String): CommunityCategory =
            entries.firstOrNull { it.name == name } ?: TEMPLATES
    }
}

enum class CommunityStatus { PENDING, APPROVED, REJECTED, REMOVED, LOCAL_ONLY }

@Serializable
data class CommunityItem(
    val id: String,
    val title: String,
    val description: String = "",
    val category: String = CommunityCategory.TEMPLATES.name,
    val authorId: String,
    val authorName: String,
    /** One `.apexpreset` envelope as JSON text. Data only, never code. */
    val payloadJson: String,
    val likeCount: Int = 0,
    val downloadCount: Int = 0,
    val createdAtMs: Long = 0L,
    val status: String = CommunityStatus.PENDING.name,
    /** True for the honest ApexStudio starter picks shown before the server is live. */
    val isStarterPick: Boolean = false
) {
    val communityCategory: CommunityCategory get() = CommunityCategory.fromName(category)
    val statusEnum: CommunityStatus
        get() = runCatching { CommunityStatus.valueOf(status) }.getOrDefault(CommunityStatus.PENDING)
}

enum class ReportReason(val label: String) {
    INAPPROPRIATE("Inappropriate or offensive"),
    COPYRIGHT("Copied / copyrighted work"),
    SPAM("Spam or misleading"),
    BROKEN("Broken — does not work"),
    OTHER("Something else")
}

@Serializable
data class CommunityReport(
    val id: String = UUID.randomUUID().toString(),
    val itemId: String,
    val reporterId: String,
    val reason: String,
    val note: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

/** Result of an upload/download/report action, with a plain-language message. */
sealed class CommunityResult {
    data class Ok(val message: String) : CommunityResult()
    data class Error(val message: String) : CommunityResult()
}

/**
 * The community backend. Two implementations sit behind this interface:
 * [SupabaseCommunityRepository] (live server, once Prince creates the
 * free Supabase project and adds its keys) and
 * [LocalCommunityRepository] (on-device starter catalogue + the user's
 * own uploads, used until then — the UI says so plainly).
 */
interface CommunityRepository {
    /** True when items really come from / go to other users. */
    val isLive: Boolean

    suspend fun browse(category: CommunityCategory?, query: String): List<CommunityItem>
    suspend fun myUploads(): List<CommunityItem>
    suspend fun upload(item: CommunityItem): CommunityResult
    suspend fun deleteUpload(itemId: String): CommunityResult
    suspend fun setLiked(itemId: String, liked: Boolean): CommunityResult
    suspend fun likedIds(): Set<String>
    suspend fun report(report: CommunityReport): CommunityResult
    suspend fun blockedAuthorIds(): Set<String>
    suspend fun setAuthorBlocked(authorId: String, blocked: Boolean): CommunityResult
}

object CommunityValidation {
    const val MAX_TITLE = 60
    const val MAX_DESCRIPTION = 300
    const val MAX_AUTHOR_NAME = 40
    /** Payload cap: a preset envelope is small JSON; 256 KB is generous. */
    const val MAX_PAYLOAD_BYTES = 256 * 1024
    /** Upload rate limit per device (also enforced server-side by RLS). */
    const val MAX_UPLOADS_PER_DAY = 10

    private val shippedIds: Set<String> by lazy { MegaPack.presets.mapTo(HashSet()) { it.id } }

    /** Returns a plain-language problem, or null when the upload is fine. */
    fun uploadProblem(title: String, description: String, authorName: String, payloadJson: String): String? {
        if (title.isBlank()) return "Give your creation a title."
        if (title.length > MAX_TITLE) return "Title is too long (max $MAX_TITLE characters)."
        if (description.length > MAX_DESCRIPTION) return "Description is too long (max $MAX_DESCRIPTION characters)."
        if (authorName.isBlank()) return "Add a display name so people know who made it."
        if (authorName.length > MAX_AUTHOR_NAME) return "Display name is too long (max $MAX_AUTHOR_NAME characters)."
        return payloadProblem(payloadJson)
    }

    /** Strict payload check — same decoder as `.apexpreset` file import. */
    fun payloadProblem(payloadJson: String): String? {
        if (payloadJson.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) {
            return "This preset is too large to share."
        }
        return when (val r = MegaPresetIO.decode(payloadJson)) {
            is MegaPresetIO.DecodeResult.Error -> "This preset could not be read: ${r.reason}"
            is MegaPresetIO.DecodeResult.Ok ->
                if (r.presets.size != 1) "Share one preset at a time." else null
        }
    }

    /**
     * Decode a downloaded item into a preset safe to add to the user's
     * library: fresh community id (never shadows shipped/imported ids),
     * marked as user-imported. Null when the payload is unusable.
     */
    fun presetForDownload(item: CommunityItem): MegaPreset? {
        if (payloadProblem(item.payloadJson) != null) return null
        val decoded = (MegaPresetIO.decode(item.payloadJson) as? MegaPresetIO.DecodeResult.Ok)
            ?.presets?.firstOrNull() ?: return null
        val safeId = "community-" + item.id.filter { it.isLetterOrDigit() || it == '-' }.take(64)
        check(safeId !in shippedIds) { "community id collides with shipped preset" }
        return decoded.copy(id = safeId, name = item.title.ifBlank { decoded.name }, isUserImported = true)
    }
}

/** Plain-language community rules, shown in-app before uploading. */
object CommunityRules {
    val lines = listOf(
        "Share only creations you made yourself.",
        "No copied or copyrighted work, and no other app's packs.",
        "Keep titles and descriptions clean — no abuse, spam or misleading names.",
        "Uploads are checked before they appear for everyone.",
        "Any item can be reported; reported items are reviewed and can be removed.",
        "You can block any creator — their items will stop showing for you.",
        "Breaking these rules can remove your uploads and block your account."
    )
}
