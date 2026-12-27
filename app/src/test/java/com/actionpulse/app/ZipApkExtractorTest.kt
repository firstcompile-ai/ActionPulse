package com.actionpulse.app

import com.actionpulse.app.core.util.ZipApkExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipApkExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractsFirstApkFromZipArchive() {
        val zipFile = tempFolder.newFile("artifact.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("notes.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("output/app-debug.apk"))
            zos.write("PK-fake-apk-bytes".toByteArray())
            zos.closeEntry()
        }

        val outDir = tempFolder.newFolder("extracted")
        val apk = ZipApkExtractor.extractFirstApk(zipFile, outDir)
        assertNotNull(apk)
        assertEquals("app-debug.apk", apk!!.name)
        assertEquals("PK-fake-apk-bytes", apk.readText())
    }

    @Test
    fun returnsNullWhenZipHasNoApk() {
        val zipFile = tempFolder.newFile("logs.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("build.log"))
            zos.write("ok".toByteArray())
            zos.closeEntry()
        }

        val outDir = tempFolder.newFolder("out")
        val apk: File? = ZipApkExtractor.extractFirstApk(zipFile, outDir)
        assertNull(apk)
    }
}
