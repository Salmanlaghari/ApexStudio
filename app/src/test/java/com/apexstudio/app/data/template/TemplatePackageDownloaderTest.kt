package com.apexstudio.app.data.template

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.nio.charset.StandardCharsets

@RunWith(JUnit4::class)
class TemplatePackageDownloaderTest {

    @Test
    fun sha256OfFile_matches_known_digest() {
        val dir = File(java.io.File.createTempDir(), "tp")
        dir.mkdirs()
        val file = File(dir, "pkg.json")
        val bytes = "{\"id\":\"tpl_1\",\"name\":\"Test\"}".byteArray(StandardCharsets.UTF_8)
        file.outputStream().use { it.write(bytes) }
        val digest = TemplatePackageDownloader.sha256OfFile(file)
        val expected = java.security.MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(expected, digest)
    }

    @Test
    fun sha256OfFile_different_bytes_different_digest() {
        val dir = File(java.io.File.createTempDir(), "tp2")
        dir.mkdirs()
        val a = File(dir, "a.json"); a.outputStream().use { it.write("aaa".byteArray(StandardCharsets.UTF_8)) }
        val b = File(dir, "b.json"); b.outputStream().use { it.write("bbb".byteArray(StandardCharsets.UTF_8)) }
        assertEquals(false, TemplatePackageDownloader.sha256OfFile(a) == TemplatePackageDownloader.sha256OfFile(b))
    }
}
