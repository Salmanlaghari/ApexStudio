package com.apexstudio.app.data.template

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads and verifies a single template package with SHA-256 integrity,
 * resume/retry on failure, and offline reuse of cached templates.
 *
 * Packages live in `context.cacheDir/template_packages/<id>.json`. A package
 * is reused from cache when its on-disk SHA-256 matches the manifest's
 * [TemplatePackage.packageSha256]; otherwise it is re-downloaded (with
 * retry). Download failures surface a clear error — never a fake apply.
 */
object TemplatePackageDownloader {
    private const val MAX_RETRIES = 3

    /**
     * Download (or reuse from cache) the raw package bytes for [pkg], verifying
     * SHA-256 against the manifest. The package URL is resolved as
     * [catalog base URL]/[pkg.packagePath]. Returns the verified bytes.
     *
     * Call off the main thread. Deserialization is handled by the caller using
     * a shared [kotlinx.serialization.json.Json] instance.
     */
    suspend fun downloadAndVerify(
        context: Context,
        pkg: TemplatePackage,
        baseUrl: String = TemplateCatalogRepository.catalogUrl
    ): ByteArray {
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "template_packages").apply { mkdirs() }
            val file = File(dir, "${pkg.id}.json")

            val packageUrl = pkg.packageUrl(baseUrl)
            val bytes = if (file.exists() && file.length() > 0L &&
                sha256OfFile(file) == pkg.packageSha256) {
                // Offline reuse of a verified cached template.
                file.readBytes()
            } else {
                downloadBytesWithRetry(packageUrl, file)
            }
            // Final integrity gate on the bytes we are about to parse.
            val actual = sha256(bytes)
            if (actual != pkg.packageSha256) {
                throw RuntimeException(
                    "Package ${pkg.id} SHA-256 mismatch: expected ${pkg.packageSha256}, got $actual"
                )
            }
            bytes
        }
    }

    /** SHA-256 of a byte array. */
    fun sha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    /** SHA-256 of a file on disk. */
    fun sha256OfFile(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read: Int
            while (true) {
                read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Download with retry, writing to a temp file then atomically renaming. */
    private suspend fun downloadBytesWithRetry(urlString: String, dest: File): ByteArray {
        var last: Exception? = null
        for (attempt in 1..MAX_RETRIES) {
            try {
                return downloadBytesOnce(urlString, dest)
            } catch (e: Exception) {
                last = e
                if (attempt < MAX_RETRIES) {
                    delay(1000L * attempt)
                }
            }
        }
        throw last ?: IllegalStateException("Download failed for $urlString")
    }

    private suspend fun downloadBytesOnce(urlString: String, dest: File): ByteArray {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        return try {
            val code = conn.responseCode
            if (code != 200) throw RuntimeException("Package HTTP $code")
            val tmp = File(dest.parent, "${dest.name}.tmp")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    copyWithCap(input, output)
                }
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            dest.readBytes()
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun copyWithCap(input: InputStream, output: java.io.OutputStream) {
        val buf = ByteArray(64 * 1024)
        var copied = 0L
        val cap = 500L * 1024L * 1024L // 500 MB package cap
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            copied += n
            if (copied > cap) throw IllegalStateException("Package exceeds 500 MB cap")
            output.write(buf, 0, n)
        }
    }
}
