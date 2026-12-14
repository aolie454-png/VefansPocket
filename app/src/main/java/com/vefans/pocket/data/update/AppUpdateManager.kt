package com.vefans.pocket.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.vefans.pocket.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionName: String,
    val tagName: String,
    val releaseTitle: String,
    val changelog: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateManager {
    const val GITHUB_OWNER = "aolie454-png"
    const val GITHUB_REPO = "VefansPocket"
    const val REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val RELEASES_PAGE_URL = "$REPO_URL/releases"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
            .trim()
    }

    fun isRemoteVersionNewer(currentVersion: String, remoteVersion: String): Boolean {
        val curParts = normalizeVersion(currentVersion).split(".").map { it.toIntOrNull() ?: 0 }
        val remParts = normalizeVersion(remoteVersion).split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(curParts.size, remParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val r = remParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun parseReleaseJson(jsonBody: String): AppUpdateInfo? {
        return runCatching {
            val obj = JSONObject(jsonBody)
            val tagName = obj.optString("tag_name").trim()
            if (tagName.isBlank()) return@runCatching null
            val versionName = normalizeVersion(tagName)
            val title = obj.optString("name").trim().ifBlank { tagName }
            val body = obj.optString("body").trim().ifBlank { "包含常规功能更新与问题修复。" }
            val htmlUrl = obj.optString("html_url").trim().ifBlank { RELEASES_PAGE_URL }
            val publishedAt = obj.optString("published_at").trim().substringBefore("T")

            var apkUrl: String? = null
            var apkName: String? = null
            var apkSize = 0L
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    val dlUrl = asset.optString("browser_download_url").trim()
                    if (name.endsWith(".apk", ignoreCase = true) && dlUrl.isNotBlank()) {
                        apkUrl = dlUrl
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            AppUpdateInfo(
                versionName = versionName,
                tagName = tagName,
                releaseTitle = title,
                changelog = body,
                releasePageUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                apkSizeBytes = apkSize,
                publishedAt = publishedAt
            )
        }.getOrNull()
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "VefansPocket/$currentVersion")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    // Repository has no published GitHub Release yet
                    return@runCatching UpdateCheckResult.UpToDate(currentVersion)
                }
                if (!resp.isSuccessful) {
                    return@runCatching UpdateCheckResult.Error("检查更新失败 (HTTP ${resp.code})")
                }
                val body = resp.body?.string().orEmpty()
                val info = parseReleaseJson(body)
                    ?: return@runCatching UpdateCheckResult.Error("解析版本信息失败")
                if (isRemoteVersionNewer(currentVersion, info.versionName)) {
                    UpdateCheckResult.UpdateAvailable(info)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        }.getOrElse { e ->
            UpdateCheckResult.Error(
                if (e.message?.contains("Unable to resolve host", true) == true ||
                    e.message?.contains("timeout", true) == true
                ) {
                    "无法连接 GitHub，请检查网络或稍后再试"
                } else {
                    e.message ?: "检查更新失败"
                }
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = info.apkDownloadUrl?.takeIf { it.isNotBlank() }
                ?: throw IOException("该版本未附带可直接下载的 APK 文件")
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached update APKs
            updatesDir.listFiles()?.forEach { it.delete() }

            val safeFileName = (info.apkFileName?.takeIf { it.endsWith(".apk", true) }
                ?: "VefansPocket-${info.tagName}.apk")
                .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            val targetFile = File(updatesDir, safeFileName)

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "VefansPocket/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("下载安装包失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("下载响应为空")
                val total = body.contentLength().takeIf { it > 0 } ?: info.apkSizeBytes
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                        output.flush()
                    }
                }
            }
            targetFile
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.2f MB", mb) else String.format("%.0f KB", bytes / 1024.0)
    }
}
