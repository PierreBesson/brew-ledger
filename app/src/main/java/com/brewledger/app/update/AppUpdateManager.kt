package com.brewledger.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseUpdateInfo(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkFileName: String,
    val htmlUrl: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data object UpToDate : AppUpdateUiState
    data class Available(val info: ReleaseUpdateInfo) : AppUpdateUiState
    data class Downloading(val info: ReleaseUpdateInfo, val progress: Float?) : AppUpdateUiState
    data class ReadyToInstall(val info: ReleaseUpdateInfo, val apkFile: File) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

class AppUpdateManager(
    private val latestReleaseApiUrl: String = DEFAULT_LATEST_RELEASE_URL,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(latestReleaseApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "BrewLog-Android/$currentVersionName")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Empty response")
                }

                val root = json.parseToJsonElement(body).jsonObject
                val info = parseReleaseInfo(root)
                    ?: return@withContext UpdateCheckResult.Error("No APK asset found in latest release")

                if (isNewerVersion(info.versionName, currentVersionName)) {
                    UpdateCheckResult.UpdateAvailable(info)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: ReleaseUpdateInfo,
        onProgress: (Float?) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean previous APKs
        updatesDir.listFiles()?.forEach { it.delete() }
        val targetFile = File(updatesDir, info.apkFileName.ifBlank { "brewlog-update.apk" })

        val request = Request.Builder()
            .url(info.apkUrl)
            .header("User-Agent", "BrewLog-Android")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("Empty APK response")
            val totalBytes = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        } else {
                            onProgress(null)
                        }
                    }
                    output.flush()
                }
            }
        }
        targetFile
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    companion object {
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/PierreBesson/cadence-brewlog/releases/latest"

        internal fun parseReleaseInfo(root: JsonObject): ReleaseUpdateInfo? {
            val tagName = root["tag_name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (tagName.isBlank()) return null
            val versionName = normalizeVersion(tagName)
            val releaseNotes = root["body"]?.jsonPrimitive?.content?.trim().orEmpty()
            val htmlUrl = root["html_url"]?.jsonPrimitive?.content?.trim().orEmpty()

            val assets = root["assets"]?.jsonArray ?: return null
            val apkAsset = assets
                .mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                .firstOrNull { asset ->
                    val name = asset["name"]?.jsonPrimitive?.content.orEmpty()
                    name.endsWith(".apk", ignoreCase = true)
                } ?: return null

            val apkUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.content?.trim().orEmpty()
            val apkName = apkAsset["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (apkUrl.isBlank()) return null

            return ReleaseUpdateInfo(
                versionName = versionName,
                tagName = tagName,
                releaseNotes = releaseNotes,
                apkUrl = apkUrl,
                apkFileName = apkName,
                htmlUrl = htmlUrl
            )
        }

        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
            val remoteParts = parseVersionParts(remoteVersion)
            val currentParts = parseVersionParts(currentVersion)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseVersionParts(version: String): List<Int> {
            val clean = normalizeVersion(version).substringBefore("-")
            return clean.split(".").map { it.toIntOrNull() ?: 0 }
        }
    }
}
