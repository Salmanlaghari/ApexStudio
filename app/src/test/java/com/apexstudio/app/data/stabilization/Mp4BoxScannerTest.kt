package com.apexstudio.app.data.stabilization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Mp4BoxScannerTest {

    private val sampleA = ByteArray(16) { it.toByte() }
    private val sampleB = ByteArray(24) { (100 + it).toByte() }

    @Test
    fun findsGpmdTrackTable() {
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(sampleA, sampleB))
        val table = Mp4BoxScanner.findTrackTable(InMemoryByteSource(mp4), "gpmd")
        assertNotNull(table)
        table!!
        assertEquals(1000L, table.timescale)
        assertEquals(2, table.sampleCount)
        assertEquals(0L, table.sampleTimesUs[0])
        assertEquals(500_000L, table.sampleTimesUs[1])
        assertEquals(500_000L, table.sampleDurationUs(0))
        assertEquals(16, table.sampleSizes[0])
        assertEquals(24, table.sampleSizes[1])
        // Sample bytes land exactly where the table points.
        val source = InMemoryByteSource(mp4)
        assertEquals(sampleA.toList(), source.read(table.sampleOffsets[0], 16).toList())
        assertEquals(sampleB.toList(), source.read(table.sampleOffsets[1], 24).toList())
    }

    @Test
    fun findsGpmdTrackTableWithCo64() {
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(sampleA, sampleB), useCo64 = true)
        val table = Mp4BoxScanner.findTrackTable(InMemoryByteSource(mp4), "gpmd")
        assertNotNull(table)
        assertEquals(2, table!!.sampleCount)
    }

    @Test
    fun nonGpmdEntryTypeReturnsNull() {
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(sampleA), entryType = "avc1")
        assertNull(Mp4BoxScanner.findTrackTable(InMemoryByteSource(mp4), "gpmd"))
    }

    @Test
    fun garbageReturnsNull() {
        assertNull(Mp4BoxScanner.findTrackTable(InMemoryByteSource(ByteArray(256) { 0x55 }), "gpmd"))
        assertNull(Mp4BoxScanner.findTrackTable(InMemoryByteSource(ByteArray(0)), "gpmd"))
    }

    @Test
    fun truncatedFileReturnsNull() {
        val mp4 = GpmfFixtures.mp4WithMetadataTrack(listOf(sampleA, sampleB))
        val truncated = mp4.copyOf(mp4.size / 2)
        assertNull(Mp4BoxScanner.findTrackTable(InMemoryByteSource(truncated), "gpmd"))
    }
}
