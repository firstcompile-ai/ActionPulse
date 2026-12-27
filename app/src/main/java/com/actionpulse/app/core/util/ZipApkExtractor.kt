package com.actionpulse.app.core.util

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object ZipApkExtractor {
    fun extractFirstApk(zipFile: File, outputDir: File): File? {
        if (!outputDir.exists()) outputDir.mkdirs()
        val canonicalDir = outputDir.canonicalFile

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                    val safeName = File(entry.name).name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val outFile = File(canonicalDir, safeName).canonicalFile
                    if (!outFile.path.startsWith(canonicalDir.path + File.separator)) {
                        zis.closeEntry()
                        continue
                    }
                    FileOutputStream(outFile).use { fos ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            fos.write(buffer, 0, read)
                        }
                    }
                    zis.closeEntry()
                    return outFile
                }
                zis.closeEntry()
            }
        }
        return null
    }
}
