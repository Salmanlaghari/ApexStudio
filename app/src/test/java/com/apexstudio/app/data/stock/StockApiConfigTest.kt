package com.apexstudio.app.data.stock

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockApiConfigTest {

    @Test
    fun `sanitizeApiKey trims whitespace strips newlines and rejects short or blank values`() {
        assertNull(StockApiConfig.sanitizeApiKey(null))
        assertNull(StockApiConfig.sanitizeApiKey("   "))
        assertNull(StockApiConfig.sanitizeApiKey("short"))
        assertEquals("abc12345xyz", StockApiConfig.sanitizeApiKey("  abc12345\nxyz \r "))
    }

    @Test
    fun `isWithinDownloadLimit accepts unknown size and rejects files over cap`() {
        assertTrue(StockApiConfig.isWithinDownloadLimit(-1L))
        assertTrue(StockApiConfig.isWithinDownloadLimit(StockApiConfig.MAX_STOCK_DOWNLOAD_BYTES))
        assertFalse(StockApiConfig.isWithinDownloadLimit(StockApiConfig.MAX_STOCK_DOWNLOAD_BYTES + 1L))
    }

    @Test
    fun `pruneCacheDir evicts oldest files first and preserves keepFile`() {
        val dir = Files.createTempDirectory("stock_cache_test").toFile()
        try {
            val oldest = File(dir, "old.bin").apply { writeBytes(ByteArray(100)); setLastModified(1_000L) }
            val middle = File(dir, "mid.bin").apply { writeBytes(ByteArray(100)); setLastModified(2_000L) }
            val newest = File(dir, "new.bin").apply { writeBytes(ByteArray(100)); setLastModified(3_000L) }

            val deleted = StockApiConfig.pruneCacheDir(dir, maxTotalBytes = 150L, keepFile = oldest)
            assertEquals(2, deleted)
            assertTrue("keepFile must never be deleted", oldest.exists())
            assertFalse("middle should be evicted before keepFile", middle.exists())
            assertFalse("newest should be evicted to respect maxTotalBytes while keeping oldest", newest.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
