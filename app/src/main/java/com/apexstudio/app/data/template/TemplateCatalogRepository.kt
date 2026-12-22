package com.apexstudio.app.data.template

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.coerceAtLeast
import kotlin.math.max
import kotlin.math.min

/**
 * Loads the Drive-hosted template catalog.
 *
 * Templates are downloaded as [TemplatePackage] recipes from a configurable
 * Drive direct-download URL ([catalogUrl]). The manifest itself is a JSON
 * [TemplateCatalogManifest]. Preview images are lazy-loaded from their own
 * Drive URLs and cached in the app cache dir keyed by SHA-256.
 *
 * A configurable [catalogUrl] lets production point at the real Drive
 * direct-download link; tests and offline builds can point at a bundled
 * fixture or return empty.
 */
object TemplateCatalogRepository {
    /** Drive direct-download URL of the template catalog manifest JSON. */
    var catalogUrl: String = ""
        private set

    /** Bundled lightweight catalog index asset (metadata only, no template payloads). */
    private const val BUNDLED_CATALOG_ASSET = "templates/catalog_index.json"

    /** Configure the manifest URL (called once at app start, e.g. from remote config). */
    fun configureCatalogUrl(url: String) {
        catalogUrl = url
    }

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** All packages currently loaded from the manifest (empty until loaded). */
    var packages: List<TemplatePackage> = emptyList()
        private set

    /** The package for [id] from the currently loaded catalog (bundled fallback when offline). */
    fun packageById(id: String): TemplatePackage? = packages.firstOrNull { it.id == id }

    /** Convert a bundled catalog [TemplatePackage] into a typed [ApexTemplate] ready for the editor.
     * Recipe fields (slots, transitions, effects, filters, background, text style, music) are
     * generated deterministically from the entry so every template is distinct and valid offline.
     */
    fun asApexTemplate(pkg: TemplatePackage): ApexTemplate {
        val r = pkg.recipe
        return ApexTemplate(
            id = pkg.id,
            name = pkg.name,
            category = pkg.category,
            aspectRatio = pkg.aspectRatio,
            beatMs = r.beatMs.coerceAtLeast(1L),
            clipSlots = r.slots.mapIndexed { index, s ->
                ApexClipSlot(
                    durationMs = s.durationMs.coerceAtLeast(1L),
                    transition = s.transition.ifBlank { "cross_dissolve" },
                    transitionDurationMs = s.transitionDurationMs.coerceAtLeast(1L),
                    effect = s.effect.ifBlank { "bloom" },
                    effectIntensity = s.effectIntensity.coerceIn(0f, 1f),
                    speed = s.speed.coerceIn(0.1f, 10f),
                    filter = s.filter.ifBlank { FILTER_LIST.first() },
                    filterIntensity = s.filterIntensity.coerceIn(0f, 1f)
                )
            },
            musicTrack = ApexMusicTrack(
                id = pkg.musicTrack.id,
                source = pkg.musicTrack.source.ifBlank { "royalty" },
                title = pkg.musicTrack.title.ifBlank { pkg.name },
                bpm = pkg.musicTrack.bpm.coerceAtLeast(1),
                durationMs = pkg.musicTrack.durationMs.coerceAtLeast(1L)
            ),
            themeBackground = ApexThemeBackground(
                wallpaperAssetId = "",
                assetPath = pkg.previewPath,
                sha256 = pkg.previewImageSha256,
                name = pkg.name,
                fallbackStartArgb = r.themeBackground.fallbackStartArgb,
                fallbackEndArgb = r.themeBackground.fallbackEndArgb,
                inset = r.themeBackground.inset.coerceIn(0f, 0.5f),
                mode = r.themeBackground.mode.ifBlank { "GRADIENT" }
            ),
            textStyle = ApexTextStyle(
                fontFamily = r.textStyle.fontFamily.ifBlank { "sans" },
                titleColorArgb = r.textStyle.titleColorArgb,
                subtitleColorArgb = r.textStyle.subtitleColorArgb,
                titleAnimation = r.textStyle.titleAnimation.ifBlank { "FADE_IN" },
                subtitleAnimation = r.textStyle.subtitleAnimation.ifBlank { "SLIDE_UP" },
                titleSizeScale = r.textStyle.titleSizeScale.coerceIn(0.5f, 2f),
                subtitleSizeScale = r.textStyle.subtitleSizeScale.coerceIn(0.5f, 2f),
                sampleTitle = r.textStyle.sampleTitle.ifBlank { pkg.name },
                sampleSubtitle = r.textStyle.sampleSubtitle.ifBlank { pkg.category },
                textAlign = r.textStyle.textAlign.ifBlank { "CENTER" },
                isBold = r.textStyle.isBold,
                isItalic = r.textStyle.isItalic,
                letterSpacingEm = r.textStyle.letterSpacingEm,
                bgArgb = r.textStyle.bgArgb,
                titleX = r.textStyle.titleX,
                titleY = r.textStyle.titleY,
                subtitleX = r.textStyle.subtitleX,
                subtitleY = r.textStyle.subtitleY
            )
        )
    }

