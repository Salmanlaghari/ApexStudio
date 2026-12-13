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
    FRAMES("Frames", MegaCategory.FRAMES),
    AR_LENS("AR Lens", null);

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
 * [FirestoreCommunityRepository] (live server, once Prince creates the
 * Firebase project and adds its keys) and
 * [LocalCommunityRepository] (on-device starter catalogue + the user's
 * own uploads, used until then — the UI says so plainly).
 */
/**
 * Result of loading a list. A failure is NEVER an empty list: the UI
 * shows a plain-language error with Retry, and the "nothing here yet"
 * empty state only appears when loading succeeded with zero items.
 * (11 Dec 2026: a failed Firestore query was swallowed into an empty
 * list, so Browse claimed "Nothing here yet" while an APPROVED item
 * existed on the server.)
 */
sealed class CommunityLoadResult {
    data class Ok(val items: List<CommunityItem>) : CommunityLoadResult()
    data class Error(val message: String) : CommunityLoadResult()
}

/** Pure browse filtering/sorting, shared by both repositories and unit-tested. */
object CommunityBrowse {
    /**
     * Newest first. Sorting happens on the device: the live query is a
     * single-field equality on `status`, which Firestore serves from its
     * automatic index. Adding a server-side `orderBy(createdAtMs)` would
     * need a composite index that does not exist in Prince's project —
     * Firestore then fails the whole query with FAILED_PRECONDITION.
     */
    fun filterAndSort(
        items: List<CommunityItem>,
        category: CommunityCategory?,
        query: String,
        blockedAuthorIds: Set<String>
    ): List<CommunityItem> {
        val q = query.trim().lowercase()
        return items
            .filter { it.authorId !in blockedAuthorIds }
            // TEMPLATES is the umbrella chip: every community item is a
            // preset/template, and no upload path produces the TEMPLATES
            // category itself (CommunityCategory.of maps presets to
            // EFFECTS/COLOUR/TEXT/...), so an exact match would make the
            // Templates chip permanently empty. All other chips filter
            // exactly. Pinned by CommunityBrowseTest.
            .filter { category == null || category == CommunityCategory.TEMPLATES ||
                it.communityCategory == category }
            .filter { q.isEmpty() || it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q) || it.authorName.lowercase().contains(q) }
            .sortedByDescending { it.createdAtMs }
    }
}

/**
 * Plain-language message for a failed Community load, by Firestore
 * error code name. The raw code is appended in brackets so a failure
 * is self-diagnosing from a screenshot (11 Dec 2026: a
 * PERMISSION_DENIED from the blocked-creators query was reported as a
 * vague "sign-in problem" even though anonymous sign-in and the items
 * query both worked — the code would have pointed straight at the
 * server rules).
 */
object CommunityLoadErrors {
    fun messageFor(codeName: String?): String {
        val base = when (codeName) {
            "UNAVAILABLE", "DEADLINE_EXCEEDED" ->
                "Could not load Community. Check your internet and tap Retry."
            "PERMISSION_DENIED" ->
                "Could not load Community — the server refused this request. " +
                    "Tap Retry; if it keeps happening, the server settings need a fix."
            "UNAUTHENTICATED" ->
                "Could not load Community — sign-in problem. Tap Retry; " +
                    "if it keeps happening, reopen the app."
            "FAILED_PRECONDITION" ->
                "Community is still setting up on the server. Tap Retry in a few minutes."
            else ->
                "Could not load Community. Tap Retry in a moment."
        }
        return if (codeName.isNullOrBlank()) base else "$base ($codeName)"
    }

    /**
     * Plain-language message for a failed Firebase Auth sign-in, by
     * FirebaseAuthException error code. Anonymous sign-in is the
     * current path; a Google sign-in flow is being added separately
     * and should reuse this mapping.
     */
    fun authMessageFor(errorCode: String?): String {
        val base = when (errorCode) {
            "ERROR_NETWORK_REQUEST_FAILED" ->
                "Could not sign in to Community. Check your internet and tap Retry."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Community sign-in is switched off on the server. Tap Retry later."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many sign-in tries. Wait a few minutes and tap Retry."
            "ERROR_INVALID_API_KEY", "ERROR_APP_NOT_AUTHORIZED",
            "ERROR_INVALID_APP_CREDENTIAL" ->
                "Community sign-in is not set up correctly in this app build. " +
                    "Tap Retry; if it keeps happening, update the app."
            "ERROR_USER_DISABLED" ->
                "This Community account is disabled. Tap Retry later."
            else -> CONNECT_FAILED
        }
        return if (errorCode.isNullOrBlank()) base else "$base ($errorCode)"
    }

    // Sign-in can fail for network or server-config reasons; do not
    // blame only the user's internet.
    const val CONNECT_FAILED =
        "Could not connect to Community. Tap Retry; if it keeps happening, check your internet and reopen the app."

    // Defence in depth: the UI gate shows the sign-in card first, so
    // this only appears if a session ends mid-use.
    const val SIGN_IN_REQUIRED =
        "Community ke liye sign in karo — sign in with Google to continue."
}

interface CommunityRepository {
    /** True when items really come from / go to other users. */
    val isLive: Boolean

    suspend fun browse(category: CommunityCategory?, query: String): CommunityLoadResult
    suspend fun myUploads(): CommunityLoadResult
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
