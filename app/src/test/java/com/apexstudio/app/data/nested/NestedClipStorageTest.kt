package com.apexstudio.app.data.nested

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class NestedClipStorageTest {
    @Test
    fun `directory nests under filesDir projects`() {
        val filesDir = File("/data/files")
        val dir = NestedClipStorage.directory(filesDir, "proj1")
        assertEquals(File("/data/files/projects/proj1/nested"), dir)
    }

    @Test
    fun `collectOrphans deletes only unreferenced files`() {
        val dir = Files.createTempDirectory("nested-storage").toFile()
        try {
            val keep = File(dir, "keep.mp4").apply { writeBytes(byteArrayOf(1)) }
            val drop = File(dir, "drop.mp4").apply { writeBytes(byteArrayOf(2)) }
            val deleted = NestedClipStorage.collectOrphans(dir, setOf("keep.mp4"))
            assertEquals(listOf("drop.mp4"), deleted)
            assertTrue(keep.exists())
            assertFalse(drop.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `collectOrphans on missing directory is a no-op`() {
        val missing = File("/nonexistent/nested")
        assertEquals(emptyList<String>(), NestedClipStorage.collectOrphans(missing, emptySet()))
    }
}
