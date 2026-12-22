package com.apexstudio.app.data.template

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest

@RunWith(JUnit4::class)
class TemplatePackageDownloaderTest {

    @Test
    fun sha256OfFile_matches_known_digest() {
        val dir = Files.createTempDirectory("tp").toFile()
        try {
            val file = File(dir, "pkg.json")
            val bytes = "{\"id\":\"tpl_1\",\"name\":\"Test\"}".toByteArray(StandardCharsets.UTF_8)
            file.writeBytes(bytes)
            val digest = TemplatePackageDownloader.sha256OfFile(file)
            val expected = MessageDigest.getInstance("SHA-256")
                .digest(bytes).joinToString("") { "%02x".format(it) }
            assertEquals(expected, digest)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun sha256OfFile_different_bytes_different_digest() {
        val dir = Files.createTempDirectory("tp2").toFile()
        try {
            val a = File(dir, "a.json").apply { writeBytes("aaa".toByteArray(StandardCharsets.UTF_8)) }
            val b = File(dir, "b.json").apply { writeBytes("bbb".toByteArray(StandardCharsets.UTF_8)) }
            assertEquals(false, TemplatePackageDownloader.sha256OfFile(a) == TemplatePackageDownloader.sha256OfFile(b))
        } finally {
            dir.deleteRecursively()
        }
    }
}
