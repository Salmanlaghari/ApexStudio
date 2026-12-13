package com.apexstudio.app.data.stock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class StockItem(
    val id: String,
    val title: String,
    val thumbUrl: String,
    val downloadUrl: String,
    val isVideo: Boolean,
    val creator: String,
    val license: String,
    val source: String
)

object StockMediaApi {

    private const val USER_AGENT = "ApexStudio/1.0"
    private const val TIMEOUT_MS = 15_000

    fun imageSearchUrl(query: String, page: Int = 1): String {
        val effectiveQuery = query.ifBlank { "nature" }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        return "https://api.openverse.org/v1/images/?q=$encoded&page=$page&page_size=24&license_type=all&filter_dead=false"
    }

    fun videoSearchUrl(query: String): String {
        val effectiveQuery = query.ifBlank { "nature" }
        val searchTerm = "$effectiveQuery filetype:video"
        val encoded = URLEncoder.encode(searchTerm, "UTF-8")
        return "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=24&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=400&format=json"
    }

    fun parseImages(json: String): List<StockItem> {
        val root = JSONObject(json)
        val results: JSONArray = root.optJSONArray("results") ?: return emptyList()
        val items = mutableListOf<StockItem>()

        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            val thumbnail = obj.optString("thumbnail").trim()
            if (url.isBlank() || thumbnail.isBlank()) continue

            val id = obj.optString("id").trim().ifBlank { url }
            val title = obj.optString("title").trim().ifBlank { "Untitled" }
            val creator = obj.optString("creator").trim().ifBlank { "Unknown" }
            val license = obj.optString("license").trim().ifBlank { "See source" }
            val source = obj.optString("foreign_landing_url").trim().ifBlank { "Openverse" }

            items.add(
                StockItem(
                    id = id,
                    title = title,
                    thumbUrl = thumbnail,
                    downloadUrl = url,
                    isVideo = false,
                    creator = creator,
                    license = license,
                    source = source
                )
            )
        }
        return items
    }

    fun parseVideos(json: String): List<StockItem> {
        val root = JSONObject(json)
        val query = root.optJSONObject("query") ?: return emptyList()
        val pages = query.optJSONObject("pages") ?: return emptyList()
        val items = mutableListOf<StockItem>()

        val pageIds = pages.keys()
        while (pageIds.hasNext()) {
            val key = pageIds.next()
            val page = pages.optJSONObject(key) ?: continue

            val imageInfoArray = page.optJSONArray("imageinfo") ?: continue
            if (imageInfoArray.length() == 0) continue
            val info = imageInfoArray.optJSONObject(0) ?: continue

            val url = info.optString("url").trim()
            if (url.isBlank()) continue

            val lowerUrl = url.substringBefore('?').lowercase()
            if (!lowerUrl.endsWith(".webm") &&
                !lowerUrl.endsWith(".mp4") &&
                !lowerUrl.endsWith(".ogv")
            ) {
                continue
            }

            val thumbUrl = info.optString("thumburl").trim().ifBlank { url }
            val id = page.optString("pageid").trim()
                .ifBlank { key }
            val title = page.optString("title").trim().ifBlank { "Untitled" }

            var creator = "Wikimedia Commons"
            var license = "Free license — see source"

            val extMetadata = info.optJSONObject("extmetadata")
            if (extMetadata != null) {
                val artistValue = extMetadata.optJSONObject("Artist")
                    ?.optString("value")?.trim().orEmpty()
                if (artistValue.isNotBlank()) {
                    val cleaned = artistValue.replace(Regex("<[^>]*>"), "").trim()
                    if (cleaned.isNotBlank()) creator = cleaned
                }

                val licenseValue = extMetadata.optJSONObject("LicenseShortName")
                    ?.optString("value")?.trim().orEmpty()
                if (licenseValue.isNotBlank()) {
                    val cleaned = licenseValue.replace(Regex("<[^>]*>"), "").trim()
                    if (cleaned.isNotBlank()) license = cleaned
                }
            }

            items.add(
                StockItem(
                    id = id,
                    title = title,
                    thumbUrl = thumbUrl,
                    downloadUrl = url,
                    isVideo = true,
                    creator = creator,
                    license = license,
                    source = "Wikimedia Commons"
                )
            )
        }
        return items
    }

    suspend fun searchImages(query: String): List<StockItem> {
        val json = fetchText(imageSearchUrl(query))
        return parseImages(json)
    }

    suspend fun searchVideos(query: String): List<StockItem> {
        val json = fetchText(videoSearchUrl(query))
        return parseVideos(json)
    }

    suspend fun download(url: String, dest: File, onProgress: (Float) -> Unit = {}): File {
        return withContext(Dispatchers.IO) {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IOException("Download failed: HTTP $code for $url")
                }
                dest.parentFile?.mkdirs()
                val total = connection.contentLength.toLong()
                var downloaded = 0L

                connection.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            } else {
                                onProgress(0f)
                            }
                        }
                    }
                }
                onProgress(1f)
                dest
            } finally {
                connection.disconnect()
            }
        }
    }

    private suspend fun fetchText(urlString: String): String {
        return withContext(Dispatchers.IO) {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    val errorBody = try {
                        connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    } catch (e: Exception) {
                        ""
                    }
                    throw IOException("Request failed: HTTP $code for $urlString${if (errorBody.isNotBlank()) ": $errorBody" else ""}")
                }
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }
}
