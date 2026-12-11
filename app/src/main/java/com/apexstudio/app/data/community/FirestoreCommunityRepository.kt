package com.apexstudio.app.data.community

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

/**
 * Live Community backend: Firebase (free Spark plan, Prince's project
 * `apexstudio-91b12`). Anonymous Auth gives every install a stable uid;
 * Firestore holds the items — presets are small JSON documents, so no
 * Cloud Storage (paid Blaze) is needed. Thumbnails can move to Storage
 * later behind this same interface if Prince upgrades.
 *
 * Security lives in Firestore rules (`firestore.rules` in the repo):
 * - signed-in users read APPROVED items (authors also see their own);
 * - uploads are created PENDING with strict field/size validation and
 *   appear publicly only after moderation approves them;
 * - only the author can delete an upload; status changes are
 *   moderation-only (Firebase console);
 * - reports/blocks/likes are per-user documents.
 */
class FirestoreCommunityRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) : CommunityRepository {

    override val isLive: Boolean = true

    private suspend fun uid(): String? {
        auth.currentUser?.let { return it.uid }
        return runCatching { auth.signInAnonymously().await().user?.uid }.getOrNull()
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toItem(): CommunityItem? {
        val title = getString("title") ?: return null
        val payload = getString("payloadJson") ?: return null
        return CommunityItem(
            id = id,
            title = title,
            description = getString("description") ?: "",
            category = getString("category") ?: CommunityCategory.TEMPLATES.name,
            authorId = getString("authorId") ?: "",
            authorName = getString("authorName") ?: "Creator",
            payloadJson = payload,
            likeCount = (getLong("likeCount") ?: 0L).toInt(),
            downloadCount = (getLong("downloadCount") ?: 0L).toInt(),
            createdAtMs = getLong("createdAtMs") ?: 0L,
            status = getString("status") ?: CommunityStatus.PENDING.name
        )
    }

    override suspend fun browse(category: CommunityCategory?, query: String): List<CommunityItem> {
        if (uid() == null) return emptyList()
        val blocked = blockedAuthorIds()
        val snapshot = runCatching {
            db.collection(ITEMS)
                .whereEqualTo("status", CommunityStatus.APPROVED.name)
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(100)
                .get().await()
        }.getOrNull() ?: return emptyList()
        val q = query.trim().lowercase()
        return snapshot.documents.mapNotNull { it.toItem() }
            .filter { it.authorId !in blocked }
            .filter { category == null || category == CommunityCategory.TEMPLATES ||
                it.communityCategory == category }
            .filter { q.isEmpty() || it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q) || it.authorName.lowercase().contains(q) }
    }

    override suspend fun myUploads(): List<CommunityItem> {
        val me = uid() ?: return emptyList()
        val snapshot = runCatching {
            db.collection(ITEMS).whereEqualTo("authorId", me).limit(100).get().await()
        }.getOrNull() ?: return emptyList()
        return snapshot.documents.mapNotNull { it.toItem() }
            .sortedByDescending { it.createdAtMs }
    }

    override suspend fun upload(item: CommunityItem): CommunityResult {
        // Serialise uploads from this install so the daily-limit check
        // below cannot be raced by double-taps/concurrent calls.
        if (!uploadInFlight.compareAndSet(false, true)) {
            return CommunityResult.Error("An upload is already in progress.")
        }
        try {
            return uploadInternal(item)
        } finally {
            uploadInFlight.set(false)
        }
    }

    private suspend fun uploadInternal(item: CommunityItem): CommunityResult {
        CommunityValidation.uploadProblem(item.title, item.description, item.authorName, item.payloadJson)
            ?.let { return CommunityResult.Error(it) }
        val me = uid() ?: return CommunityResult.Error(
            "Could not connect. Check your internet and try again.")
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        val recent = myUploads().count { it.createdAtMs > dayAgo }
        if (recent >= CommunityValidation.MAX_UPLOADS_PER_DAY) {
            return CommunityResult.Error(
                "Daily upload limit reached (${CommunityValidation.MAX_UPLOADS_PER_DAY}). Try again tomorrow.")
        }
        val doc = mapOf(
            "title" to item.title.trim(),
            "description" to item.description.trim(),
            "category" to item.category,
            "authorId" to me,
            "authorName" to item.authorName.trim(),
            "payloadJson" to item.payloadJson,
            "likeCount" to 0,
            "downloadCount" to 0,
            "createdAtMs" to System.currentTimeMillis(),
            "status" to CommunityStatus.PENDING.name
        )
        return runCatching { db.collection(ITEMS).add(doc).await() }
            .fold(
                onSuccess = { CommunityResult.Ok(
                    "Uploaded! It will appear for everyone after a quick review.") },
                onFailure = { CommunityResult.Error(
                    "Upload failed. Check your internet and try again.") }
            )
    }

