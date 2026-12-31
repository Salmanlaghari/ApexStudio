package com.apexstudio.app.data.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CacheBudgetManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun managedFile(
        directory: String,
        name: String,
        size: Int,
        ageSeconds: Long
    ): File {
        val file = File(tempFolder.root, "$directory/$name")
        file.parentFile.mkdirs()
        file.writeBytes(ByteArray(size) { 0 })
        file.setLastModified(System.currentTimeMillis() - ageSeconds * 1000L)
        return file
    }

    @Test
    fun enforceLimitEvictsOldestFilesFirst() {
        val oldest = managedFile("timeline_thumbs", "old.bin", 1000, 300)
        val middle = managedFile("timeline_thumbs", "middle.bin", 1000, 200)
        val newest = managedFile("timeline_thumbs", "new.bin", 1000, 100)

        val result = CacheBudgetManager(tempFolder.root).enforceLimit(1_500L)

        assertEquals(2, result.evictedFiles)
        assertEquals(1_000L, result.afterBytes)
        assertEquals(1_000L, CacheBudgetManager(tempFolder.root).usageBytes())
        assertFalse(oldest.exists())
        assertFalse(middle.exists())
        assertTrue(newest.exists())
    }

    @Test
    fun enforceLimitIsANoOpWhenWithinBudget() {
        managedFile("timeline_thumbs", "a.bin", 1000, 100)
        managedFile("sfx", "b.wav", 1000, 50)

        val result = CacheBudgetManager(tempFolder.root).enforceLimit(5_000L)

        assertEquals(0, result.evictedFiles)
        assertEquals(2_000L, result.afterBytes)
        assertEquals(2_000L, CacheBudgetManager(tempFolder.root).usageBytes())
    }

    @Test
    fun enforceLimitReportsCorrectAfterSizeWhenEvictingOneFile() {
        // Regression: the old implementation subtracted length() AFTER delete(),
        // where length() is 0, so the reported/after size was wrong.
        managedFile("timeline_thumbs", "one.bin", 1000, 300)
        managedFile("timeline_thumbs", "two.bin", 500, 200)
        managedFile("timeline_thumbs", "three.bin", 500, 100)

        val result = CacheBudgetManager(tempFolder.root).enforceLimit(1_000L)

        assertEquals(1, result.evictedFiles)
        assertEquals(1_000L, result.afterBytes)
        assertEquals(1_000L, CacheBudgetManager(tempFolder.root).usageBytes())
        assertNotEquals(2_000L, result.afterBytes)
    }

    @Test
    fun cleanRemovesEveryManagedFileAndCountsIt() {
        managedFile("timeline_thumbs", "a.bin", 100, 10)
        managedFile("transition-segments", "b.mp4", 200, 10)
        managedFile("online-stickers", "c.png", 300, 10)
        val outside = File(tempFolder.root, "project-export").apply { mkdirs() }
        File(outside, "keep.mp4").writeBytes(ByteArray(999))

        val result = CacheBudgetManager(tempFolder.root).clean()

        assertEquals(3, result.evictedFiles)
        assertEquals(0L, result.afterBytes)
        assertEquals(0L, CacheBudgetManager(tempFolder.root).usageBytes())
        assertEquals(999L, outside.walkTopDown().filter { it.isFile }.sumOf { it.length() })
    }

    @Test
    fun usageAndCleanIgnoreUnmanagedDirectories() {
        val outside = File(tempFolder.root, "exports").apply { mkdirs() }
        File(outside, "big.mp4").writeBytes(ByteArray(4096))

        assertEquals(0L, CacheBudgetManager(tempFolder.root).usageBytes())
        val result = CacheBudgetManager(tempFolder.root).clean()
        assertEquals(0, result.evictedFiles)
        assertEquals(4096L, outside.walkTopDown().filter { it.isFile }.sumOf { it.length() })
    }

    @Test
    fun emptyCacheReportsZeroUsageAndNoEviction() {
        val result = CacheBudgetManager(tempFolder.root).enforceLimit(1024L)
        assertEquals(0L, result.beforeBytes)
        assertEquals(0L, result.afterBytes)
        assertEquals(0, result.evictedFiles)
        assertFalse(result.changed)
    }
}