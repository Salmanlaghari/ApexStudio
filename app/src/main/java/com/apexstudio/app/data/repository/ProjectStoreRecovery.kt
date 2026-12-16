package com.apexstudio.app.data.repository

object ProjectStoreRecovery {

    fun <T> decodeWithFallback(
        primaryRaw: String?,
        backupRaw: String?,
        decode: (String) -> T?
    ): T? {
        if (isValid(primaryRaw, decode)) {
            return decode(primaryRaw!!)
        }
        if (isValid(backupRaw, decode)) {
            return decode(backupRaw!!)
        }
        return null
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
