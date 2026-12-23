package com.example.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.coroutines.coroutineContext

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

sealed interface AppUpdateDialogState {
    data object Hidden : AppUpdateDialogState
    data class Available(val info: AppUpdateInfo) : AppUpdateDialogState
    data class Downloading(
        val info: AppUpdateInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateDialogState
    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkFile: File,
        val awaitingPermission: Boolean
    ) : AppUpdateDialogState
    data class Error(
        val info: AppUpdateInfo,
        val message: String
    ) : AppUpdateDialogState
}

object AppUpdateManager {
    const val UPDATE_METADATA_URL = "https://vaultchat-f2eef-default-rtdb.asia-southeast1.firebasedatabase.app/app_updates/vaultchat.json"

    private const val UPDATES_DIR_NAME = "updates"
    private const val UPDATE_APK_FILE_NAME = "vaultchat-update.apk"
    private const val TEMP_APK_FILE_NAME = "vaultchat-update.apk.tmp"

    private const val CHECK_CONNECT_TIMEOUT_MS = 5_000
    private const val CHECK_READ_TIMEOUT_MS = 5_000
    private const val DOWNLOAD_CONNECT_TIMEOUT_MS = 10_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 5
    private const val BUFFER_SIZE = 16 * 1024
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    private fun updatesDir(context: Context): File = File(context.cacheDir, UPDATES_DIR_NAME)

    fun cleanupOldApks(context: Context) {
        runCatching {
            val dir = updatesDir(context)
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                runCatching { file.deleteRecursively() }
            }
        }
    }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = openHttpsConnection(
                rawUrl = UPDATE_METADATA_URL,
                connectTimeoutMs = CHECK_CONNECT_TIMEOUT_MS,
                readTimeoutMs = CHECK_READ_TIMEOUT_MS
            ) ?: return@withContext UpdateCheckResult.Failed

            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Failed
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            if (body.isEmpty() || body == "null") {
                return@withContext UpdateCheckResult.UpToDate
            }

            val json = JSONObject(body)
            val remoteCode = json.optInt("versionCode", -1)
            val remoteName = json.optString("versionName", "").trim()
            val apkUrl = json.optString("apkUrl", "").trim()
            val changelog = json.optString("changelog", "Performance & stability update").trim()
                .ifBlank { "Performance & stability update" }

            if (remoteCode <= 0 || remoteName.isBlank() || !isValidHttpsUrl(apkUrl)) {
                return@withContext UpdateCheckResult.Failed
            }

            if (remoteCode > BuildConfig.VERSION_CODE) {
                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        versionCode = remoteCode,
                        versionName = remoteName,
                        apkUrl = apkUrl,
                        changelog = changelog
                    )
                )
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Throwable) {
            UpdateCheckResult.Failed
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isValidHttpsUrl(apkUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid HTTPS download URL"))
        }

        val dir = updatesDir(context)
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext Result.failure(IllegalStateException("Could not create updates cache folder"))
        }

        val tempFile = File(dir, TEMP_APK_FILE_NAME)
        val finalFile = File(dir, UPDATE_APK_FILE_NAME)
        runCatching { if (tempFile.exists()) tempFile.delete() }

        var conn: HttpURLConnection? = null
        try {
            conn = openHttpsConnection(
                rawUrl = apkUrl,
                connectTimeoutMs = DOWNLOAD_CONNECT_TIMEOUT_MS,
                readTimeoutMs = DOWNLOAD_READ_TIMEOUT_MS
            ) ?: return@withContext Result.failure(IllegalStateException("Insecure or invalid redirect URL"))

            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(IllegalStateException("Server returned HTTP ${conn.responseCode}"))
            }

            val totalBytes = conn.contentLengthLong.coerceAtLeast(-1L)
            var downloadedBytes = 0L
            var lastReportedPercent = -1
            var lastReportedBytes = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        val percent = if (totalBytes > 0L) {
                            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            -1
                        }

                        val shouldEmit = if (percent >= 0) {
                            percent != lastReportedPercent && (percent - lastReportedPercent >= 2 || percent == 100)
                        } else {
                            downloadedBytes - lastReportedBytes >= 128 * 1024L
                        }

                        if (shouldEmit) {
                            lastReportedPercent = percent
                            lastReportedBytes = downloadedBytes
                            onProgress(percent.coerceAtLeast(0), downloadedBytes, totalBytes)
                        }
                    }
                    output.fd.sync()
                }
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                runCatching { tempFile.delete() }
                return@withContext Result.failure(IllegalStateException("Downloaded APK is empty"))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(100, finalFile.length(), finalFile.length())
            Result.success(finalFile)
        } catch (t: Throwable) {
            runCatching { if (tempFile.exists()) tempFile.delete() }
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildUnknownSourcesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun isValidHttpsUrl(rawUrl: String): Boolean {
        return runCatching {
            val uri = URI(rawUrl)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    private fun openHttpsConnection(
        rawUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection? {
        var currentUrl = rawUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!isValidHttpsUrl(currentUrl)) return null
            val conn = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
            conn.instanceFollowRedirects = false
            conn.requestMethod = "GET"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.setRequestProperty("Accept", "*/*")
            conn.setRequestProperty("User-Agent", "VaultChat/${BuildConfig.VERSION_NAME}")

            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return null
                currentUrl = runCatching { URL(URL(currentUrl), location).toString() }.getOrElse { return null }
            } else {
                return conn
            }
        }
        return null
    }
}
