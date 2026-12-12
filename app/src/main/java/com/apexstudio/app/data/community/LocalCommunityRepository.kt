package com.apexstudio.app.data.community

import android.content.Context
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPresetIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * On-device community store, used until the live server is connected
 * (see docs/community-backend-setup.md).
 *
 * Honest by design: the catalogue shows ApexStudio's own starter picks
 * (labelled as such, zero likes/downloads — no fake users, no fake
 * numbers) plus the user's own uploads, which are saved on this phone
 * with status LOCAL_ONLY and publish once the server is live.
 * Likes, reports and blocked creators are stored locally too, so every
 * button in the UI really works today.
 */
class LocalCommunityRepository(context: Context) : CommunityRepository {

    override val isLive: Boolean = false

    private val dir = File(context.filesDir, "community").apply { mkdirs() }
    private val storeFile = File(dir, "local_community.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class Store(
        val deviceAuthorId: String = "device-" + UUID.randomUUID().toString(),
        val myUploads: List<CommunityItem> = emptyList(),
        val likedIds: Set<String> = emptySet(),
        val reports: List<CommunityReport> = emptyList(),
        val blockedAuthorIds: Set<String> = emptySet()
    )

    private fun load(): Store {
        if (!storeFile.exists()) return Store().also { save(it) }
        return runCatching {
            json.decodeFromString(Store.serializer(), storeFile.readText())
        }.getOrDefault(Store())
    }

    private fun save(store: Store) {
        // Temp file + rename: a crash mid-write never truncates the store.
        val tmp = File(dir, storeFile.name + ".tmp")
        tmp.writeText(json.encodeToString(Store.serializer(), store))
        if (!tmp.renameTo(storeFile)) {
            storeFile.writeText(tmp.readText())
            tmp.delete()
        }
    }

    /** ApexStudio's own starter picks — real shipped presets, honestly labelled. */
    private fun starterPicks(): List<CommunityItem> {
        val powerGroup = com.apexstudio.app.data.megapack.PowerfulEditionAePack.GROUP
        val powerPicks = MegaPack.presets.filter { it.group == powerGroup }
        val regularPicks = MegaPack.presets
            .filter { it.group != powerGroup }
            .groupBy { it.category }
            .values
            .flatMap { it.take(2) }
        return (powerPicks + regularPicks).map { preset ->
            CommunityItem(
                id = "starter-" + preset.id,
                title = preset.name,
                description = (if (preset.group == powerGroup) "Powerful Edition AE - " else "") + preset.description.ifBlank { "ApexStudio starter pick." },
                category = CommunityCategory.of(preset).name,
                authorId = "apexstudio",
                authorName = "ApexStudio",
                payloadJson = MegaPresetIO.encode(listOf(preset)),
                likeCount = 0,
                downloadCount = 0,
                createdAtMs = 0L,
                status = CommunityStatus.APPROVED.name,
                isStarterPick = true
            )
        }
    }

    override suspend fun browse(category: CommunityCategory?, query: String): CommunityLoadResult =
        withContext(Dispatchers.IO) {
            val store = load()
            // Starter picks keep their catalogue order after the user's
            // own uploads; filtering is the shared CommunityBrowse logic.
            val filtered = CommunityBrowse.filterAndSort(
                starterPicks() + store.myUploads, category, query, store.blockedAuthorIds
            )
            CommunityLoadResult.Ok(
                filtered.sortedWith(compareByDescending<CommunityItem> { !it.isStarterPick }
                    .thenByDescending { it.createdAtMs })
            )
        }

    override suspend fun myUploads(): CommunityLoadResult =
        withContext(Dispatchers.IO) {
            CommunityLoadResult.Ok(load().myUploads.sortedByDescending { it.createdAtMs })
        }

    override suspend fun upload(item: CommunityItem): CommunityResult = withContext(Dispatchers.IO) {
        CommunityValidation.uploadProblem(item.title, item.description, item.authorName, item.payloadJson)
            ?.let { return@withContext CommunityResult.Error(it) }
        val store = load()
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        if (store.myUploads.count { it.createdAtMs > dayAgo } >= CommunityValidation.MAX_UPLOADS_PER_DAY) {
            return@withContext CommunityResult.Error(
                "Daily upload limit reached (${CommunityValidation.MAX_UPLOADS_PER_DAY}). Try again tomorrow.")
        }
        val saved = item.copy(
            id = "local-" + UUID.randomUUID().toString(),
            authorId = store.deviceAuthorId,
            status = CommunityStatus.LOCAL_ONLY.name,
            createdAtMs = System.currentTimeMillis()
        )
        save(store.copy(myUploads = store.myUploads + saved))
        CommunityResult.Ok(
            "Saved on this phone. It will publish for everyone once the community server is connected.")
    }

    override suspend fun deleteUpload(itemId: String): CommunityResult = withContext(Dispatchers.IO) {
        val store = load()
        if (store.myUploads.none { it.id == itemId }) {
            return@withContext CommunityResult.Error("That upload was not found.")
        }
        save(store.copy(myUploads = store.myUploads.filterNot { it.id == itemId }))
        CommunityResult.Ok("Upload deleted.")
    }

    override suspend fun setLiked(itemId: String, liked: Boolean): CommunityResult =
        withContext(Dispatchers.IO) {
            val store = load()
            save(store.copy(likedIds = if (liked) store.likedIds + itemId else store.likedIds - itemId))
            CommunityResult.Ok(if (liked) "Added to your favourites." else "Removed from favourites.")
        }

    override suspend fun likedIds(): Set<String> = withContext(Dispatchers.IO) { load().likedIds }

    override suspend fun report(report: CommunityReport): CommunityResult = withContext(Dispatchers.IO) {
        val store = load()
        save(store.copy(reports = store.reports + report.copy(reporterId = store.deviceAuthorId)))
        CommunityResult.Ok("Thanks — this item has been reported for review.")
    }

    override suspend fun blockedAuthorIds(): Set<String> =
        withContext(Dispatchers.IO) { load().blockedAuthorIds }

    override suspend fun setAuthorBlocked(authorId: String, blocked: Boolean): CommunityResult =
        withContext(Dispatchers.IO) {
            val store = load()
            save(store.copy(blockedAuthorIds =
                if (blocked) store.blockedAuthorIds + authorId else store.blockedAuthorIds - authorId))
            CommunityResult.Ok(if (blocked) "Creator blocked. Their items will stop showing."
                               else "Creator unblocked.")
        }
}