    /** Test accessor: default recipe produced for a bundled catalog entry. */
    fun defaultRecipeForTest(entry: TemplateCatalogIndexEntry): TemplateRecipe = defaultRecipe(entry)

    /** Last load error, if any. */
    var lastError: String? = null
        private set

    /**
     * Download + verify the catalog manifest. Returns the packages on success.
     * Call off the main thread.
     */
    suspend fun loadCatalog(context: Context): List<TemplatePackage> {
        lastError = null
        return withContext(Dispatchers.IO) {
            val url = catalogUrl.ifBlank {
                Logger.w("TemplateCatalogRepository", "No Drive catalog URL wired; loading bundled fallback catalog")
                return@withContext loadBundledCatalog(context)
            }
            val manifestJson = downloadString(url)
            val manifest: TemplateCatalogManifest = try {
                json.decodeFromString(manifestJson)
            } catch (e: Exception) {
                lastError = "Catalog manifest could not be parsed: ${e.message}"
                packages = emptyList()
                return@withContext emptyList()
            }
            val verified = manifest.packages.filter { p ->
                verifyPackageSha256(p)
            }
            packages = verified
            lastError = if (verified.size < manifest.packages.size) {
                "Some packages failed SHA-256 verification and were skipped"
            } else null
            verified
        }
    }

    /**
     * Loads the bundled lightweight catalog index from app assets when no Drive catalog URL is wired.
     * Keeps the gallery non-empty offline; packages/previews are still resolved (downloaded) on apply.
     */
    private suspend fun loadBundledCatalog(context: Context): List<TemplatePackage> {
        val jsonText = context.assets.open(BUNDLED_CATALOG_ASSET).bufferedReader().use { it.readText() }
        val index: TemplateCatalogIndex = try {
            json.decodeFromString(jsonText)
        } catch (e: Exception) {
            lastError = "Bundled template catalog could not be parsed: ${e.message}"
            return emptyList()
        }
        val loaded = index.packages.map { entry ->
            TemplatePackage(
                id = entry.id,
                name = entry.name,
                category = entry.category,
                durationMs = entry.durationMs,
                slotCount = entry.slotCount,
                aspectRatio = entry.aspectRatio,
                packagePath = entry.packagePath,
                packageSha256 = entry.packageSha256,
                previewPath = entry.previewPath,
                previewImageSha256 = entry.previewImageSha256,
                musicTrack = entry.musicTrack,
                sizeBytes = entry.sizeBytes,
                recipe = defaultRecipe(entry)
            )
        }
        packages = loaded
        lastError = null
        return loaded
    }

