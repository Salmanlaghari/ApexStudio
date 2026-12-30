package com.apexstudio.app.data.stock

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.OffsetDateTime

data class StockItem(
    val id: String,
    val title: String,
    val thumbUrl: String,
    val downloadUrl: String,
    val isVideo: Boolean,
    val creator: String,
    val license: String,
    val source: String,
    /** Epoch seconds when the API exposes a date, else null (keep API order). */
    val dateAddedSec: Long? = null,
    /** Real duration in seconds when exposed by the API (e.g., Wikimedia imageinfo). */
    val durationSec: Double? = null,
    /** Source pixel width when exposed by the API. */
    val width: Int? = null,
    /** Source pixel height when exposed by the API. */
    val height: Int? = null,
    /** Source file size in bytes when exposed by the API. */
    val sizeBytes: Long? = null
) {
    /** True when source dimensions are 720p HD or higher. */
    val isHd: Boolean
        get() = (height ?: 0) >= 720 || (width ?: 0) >= 1280
}

/** First ISO-8601 date-time in a string, tolerating HTML wrappers/trailing text. */
private val WIKIMEDIA_ISO_DATE_TIME = Regex(
    """(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2}:\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?"""
)

object StockMediaApi {

    private const val USER_AGENT = "ApexStudio/1.0 (Android; https://github.com/Salmanlaghari/ApexStudio)"
    private const val TIMEOUT_MS = 15_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    const val COPYRIGHT_NOTICE =
        "Free CC / Public Domain sources (Wikimedia Commons & Openverse). Check each clip's creator & license before commercial publishing."

