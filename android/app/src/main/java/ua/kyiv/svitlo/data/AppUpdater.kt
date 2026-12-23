package ua.kyiv.svitlo.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val apkUrl: String
)

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(val progressPercent: Int) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

object AppUpdater {

    private const val LATEST_RELEASE_API = "https://api.github.com/repos/Miroboku/Light/releases/latest"
    private const val RAW_REPO_BASE = "https://github.com/Miroboku/Light/raw"
    private val APK_URL_REGEX = Regex("""https://github\.com/Miroboku/Light/[^\s)"'<>]+\.apk""", RegexOption.IGNORE_CASE)

    fun currentVersionName(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    suspend fun checkLatestRelease(currentVersion: String): AppReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                useCaches = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SvitloKyiv/$currentVersion")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val release = parseLatestRelease(raw) ?: return@withContext null
                if (isNewerVersion(release.versionName, currentVersion)) release else null
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseLatestRelease(rawJson: String): AppReleaseInfo? {
        val root = JSONObject(rawJson)
        if (root.optBoolean("draft", false)) return null
        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null
        val versionName = normalizeVersion(tagName)
        val title = root.optString("name", "").trim().ifEmpty { tagName }
        val body = root.optString("body", "").trim()

        // 1. Prefer attached .apk release asset
        var apkUrl: String? = null
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val dl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && dl.startsWith("https://")) {
                    apkUrl = dl
                    break
                }
            }
        }

        // 2. Fallback: direct .apk URL inside release notes
        if (apkUrl == null) {
            apkUrl = APK_URL_REGEX.find(body)?.value
        }

        // 3. Fallback: convention apk/svitlo-kyiv-<tag>.apk on the tag
        if (apkUrl == null) {
            apkUrl = "$RAW_REPO_BASE/$tagName/apk/svitlo-kyiv-$tagName.apk"
        }

        return AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            title = title,
            notes = body,
            apkUrl = apkUrl
        )
    }

    fun normalizeVersion(version: String): String =
        version.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val candParts = parseVersionNumbers(candidate)
        val currParts = parseVersionNumbers(current)
        val maxLen = maxOf(candParts.size, currParts.size)
        for (i in 0 until maxLen) {
            val a = candParts.getOrElse(i) { 0 }
            val b = currParts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parseVersionNumbers(version: String): List<Int> {
        return normalizeVersion(version)
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "svitlo-kyiv-${release.versionName}.apk")
            val tmpFile = File(updatesDir, "svitlo-kyiv-download.tmp")

            val conn = openFollowingRedirects(release.apkUrl)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("Помилка завантаження (HTTP $code)"))
                }
                val totalBytes = conn.contentLengthLong
                var downloaded = 0L
                var lastReported = -1
                conn.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReported) {
                                    lastReported = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                if (downloaded < 100_000L) {
                    tmpFile.delete()
                    return@withContext Result.failure(IllegalStateException("Завантажено пошкоджений файл"))
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                onProgress(100)
                Result.success(targetFile)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun openFollowingRedirects(startUrl: String, maxRedirects: Int = 6): HttpURLConnection {
        var currentUrl = startUrl
        repeat(maxRedirects) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SvitloKyiv-Updater/1.0")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Помилка перенаправлення (HTTP $code)")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Забагато перенаправлень при завантаженні")
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
