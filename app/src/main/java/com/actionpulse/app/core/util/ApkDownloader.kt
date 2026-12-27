package com.actionpulse.app.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.actionpulse.app.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

sealed class DownloadResult {
    data class Success(val file: File, val isApk: Boolean, val extractedFromZip: Boolean) : DownloadResult()
    data class Failure(val message: String) : DownloadResult()
}

class ApkDownloader(
    private val context: Context,
    private val networkModule: NetworkModule
) {
    private val downloadsDir: File
        get() {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
            return File(base, "ActionPulse").apply { mkdirs() }
        }

    suspend fun downloadArtifact(
        archiveUrl: String,
        artifactName: String,
        onProgress: (Float, String) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val safeBase = artifactName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "artifact" }
        val tempZip = File(context.cacheDir, "apks/${safeBase}.zip").apply {
            parentFile?.mkdirs()
        }

        try {
            onProgress(0f, "Connecting to GitHub...")
            val response = networkModule.executeWithSafeRedirect(
                url = archiveUrl,
                accept = "application/vnd.github+json",
                includeAuth = true
            )
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext DownloadResult.Failure(
                        "Download failed (${resp.code}). Make sure the artifact is not expired and token has repo scope."
                    )
                }
                val body = resp.body ?: return@withContext DownloadResult.Failure("Empty artifact response.")
                val total = body.contentLength()
                var copied = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempZip).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (total > 0) {
                                onProgress(
                                    (copied.toFloat() / total.toFloat()).coerceIn(0f, 0.9f),
                                    "Downloading ${TimeFormatter.formatBytes(copied)} / ${TimeFormatter.formatBytes(total)}"
                                )
                            } else {
                                onProgress(-1f, "Downloading ${TimeFormatter.formatBytes(copied)}")
                            }
                        }
                    }
                }
            }

            onProgress(0.95f, "Inspecting archive for APK...")
            val extractedApk = ZipApkExtractor.extractFirstApk(tempZip, downloadsDir)
            if (extractedApk != null) {
                tempZip.delete()
                onProgress(1f, "Ready to install")
                DownloadResult.Success(extractedApk, isApk = true, extractedFromZip = true)
            } else {
                val targetZip = File(downloadsDir, "${safeBase}.zip")
                tempZip.copyTo(targetZip, overwrite = true)
                tempZip.delete()
                onProgress(1f, "Saved ZIP archive")
                DownloadResult.Success(targetZip, isApk = false, extractedFromZip = false)
            }
        } catch (e: Exception) {
            tempZip.delete()
            DownloadResult.Failure(e.message ?: "Artifact download failed.")
        }
    }

    suspend fun downloadReleaseAsset(
        assetApiUrl: String,
        browserDownloadUrl: String,
        assetName: String,
        isPrivateRepo: Boolean,
        onProgress: (Float, String) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val safeName = assetName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "release.apk" }
        val targetFile = File(downloadsDir, safeName)

        try {
            onProgress(0f, "Connecting to release asset...")
            val response = if (isPrivateRepo && assetApiUrl.isNotBlank()) {
                networkModule.executeWithSafeRedirect(
                    url = assetApiUrl,
                    accept = "application/octet-stream",
                    includeAuth = true
                )
            } else {
                networkModule.executeWithSafeRedirect(
                    url = browserDownloadUrl.ifBlank { assetApiUrl },
                    accept = "application/octet-stream",
                    includeAuth = false
                )
            }
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext DownloadResult.Failure("Release download failed (${resp.code}).")
                }
                val body = resp.body ?: return@withContext DownloadResult.Failure("Empty release asset.")
                val total = body.contentLength()
                var copied = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (total > 0) {
                                onProgress(
                                    (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                                    "Downloading ${TimeFormatter.formatBytes(copied)} / ${TimeFormatter.formatBytes(total)}"
                                )
                            } else {
                                onProgress(-1f, "Downloading ${TimeFormatter.formatBytes(copied)}")
                            }
                        }
                    }
                }
            }
            val isApk = safeName.endsWith(".apk", ignoreCase = true)
            onProgress(1f, if (isApk) "Ready to install" else "Saved file")
            DownloadResult.Success(targetFile, isApk = isApk, extractedFromZip = false)
        } catch (e: Exception) {
            targetFile.delete()
            DownloadResult.Failure(e.message ?: "Release download failed.")
        }
    }

    fun installApk(file: File): Result<Unit> = runCatching {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            throw IllegalStateException("Enable 'Install unknown apps' for ActionPulse, then tap Install again.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${file.name}")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun shareLogText(fileName: String, content: String) {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(context.cacheDir, "logs/$safeName").apply {
            parentFile?.mkdirs()
            writeText(content)
        }
        shareFile(file, "text/plain")
    }
}