    val FALLBACK_ITEMS: List<StockItem> = listOf(
        StockItem(
            id = "fallback-1",
            title = "Autumn landscape, Hinnøya",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/2/23/Autumn_landscape_near_Gullesfjordbotn%2C_Hinn%C3%B8ya%2C_2010_September.jpg/500px-Autumn_landscape_near_Gullesfjordbotn%2C_Hinn%C3%B8ya%2C_2010_September.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/2/23/Autumn_landscape_near_Gullesfjordbotn%2C_Hinn%C3%B8ya%2C_2010_September.jpg",
            isVideo = false,
            creator = "Ximonic (Simo Räsänen)",
            license = "CC BY-SA 3.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-2",
            title = "Azerbajiani landscape - Another version",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e9/Azerbajiani_landscape_-_Another_version.jpg/500px-Azerbajiani_landscape_-_Another_version.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/e/e9/Azerbajiani_landscape_-_Another_version.jpg",
            isVideo = false,
            creator = "Original: Matthew Hadley (nickname diff_sky) derivative work",
            license = "CC BY 1.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-3",
            title = "Frosty Raftsundet landscape",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/7/78/Frosty_Raftsundet_landscape_with_Trolltindan_in_morning%2C_2012_October.JPG/500px-Frosty_Raftsundet_landscape_with_Trolltindan_in_morning%2C_2012_October.JPG",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/7/78/Frosty_Raftsundet_landscape_with_Trolltindan_in_morning%2C_2012_October.JPG",
            isVideo = false,
            creator = "Ximonic (Simo Räsänen)",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-4",
            title = "Large cloud over Mexican landscape",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/f/fb/Large_cloud_over_Mexican_landscape.jpg/500px-Large_cloud_over_Mexican_landscape.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/f/fb/Large_cloud_over_Mexican_landscape.jpg",
            isVideo = false,
            creator = "Tomascastelazo",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-5",
            title = "Nature landscape image",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e0/Nature_landscape_image.jpg/500px-Nature_landscape_image.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/e/e0/Nature_landscape_image.jpg",
            isVideo = false,
            creator = "Varunarivazhagan",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-6",
            title = "Landscape of Wildlife and Nature Reserve of Bawean Island",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/f/fe/Landscape_of_Wildlife_and_Nature_Reserve_of_Bawean_Island.jpg/500px-Landscape_of_Wildlife_and_Nature_Reserve_of_Bawean_Island.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/f/fe/Landscape_of_Wildlife_and_Nature_Reserve_of_Bawean_Island.jpg",
            isVideo = false,
            creator = "Raafi Nur Ali",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-7",
            title = "Landscape at Jahra Nature Reserve",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/4/40/Landscape_at_Jahra_Nature_Reserve.jpg/500px-Landscape_at_Jahra_Nature_Reserve.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/4/40/Landscape_at_Jahra_Nature_Reserve.jpg",
            isVideo = false,
            creator = "Hiavihere",
            license = "CC0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-8",
            title = "Nature Landscape (248036051)",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/7/7c/Nature_Landscape_%28248036051%29.jpeg/500px-Nature_Landscape_%28248036051%29.jpeg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/7/7c/Nature_Landscape_%28248036051%29.jpeg",
            isVideo = false,
            creator = "Semen Perez",
            license = "CC0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-9",
            title = "Risang Waterfall, Khagrachari",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3d/Risang_Waterfall_%28Terang_Toikalai%29_%2C_Khagrachari_%2C_Chittagong.webm/330px-Risang_Waterfall_%28Terang_Toikalai%29_%2C_Khagrachari_%2C_Chittagong.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/3/3d/Risang_Waterfall_%28Terang_Toikalai%29_%2C_Khagrachari_%2C_Chittagong.webm",
            isVideo = true,
            creator = "Tanvir Rahat",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-10",
            title = "Waves at Hikkaduwa beach, Sri Lanka",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/1/16/Waves_at_Hikkaduwa_beach%2C_Sri_Lanka.webm/500px-Waves_at_Hikkaduwa_beach%2C_Sri_Lanka.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/1/16/Waves_at_Hikkaduwa_beach%2C_Sri_Lanka.webm",
            isVideo = true,
            creator = "Jan Kranendonk (https://www.jankranendonk.nl)",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-11",
            title = "Cow Island, Upper Missouri River",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/2/21/Cow_Island_area_of_the_Upper_Missouri_River_Breaks_National_Monument_%2852294177378%29.webm/500px-Cow_Island_area_of_the_Upper_Missouri_River_Breaks_National_Monument_%2852294177378%29.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/2/21/Cow_Island_area_of_the_Upper_Missouri_River_Breaks_National_Monument_%2852294177378%29.webm",
            isVideo = true,
            creator = "Forest Service - Northern Region",
            license = "Public domain",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-12",
            title = "Sunset Sky Minggir",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/5/59/Sunset_Sky_Minggir.webm/500px-Sunset_Sky_Minggir.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/5/59/Sunset_Sky_Minggir.webm",
            isVideo = true,
            creator = "Yuliana Nurlaili dan Fandy Aprianto Rohman",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-13",
            title = "11Fountains - Sloten",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/8/83/11Fountains_-_Sloten.webm/500px-11Fountains_-_Sloten.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/8/83/11Fountains_-_Sloten.webm",
            isVideo = true,
            creator = "Artisan Creatives",
            license = "CC BY 3.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-14",
            title = "4K Nature Cinematography recorded with Nikon D5300",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/4/46/4K_Nature_Cinematography_recorded_with_Nikon_D5300.webm/500px-4K_Nature_Cinematography_recorded_with_Nikon_D5300.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/4/46/4K_Nature_Cinematography_recorded_with_Nikon_D5300.webm",
            isVideo = true,
            creator = "Aliioss Film",
            license = "CC BY 3.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-15",
            title = "Affectionate lions",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d5/Affectionate_lions.webm/500px-Affectionate_lions.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/d/d5/Affectionate_lions.webm",
            isVideo = true,
            creator = "Omar & Cintya García",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-16",
            title = "Alpaca (Vicugna pacos)",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/6/66/Alpaca_%28Vicugna_pacos%29.webm/500px-Alpaca_%28Vicugna_pacos%29.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/6/66/Alpaca_%28Vicugna_pacos%29.webm",
            isVideo = true,
            creator = "The Nature Box",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-17",
            title = "Bees on flowers",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/2/26/Bees_on_flowers.webm/500px-Bees_on_flowers.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/2/26/Bees_on_flowers.webm",
            isVideo = true,
            creator = "J. M. Pearson",
            license = "CC0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-18",
            title = "Black swan (Cygnus atratus)",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c9/Black_swan_%28Cygnus_atratus%29.webm/500px-Black_swan_%28Cygnus_atratus%29.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/c/c9/Black_swan_%28Cygnus_atratus%29.webm",
            isVideo = true,
            creator = "The Nature Box",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-19",
            title = "Blue-tailed Damselfly (Ischnura elegans)",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/2/28/Blue-tailed_Damselfly_%28Ischnura_elegans%29.webm/500px-Blue-tailed_Damselfly_%28Ischnura_elegans%29.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/2/28/Blue-tailed_Damselfly_%28Ischnura_elegans%29.webm",
            isVideo = true,
            creator = "The Nature Box",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        ),
        StockItem(
            id = "fallback-20",
            title = "Carmel River State Beach",
            thumbUrl = "https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3b/Carmel_River_State_Beach_video.webm/500px-Carmel_River_State_Beach_video.webm.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/3/3b/Carmel_River_State_Beach_video.webm",
            isVideo = true,
            creator = "Mike Peel (www.mikepeel.net)",
            license = "CC BY-SA 4.0",
            source = "Wikimedia Commons"
        )
    )

