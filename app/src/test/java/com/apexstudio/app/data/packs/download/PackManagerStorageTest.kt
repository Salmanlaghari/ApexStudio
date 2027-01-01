package com.apexstudio.app.data.packs.download

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * On-disk size reporting for downloaded packs. The Packs UI must show the
 * real size of the installed payload (registry metadata can be stale), and
 * delete must remove exactly the pack directory. These cover the pure
 * measurement logic; the delete/remove flow itself is exercised by the
 * existing PackInstallValidationTest.
 */
class PackManagerStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun directorySizeSumsNestedPayloadFiles() {
        val packDir = tempFolder.newFolder("pack")
        File(packDir, "model.bin").writeBytes(ByteArray(10))
        File(packDir, "sub").mkdirs()
        File(packDir, "sub/part2.bin").writeBytes(ByteArray(20))
        File(packDir, "sub/deep").mkdirs()
        File(packDir, "sub/deep/part3.bin").writeBytes(ByteArray(30))

        assertEquals(60L, PackManager.directorySize(packDir))
    }

    @Test
    fun directorySizeIsZeroWhenThePackFolderIsMissing() {
        assertEquals(0L, PackManager.directorySize(File(tempFolder.root, "not-downloaded")))
    }

    @Test
    fun directorySizeOfAFileIsItsLength() {
        val file = tempFolder.newFile("single.bin")
        file.writeBytes(ByteArray(123))
        assertEquals(123L, PackManager.directorySize(file))
    }
}