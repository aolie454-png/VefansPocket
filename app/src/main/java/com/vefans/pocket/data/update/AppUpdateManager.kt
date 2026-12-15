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
    private const val JSDELIVR_VERSION_JSON = "https://cdn.jsdelivr.net/gh/$GITHUB_OWNER/$GITHUB_REPO@main/version.json"

    private val GH_PROXY_PREFIXES = listOf(
        "https://hk.gh-proxy.com/",
        "https://gh-proxy.com/"
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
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
        val candidateUrls = listOf(
            LATEST_RELEASE_API,
            "${GH_PROXY_PREFIXES[0]}$LATEST_RELEASE_API",
            "${GH_PROXY_PREFIXES[1]}$LATEST_RELEASE_API",
            JSDELIVR_VERSION_JSON
        )

        var lastError: String? = null
        var saw404 = false

        for (url in candidateUrls) {
            val outcome = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json, application/json")
                    .header("User-Agent", "VefansPocket/$currentVersion")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 404) {
                        saw404 = true
                        return@runCatching null
                    }
                    if (!resp.isSuccessful) {
                        lastError = "HTTP ${resp.code}"
                        return@runCatching null
                    }
                    val body = resp.body?.string().orEmpty()
                    val info = parseReleaseJson(body)
                    if (info == null) {
                        lastError = "解析版本信息失败"
                    }
                    info
                }
            }.onFailure { e ->
                lastError = e.message
            }.getOrNull()

            if (outcome != null) {
                return@withContext if (isRemoteVersionNewer(currentVersion, outcome.versionName)) {
                    UpdateCheckResult.UpdateAvailable(outcome)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        }

        if (saw404 && lastError == null) {
            return@withContext UpdateCheckResult.UpToDate(currentVersion)
        }
        UpdateCheckResult.Error(
            if (lastError?.contains("Unable to resolve host", true) == true ||
                lastError?.contains("timeout", true) == true
            ) {
                "无法连接更新服务器，请检查网络或稍后再试"
            } else {
                "检查更新失败（${lastError ?: "网络异常"}）"
            }
        )
    }

    internal fun buildDownloadCandidateUrls(rawUrl: String): List<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return emptyList()
        if (!trimmed.startsWith("https://github.com/", ignoreCase = true)) {
            return listOf(trimmed)
        }
        return GH_PROXY_PREFIXES.map { "$it$trimmed" } + trimmed
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val rawUrl = info.apkDownloadUrl?.takeIf { it.isNotBlank() }
                ?: throw IOException("该版本未附带可直接下载的 APK 文件")
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }

            val safeFileName = (info.apkFileName?.takeIf { it.endsWith(".apk", true) }
                ?: "VefansPocket-${info.tagName}.apk")
                .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            val targetFile = File(updatesDir, safeFileName)

            val candidates = buildDownloadCandidateUrls(rawUrl)
            var lastError: Throwable? = null

            for (url in candidates) {
                targetFile.delete()
                val attempt = runCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "VefansPocket/${BuildConfig.VERSION_NAME}")
                        .get()
                        .build()

                    downloadClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IOException("HTTP ${resp.code}")
                        }
                        val contentType = resp.header("Content-Type").orEmpty()
                        if (contentType.contains("text/html", ignoreCase = true)) {
                            throw IOException("镜像返回异常页面")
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
                        verifyApk(targetFile, info.apkSizeBytes)
                    }
                }
                if (attempt.isSuccess) {
                    return@runCatching targetFile
                } else {
                    lastError = attempt.exceptionOrNull()
                    targetFile.delete()
                    onProgress(0L, info.apkSizeBytes)
                }
            }

            throw IOException("所有下载线路均失败（${lastError?.message ?: "网络超时"}），可点击「浏览器打开」下载")
        }
    }

    internal fun verifyApk(file: File, expectedBytes: Long) {
        if (file.length() < 102400 || (expectedBytes > 0 && file.length() != expectedBytes)) {
            throw IOException("安装包大小与发布记录不符")
        }
        file.inputStream().use { input ->
            if (input.read() != 0x50 || input.read() != 0x4B) throw IOException("安装包格式错误")
        }
        java.util.zip.ZipFile(file).use { zip ->
            if (zip.getEntry("AndroidManifest.xml") == null || zip.getEntry("classes.dex") == null) {
                throw IOException("安装包缺少必要文件")
            }
            val buffer = ByteArray(65536)
            for (entry in zip.entries().asSequence()) {
                if (entry.isDirectory) continue
                val crc = java.util.zip.CRC32()
                zip.getInputStream(entry).use { input ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        crc.update(buffer, 0, n)
                    }
                }
                if (crc.value != entry.crc) throw IOException("安装包数据损坏")
            }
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
