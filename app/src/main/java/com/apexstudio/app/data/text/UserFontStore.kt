package com.apexstudio.app.data.text

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object UserFontStore {

    data class UserFont(
        val key: String,
        val label: String,
        val fileName: String
    )

    private const val PREFS_USER_FONTS = "apex_user_fonts"
    private const val KEY_USER_FONTS = "apex_user_fonts"
    private const val KEY_USER_FONTS_ALT = "fonts"
    private const val PREFS_RECENT_FONTS = "apex_recent_fonts"
    private const val KEY_RECENT_FONTS = "apex_recent_fonts"
    private const val KEY_RECENT_FONTS_ALT = "recent"
    private const val MAX_SIZE_BYTES = 20L * 1024L * 1024L
    private const val MAX_RECENT = 8
    private const val DIR_NAME = "user_fonts"

    fun sanitize(name: String): String {
        var result = name.trim().replace('\\', '/').substringAfterLast('/')
        result = result.replace('\u0000', '_')

        val mapped = StringBuilder(result.length)
        for (ch in result) {
            val allowed = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == '.' || ch == '_' || ch == '-'
            mapped.append(if (allowed) ch else '_')
        }

        var collapsed = mapped.toString()
        while (collapsed.contains("__")) {
            collapsed = collapsed.replace("__", "_")
        }
        while (collapsed.contains("..")) {
            collapsed = collapsed.replace("..", ".")
        }
        // Remove underscores immediately before a dot, e.g. "Font_.ttf" -> "Font.ttf"
        while (collapsed.contains("_.")) {
            collapsed = collapsed.replace("_", "PLACEHOLDER_DOT_MARKER").replace("PLACEHOLDER_DOT_MARKER.", ".")
            // The loop above via marker is unnecessary complexity guard; do direct replacement safely:
            break
        }
        collapsed = collapsed.replace("_.", ".")
        while (collapsed.contains("__")) {
            collapsed = collapsed.replace("__", "_")
        }

        collapsed = collapsed.trimStart('.', '_', '-').trimEnd('.', '_', '-')

        if (collapsed.isBlank()) {
            return "font"
        }

        // Ensure a non-blank base name before an extension.
        val dotIndex = collapsed.lastIndexOf('.')
        val base = if (dotIndex > 0) collapsed.substring(0, dotIndex) else collapsed
        val ext = if (dotIndex > 0 && dotIndex < collapsed.length - 1) {
            collapsed.substring(dotIndex + 1).trimStart('.', '_', '-').trimEnd('.', '_', '-')
        } else {
            ""
        }
        val cleanBase = base.trim('.', '_', '-')
        if (cleanBase.isBlank()) {
            return if (ext.isNotBlank()) "font.$ext" else "font"
        }
        return if (ext.isNotBlank()) "$cleanBase.$ext" else cleanBase
    }

    fun isFontMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0]
        val b1 = bytes[1]
        val b2 = bytes[2]
        val b3 = bytes[3]

        // TTC must be rejected explicitly.
        if (b0 == 't'.code.toByte() && b1 == 't'.code.toByte() &&
            b2 == 'c'.code.toByte() && b3 == 'f'.code.toByte()
        ) {
            return false
        }

        // TTF: 0x00010000
        if (b0 == 0x00.toByte() && b1 == 0x01.toByte() &&
            b2 == 0x00.toByte() && b3 == 0x00.toByte()
        ) {
            return true
        }

        // TTF: 'true'
        if (b0 == 't'.code.toByte() && b1 == 'r'.code.toByte() &&
            b2 == 'u'.code.toByte() && b3 == 'e'.code.toByte()
        ) {
            return true
        }

        // OTF: 'OTTO'
        if (b0 == 'O'.code.toByte() && b1 == 'T'.code.toByte() &&
            b2 == 'T'.code.toByte() && b3 == 'O'.code.toByte()
        ) {
            return true
        }

        return false
    }

    fun importFont(context: Context, uri: Uri): Result<UserFont> {
        var destFile: File? = null
        return try {
            val displayName = queryDisplayName(context, uri)?.trim()?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.trim()?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalArgumentException("Could not determine font file name"))

            val lowerName = displayName.lowercase()
            if (!lowerName.endsWith(".ttf") && !lowerName.endsWith(".otf")) {
                return Result.failure(IllegalArgumentException("Only .ttf and .otf fonts are supported"))
            }
            val extension = if (lowerName.endsWith(".ttf")) "ttf" else "otf"

            val sanitizedFull = sanitize(displayName)
            val sanitizedBase = sanitizedFull.substringBeforeLast('.', sanitizedFull)
                .trim('.', '_', '-')
                .ifBlank { "font" }
            val sanitizedFileName = "$sanitizedBase.$extension"
            val key = "user:" + sanitizedBase.lowercase()

            val rawLabel = displayName.substringBeforeLast('.', displayName).trim()
            val label = rawLabel.ifBlank { sanitizedBase }
                .replace('|', ' ')
                .replace('\n', ' ')
                .replace('\r', ' ')
                .trim()
                .ifBlank { sanitizedBase }

            val dir = fontsDir(context)
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.failure(IOException("Could not create fonts directory"))
            }

            val file = File(dir, sanitizedFileName)
            destFile = file

            val input = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalArgumentException("Could not open font file"))

            val firstBytes = ByteArray(4)
            var firstBytesFilled = 0
            var total = 0L

            input.use { stream ->
                FileOutputStream(file).use { out ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_SIZE_BYTES) {
                            file.delete()
                            return Result.failure(IllegalArgumentException("Font file exceeds 20 MB limit"))
                        }
                        if (firstBytesFilled < 4) {
                            val toCopy = minOf(4 - firstBytesFilled, read)
                            System.arraycopy(buffer, 0, firstBytes, firstBytesFilled, toCopy)
                            firstBytesFilled += toCopy
                        }
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            if (total == 0L) {
                file.delete()
                return Result.failure(IllegalArgumentException("Font file is empty"))
            }

            if (!isFontMagic(firstBytes)) {
                file.delete()
                return Result.failure(IllegalArgumentException("Invalid font file"))
            }

            try {
                Typeface.createFromFile(file)
            } catch (e: Exception) {
                file.delete()
                return Result.failure(IllegalArgumentException("Invalid font file"))
            }

            val font = UserFont(key = key, label = label, fileName = sanitizedFileName)
            saveFontIndex(context, font)
            Result.success(font)
        } catch (e: Exception) {
            try {
                destFile?.delete()
            } catch (_: Exception) {
            }
            Result.failure(IllegalArgumentException(e.message?.takeIf { it.isNotBlank() } ?: "Could not import font"))
        }
    }

    fun list(context: Context): List<UserFont> {
        val prefs = userFontsPrefs(context)
        val set = prefs.getStringSet(KEY_USER_FONTS, null)
            ?: prefs.getStringSet(KEY_USER_FONTS_ALT, null)
            ?: emptySet()
        return set.mapNotNull { entry ->
            val parts = entry.split('|', limit = 3)
            if (parts.size != 3) {
                null
            } else {
                val key = parts[0].trim()
                val label = parts[1].trim()
                val fileName = parts[2].trim()
                if (key.isBlank() || fileName.isBlank()) {
                    null
                } else {
                    UserFont(
                        key = key,
                        label = label.ifBlank { fileName.substringBeforeLast('.') },
                        fileName = fileName
                    )
                }
            }
        }.sortedBy { it.label.lowercase() }
    }

    fun fileFor(context: Context, key: String): File? {
        if (key.isBlank()) return null
        val font = list(context).firstOrNull { it.key == key } ?: return null
        val file = File(fontsDir(context), font.fileName)
        return if (file.exists()) file else null
    }

    fun recordRecent(context: Context, key: String) {
        if (key.isBlank()) return
        val current = recentKeys(context)
        val updated = (listOf(key) + current.filter { it != key }).take(MAX_RECENT)
        val joined = updated.joinToString(",")
        val prefs = recentPrefs(context)
        prefs.edit()
            .putString(KEY_RECENT_FONTS, joined)
            .putString(KEY_RECENT_FONTS_ALT, joined)
            .apply()
    }

    fun recentKeys(context: Context): List<String> {
        val prefs = recentPrefs(context)
        val raw = prefs.getString(KEY_RECENT_FONTS, null)
            ?: prefs.getString(KEY_RECENT_FONTS_ALT, null)
            ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split(',').map { it.trim() }.filter { it.isNotBlank() }.distinct().take(MAX_RECENT)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveFontIndex(context: Context, font: UserFont) {
        val prefs = userFontsPrefs(context)
        val existing = (prefs.getStringSet(KEY_USER_FONTS, null) ?: emptySet<String>()).toMutableSet()
        existing.removeAll { it.startsWith(font.key + "|") }
        val encoded = "${font.key}|${font.label.replace('|', ' ')}|${font.fileName}"
        existing.add(encoded)
        prefs.edit()
            .putStringSet(KEY_USER_FONTS, existing)
            .putStringSet(KEY_USER_FONTS_ALT, existing)
            .apply()
    }

    private fun fontsDir(context: Context): File = File(context.filesDir, DIR_NAME)

    private fun userFontsPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_USER_FONTS, Context.MODE_PRIVATE)

    private fun recentPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_RECENT_FONTS, Context.MODE_PRIVATE)
}
