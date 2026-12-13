package com.apexstudio.app.data.community

import android.util.Log

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Live Community backend: Firebase (free Spark plan, Prince's project
 * `apexstudio-91b12`). Anonymous Auth gives every install a stable uid;
 * Firestore holds the items — presets are small JSON documents, so no
 * Cloud Storage (paid Blaze) is needed. Thumbnails can move to Storage
 * later behind this same interface if Prince upgrades.
 *
 * Security lives in Firestore rules (`firestore.rules` in the repo):
 * - anyone may read APPROVED items (public view-only browse, Prince
 *   11 Dec 2026); authors also see their own PENDING items;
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

    /** Sign-in outcome: a uid, or a plain-language reason it failed. */
    private sealed class AuthOutcome {
        data class SignedIn(val uid: String) : AuthOutcome()
        data class Failed(val message: String) : AuthOutcome()
    }

    // Browse is public view-only; USING Community (download counter,
    // like, upload, report, block) requires a real Google sign-in,
    // enforced by the UI sign-in card + these checks. Never
    // auto-create an anonymous account here.
    private fun signIn(): AuthOutcome {
        val user = auth.currentUser
        return if (user != null && !user.isAnonymous) {
            AuthOutcome.SignedIn(user.uid)
        } else {
            AuthOutcome.Failed(CommunityLoadErrors.SIGN_IN_REQUIRED)
        }
    }

    private fun uid(): String? = (signIn() as? AuthOutcome.SignedIn)?.uid

    /** Load failure as a plain-language result — never a fake empty list. */
    private fun loadError(e: Exception): CommunityLoadResult.Error {
        val code = (e as? FirebaseFirestoreException)?.code?.name
        Log.w("Community", "load failed: ${code ?: e.javaClass.simpleName}", e)
        return CommunityLoadResult.Error(CommunityLoadErrors.messageFor(code))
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

    override suspend fun browse(category: CommunityCategory?, query: String): CommunityLoadResult {
        // Public browse: APPROVED items load without sign-in (rules
        // allow it). Blocked-creator filtering only applies signed in.
        // Blocked creators are hidden whenever the list loads. If it
        // cannot load, Browse still shows the items: on 11 Dec 2026
        // the server rules denied reading community_blocks (even a
        // user's own documents) while the items query worked, and
        // failing the whole screen left Community unusable with a
        // misleading "sign-in problem". The failure is logged with
        // its code, and filtering applies again on the next load once
        // the rules are fixed. Items themselves still fail honestly
        // below — never a fake empty list.
        val blocked = try {
            if (uid() == null) emptySet() else blockedAuthorIdsStrict()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? FirebaseFirestoreException)?.code?.name
            Log.w("Community", "blocked list load failed: ${code ?: e.javaClass.simpleName}", e)
            emptySet()
        }
        val snapshot = try {
            // Single-field equality only — served by Firestore's automatic
            // index. Do NOT add orderBy(createdAtMs) here: equality +
            // orderBy on another field needs a composite index, and
            // without one Firestore fails the whole query
            // (FAILED_PRECONDITION). That is exactly why Browse showed
            // "Nothing here yet" on 11 Dec 2026 while an APPROVED item
            // existed. Newest-first sorting happens on the device in
            // CommunityBrowse.filterAndSort. Limit 200 (was 100) because
            // category/search filtering now happens on the device.
            db.collection(ITEMS)
                .whereEqualTo("status", CommunityStatus.APPROVED.name)
                .limit(200)
                .get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return loadError(e)
        }
        val live = snapshot.documents.mapNotNull { it.toItem() }
        // Official Lakha HDR Look (Prince 13 Dec): original preset,
        // APPROVED, download -> apply works even before the Firestore
        // seed document lands; deduped by title once it does.
        val official = listOf(
            OfficialCommunitySeeds.hdrSmoothScan(), OfficialCommunitySeeds.softGelPinkHd(), OfficialCommunitySeeds.lakhaVividHdr(), OfficialCommunitySeeds.lakhaHdrLook(),
            OfficialCommunitySeeds.beautyGlow()
        ) + OfficialCommunitySeeds.arLenses()
        val withOfficial = official.filter { seed -> live.none { it.title == seed.title } } + live
        return CommunityLoadResult.Ok(
            CommunityBrowse.filterAndSort(withOfficial, category, query, blocked)
        )
    }

    override suspend fun myUploads(): CommunityLoadResult {
        val me = when (val outcome = signIn()) {
            is AuthOutcome.SignedIn -> outcome.uid
            is AuthOutcome.Failed -> return CommunityLoadResult.Error(outcome.message)
        }
        val snapshot = try {
            db.collection(ITEMS).whereEqualTo("authorId", me).limit(100).get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return loadError(e)
        }
        return CommunityLoadResult.Ok(
            snapshot.documents.mapNotNull { it.toItem() }.sortedByDescending { it.createdAtMs }
        )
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
            "Sign in to Community first, then try again.")
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        val mine = when (val r = myUploads()) {
            is CommunityLoadResult.Ok -> r.items
            is CommunityLoadResult.Error -> return CommunityResult.Error(
                "Could not check your uploads. Check your internet and try again.")
        }
        val recent = mine.count { it.createdAtMs > dayAgo }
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
        val me = uid() ?: return CommunityResult.Error("Sign in to Community first, then try again.")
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
        // Non-critical decoration (filled hearts): a failure must not
        // block Browse, unlike browse()/myUploads() errors. Logged so
        // it is diagnosable instead of silent.
        val me = uid() ?: return emptySet()
        return try {
            val snapshot = db.collection(LIKES).whereEqualTo("userId", me).limit(500).get().await()
            snapshot.documents.mapNotNull { it.getString("itemId") }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Community", "likedIds load failed", e)
            emptySet()
        }
    }

    override suspend fun report(report: CommunityReport): CommunityResult {
        val me = uid() ?: return CommunityResult.Error("Sign in to Community first, then try again.")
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

    /** Throws on failure so browse() can fail honestly (see above). */
    private suspend fun blockedAuthorIdsStrict(): Set<String> {
        val me = uid() ?: throw IllegalStateException("not signed in")
        val snapshot = db.collection(BLOCKS).whereEqualTo("userId", me).limit(500).get().await()
        return snapshot.documents.mapNotNull { it.getString("blockedAuthorId") }.toSet()
    }

    override suspend fun blockedAuthorIds(): Set<String> = try {
        blockedAuthorIdsStrict()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptySet()
    }

    override suspend fun setAuthorBlocked(authorId: String, blocked: Boolean): CommunityResult {
        val me = uid() ?: return CommunityResult.Error("Sign in to Community first, then try again.")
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
