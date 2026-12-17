package com.apexstudio.app.data.packs.download

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32
import java.util.zip.Deflater

class ZipItemDownloaderTest {

    private fun rawDeflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArray(data.size + 64)
        val n = deflater.deflate(out)
        deflater.end()
        return out.copyOf(n)
    }

    @Test
    fun inflateAndVerify_roundTripsRawDeflateEntry() {
        val data = "ApexStudio item-wise download".repeat(40).toByteArray()
        val crc = CRC32().apply { update(data) }.value
        val result = ZipItemDownloader.inflateAndVerify(
            rawDeflate(data), data.size.toLong(), crc
        )
        assertArrayEquals(data, result)
    }

    @Test
    fun inflateAndVerify_rejectsWrongCrcAndWrongSize() {
        val data = ByteArray(512) { (it % 251).toByte() }
        val crc = CRC32().apply { update(data) }.value
        assertNull(ZipItemDownloader.inflateAndVerify(rawDeflate(data), data.size.toLong(), crc + 1))
        assertNull(ZipItemDownloader.inflateAndVerify(rawDeflate(data), data.size + 1L, crc))
        assertNull(ZipItemDownloader.inflateAndVerify(byteArrayOf(1, 2, 3), 10L, 0L))
    }

    @Test
    fun safeRelativePath_rejectsTraversal() {
        assertTrue(ZipItemDownloader.isSafeRelativePath("stickers/stk_0001.png"))
        assertTrue(ZipItemDownloader.isSafeRelativePath("filters/ff_x.cube"))
        assertFalse(ZipItemDownloader.isSafeRelativePath("../evil.png"))
        assertFalse(ZipItemDownloader.isSafeRelativePath("/abs.png"))
        assertFalse(ZipItemDownloader.isSafeRelativePath("a\\b.png"))
        assertFalse(ZipItemDownloader.isSafeRelativePath("a//b.png"))
        assertFalse(ZipItemDownloader.isSafeRelativePath(""))
    }

    @Test
    fun previewCatalog_parsesBundledShape() {
        val json = """{"pack":"stickers749","cell":96,"cols":16,"sheets":["s_0.webp"],
            "items":[{"id":"stk_0001","name":"Heart Ruby","category":"Love",
            "file":"stickers/stk_0001.png","kind":"vector","tags":["heart"],
            "off":100,"csize":50,"size":80,"crc":123}]}"""
        val catalog = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .decodeFromString(PreviewCatalog.serializer(), json)
        assertTrue(catalog.items.size == 1)
        assertTrue(catalog.items[0].entry().off == 100L)
    }

    @Test
    fun storedAndVerify_returnsDataWhenSizeAndCrcMatch() {
        val data = "ApexStudio stored entry verification".repeat(20).toByteArray()
        val crc = CRC32().apply { update(data) }.value
        val result = ZipItemDownloader.storedAndVerify(data, data.size.toLong(), crc)
        assertArrayEquals(data, result!!)
    }

    @Test
    fun storedAndVerify_returnsNullOnCrcMismatch() {
        val data = ByteArray(256) { (it * 7 % 251).toByte() }
        val crc = CRC32().apply { update(data) }.value
        assertNull(ZipItemDownloader.storedAndVerify(data, data.size.toLong(), crc + 1))
    }

    @Test
    fun storedAndVerify_returnsNullOnSizeMismatch() {
        val data = "size mismatch test".toByteArray()
        val crc = CRC32().apply { update(data) }.value
        assertNull(ZipItemDownloader.storedAndVerify(data, data.size + 10L, crc))
        assertNull(ZipItemDownloader.storedAndVerify(data, data.size - 5L, crc))
    }

    @Test
    fun storedAndVerify_rejectsEmptyEntry() {
        // A zero-size entry is never a real pack item.
        assertNull(ZipItemDownloader.storedAndVerify(ByteArray(0), 0L, 0L))
    }
}