    /**
     * Wikimedia Commons serves a JPG poster-frame for a video file at:
     *   upload.wikimedia.org/wikipedia/commons/a/ab/File.webm
     *     -> thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/File.webm/400px-File.webm.jpg
     * The raw .webm/.mp4/.ogv URL itself is NOT a displayable thumbnail,
     * which is why video tiles rendered blank. Non-Wikimedia URLs cannot
     * be rewritten this way, so they are returned unchanged.
     */
    fun deriveVideoThumbUrl(url: String): String {
        val clean = url.trim().substringBefore('?').substringBefore('#')
        if (clean.isBlank()) return url

        val parsed = try {
            URL(clean)
        } catch (_: Exception) {
            return url
        }
        val host = parsed.host.lowercase()
        val path = parsed.path.orEmpty()
        if (host != "upload.wikimedia.org" && host != "thumb.wikimedia.org") return url

        val marker = "/wikipedia/commons/"
        val markerIndex = path.indexOf(marker)
        if (markerIndex < 0) return url

        // Already a thumb URL: just strip the query/fragment.
        if (host == "thumb.wikimedia.org") return clean

        val rest = path.substring(markerIndex + marker.length).trim('/')
        val segments = rest.split('/').filter { it.isNotBlank() }
        // Expected shape: <hash1>/<hash2>/<filename>
        if (segments.size < 2) return url
        val fileName = segments.last()
        val lowerName = fileName.lowercase()
        if (!lowerName.endsWith(".webm") &&
            !lowerName.endsWith(".mp4") &&
            !lowerName.endsWith(".ogv")
        ) {
            return url
        }
        return "https://thumb.wikimedia.org/wikipedia/commons/thumb/$rest/400px-$fileName.jpg"
    }

    private fun isVideoFileUrl(url: String): Boolean {
        val lower = url.trim().substringBefore('?').substringBefore('#').lowercase()
        return lower.endsWith(".webm") || lower.endsWith(".mp4") || lower.endsWith(".ogv")
    }

    fun imageSearchUrl(query: String, page: Int = 1): String {
        val effectiveQuery = query.ifBlank { "nature" }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        return "https://api.openverse.org/v1/images/?q=$encoded&page=$page&page_size=20&license=cc0,pdm,by,by-sa&filter_dead=false"
    }

