package com.apexstudio.app.data.community

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Live community backend on Supabase (free tier, owned by Prince).
 *
 * Plain REST (PostgREST + anonymous Auth) over HttpURLConnection — no
 * new SDK dependency. Security lives in Row Level Security on the
 * server (see docs/community-backend-setup.md for the exact SQL):
 * - anyone signed in (anonymously) can read APPROVED items only;
 * - uploads are inserted as PENDING and appear publicly only after
 *   moderation approves them;
 * - users can edit/delete only their own rows;
 * - reports/blocks/likes are per-user rows.
 * The anon key is publishable by design; RLS is the protection. No
 * service-role key ever ships in the app.
 */
class SupabaseCommunityRepository(
    context: Context,
    private val baseUrl: String,
    private val anonKey: String
) : CommunityRepository {

    override val isLive: Boolean = true

    private val prefs = context.getSharedPreferences("community_auth", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class ItemRow(
        val id: String,
        val title: String,
        val description: String = "",
        val category: String = "TEMPLATES",
        val author_id: String,
        val author_name: String,
        val payload_json: String,
        val like_count: Int = 0,
        val download_count: Int = 0,
        val created_at_ms: Long = 0L,
        val status: String = "PENDING"
    ) {
        fun toItem() = CommunityItem(id, title, description, category, author_id, author_name,
            payload_json, like_count, download_count, created_at_ms, status)
    }

    private data class Session(val accessToken: String, val refreshToken: String, val userId: String)

    private fun request(
        method: String, path: String, body: String? = null,
        token: String? = null, prefer: String? = null
    ): Pair<Int, String> {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("apikey", anonKey)
        conn.setRequestProperty("Authorization", "Bearer ${token ?: anonKey}")
        conn.setRequestProperty("Content-Type", "application/json")
        if (prefer != null) conn.setRequestProperty("Prefer", prefer)
        if (body != null) {
            conn.doOutput = true
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return code to text
    }

    /** Anonymous sign-in, cached; refreshed once on expiry. */
    private fun session(forceRefresh: Boolean = false): Session? {
        if (!forceRefresh) {
            val token = prefs.getString("access_token", null)
            val refresh = prefs.getString("refresh_token", null)
            val userId = prefs.getString("user_id", null)
            if (token != null && refresh != null && userId != null) return Session(token, refresh, userId)
        }
        val refresh = prefs.getString("refresh_token", null)
        val attempts = listOfNotNull(
            refresh?.let { "/auth/v1/token?grant_type=refresh_token" to
                buildJsonObject { put("refresh_token", it) }.toString() },
            "/auth/v1/signup" to "{}"
        )
        for ((path, body) in attempts) {
            val (code, text) = runCatching { request("POST", path, body) }.getOrNull() ?: continue
            if (code !in 200..299) continue
            val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: continue
            val access = root["access_token"]?.jsonPrimitive?.content ?: continue
            val newRefresh = root["refresh_token"]?.jsonPrimitive?.content ?: continue
            val userId = root["user"]?.jsonObject?.get("id")?.jsonPrimitive?.content ?: continue
            prefs.edit().putString("access_token", access)
                .putString("refresh_token", newRefresh).putString("user_id", userId).apply()
            return Session(access, newRefresh, userId)
        }
        return null
    }

    private fun authed(method: String, path: String, body: String? = null, prefer: String? = null): Pair<Int, String> {
        val first = session() ?: return 0 to ""
        var result = request(method, path, body, first.accessToken, prefer)
        if (result.first == 401) {
            val renewed = session(forceRefresh = true) ?: return result
            result = request(method, path, body, renewed.accessToken, prefer)
        }
        return result
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    override suspend fun browse(category: CommunityCategory?, query: String): List<CommunityItem> =
        withContext(Dispatchers.IO) {
            val blocked = blockedAuthorIds()
            val params = StringBuilder("status=eq.APPROVED&order=created_at_ms.desc&limit=100")
            if (category != null && category != CommunityCategory.TEMPLATES) {
                params.append("&category=eq.").append(category.name)
            }
            if (query.isNotBlank()) {
                params.append("&title=ilike.*").append(enc(query.trim())).append("*")
            }
            val (code, text) = runCatching { authed("GET", "/rest/v1/community_items?$params") }
                .getOrDefault(0 to "")
            if (code !in 200..299) return@withContext emptyList()
            runCatching { json.decodeFromString<List<ItemRow>>(text) }.getOrDefault(emptyList())
                .map { it.toItem() }.filter { it.authorId !in blocked }
        }

    override suspend fun myUploads(): List<CommunityItem> = withContext(Dispatchers.IO) {
        val me = session()?.userId ?: return@withContext emptyList()
        val (code, text) = runCatching {
            authed("GET", "/rest/v1/community_items?author_id=eq.$me&order=created_at_ms.desc&limit=100")
        }.getOrDefault(0 to "")
        if (code !in 200..299) return@withContext emptyList()
        runCatching { json.decodeFromString<List<ItemRow>>(text) }.getOrDefault(emptyList())
            .map { it.toItem() }
    }

    override suspend fun upload(item: CommunityItem): CommunityResult = withContext(Dispatchers.IO) {
        CommunityValidation.uploadProblem(item.title, item.description, item.authorName, item.payloadJson)
            ?.let { return@withContext CommunityResult.Error(it) }
        val me = session()?.userId
            ?: return@withContext CommunityResult.Error("Could not connect. Check your internet and try again.")
        val body = buildJsonObject {
            put("title", item.title.trim())
            put("description", item.description.trim())
            put("category", item.category)
            put("author_id", me)
            put("author_name", item.authorName.trim())
            put("payload_json", item.payloadJson)
            put("created_at_ms", System.currentTimeMillis())
            put("status", "PENDING") // RLS also forces this; moderation approves.
        }.toString()
        val (code, _) = runCatching { authed("POST", "/rest/v1/community_items", body) }
            .getOrDefault(0 to "")
        if (code in 200..299) CommunityResult.Ok(
            "Uploaded! It will appear for everyone after a quick review.")
        else CommunityResult.Error("Upload failed. Check your internet and try again.")
    }

    override suspend fun deleteUpload(itemId: String): CommunityResult = withContext(Dispatchers.IO) {
        val (code, _) = runCatching {
            authed("DELETE", "/rest/v1/community_items?id=eq.${enc(itemId)}")
        }.getOrDefault(0 to "")
        if (code in 200..299) CommunityResult.Ok("Upload deleted.")
        else CommunityResult.Error("Could not delete. Try again.")
    }

    override suspend fun setLiked(itemId: String, liked: Boolean): CommunityResult =
        withContext(Dispatchers.IO) {
            val me = session()?.userId
                ?: return@withContext CommunityResult.Error("Could not connect. Try again.")
            val (code, _) = runCatching {
                if (liked) authed("POST", "/rest/v1/community_likes",
                    buildJsonObject { put("item_id", itemId); put("user_id", me) }.toString(),
                    prefer = "resolution=ignore-duplicates")
                else authed("DELETE",
                    "/rest/v1/community_likes?item_id=eq.${enc(itemId)}&user_id=eq.$me")
            }.getOrDefault(0 to "")
            if (code in 200..299) CommunityResult.Ok(
                if (liked) "Added to your favourites." else "Removed from favourites.")
            else CommunityResult.Error("Could not save. Try again.")
        }

    override suspend fun likedIds(): Set<String> = withContext(Dispatchers.IO) {
        val me = session()?.userId ?: return@withContext emptySet()
        val (code, text) = runCatching {
            authed("GET", "/rest/v1/community_likes?user_id=eq.$me&select=item_id")
        }.getOrDefault(0 to "")
        if (code !in 200..299) return@withContext emptySet()
        runCatching {
            (json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("item_id")?.let { v -> (v as? JsonPrimitive)?.content } }
                ?.toSet()
        }.getOrNull() ?: emptySet()
    }

    override suspend fun report(report: CommunityReport): CommunityResult = withContext(Dispatchers.IO) {
        val me = session()?.userId
            ?: return@withContext CommunityResult.Error("Could not connect. Try again.")
        val body = buildJsonObject {
            put("item_id", report.itemId)
            put("reporter_id", me)
            put("reason", report.reason)
            put("note", report.note.take(300))
            put("created_at_ms", System.currentTimeMillis())
        }.toString()
        val (code, _) = runCatching { authed("POST", "/rest/v1/community_reports", body) }
            .getOrDefault(0 to "")
        if (code in 200..299) CommunityResult.Ok("Thanks — this item has been reported for review.")
        else CommunityResult.Error("Could not send the report. Try again.")
    }

    override suspend fun blockedAuthorIds(): Set<String> = withContext(Dispatchers.IO) {
        val me = session()?.userId ?: return@withContext emptySet()
        val (code, text) = runCatching {
            authed("GET", "/rest/v1/community_blocks?user_id=eq.$me&select=blocked_author_id")
        }.getOrDefault(0 to "")
        if (code !in 200..299) return@withContext emptySet()
        runCatching {
            (json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("blocked_author_id")
                    ?.let { v -> (v as? JsonPrimitive)?.content } }?.toSet()
        }.getOrNull() ?: emptySet()
    }

    override suspend fun setAuthorBlocked(authorId: String, blocked: Boolean): CommunityResult =
        withContext(Dispatchers.IO) {
            val me = session()?.userId
                ?: return@withContext CommunityResult.Error("Could not connect. Try again.")
            val (code, _) = runCatching {
                if (blocked) authed("POST", "/rest/v1/community_blocks",
                    buildJsonObject { put("user_id", me); put("blocked_author_id", authorId) }.toString(),
                    prefer = "resolution=ignore-duplicates")
                else authed("DELETE",
                    "/rest/v1/community_blocks?user_id=eq.$me&blocked_author_id=eq.${enc(authorId)}")
            }.getOrDefault(0 to "")
            if (code in 200..299) CommunityResult.Ok(
                if (blocked) "Creator blocked. Their items will stop showing." else "Creator unblocked.")
            else CommunityResult.Error("Could not save. Try again.")
        }
}