    /** Download a preview image, cache it by SHA-256, and return the local File. */
    suspend fun previewImageFile(
        context: Context,
        pkg: TemplatePackage
    ): File? {
        return withContext(Dispatchers.IO) {
            val baseUrl = catalogUrl.ifBlank {
                Logger.w("TemplateCatalogRepository", "No Drive catalog base URL wired; cannot load preview ${pkg.id}")
                return@withContext null
            }
            val previewUrl = pkg.previewImageUrl(baseUrl)
            val cacheDir = context.cacheDir
            val cached = File(cacheDir, "preview_${pkg.previewImageSha256}.jpg")
            if (cached.exists() && cached.length() > 0L) {
                cached
            } else {
                val bytes = try {
                    downloadBytes(previewUrl)
                } catch (e: Exception) {
                    Logger.w("TemplateCatalogRepository", "Preview download failed for ${pkg.id}: ${e.message}")
                    null
                }
                if (bytes == null || bytes.isEmpty()) {
                    null
                } else {
                    val sha = sha256(bytes)
                    if (sha != pkg.previewImageSha256) {
                        Logger.w("TemplateCatalogRepository",
                            "Preview SHA-256 mismatch for ${pkg.id}")
                        null
                    } else {
                        cached.outputStream().use { it.write(bytes) }
                        cached
                    }
                }
            }
        }
    }