    // Wikimedia full-text search (generator=search) frequently returns
    // HTTP 200 with a "cirrussearch-too-busy-error" body and zero pages,
    // which left Videos with only the 4 bundled fallback items. Category
    // members are reliable and return real videos, so map the query to a
    // Commons video category (verified live 14 Dec 2026).
    fun videoCategoryFor(query: String): String {
        val q = query.lowercase()
        return when {
            "waterfall" in q -> "Category:Videos of waterfalls"
            "beach" in q || "ocean" in q || "sea" in q -> "Category:Videos of beaches"
            "city" in q || "urban" in q -> "Category:Videos of cities"
            "animal" in q || "bird" in q || "dog" in q || "cat" in q -> "Category:Videos of animals"
            "sunset" in q || "sunrise" in q -> "Category:Videos of sunsets"
            "mountain" in q -> "Category:Videos of mountains"
            "river" in q -> "Category:Videos of rivers"
            "food" in q -> "Category:Videos of food"
            "forest" in q || q.split(Regex("[^a-z]+")).any { it == "tree" || it == "trees" } || "jungle" in q || "woods" in q || "rainforest" in q -> "Category:Videos of forests"
            "people" in q || "person" in q -> "Category:Videos of people"
            "nature" in q || "landscape" in q || "green" in q || "outdoor" in q || "wildlife" in q || q.isBlank() -> "Category:Videos of nature"
            else -> "Category:Videos"
        }
    }

