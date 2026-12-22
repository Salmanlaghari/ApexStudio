package com.apexstudio.app.data.template

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.apexstudio.app.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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

    /** Configure the manifest URL (called once at app start, e.g. from remote config). */
    fun configureCatalogUrl(url: String) {
        catalogUrl = url
    }

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** All packages currently loaded from the manifest (empty until loaded). */
    var packages: List<TemplatePackage> = emptyList()
        private set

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
                Logger.w("TemplateCatalogRepository", "No Drive catalog URL wired; returning empty catalog")
                packages = emptyList()
                return@withContext emptyList()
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
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = inSampleSize }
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
        conn.useStreams = true
        try {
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
        conn.useStreams = true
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
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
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

/** Minimal logger so the repository compiles without depending on app logger. */
private object Logger {
    fun w(tag: String, msg: String) = android.util.Log.w(tag, msg)
}
