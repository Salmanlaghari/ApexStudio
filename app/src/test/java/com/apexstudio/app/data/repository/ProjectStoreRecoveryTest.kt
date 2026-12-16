package com.apexstudio.app.data.repository

import org.junit.Assert.*
import org.junit.Test

class ProjectStoreRecoveryTest {

    private val decodeOk: (String) -> String? = { s ->
        if (s.startsWith("ok:")) s else null
    }

    private val decodeThrow: (String) -> String? = { s ->
        if (s == "boom") throw RuntimeException("boom")
        if (s.startsWith("ok:")) s else null
    }

    @Test
    fun testPrimaryValidWins() {
        val result = ProjectStoreRecovery.decodeWithFallback("ok:primary", "ok:backup", decodeOk)
        assertEquals("ok:primary", result)
    }

    @Test
    fun testCorruptPrimaryFallsBackToBackup() {
        val result = ProjectStoreRecovery.decodeWithFallback("bad:primary", "ok:backup", decodeOk)
        assertEquals("ok:backup", result)
    }

    @Test
    fun testBothCorruptReturnsNull() {
        val result = ProjectStoreRecovery.decodeWithFallback("bad:primary", "bad:backup", decodeOk)
        assertNull(result)
    }

    @Test
    fun testBlankPrimaryUsesBackup() {
        val result = ProjectStoreRecovery.decodeWithFallback("", "ok:backup", decodeOk)
        assertEquals("ok:backup", result)
    }

    @Test
    fun testNextBackupRawRotatesValidPrimary() {
        val backup = ProjectStoreRecovery.nextBackupRaw("ok:primary", "ok:oldBackup", decodeOk)
        assertEquals("ok:primary", backup)
    }

    @Test
    fun testNextBackupRawKeepsOldBackupWhenPrimaryCorrupt() {
        val backup = ProjectStoreRecovery.nextBackupRaw("bad:primary", "ok:oldBackup", decodeOk)
        assertEquals("ok:oldBackup", backup)
    }

    @Test
    fun testNextBackupRawNullWhenBothBadOrAbsent() {
        var backup = ProjectStoreRecovery.nextBackupRaw("bad:primary", "bad:backup", decodeOk)
        assertNull(backup)
        backup = ProjectStoreRecovery.nextBackupRaw(null, null, decodeOk)
        assertNull(backup)
        backup = ProjectStoreRecovery.nextBackupRaw("", "", decodeOk)
        assertNull(backup)
    }

    @Test
    fun testDecodeThrowHandledAsInvalid() {
        val result = ProjectStoreRecovery.decodeWithFallback("boom", "ok:backup", decodeThrow)
        assertEquals("ok:backup", result)
    }

    @Test
    fun testIsValidHandlesThrow() {
        assertFalse(ProjectStoreRecovery.isValid("boom", decodeThrow))
        assertTrue(ProjectStoreRecovery.isValid("ok:good", decodeThrow))
        assertFalse(ProjectStoreRecovery.isValid("bad", decodeThrow))
        assertFalse(ProjectStoreRecovery.isValid(null, decodeThrow))
        assertFalse(ProjectStoreRecovery.isValid("", decodeThrow))
    }
}
