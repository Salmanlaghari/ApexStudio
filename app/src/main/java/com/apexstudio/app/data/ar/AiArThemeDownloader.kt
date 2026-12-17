package com.apexstudio.app.data.ar

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * On-demand per-effect download (Prince, 17 Dec 2026): tapping a card
 * downloads only that effect's full theme PNG (~58 KB) from the Drive
 * pack zip with an HTTP Range request — never the whole 37 MB pack,
 * and the user never downloads anything by hand. The file is SHA-256
 * verified and cached; a cached effect applies instantly next time
 * with no progress circle.
 */
object AiArThemeDownloader {

    fun cacheDir(context: Context): File =
        File(context.filesDir, "ar_effects/themes").apply { mkdirs() }

    fun cachedFile(context: Context, spec: ArEffectSpec): File =
        File(cacheDir(context), "${spec.id}.png")

    fun isCached(context: Context, spec: ArEffectSpec): Boolean {
        val f = cachedFile(context, spec)
        return f.isFile && f.length() == spec.themeLength && spec.themeLength > 0
    }

    /** Ids already downloaded, for the panel's downloaded marks. */
    fun cachedIds(context: Context): Set<String> =
        cacheDir(context).listFiles()
            ?.filter { it.isFile && it.length() > 0 }
            ?.map { it.nameWithoutExtension }
            ?.toSet()
            ?: emptySet()

    sealed interface Result {
        data class Ready(val file: File) : Result
        /** Plain-words failure for the user; tap the card to retry. */
        data class Failed(val message: String) : Result
    }

    suspend fun download(
        context: Context,
        spec: ArEffectSpec,
        onProgress: (Float) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        val target = cachedFile(context, spec)
        if (isCached(context, spec)) {
            onProgress(1f)
            return@withContext Result.Ready(target)
        }
        if (spec.themeOffset < 0 || spec.themeLength <= 0) {
            return@withContext Result.Failed("Ye effect abhi tayyar nahi. Dobara try karein.")
        }
        val tmp = File(target.parentFile, "${spec.id}.part")
        try {
            val conn = (URL(AiArEffectsRegistry.THEMES_PACK_URL)
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty(
                    "Range",
                    "bytes=${spec.themeOffset}-${spec.themeOffset + spec.themeLength - 1}"
                )
            }
            try {
                // 206 = exactly this effect's bytes. A 200 would mean the
                // server ignored Range and is sending the whole pack —
                // refuse it instead of silently downloading 37 MB.
                val rangeTotal = conn.getHeaderField("Content-Range")
                    ?.substringAfter('/', "")?.toLongOrNull()
                if (rangeTotal != null &&
                    rangeTotal != AiArEffectsRegistry.THEMES_PACK_SIZE_BYTES
                ) {
                    return@withContext Result.Failed(
                        "Effect pack purana ho gaya hai. App update karke dobara try karein."
                    )
                }
                if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    return@withContext Result.Failed(
                        "Download nahi ho saka. Internet check karke dobara tap karein."
                    )
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            done += read
                            onProgress(
                                (done.toFloat() / spec.themeLength).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                if (done != spec.themeLength || sha != spec.themeSha256) {
                    tmp.delete()
                    return@withContext Result.Failed(
                        "Download adhoora reh gaya. Dobara tap karein."
                    )
                }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                onProgress(1f)
                Result.Ready(target)
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            tmp.delete()
            throw e
        } catch (e: Exception) {
            tmp.delete()
            Result.Failed("Download nahi ho saka. Internet check karke dobara tap karein.")
        }
    }
}