    fun videoSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(videoCategoryFor(query), "UTF-8")
        return "https://commons.wikimedia.org/w/api.php?action=query&generator=categorymembers&gcmtitle=$encoded&gcmnamespace=6&gcmlimit=50&gcmtype=file&prop=imageinfo&iiprop=url|size|extmetadata&iiurlwidth=400&format=json"
    }

    /**
     * Fetches real transcoded derivatives (SD/HD streams) for a single
     * Wikimedia Commons video page when the user taps that video to download.
     */
    fun videoQualityUrl(pageId: String): String {
        val encoded = URLEncoder.encode(pageId.trim(), "UTF-8")
        return "https://commons.wikimedia.org/w/api.php?action=query&pageids=$encoded&prop=videoinfo&viprop=url|size|derivatives&format=json"
    }

    /**
     * Selects the best video stream URL from a Wikimedia `prop=videoinfo`
     * response. When [preferHd] is true, prefers the highest-resolution stream
     * (or original file URL); when false, prefers a lighter <= 720p stream
     * (ideally ~480p) to save bandwidth. Returns null when unavailable.
     */
    fun parseVideoStreamUrl(json: String, preferHd: Boolean): String? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val pageId = pages.keys().asSequence().firstOrNull() ?: return null
        val page = pages.optJSONObject(pageId) ?: return null
        val info = page.optJSONArray("videoinfo")?.optJSONObject(0) ?: return null
        val originalUrl = info.optString("url").trim().takeIf { it.startsWith("https://") }
        val derivatives = info.optJSONArray("derivatives")

        data class Stream(val url: String, val height: Int, val isPlayable: Boolean)

        val candidates = mutableListOf<Stream>()
        if (derivatives != null) {
            for (i in 0 until derivatives.length()) {
                val d = derivatives.optJSONObject(i) ?: continue
                val srcUrl = d.optString("src").trim()
                if (!srcUrl.startsWith("https://")) continue
                val cleanPath = srcUrl.substringBefore('?').lowercase()
                val mime = d.optString("type").lowercase()
                val playable = cleanPath.endsWith(".mp4") || cleanPath.endsWith(".webm") ||
                    "mp4" in mime || "webm" in mime
                if (!playable) continue
                candidates.add(Stream(srcUrl, d.optInt("height", 0), true))
            }
        }
        if (candidates.isEmpty()) return originalUrl
        return if (preferHd) {
            val bestHd = candidates.maxByOrNull { it.height }
            val originalHeight = info.optInt("height", 0)
            if (originalUrl != null && originalHeight >= (bestHd?.height ?: 0) && isVideoFileUrl(originalUrl)) {
                originalUrl
            } else {
                bestHd?.url ?: originalUrl
            }
        } else {
            val sd = candidates.filter { it.height in 240..720 }
                .minByOrNull { kotlin.math.abs(it.height - 480) }
            sd?.url ?: candidates.minByOrNull { it.height }?.url ?: originalUrl
        }
    }

    /** Formats real duration seconds as `M:SS` (or `H:MM:SS`), or null if unknown. */
    fun formatDuration(durationSec: Double?): String? {
        if (durationSec == null || !durationSec.isFinite() || durationSec <= 0.0) return null
        val totalSeconds = kotlin.math.round(durationSec).toLong().coerceAtLeast(1L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    /** Formats byte size as MB/KB, or null if unknown. */
    fun formatFileSize(sizeBytes: Long?): String? {
        if (sizeBytes == null || sizeBytes <= 0L) return null
        return when {
            sizeBytes >= 1024L * 1024L -> "%.1f MB".format(sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024L -> "%d KB".format(sizeBytes / 1024L)
            else -> "$sizeBytes B"
        }
    }

    /** Formats resolution label (e.g. `1080p`, `720p`, `480p`), or null if unknown. */
    fun formatResolution(width: Int?, height: Int?): String? {
        val h = height?.takeIf { it > 0 } ?: return null
        return "${h}p"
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

            // Never use the video file itself as the thumbnail: AsyncImage
            // cannot render .webm/.mp4/.ogv as a poster frame. Prefer a
            // real thumburl; otherwise derive Wikimedia's thumb URL.
            val apiThumb = info.optString("thumburl").trim()
            val derived = deriveVideoThumbUrl(url)
            val thumbUrl = when {
                apiThumb.isNotBlank() && !isVideoFileUrl(apiThumb) -> apiThumb
                !isVideoFileUrl(derived) -> derived
                else -> ""
            }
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

            val dateRaw = extMetadata
                ?.optJSONObject("DateTimeOriginal")
                ?.optString("value")
                ?.takeIf { it.isNotBlank() }
                ?: extMetadata
                    ?.optJSONObject("DateTime")
                    ?.optString("value")
                    ?.takeIf { it.isNotBlank() }
            val dateAddedSec = parseWikimediaDate(dateRaw)
            val durationSec = info.optDouble("duration", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
            val width = info.optInt("width", 0).takeIf { it > 0 }
            val height = info.optInt("height", 0).takeIf { it > 0 }
            val sizeBytes = info.optLong("size", 0L).takeIf { it > 0L }

            items.add(
                StockItem(
                    id = id,
                    title = title,
                    thumbUrl = thumbUrl,
                    downloadUrl = url,
                    isVideo = true,
                    creator = creator,
                    license = license,
                    source = "Wikimedia Commons",
                    dateAddedSec = dateAddedSec,
                    durationSec = durationSec,
                    width = width,
                    height = height,
                    sizeBytes = sizeBytes
                )
            )
        }
        return items
    }

    /**
     * Parses a Wikimedia Commons extmetadata date (usually `DateTimeOriginal`,
     * sometimes wrapped in HTML or followed by extra text) into epoch seconds.
     * Returns null when missing/unparseable so callers keep API order instead
     * of guessing. Numeric offsets (`+0530`) and missing zones (UTC) are
     * accepted.
     */
    internal fun parseWikimediaDate(value: String?): Long? {
        val cleaned = value?.replace(Regex("<[^>]*>"), "")?.trim() ?: return null
        val match = WIKIMEDIA_ISO_DATE_TIME.find(cleaned) ?: return null
        val date = match.groupValues[1]
        val time = match.groupValues[2]
        val zone = match.groupValues[3].ifEmpty { "Z" }
        val normalizedZone = if (zone.length == 5 && zone[3] != ':') {
            zone.substring(0, 3) + ":" + zone.substring(3)
        } else {
            zone
        }
        return runCatching {
            OffsetDateTime.parse("${date}T$time$normalizedZone").toEpochSecond()
        }.getOrNull()
    }

    /**
     * Newest-first ordering for stock items. When no item has a known date the
     * input order is returned unchanged (Openverse image results carry no
     * date); otherwise dated items come first, newest first, and undated items
     * keep their API order after them. The sort is stable.
     */
    fun sortStockNewestFirst(items: List<StockItem>): List<StockItem> {
        if (items.none { it.dateAddedSec != null }) return items
        return items.sortedWith(
            compareByDescending<StockItem> { it.dateAddedSec ?: Long.MIN_VALUE }
        )
    }

    /**
     * Fetches and parses image results. Network, HTTP and parse errors are
     * thrown to the caller, which shows the retry state instead of hiding the
     * failure behind an empty list.
     */
    suspend fun searchImages(query: String): List<StockItem> {
        return parseImages(fetchText(imageSearchUrl(query)))
    }

    /**
     * Same contract as [searchImages]: failures reach the caller. When
     * [fallbackToNature] is false an empty category stays empty instead of
     * returning unrelated nature videos (Script-to-Video matches by relevance).
     */
    suspend fun searchVideos(query: String, fallbackToNature: Boolean = true): List<StockItem> {
        val items = parseVideos(fetchText(videoSearchUrl(query)))
        if (items.isNotEmpty() || !fallbackToNature) return items
        // Category empty/unavailable: fall back to the nature videos
        // category (blank query) so the tab never shows only bundled items.
        return parseVideos(fetchText(videoSearchUrl("")))
    }

    /**
     * Resolves an HD or SD download URL for a single Wikimedia video item.
     * Falls back to [item.downloadUrl] if derivatives cannot be fetched.
     */
    suspend fun resolveVideoDownloadUrl(item: StockItem, preferHd: Boolean): String {
        if (!item.isVideo || item.source != "Wikimedia Commons" || item.id.startsWith("fallback-")) {
            return item.downloadUrl
        }
        return runCatching {
            parseVideoStreamUrl(fetchText(videoQualityUrl(item.id)), preferHd)
        }.getOrNull() ?: item.downloadUrl
    }

    suspend fun download(url: String, dest: File, onProgress: (Float) -> Unit = {}): File {
        return withContext(Dispatchers.IO) {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (!currentCoroutineContext().isActive) {
                    throw CancellationException("Download cancelled")
                }
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IOException("Download failed: HTTP $code for $url")
                }
                dest.parentFile?.mkdirs()
                val total = connection.contentLengthLong
                if (!StockApiConfig.isWithinDownloadLimit(total)) {
                    val mb = total / (1024L * 1024L)
                    throw IOException("File too large to download safely (${mb} MB exceeds 250 MB cap)")
                }
                var downloaded = 0L

                connection.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            if (!currentCoroutineContext().isActive) {
                                throw CancellationException("Download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            downloaded += read
                            if (downloaded > StockApiConfig.MAX_STOCK_DOWNLOAD_BYTES) {
                                throw IOException("Download exceeded 250 MB safety limit and was aborted")
                            }
                            output.write(buffer, 0, read)
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            } else {
                                onProgress(0f)
                            }
                        }
                    }
                }
                dest.parentFile?.let { StockApiConfig.pruneCacheDir(it, keepFile = dest) }
                onProgress(1f)
                dest
            } catch (t: Throwable) {
                if (dest.exists()) {
                    dest.delete()
                }
                throw t
            } finally {
                connection.disconnect()
            }
        }
    }

    private suspend fun fetchText(urlString: String): String {
        return withContext(Dispatchers.IO) {
            var lastError: IOException? = null
            for (attempt in 0..1) {
                try {
                    return@withContext fetchTextOnce(urlString, if (attempt == 0) TIMEOUT_MS else 6_000)
                } catch (e: IOException) {
                    lastError = e
                    if (attempt == 0 && isRetryable(e)) {
                        try {
                            Thread.sleep(800L)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
            }
            throw lastError ?: IOException("Request failed for $urlString")
        }
    }

    private fun isRetryable(e: IOException): Boolean {
        val code = Regex("HTTP (\\d{3})").find(e.message.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: return true
        return code == 429 || code >= 500
    }

    private fun fetchTextOnce(urlString: String, timeoutMs: Int = TIMEOUT_MS): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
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
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
