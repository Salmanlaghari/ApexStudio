package com.apexstudio.app.data.repository

object ProjectStoreRecovery {

    fun <T> decodeWithFallback(
        primaryRaw: String?,
        backupRaw: String?,
        decode: (String) -> T?
    ): T? {
        // Decode each candidate once; the project blob can be large.
        decodeOrNull(primaryRaw, decode)?.let { return it }
        return decodeOrNull(backupRaw, decode)
    }

    private fun <T> decodeOrNull(raw: String?, decode: (String) -> T?): T? {
        if (raw.isNullOrBlank()) return null
        return try {
            decode(raw)
        } catch (e: Exception) {
            null
        }
    }

    fun <T> nextBackupRaw(
        currentPrimaryRaw: String?,
        currentBackupRaw: String?,
        decode: (String) -> T?
    ): String? {
        if (isValid(currentPrimaryRaw, decode)) {
            return currentPrimaryRaw
        }
        if (isValid(currentBackupRaw, decode)) {
            return currentBackupRaw
        }
        return null
    }

    fun <T> isValid(raw: String?, decode: (String) -> T?): Boolean {
        if (raw == null || raw.isBlank()) {
            return false
        }
        return try {
            decode(raw) != null
        } catch (e: Exception) {
            false
        }
    }
}