    /** Decode a cached preview image File into a Bitmap for the gallery card. */
    fun decodePreview(file: File, maxDimension: Int = 512): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            file.inputStream().use { BitmapFactory.decodeStream(it, null, options) }
            val inSampleSize = computeInSampleSize(options, maxDimension, maxDimension)
            val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            file.inputStream().use { BitmapFactory.decodeStream(it, null, decodeOptions) }
        } catch (e: Exception) {
            null
        }
    }

    // ---------- private ----------

    private fun verifyPackageSha256(pkg: TemplatePackage): Boolean {
        if (pkg.packageSha256.isBlank() || pkg.previewImageSha256.isBlank()) {
            lastError = "Package ${pkg.id} missing SHA-256"
            return false
        }
        // We cannot verify the package bytes before downloading them; the
        // downloader ([TemplatePackageDownloader]) verifies bytes at fetch time.
        // Here we only reject packages that are missing checksums outright.
        return true
    }

    private suspend fun downloadString(urlString: String): String {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        return try {
            val code = conn.responseCode
            if (code != 200) throw RuntimeException("Manifest HTTP $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadBytes(urlString: String): ByteArray? {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        return try {
            val code = conn.responseCode
            if (code != 200) {
                Logger.w("TemplateCatalogRepository", "Preview HTTP $code for $urlString")
                null
            } else {
                conn.inputStream.use { it.readBytes() }
            }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun computeInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /** For Compose previews / tests: expose a snapshot without loading. */
    @Composable
    fun currentPackagesSnapshot(): List<TemplatePackage> = remember { packages }
}

/** Metadata-only entry from the bundled lightweight catalog index (no template payloads/recipes). */
@Serializable
data class TemplateCatalogIndexEntry(
    val id: String,
    val name: String,
    val category: String,
    val durationMs: Long,
    val slotCount: Int,
    val aspectRatio: String = "9:16",
    val packagePath: String,
    val packageSha256: String,
    val previewPath: String,
    val previewImageSha256: String,
    val musicTrack: TemplateMusicReference,
    val sizeBytes: Long = 0L
)

/** Top-level bundled catalog index: metadata only, decodable from the template_bundle/manifest.json shape. */
@Serializable
data class TemplateCatalogIndex(
    val version: Int = 1,
    val count: Int = 0,
    val updatedAt: String = "",
    val packages: List<TemplateCatalogIndexEntry> = emptyList()
)

/** Deterministic per-template style picks so every bundled template is distinct but valid. */
private val FILTER_LIST = ApexTemplateCatalog.FILTER_IDS.toList()
private val TRANSITION_LIST = ApexTemplateCatalog.ALLOWED_TRANSITIONS.toList()
private val EFFECT_LIST = listOf("bloom", "glitch", "rgb_jitter", "soft_blur", "lens_flare", "shake", "vignette", "prism", "light_leak", "motion_streak")
private val FONT_LIST = ApexTemplateCatalog.FONT_FAMILIES.toList()

/**
 * Builds a minimal metadata-derived recipe so gallery cards render: a gradient backdrop,
 * sample title/subtitle from the index, and slots distributed so totalDurationMs and
 * slotCount match the index metadata exactly (no real template payloads bundled).
 */
private fun defaultRecipe(entry: TemplateCatalogIndexEntry): TemplateRecipe {
    val beatMs = 100L
    val slotCount = entry.slotCount.coerceAtLeast(1)
    val durationMs = entry.durationMs.coerceAtLeast(1L)
    val style = entryStyle(entry)
    val slots = buildSlots(durationMs, slotCount, beatMs, style.filter, style.effect)
    return TemplateRecipe(
        aspectRatio = entry.aspectRatio,
        beatMs = beatMs,
        slots = slots,
        themeBackground = TemplateThemeBackground(
            mode = "GRADIENT",
            name = entry.name,
            fallbackStartArgb = style.startArgb,
            fallbackEndArgb = style.endArgb,
            inset = 0.06f
        ),
        textStyle = TemplateTextStyle(
            fontFamily = style.fontFamily,
            titleColorArgb = 0xFFFFFFFFL,
            subtitleColorArgb = 0xFFFFFFFFL,
            titleAnimation = "FADE_IN",
            subtitleAnimation = "SLIDE_UP",
            titleSizeScale = 1.28f,
            subtitleSizeScale = 0.72f,
            sampleTitle = entry.name,
            sampleSubtitle = entry.category,
            textAlign = "CENTER",
            isBold = true,
            isItalic = false,
            titleX = 0.5f,
            titleY = 0.10f,
            subtitleX = 0.5f,
            subtitleY = 0.92f
        ),
        musicTrack = entry.musicTrack
    )
}

    private data class EntryStyle(val fontFamily: String, val startArgb: Long, val endArgb: Long, val filter: String, val effect: String)

private fun entryStyle(entry: TemplateCatalogIndexEntry): EntryStyle {
    val i = entry.id.hashCode().toInt().and(0x7fffffff)
    return EntryStyle(
        fontFamily = FONT_LIST[i % FONT_LIST.size],
        startArgb = themeStart(i),
        endArgb = themeEnd(i),
        filter = FILTER_LIST[i % FILTER_LIST.size],
        effect = EFFECT_LIST[i % EFFECT_LIST.size]
    )
}

private fun themeStart(i: Int): Long {
    // Deterministic opaque gradient start derived from the template id.
    val seed = (i * 2654435761 and 0x7fffffff).toInt()
    return opaqueArgb(seed, 0xFF222222L, 0xFF444444L)
}

private fun themeEnd(i: Int): Long {
    val seed = (i * 1597334677 and 0x7fffffff).toInt()
    return opaqueArgb(seed, 0xFF111114L, 0xFF222222L)
}

private fun opaqueArgb(seed: Int, floor: Long, span: Long): Long {
    val v = (seed.abs() % 128L)
    return (floor + v).coerceAtLeast(0xFF000000L) or 0xFF000000L
}

private fun buildSlots(durationMs: Long, slotCount: Int, beatMs: Long, filter: String, effect: String): List<TemplateSlot> {
    if (slotCount <= 0) return emptyList()
    val base = (durationMs / slotCount / beatMs) * beatMs
    val remainder = durationMs - base * slotCount
    val slotDurs = (0 until slotCount).map { i ->
        val raw = if (i == slotCount - 1) base + remainder else base
        (raw / beatMs) * beatMs
    }
    return slotDurs.mapIndexed { i, slotDur ->
        val nextDur = slotDurs[(i + 1) % slotCount]
        val handleLimit = min(slotDur, nextDur) / 2L
        TemplateSlot(
            index = i,
            durationMs = slotDur.coerceAtLeast(1L),
            transition = TRANSITION_LIST.first { t -> t == "cross_dissolve" },
            transitionDurationMs = min(300L, handleLimit).coerceIn(100L, handleLimit.coerceAtLeast(100L)),
            effect = effect,
            effectIntensity = 0.3f,
            speed = 1f,
            filter = filter,
            filterIntensity = 0.8f
        )
    }
}

/** Minimal logger so the repository compiles without depending on app logger. */
private object Logger {
    fun w(tag: String, msg: String) = android.util.Log.w(tag, msg)
}