    override suspend fun deleteUpload(itemId: String): CommunityResult =
        runCatching { db.collection(ITEMS).document(itemId).delete().await() }
            .fold(
                onSuccess = { CommunityResult.Ok("Upload deleted.") },
                onFailure = { CommunityResult.Error("Could not delete. Try again.") }
            )

    override suspend fun setLiked(itemId: String, liked: Boolean): CommunityResult {
        val me = uid() ?: return CommunityResult.Error("Could not connect. Try again.")
        val likeRef = db.collection(LIKES).document("${itemId}_$me")
        val itemRef = db.collection(ITEMS).document(itemId)
        return runCatching {
            db.runTransaction { tx ->
                val existing = tx.get(likeRef).exists()
                if (liked && !existing) {
                    tx.set(likeRef, mapOf("itemId" to itemId, "userId" to me,
                        "createdAtMs" to System.currentTimeMillis()))
                    tx.update(itemRef, "likeCount", FieldValue.increment(1))
                } else if (!liked && existing) {
                    tx.delete(likeRef)
                    tx.update(itemRef, "likeCount", FieldValue.increment(-1))
                }
            }.await()
        }.fold(
            onSuccess = { CommunityResult.Ok(
                if (liked) "Added to your favourites." else "Removed from favourites.") },
            onFailure = { CommunityResult.Error("Could not save. Try again.") }
        )
    }

    override suspend fun likedIds(): Set<String> {
        val me = uid() ?: return emptySet()
        val snapshot = runCatching {
            db.collection(LIKES).whereEqualTo("userId", me).limit(500).get().await()
        }.getOrNull() ?: return emptySet()
        return snapshot.documents.mapNotNull { it.getString("itemId") }.toSet()
    }

    override suspend fun report(report: CommunityReport): CommunityResult {
        val me = uid() ?: return CommunityResult.Error("Could not connect. Try again.")
        val doc = mapOf(
            "itemId" to report.itemId,
            "reporterId" to me,
            "reason" to report.reason,
            "note" to report.note.take(300),
            "createdAtMs" to System.currentTimeMillis()
        )
        // Deterministic id: one report per user per item (rules deny
        // updates, so re-reporting cannot spam the moderation queue).
        return runCatching {
            db.collection(REPORTS).document("${report.itemId}_$me").set(doc).await()
        }
            .fold(
                onSuccess = { CommunityResult.Ok("Thanks — this item has been reported for review.") },
                onFailure = { CommunityResult.Error("Could not send the report. Try again.") }
            )
    }

    override suspend fun blockedAuthorIds(): Set<String> {
        val me = uid() ?: return emptySet()
        val snapshot = runCatching {
            db.collection(BLOCKS).whereEqualTo("userId", me).limit(500).get().await()
        }.getOrNull() ?: return emptySet()
        return snapshot.documents.mapNotNull { it.getString("blockedAuthorId") }.toSet()
    }

    override suspend fun setAuthorBlocked(authorId: String, blocked: Boolean): CommunityResult {
        val me = uid() ?: return CommunityResult.Error("Could not connect. Try again.")
        val ref = db.collection(BLOCKS).document("${me}_$authorId")
        return runCatching {
            if (blocked) ref.set(mapOf("userId" to me, "blockedAuthorId" to authorId,
                "createdAtMs" to System.currentTimeMillis())).await()
            else ref.delete().await()
        }.fold(
            onSuccess = { CommunityResult.Ok(
                if (blocked) "Creator blocked. Their items will stop showing."
                else "Creator unblocked.") },
            onFailure = { CommunityResult.Error("Could not save. Try again.") }
        )
    }

    companion object {
        private val uploadInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
        const val ITEMS = "community_items"
        const val LIKES = "community_likes"
        const val REPORTS = "community_reports"
        const val BLOCKS = "community_blocks"
    }
}
