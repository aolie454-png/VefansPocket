package com.vefans.pocket.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.model.AtMentionItem
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.ChatMessage
import com.vefans.pocket.data.model.ChatRoomState
import com.vefans.pocket.data.model.EditPostFormState
import com.vefans.pocket.data.model.ForumPageData
import com.vefans.pocket.data.model.ForumSmileyPack
import com.vefans.pocket.data.model.LoginFormState
import com.vefans.pocket.data.model.NewThreadFormMeta
import com.vefans.pocket.data.model.NewThreadPostOptions
import com.vefans.pocket.data.model.PollDraft
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.PmConversation
import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.model.PortalData
import com.vefans.pocket.data.model.ProfileEditData
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.PostRatingItem
import com.vefans.pocket.data.model.RateFormState
import com.vefans.pocket.data.model.SearchPageData
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.model.ThreadPreviewMeta
import com.vefans.pocket.data.model.UserMedal
import com.vefans.pocket.data.model.UserThreadRecord
import com.vefans.pocket.data.network.VefansHttpClient
import com.vefans.pocket.data.parser.VefansHtmlParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.IOException

sealed interface ActionResult<out T> {
    data class Success<T>(val data: T, val message: String? = null) : ActionResult<T>
    data class Error(val message: String, val cause: Throwable? = null) : ActionResult<Nothing>
}

internal class ForumHttpError(val status: Int, reason: String) : IOException("HTTP $status: $reason")

// Only the reader UI can opt into stale data. Never use this for submission confirmation.
internal fun <T> ActionResult<T>.forBrowsing(cached: () -> T?): ActionResult<T> {
    if (this !is ActionResult.Error || cause !is IOException) return this
    if (cause is ForumHttpError && cause.status !in 500..599) return this
    val page = cached() ?: return this
    return ActionResult.Success(page, "网络不可用，正在显示缓存")
}

class VefansRepository(
    private val context: Context,
    val httpClient: VefansHttpClient,
    val preferences: AppPreferences
) {
    val mirrorManager = httpClient.mirrorManager
    val parser = VefansHtmlParser { mirrorManager.buildUrl(it) }

    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    private val _cachedFormHash = MutableStateFlow<String?>(null)
    val cachedFormHash: StateFlow<String?> = _cachedFormHash.asStateFlow()

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val avatarPrefs = context.getSharedPreferences("vefans_avatar_cache", Context.MODE_PRIVATE)
    private val profilePrefs = context.getSharedPreferences("vefans_profile_cache", Context.MODE_PRIVATE)
    private val userAvatarCache = ConcurrentHashMap<String, String>()
    private val inFlightAvatarLookups = ConcurrentHashMap.newKeySet<String>()
    private val _avatarCache = MutableStateFlow<Map<String, String>>(emptyMap())
    val avatarCache: StateFlow<Map<String, String>> = _avatarCache.asStateFlow()
    private val _inboxUpdates = kotlinx.coroutines.flow.MutableSharedFlow<List<PmItem>>(extraBufferCapacity = 1)
    val inboxUpdates: kotlinx.coroutines.flow.SharedFlow<List<PmItem>> = _inboxUpdates
    private var localPmReads = emptySet<String>()
    private var arrivals = PmArrivals()
    private var inboxRequest = 0L
    private var unreadPmIds = emptySet<String>()
    private var readThroughPmid = 0L
    private val _unreadPmCount = MutableStateFlow(0)
    val unreadPmCount: StateFlow<Int> = _unreadPmCount.asStateFlow()
    private val _unreadAtCount = MutableStateFlow(0)
    val unreadAtCount: StateFlow<Int> = _unreadAtCount.asStateFlow()
    private val dismissedAtIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var lastProfileRefreshMs: Long = 0L

    init {
        // Hydrate persisted username -> avatarUrl map immediately (0ms on startup)
        val initial = mutableMapOf<String, String>()
        avatarPrefs.all.forEach { (k, v) ->
            val raw = v as? String
            if (k.isNotBlank() && !raw.isNullOrBlank()) {
                val resolved = mirrorManager.buildUrl(raw)
                userAvatarCache[k] = resolved
                initial[k] = resolved
            }
        }
        if (initial.isNotEmpty()) {
            _avatarCache.value = initial
        }
        // Hydrate persisted user profile immediately so "我的" opens with 0ms wait
        if (httpClient.cookieJar.hasSessionCookies()) {
            loadPersistedProfile()?.let { cached ->
                _session.value = cached
                restoreNotices(cached.username)
            }
        }
    }

    private fun savePersistedProfile(session: AuthSession) {
        runCatching {
            val obj = JSONObject().apply {
                put("username", session.username)
                put("uid", session.uid.orEmpty())
                put("avatarUrl", session.avatarUrl.orEmpty())
                put("userGroup", session.userGroup)
                put("customTitle", session.customTitle)
                put("onlineStatus", session.onlineStatus)
                put("signature", session.signature)
                put("unreadPmCount", session.unreadPmCount)
                put("creditsSummary", JSONArray().apply {
                    session.creditsSummary.forEach { (k, v) ->
                        put(JSONObject().put("k", k).put("v", v))
                    }
                })
                put("profileDetails", JSONArray().apply {
                    session.profileDetails.forEach { (k, v) ->
                        put(JSONObject().put("k", k).put("v", v))
                    }
                })
                put("medals", JSONArray().apply {
                    session.medals.forEach { m ->
                        put(JSONObject().put("iconUrl", m.iconUrl).put("title", m.title))
                    }
                })
                put("recentPosts", JSONArray().apply {
                    session.recentPosts.forEach { p ->
                        put(
                            JSONObject()
                                .put("tid", p.tid)
                                .put("title", p.title)
                                .put("forumName", p.forumName)
                                .put("postTime", p.postTime)
                                .put("statusText", p.statusText)
                        )
                    }
                })
            }
            profilePrefs.edit().putString("profile_json", obj.toString()).apply()
        }
    }

    private fun loadPersistedProfile(): AuthSession? {
        return runCatching {
            val raw = profilePrefs.getString("profile_json", null)?.takeIf { it.isNotBlank() }
                ?: return@runCatching null
            val obj = JSONObject(raw)
            val username = obj.optString("username").trim()
            if (username.isBlank()) return@runCatching null
            fun parsePairs(arr: JSONArray?): List<Pair<String, String>> {
                if (arr == null) return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val k = item.optString("k")
                        val v = item.optString("v")
                        if (k.isNotBlank()) add(k to v)
                    }
                }
            }
            val medalsArr = obj.optJSONArray("medals")
            val medals = buildList {
                if (medalsArr != null) {
                    for (i in 0 until medalsArr.length()) {
                        val item = medalsArr.optJSONObject(i) ?: continue
                        val icon = item.optString("iconUrl")
                        if (icon.isNotBlank()) {
                            add(UserMedal(iconUrl = mirrorManager.buildUrl(icon), title = item.optString("title")))
                        }
                    }
                }
            }
            val postsArr = obj.optJSONArray("recentPosts")
            val recentPosts = buildList {
                if (postsArr != null) {
                    for (i in 0 until postsArr.length()) {
                        val item = postsArr.optJSONObject(i) ?: continue
                        val tid = item.optString("tid")
                        val title = item.optString("title")
                        if (tid.isNotBlank() && title.isNotBlank()) {
                            add(
                                UserThreadRecord(
                                    tid = tid,
                                    title = title,
                                    forumName = item.optString("forumName"),
                                    postTime = item.optString("postTime"),
                                    statusText = item.optString("statusText")
                                )
                            )
                        }
                    }
                }
            }
            val avatarRaw = obj.optString("avatarUrl").trim()
            AuthSession(
                username = username,
                uid = obj.optString("uid").takeIf { it.isNotBlank() },
                avatarUrl = avatarRaw.takeIf { it.isNotBlank() }?.let { mirrorManager.buildUrl(it) },
                userGroup = obj.optString("userGroup"),
                customTitle = obj.optString("customTitle"),
                onlineStatus = obj.optString("onlineStatus"),
                creditsSummary = parsePairs(obj.optJSONArray("creditsSummary")),
                profileDetails = parsePairs(obj.optJSONArray("profileDetails")),
                medals = medals,
                signature = obj.optString("signature"),
                recentPosts = recentPosts,
                unreadPmCount = obj.optInt("unreadPmCount", 0)
            )
        }.getOrNull()
    }

    private fun clearPersistedProfile() {
        profilePrefs.edit().remove("profile_json").apply()
        lastProfileRefreshMs = 0L
    }

    private fun saveAvatarToCache(username: String, url: String) {
        val cleanName = username.trim()
        if (cleanName.isBlank()) return
        val normalized = if (url.isNotBlank()) mirrorManager.buildUrl(url) else ""
        userAvatarCache[cleanName] = normalized
        if (normalized.isNotBlank()) {
            avatarPrefs.edit().putString(cleanName, normalized).apply()
            _avatarCache.value = _avatarCache.value + (cleanName to normalized)
        }
    }

    private val smileyPackCache = ConcurrentHashMap<String, ForumSmileyPack>()
    @Volatile
    private var smileyTabs: List<Pair<String, String>> = listOf(
        "8" to "本地表情",
        "3" to "QQ表情",
        "10" to "皮揣子猫",
        "2" to "悠嘻猴"
    )

    // Fast in-memory caches so revisiting boards & threads is instant
    private data class TimedEntry<T>(val data: T, val savedAtMs: Long = System.currentTimeMillis())
    @Volatile
    private var portalCache: TimedEntry<PortalData>? = null
    private val forumCache = LruCache<String, TimedEntry<ForumPageData>>(24)
    private val threadCache = LruCache<String, TimedEntry<ThreadDetailData>>(30)
    private val userProfileCache = LruCache<String, TimedEntry<AuthSession>>(30)
    private val threadPreviewCache = LruCache<String, ThreadPreviewMeta>(120)
    private val inFlightPreviews = ConcurrentHashMap<String, Deferred<ThreadPreviewMeta>>()
    private val previewSemaphore = Semaphore(3)
    @Volatile private var sessionGeneration = 0L
    @Volatile private var recentChat: List<ChatMessage>? = null

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    @Synchronized
    private fun resetAccountData() {
        sessionGeneration++
        recentChat = null
        inFlightPreviews.values.forEach { it.cancel() }
        inFlightPreviews.clear()
        portalCache = null
        threadCache.evictAll()
        threadPreviewCache.evictAll()
        forumCache.evictAll()
        userProfileCache.evictAll()
        _cachedFormHash.value = null
        lastProfileRefreshMs = 0L
        _unreadAtCount.value = 0
        unreadPmIds = emptySet()
        _unreadPmCount.value = 0
        dismissedAtIds.clear()
        _pmBodies.value = emptyMap()
        localPmReads = emptySet()
        inboxRequest++
        arrivals = PmArrivals()
        readThroughPmid = 0L
        clearPersistedProfile()
        httpClient.imageLoader.memoryCache?.clear()
        repoScope.launch { httpClient.imageLoader.diskCache?.clear() }
    }

    private fun checkAccount(generation: Long) {
        check(generation == sessionGeneration) { "账号已切换，请刷新" }
    }

    private fun extractThreadPreview(detail: ThreadDetailData): ThreadPreviewMeta {
        if (detail.accessDeniedMessage != null || detail.currentPage != 1) return ThreadPreviewMeta()
        val op = detail.poll?.opener ?: detail.posts.firstOrNull { it.floorNumber == 1 }
        val avatar = op?.avatarUrl?.takeIf { it.isNotBlank() }
        val images = buildList {
            if (op != null) {
                op.blocks.filterIsInstance<PostContentBlock.Image>().forEach { img ->
                    val u = img.url.trim()
                    if (u.isNotBlank() && isPreviewablePhotoUrl(u)) add(u)
                }
                op.attachments.filter { it.isImage }.forEach { att ->
                    val u = (att.previewImageUrl ?: att.downloadUrl).trim()
                    if (u.isNotBlank() && isPreviewablePhotoUrl(u)) add(u)
                }
            }
        }.distinct()
        return ThreadPreviewMeta(
            authorAvatarUrl = avatar,
            previewImages = images.take(3),
            totalImageCount = images.size,
            forumName = detail.forumName,
            author = op?.author.orEmpty(),
            postTime = op?.postTime.orEmpty(),
            isPoll = detail.poll != null
        )
    }

    private fun isPreviewablePhotoUrl(url: String): Boolean {
        val lower = url.lowercase()
        return !lower.contains("/smilies/") &&
            !lower.contains("/images/common/") &&
            !lower.contains("/images/default/") &&
            !lower.contains("attachicons") &&
            !lower.contains("none.gif") &&
            !lower.contains("sticker.png")
    }

    fun getCachedThreadPreview(tid: String): ThreadPreviewMeta? {
        threadPreviewCache.get(tid)?.let { return it }
        threadCache.get("$tid:1:")?.data?.let { detail ->
            val meta = extractThreadPreview(detail)
            threadPreviewCache.put(tid, meta)
            return meta
        }
        return null
    }

    suspend fun loadThreadPreview(tid: String, authorHint: String = ""): ThreadPreviewMeta {
        val generation = sessionGeneration
        getCachedThreadPreview(tid)?.let { return it }
        val deferred = inFlightPreviews.computeIfAbsent(tid) {
            repoScope.async {
                try {
                    previewSemaphore.withPermit {
                        getCachedThreadPreview(tid)?.let { return@withPermit it }
                        val html = getHtml("viewthread.php?tid=$tid")
                        val detail = withContext(Dispatchers.Default) {
                            parser.parseThread(html, tid, 1)
                        }
                        checkAccount(generation)
                        // Pre-warm thread cache so opening this thread from Home is instant
                        if (detail.posts.isNotEmpty()) {
                            synchronized(this@VefansRepository) {
                                checkAccount(generation)
                                threadCache.put("$tid:1:", TimedEntry(detail))
                            }
                        }
                        val meta = extractThreadPreview(detail)
                        synchronized(this@VefansRepository) {
                            checkAccount(generation)
                            threadPreviewCache.put(tid, meta)
                        }
                        val opName = meta.author.ifBlank { authorHint }
                        if (opName.isNotBlank() && !meta.authorAvatarUrl.isNullOrBlank()) {
                            saveAvatarToCache(opName, meta.authorAvatarUrl)
                        }
                        meta
                    }
                } catch (_: Throwable) {
                    ThreadPreviewMeta(
                        authorAvatarUrl = userAvatarCache[authorHint.trim()]?.takeIf { it.isNotBlank() }
                    )
                } finally {
                    if (generation == sessionGeneration) inFlightPreviews.remove(tid)
                }
            }
        }
        return deferred.await()
    }

    private fun <T> TimedEntry<T>?.isFresh(ttlMs: Long): Boolean =
        this != null && (System.currentTimeMillis() - savedAtMs) <= ttlMs

    fun getCachedPortal(): PortalData? = portalCache?.data
    fun getCachedForum(
        fid: String,
        page: Int,
        typeId: String?,
        digest: Boolean,
        orderBy: String = ""
    ): ForumPageData? =
        forumCache.get("$fid:$page:${typeId.orEmpty()}:$digest:$orderBy")?.data
    fun getCachedThread(tid: String, page: Int, authorUidOnly: String?): ThreadDetailData? =
        threadCache.get("$tid:$page:${authorUidOnly.orEmpty()}")?.data

    fun invalidateThreadCache(tid: String) {
        threadPreviewCache.remove(tid)
        threadCache.snapshot().keys.filter { it.startsWith("$tid:") }.forEach { threadCache.remove(it) }
    }

    private suspend fun getHtml(pathOrUrl: String): String = getPage(pathOrUrl).first

    private suspend fun getPage(pathOrUrl: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        val req = Request.Builder().url(url).get().build()
        httpClient.okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw ForumHttpError(resp.code, resp.message)
            }
            resp.body?.string().orEmpty() to resp.request.url.toString()
        }
    }

    /**
     * Reads HTML even when the server returns HTTP 500 after flushing partial content
     * (e.g. `space.php?action=viewpro` crashes mid-template on `下载积分:` after outputting
     * `#module_userinfo` and most of `#module_userdetails > table.info`).
     */
    private suspend fun getHtmlAllowServerError(pathOrUrl: String): String = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        val req = Request.Builder().url(url).get().build()
        httpClient.okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful) return@use body
            if (resp.code in 500..599 && body.contains("<html", ignoreCase = true) || body.contains("module_userdetails", ignoreCase = true)) {
                return@use body
            }
            throw IOException("HTTP ${resp.code}: ${resp.message}")
        }
    }

    private suspend fun postForm(
        pathOrUrl: String,
        fields: Map<String, String>,
        refererPath: String? = null,
        extraFields: List<Pair<String, String>> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        val bodyBuilder = FormBody.Builder(Charsets.UTF_8)
        fields.forEach { (k, v) -> bodyBuilder.add(k, v) }
        extraFields.forEach { (k, v) -> bodyBuilder.add(k, v) }
        val reqBuilder = Request.Builder().url(url).post(bodyBuilder.build())
        if (!refererPath.isNullOrBlank()) {
            reqBuilder.header("Referer", mirrorManager.buildUrl(refererPath))
        }
        val req = reqBuilder.build()
        httpClient.submitClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${resp.message}")
            }
            resp.body?.string().orEmpty()
        }
    }

    /**
     * Compresses oversized JPEG/PNG/WebP photos to stay well under Discuz 6.x per-file limits
     * (~1.5 MB / max 1920px edge) while keeping animated GIFs and non-image files untouched.
     */
    private fun compressUploadFileIfNeeded(file: PendingUploadFile): PendingUploadFile {
        if (!file.isImage || file.mimeType.equals("image/gif", ignoreCase = true)) return file
        val maxBytes = 1_500_000
        val maxEdge = 1920
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.localFile.path, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return file
            if (file.localFile.length() <= maxBytes && srcW <= maxEdge && srcH <= maxEdge) {
                return file
            }
            var sample = 1
            while ((srcW / sample) > maxEdge || (srcH / sample) > maxEdge) {
                sample *= 2
            }
            val decoded = BitmapFactory.decodeFile(
                file.localFile.path,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return file

            val longest = maxOf(decoded.width, decoded.height)
            val scaled = if (longest > maxEdge) {
                val ratio = maxEdge.toFloat() / longest.toFloat()
                val dstW = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val dstH = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also {
                    if (it != decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            var quality = 86
            val output = java.io.File.createTempFile("scaled", ".jpg", file.localFile.parentFile)
            try {
                while (true) {
                    output.outputStream().use {
                        if (!scaled.compress(Bitmap.CompressFormat.JPEG, quality, it)) throw IOException("图片压缩失败")
                    }
                    if (output.length() <= maxBytes || quality <= 62) break
                    quality -= 8
                }
                if (!output.renameTo(file.localFile)) throw IOException("无法保存图片")
                file.copy(fileName = file.fileName.substringBeforeLast('.') + ".jpg", mimeType = "image/jpeg")
            } finally {
                scaled.recycle()
                output.delete()
            }
        }.getOrElse { file }
    }

    suspend fun stageUpload(uri: Uri): PendingUploadFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "attachment"
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val safeName = if ('.' in name || ext == null) name else "$name.$ext"
        val directory = java.io.File(context.noBackupFilesDir, "uploads").apply { mkdirs() }
        val target = java.io.File.createTempFile("post", ".bin", directory)
        try {
            val source = resolver.openInputStream(uri) ?: throw IOException("无法打开附件")
            source.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                    }
                }
            }
            if (target.length() == 0L) throw IOException("附件为空")
            compressUploadFileIfNeeded(PendingUploadFile(fileName = safeName, mimeType = mime, localFile = target))
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
    }

    /**
     * Submits a Discuz! 6.x `post.php` form as `multipart/form-data` with `attach[]` and `localid[]`
     * so uploaded images are saved directly with the post and `[local]N[/local]` tags are auto-converted
     * into `[attach]<aid>[/attach]` by the forum server.
     */
    private suspend fun postMultipartPostForm(
        pathOrUrl: String,
        fields: Map<String, String>,
        files: List<PendingUploadFile>,
        refererPath: String? = null,
        extraFields: List<Pair<String, String>> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        if (files.any { !it.localFile.isFile || it.localFile.length() == 0L }) throw IOException("附件已失效，请重新选择")
        val mp = MultipartBody.Builder().setType(MultipartBody.FORM)
        fields.forEach { (k, v) -> mp.addFormDataPart(k, v) }
        extraFields.forEach { (k, v) -> mp.addFormDataPart(k, v) }
        files.forEachIndexed { idx, file ->
            val localId = (idx + 1).toString()
            mp.addFormDataPart("localid[]", localId)
            mp.addFormDataPart(
                "attach[]",
                file.fileName,
                file.localFile.asRequestBody(file.mimeType.toMediaTypeOrNull())
            )
            mp.addFormDataPart("attachperm[]", file.readPerm.filter(Char::isDigit).ifBlank { "0" })
            mp.addFormDataPart("attachprice[]", file.price.filter(Char::isDigit).ifBlank { "0" })
            mp.addFormDataPart("attachdesc[]", file.description)
        }
        val reqBuilder = Request.Builder().url(url).post(mp.build())
        if (!refererPath.isNullOrBlank()) {
            reqBuilder.header("Referer", mirrorManager.buildUrl(refererPath))
        }
        val uploadClient = httpClient.submitClient.newBuilder()
            .writeTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        uploadClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${resp.message}")
            }
            resp.body?.string().orEmpty()
        }
    }

    suspend fun loadForumSmileyPack(stypeId: String = "8"): ActionResult<Pair<List<Pair<String, String>>, ForumSmileyPack>> =
        runCatching {
            smileyPackCache[stypeId]?.let { cached ->
                return@runCatching ActionResult.Success(smileyTabs to cached)
            }
            val page1Raw = getHtml("post.php?action=smilies&stypeid=$stypeId&inajax=1")
            val page1 = withContext(Dispatchers.Default) { parser.parseSmiliesAjaxPage(page1Raw, stypeId) }

            // Merge discovered pack tabs while keeping 本地表情 (8) first
            val mergedTabs = linkedMapOf<String, String>()
            mergedTabs["8"] = "本地表情"
            mergedTabs[stypeId] = page1.packName
            page1.otherPacks.forEach { (id, name) -> mergedTabs.putIfAbsent(id, name) }
            smileyTabs.forEach { (id, name) -> mergedTabs.putIfAbsent(id, name) }
            smileyTabs = mergedTabs.entries.map { it.key to it.value }

            val allItems = page1.items.toMutableList()
            val extraPages = page1.totalPages.coerceAtMost(6)
            if (extraPages > 1) {
                val moreItems = coroutineScope {
                    (2..extraPages).map { p ->
                        async(Dispatchers.IO) {
                            runCatching {
                                val raw = getHtml("post.php?action=smilies&stypeid=$stypeId&inajax=1&page=$p")
                                parser.parseSmiliesAjaxPage(raw, stypeId).items
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                allItems.addAll(moreItems)
            }

            val pack = ForumSmileyPack(
                stypeId = stypeId,
                name = page1.packName,
                items = allItems.distinctBy { it.code }
            )
            if (pack.items.isNotEmpty()) {
                smileyPackCache[stypeId] = pack
            }
            ActionResult.Success(smileyTabs to pack)
        }.getOrElse { ActionResult.Error(it.message ?: "加载论坛表情失败", it) }

    suspend fun loadPortal(forceRefresh: Boolean = false): ActionResult<PortalData> = runCatching {
        val generation = sessionGeneration
        val cachedPortal = portalCache
        if (!forceRefresh && cachedPortal != null && cachedPortal.isFresh(90_000L)) {
            return@runCatching ActionResult.Success(cachedPortal.data)
        }
        val fetched = coroutineScope {
            val portalDef = async(Dispatchers.IO) { getHtml("portal.php") }
            val digestDef = async(Dispatchers.IO) {
                runCatching { getHtml("digest.php") }.getOrDefault("")
            }
            val omsi1Def = async(Dispatchers.IO) {
                runCatching { getHtml("api/javascript.php?key=Vefans%20%E6%AC%A72%E4%B8%93%E9%A2%98%E7%B2%BE%E5%8D%8Emod") }.getOrDefault("")
            }
            val omsi2Def = async(Dispatchers.IO) {
                runCatching { getHtml("api/javascript.php?key=OMSI1%E6%9C%80%E6%96%B0%E6%A8%A1%E7%BB%84%20threads_g3W") }.getOrDefault("")
            }
            val ets1Def = async(Dispatchers.IO) {
                runCatching { getHtml("api/javascript.php?key=Vefans%20%E6%AC%A72%E4%B8%93%E9%A2%98mod%E6%9C%80%E6%96%B0") }.getOrDefault("")
            }
            val ets2Def = async(Dispatchers.IO) {
                runCatching { getHtml("api/javascript.php?key=Vefans%20%E6%AC%A72%E4%B8%93%E9%A2%98mod%E6%9C%80%E6%96%B02") }.getOrDefault("")
            }
            listOf(portalDef.await(), digestDef.await(), omsi1Def.await(), omsi2Def.await(), ets1Def.await(), ets2Def.await())
        }
        val html = fetched[0]
        val digestHtml = fetched[1]
        val omsi1 = fetched[2]
        val omsi2 = fetched[3]
        val ets1 = fetched[4]
        val ets2 = fetched[5]
        val data = withContext(Dispatchers.Default) {
            val base = parser.parsePortal(html)
            val digestThreads = runCatching { parser.parseDigestThreads(digestHtml) }.getOrDefault(emptyList())
            val omsiParts = listOf(omsi1, omsi2).map { runCatching { parser.parseJavascriptModFeed(it, "OMSI 2 mod区") }.getOrDefault(emptyList()) }
            val etsParts = listOf(ets1, ets2).map { runCatching { parser.parseJavascriptModFeed(it, "欧卡2mod区") }.getOrDefault(emptyList()) }
            val omsiMods = omsiParts.flatten().distinctBy { it.tid }
            val ets2Mods = etsParts.flatten().distinctBy { it.tid }
            base.copy(
                failedFeeds = buildList {
                    if (digestThreads.isEmpty()) add("最新主题")
                    if (omsiParts.any { it.isEmpty() }) add("OMSI 2 模组")
                    if (etsParts.any { it.isEmpty() }) add("欧卡 2 模组")
                },
                latestThreads = if (digestThreads.isNotEmpty()) digestThreads else base.latestThreads,
                omsiLatestMods = omsiMods,
                ets2LatestMods = ets2Mods
            )
        }
        checkAccount(generation)
        data.latestThreads.forEach { item ->
            if (item.author.isNotBlank() && !item.authorAvatarUrl.isNullOrBlank()) {
                saveAvatarToCache(item.author, item.authorAvatarUrl)
            }
        }
        val previous = _session.value
        val incoming = data.currentUser
        if (previous != null && ((incoming == null && !httpClient.cookieJar.hasSessionCookies()) ||
                (incoming?.uid != null && previous.uid != null && previous.uid != incoming.uid))) {
            resetAccountData()
            _session.value = null
        }
        if (incoming != null && _session.value == null) restoreNotices(incoming.username)
        portalCache = TimedEntry(data)
        data.formHash?.let { _cachedFormHash.value = it }
        // The portal PM total can be stale. Only count identifiable inbox messages.
        val portalAtCount = runCatching {
            unreadMentions(html).size
        }.getOrDefault(0)
        _unreadAtCount.value = portalAtCount
        if (data.currentUser != null) {
            _session.value = _session.value?.let { old ->
                old.copy(
                    username = data.currentUser.username.ifBlank { old.username },
                    uid = data.currentUser.uid ?: old.uid,
                    avatarUrl = data.currentUser.avatarUrl ?: old.avatarUrl,
                    userGroup = data.currentUser.userGroup.ifBlank { old.userGroup },
                    creditsSummary = data.currentUser.creditsSummary.ifEmpty { old.creditsSummary },
                    unreadPmCount = data.currentUser.unreadPmCount
                )
            } ?: data.currentUser
        } else if (!httpClient.cookieJar.hasSessionCookies()) {
            _session.value = null
        }
        ActionResult.Success(data)
    }.getOrElse { ActionResult.Error(it.message ?: "加载首页失败", it) }

    suspend fun loadForum(
        fid: String,
        page: Int = 1,
        typeId: String? = null,
        filterDigest: Boolean = false,
        orderBy: String = "",
        forceRefresh: Boolean = false
    ): ActionResult<ForumPageData> = runCatching {
        val generation = sessionGeneration
        val cacheKey = "$fid:$page:${typeId.orEmpty()}:$filterDigest:$orderBy"
        if (!forceRefresh) {
            val cached = forumCache.get(cacheKey)
            if (cached != null && cached.isFresh(60_000L)) {
                return@runCatching ActionResult.Success(cached.data)
            }
        }
        val params = buildList {
            add("fid=$fid")
            if (orderBy.isNotBlank()) add("orderby=$orderBy")
            if (page > 1) add("page=$page")
            if (!typeId.isNullOrBlank()) {
                add("filter=type")
                add("typeid=$typeId")
            } else if (filterDigest) {
                add("filter=digest")
            }
        }.joinToString("&")
        val html = getHtml("forumdisplay.php?$params")
        val data = withContext(Dispatchers.Default) { parser.parseForum(html, fid, page) }
        checkAccount(generation)
        if (data.accessDeniedMessage == null) {
            forumCache.put(cacheKey, TimedEntry(data))
        }
        data.formHash?.let { _cachedFormHash.value = it }
        ActionResult.Success(data)
    }.getOrElse { ActionResult.Error(it.message ?: "加载板块失败", it) }

    suspend fun findPostLocation(tid: String?, pid: String): Pair<String, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            val path = "redirect.php?goto=findpost&pid=$pid" + (tid?.let { "&ptid=$it" } ?: "")
            val request = Request.Builder().url(mirrorManager.buildUrl(path)).build()
            httpClient.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val doc = Jsoup.parse(response.body?.string().orEmpty())
                val refresh = doc.selectFirst("meta[http-equiv=refresh]")?.attr("content").orEmpty()
                val resolvedTid = parser.extractTid(response.request.url.toString())
                    ?: parser.extractTid(refresh)
                    ?: parser.extractTid(doc.selectFirst("#pid$pid a[href*=viewthread][href*=tid=]")?.attr("href"))
                    ?: tid ?: return@use null
                if (tid != null && resolvedTid != tid) return@use null
                val page = response.request.url.queryParameter("page")?.toIntOrNull()
                    ?: doc.selectFirst("div.pages strong, div.pages .current")?.text()?.trim()?.toIntOrNull()
                    ?: Regex("""[?&]page=(\d+)""").find(refresh)?.groupValues?.get(1)?.toIntOrNull()
                    ?: if (doc.getElementById("pid$pid") != null) 1 else return@use null
                resolvedTid to page
            }
        }.getOrNull()
    }

    suspend fun loadThread(
        tid: String,
        page: Int = 1,
        authorUidOnly: String? = null,
        forceRefresh: Boolean = false
    ): ActionResult<ThreadDetailData> = runCatching {
        val generation = sessionGeneration
        val cacheKey = "$tid:$page:${authorUidOnly.orEmpty()}"
        if (!forceRefresh) {
            val cached = threadCache.get(cacheKey)
            if (cached != null && cached.isFresh(90_000L)) {
                return@runCatching ActionResult.Success(cached.data)
            }
        }
        val params = buildList {
            add("tid=$tid")
            if (page > 1) add("page=$page")
            if (!authorUidOnly.isNullOrBlank()) add("authorid=$authorUidOnly")
        }.joinToString("&")
        val html = getHtml("viewthread.php?$params")
        val data = withContext(Dispatchers.Default) { parser.parseThread(html, tid, page) }
        checkAccount(generation)
        if (data.accessDeniedMessage == null && data.posts.isNotEmpty()) {
            synchronized(this) {
                checkAccount(generation)
                threadCache.put(cacheKey, TimedEntry(data))
            }
            // Opportunistically warm shared avatar cache for chatroom & messages
            data.posts.forEach { p ->
                if (p.author.isNotBlank() && !p.avatarUrl.isNullOrBlank()) {
                    saveAvatarToCache(p.author, p.avatarUrl)
                }
            }
        }
        data.formHash?.let { _cachedFormHash.value = it }
        ActionResult.Success(data)
    }.getOrElse { ActionResult.Error(it.message ?: "加载帖子失败", it) }

    suspend fun vote(thread: ThreadDetailData, selected: Set<String>): ActionResult<Unit> = runCatching {
        val generation = sessionGeneration
        check(_session.value != null) { "请先登录" }
        val poll = requireNotNull(thread.poll) { "未找到投票" }
        val tid = thread.tid
        val fid = thread.fid
        require(tid.toLongOrNull() != null && fid.toLongOrNull() != null) { "投票地址无效，请刷新" }
        val answers = poll.answers(selected)
        checkAccount(generation)
        invalidateThreadCache(tid)
        val html = postForm(
            "misc.php?action=votepoll&fid=$fid&tid=$tid",
            mapOf("formhash" to poll.formHash, "pollsubmit" to poll.submitValue),
            refererPath = "viewthread.php?tid=$tid",
            extraFields = answers
        )
        checkAccount(generation)
        val msg = Jsoup.parse(html).selectFirst("div.box.message p, #messagetext, .alert_error, .alert_right, .alert_info")
            ?.text()?.trim().orEmpty()
        if (Regex("""投票成功|投票已(?:经|經)?(?:成功|提交|记录|記錄)|感[谢謝]您?的?投票""").containsMatchIn(msg)) {
            ActionResult.Success(Unit)
        } else {
            ActionResult.Error(msg.take(180).ifBlank { "未能确认投票结果，请查看刷新后的投票状态" })
        }
    }.getOrElse {
        if (it is kotlinx.coroutines.CancellationException) throw it
        ActionResult.Error(if (it is IOException) "未能确认投票结果，请刷新查看" else it.message ?: "投票失败", it)
    }

    suspend fun loadRatingRecords(tid: String, pid: String): ActionResult<List<PostRatingItem>> = runCatching {
        val generation = sessionGeneration
        val rows = mutableListOf<PostRatingItem>()
        val seen = mutableSetOf<List<PostRatingItem>>()
        var page = 1
        var last = 1
        while (page <= last) {
            checkAccount(generation)
            val suffix = if (page == 1) "" else "&page=$page"
            val html = getHtml("misc.php?action=viewratings&tid=$tid&pid=$pid$suffix")
            val part = withContext(Dispatchers.Default) { parser.ratingPage(html, page) }
            check(seen.add(part.entries) && part.entries.isNotEmpty()) {
                "未获取到完整评分记录，请稍后重试"
            }
            rows.addAll(part.entries)
            last = maxOf(last, part.lastPage)
            page++
        }
        checkAccount(generation)
        ActionResult.Success(rows.toList())
    }.getOrElse {
        if (it is kotlinx.coroutines.CancellationException) throw it
        ActionResult.Error(it.message ?: "加载评分记录失败", it)
    }

    suspend fun searchThreads(keyword: String, page: Int = 1, nextPageUrl: String? = null): ActionResult<SearchPageData> =
        runCatching {
            val generation = sessionGeneration
            var html = if (!nextPageUrl.isNullOrBlank()) {
                getHtml(nextPageUrl)
            } else {
                val formHash = _cachedFormHash.value?.takeIf { it.isNotBlank() } ?: run {
                    val searchHtml = getHtml("search.php")
                    parser.extractFormHash(Jsoup.parse(searchHtml)).orEmpty().also {
                        if (it.isNotBlank()) _cachedFormHash.value = it
                    }
                }
                postForm(
                    "search.php?searchsubmit=yes",
                    mapOf(
                        "formhash" to formHash,
                        "srchtxt" to keyword,
                        "srchtype" to "title",
                        "srchfilter" to "all",
                        "srchfrom" to "0",
                        "before" to "",
                        "orderby" to "lastpost",
                        "ascdesc" to "desc",
                        "srchfid[]" to "all",
                        "searchsubmit" to "true"
                    )
                )
            }

            // Follow Discuz! intermediate <meta http-equiv="refresh" content="0;url=search.php?searchid=...">
            val metaRefreshUrl = Regex(
                """<meta[^>]*http-equiv=["']?refresh["']?[^>]*content=["'][^"']*url=([^"'\s>]+)["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")?.trim()
            if (!metaRefreshUrl.isNullOrBlank() && metaRefreshUrl.contains("searchid=", ignoreCase = true)) {
                html = getHtml(metaRefreshUrl)
            }

            val parsed = parser.parseSearchResults(html, keyword, page)
            if (parsed.results.isEmpty()) {
                val doc = Jsoup.parse(html)
                val boxMsg = doc.selectFirst("div.box.message p, div.alert_error, div.alert_info")?.text()?.trim()
                if (!boxMsg.isNullOrBlank() && !boxMsg.contains("没有找到") && !boxMsg.contains("沒有找到")) {
                    val cleanMsg = boxMsg.take(120)
                    return@runCatching ActionResult.Error(cleanMsg)
                }
            }
            checkAccount(generation)
            ActionResult.Success(parsed)
        }.getOrElse { ActionResult.Error(it.message ?: "搜索失败", it) }

    suspend fun fetchLoginForm(): ActionResult<LoginFormState> = runCatching {
        val html = getHtml("logging.php?action=login")
        val form = parser.parseLoginForm(html)
        if (form.formHash.isNotBlank()) _cachedFormHash.value = form.formHash
        ActionResult.Success(form)
    }.getOrElse { ActionResult.Error(it.message ?: "获取登录页失败", it) }

    suspend fun login(
        username: String,
        password: String,
        questionId: String,
        answer: String,
        seccode: String,
        formState: LoginFormState
    ): ActionResult<AuthSession> = runCatching {
        val fields = mutableMapOf(
            "formhash" to formState.formHash,
            "referer" to mirrorManager.buildUrl("portal.php"),
            "loginfield" to "username",
            "username" to username,
            "password" to password,
            "questionid" to questionId,
            "answer" to answer,
            "cookietime" to "2592000",
            "loginsubmit" to "true"
        )
        if (seccode.isNotBlank()) {
            fields["seccodeverify"] = seccode
        }

        val html = postForm(formState.actionUrl, fields)
        val doc = Jsoup.parse(html)
        val feedback = doc.selectFirst("div.box.message p, div.alert_info, div.alert_error")?.text()?.trim().orEmpty()

        // Verify login status against portal or session cookies
        val portalHtml = getHtml("portal.php")
        val session = parser.parseCurrentSession(Jsoup.parse(portalHtml))
            ?: if (httpClient.cookieJar.hasSessionCookies()) AuthSession(username = username) else null

        if (session != null) {
            resetAccountData()
            _session.value = session
            restoreNotices(session.username)
            preferences.setSavedUsername(username)
            // Enrich profile quietly
            refreshProfile()
            ActionResult.Success(_session.value ?: session, "登录成功，欢迎回来 ${session.username}")
        } else {
            ActionResult.Error(feedback.ifBlank { "登录失败，请检查用户名、密码或安全提问回答" })
        }
    }.getOrElse { ActionResult.Error(it.message ?: "登录请求失败", it) }

    suspend fun logout(): ActionResult<Unit> = runCatching {
        val fh = _cachedFormHash.value.orEmpty()
        if (fh.isNotBlank()) {
            runCatching { getHtml("logging.php?action=logout&formhash=$fh") }
        }
        httpClient.cookieJar.clearAll()
        resetAccountData()
        _session.value = null
        ActionResult.Success(Unit, "已退出登录")
    }.getOrElse { ActionResult.Error("退出登录失败", it) }

    suspend fun refreshProfile(force: Boolean = true): ActionResult<AuthSession?> = runCatching {
        val generation = sessionGeneration
        val current = _session.value
        val now = System.currentTimeMillis()
        if (!force &&
            current != null &&
            current.creditsSummary.isNotEmpty() &&
            current.profileDetails.size > 1 &&
            (now - lastProfileRefreshMs) < 60_000L
        ) {
            return@runCatching ActionResult.Success(current)
        }

        val uid = current?.uid?.takeIf { it.isNotBlank() }
        var merged = current

        if (uid != null) {
            // Fetch personal space & desktop full profile in parallel for 2x faster refresh
            val (spaceHtml, viewproHtml) = coroutineScope {
                val spaceDef = async(Dispatchers.IO) { runCatching { getHtml("space.php?uid=$uid") }.getOrNull() }
                val viewproDef = async(Dispatchers.IO) { runCatching { getHtmlAllowServerError("space.php?action=viewpro&uid=$uid") }.getOrNull() }
                spaceDef.await() to viewproDef.await()
            }
            if (!spaceHtml.isNullOrBlank()) {
                parser.parseUserProfile(spaceHtml, merged)?.let { merged = it }
            }
            if (!viewproHtml.isNullOrBlank()) {
                parser.parseUserProfile(viewproHtml, merged)?.let { merged = it }
            }
        } else {
            val primaryHtml = getHtml("memcp.php")
            parser.parseUserProfile(primaryHtml, merged)?.let { merged = it }
            val resolvedUid = merged?.uid?.takeIf { it.isNotBlank() }
            if (resolvedUid != null) {
                val (spaceHtml, viewproHtml) = coroutineScope {
                    val spaceDef = async(Dispatchers.IO) { runCatching { getHtml("space.php?uid=$resolvedUid") }.getOrNull() }
                    val viewproDef = async(Dispatchers.IO) { runCatching { getHtmlAllowServerError("space.php?action=viewpro&uid=$resolvedUid") }.getOrNull() }
                    spaceDef.await() to viewproDef.await()
                }
                if (!spaceHtml.isNullOrBlank()) {
                    parser.parseUserProfile(spaceHtml, merged)?.let { merged = it }
                }
                if (!viewproHtml.isNullOrBlank()) {
                    parser.parseUserProfile(viewproHtml, merged)?.let { merged = it }
                }
            }
        }

        // Fallback control panel (`memcp.php`) if credits or desktop details are still sparse
        val sparseCheck = merged
        if (sparseCheck != null && (sparseCheck.creditsSummary.isEmpty() || sparseCheck.profileDetails.size <= 1)) {
            runCatching {
                val memcpHtml = getHtml("memcp.php")
                parser.parseUserProfile(memcpHtml, merged)?.let { merged = it }
            }
        }

        checkAccount(generation)
        val finalMerged = merged
        if (finalMerged != null) {
            if (_session.value == null) restoreNotices(finalMerged.username)
            _session.value = finalMerged
            lastProfileRefreshMs = System.currentTimeMillis()
            savePersistedProfile(finalMerged)
            if (finalMerged.username.isNotBlank() && !finalMerged.avatarUrl.isNullOrBlank()) {
                saveAvatarToCache(finalMerged.username, finalMerged.avatarUrl)
            }
        }
        ActionResult.Success(_session.value)
    }.getOrElse { ActionResult.Error(it.message ?: "获取个人资料失败", it) }

    fun getCachedUserProfile(uid: String?, username: String): AuthSession? {
        val key = uid?.takeIf { it.isNotBlank() }?.let { "uid:$it" } ?: "name:${username.trim()}"
        return userProfileCache.get(key)?.data
    }

    suspend fun loadUserProfile(
        uid: String?,
        username: String,
        forceRefresh: Boolean = false
    ): ActionResult<AuthSession> = runCatching {
        val generation = sessionGeneration
        val cleanUid = uid?.takeIf { it.isNotBlank() }
        val cleanName = username.trim()
        val key = cleanUid?.let { "uid:$it" } ?: "name:$cleanName"
        if (!forceRefresh) {
            val cached = userProfileCache.get(key)
            if (cached != null && cached.isFresh(120_000L)) {
                return@runCatching ActionResult.Success(cached.data)
            }
        }
        var merged: AuthSession? = AuthSession(
            username = cleanName.ifBlank { "用户" },
            uid = cleanUid,
            avatarUrl = userAvatarCache[cleanName]?.takeIf { it.isNotBlank() }
        )
        if (cleanUid != null || cleanName.isNotBlank()) {
            val who = cleanUid?.let { "uid=$it" } ?: "username=" + URLEncoder.encode(cleanName, "UTF-8")
            val (spaceHtml, viewproHtml, threadsHtml) = coroutineScope {
                val space = async { runCatching { getHtml("space.php?$who") }.getOrNull() }
                val profile = async { runCatching { getHtmlAllowServerError("space.php?action=viewpro&$who") }.getOrNull() }
                val threads = cleanUid?.let { id -> async { runCatching { getHtml("space.php?$id/mythreads") }.getOrNull() } }
                Triple(space.await(), profile.await(), threads?.await())
            }
            if (!spaceHtml.isNullOrBlank()) {
                parser.parseUserProfile(spaceHtml, merged, isViewingOtherUser = true)?.let { merged = it }
            }
            if (!viewproHtml.isNullOrBlank()) {
                parser.parseUserProfile(viewproHtml, merged, isViewingOtherUser = true)?.let { merged = it }
            }
            // If spaceHtml exposes an explicit 個人信息/个人信息 tab link and we still lack full details, follow it directly
            val afterViewpro = merged
            if (!spaceHtml.isNullOrBlank() && afterViewpro != null && afterViewpro.profileDetails.size <= 1 && afterViewpro.creditsSummary.isEmpty()) {
                val profileTabHref = Jsoup.parse(spaceHtml)
                    .select("a")
                    .firstOrNull { a ->
                        val t = a.text().trim()
                        t == "個人信息" || t == "个人信息" || t == "詳細信息" || t == "详细信息"
                    }
                    ?.attr("href")
                    ?.takeIf { it.isNotBlank() && !it.startsWith("#") }
                if (profileTabHref != null) {
                    val tabHtml = runCatching { getHtml(profileTabHref) }.getOrNull()
                    if (!tabHtml.isNullOrBlank()) {
                        parser.parseUserProfile(tabHtml, afterViewpro, isViewingOtherUser = true)?.let { merged = it }
                    }
                }
            }
            val currentMerged = merged
            if (currentMerged != null && currentMerged.recentPosts.isEmpty() && !threadsHtml.isNullOrBlank()) {
                val fallbackPosts = parser.parseUserThreadRecords(threadsHtml)
                if (fallbackPosts.isNotEmpty()) {
                    merged = currentMerged.copy(recentPosts = fallbackPosts.take(20))
                }
            }
        }
        val finalProfile = merged ?: throw IOException("未找到该用户的资料")
        checkAccount(generation)
        userProfileCache.put(key, TimedEntry(finalProfile))
        if (finalProfile.username.isNotBlank() && !finalProfile.avatarUrl.isNullOrBlank()) {
            saveAvatarToCache(finalProfile.username, finalProfile.avatarUrl)
        }
        ActionResult.Success(finalProfile)
    }.getOrElse { ActionResult.Error(it.message ?: "获取用户资料失败", it) }

    /**
     * Loads all threads published by a specific user via Discuz's built-in search endpoint
     * (`search.php?srchuid=<uid>&srchfid=all&srchfrom=0&searchsubmit=yes`), following the
     * intermediate `<meta http-equiv="refresh" ... searchid=...>` redirect automatically.
     */
    suspend fun loadUserPublishedThreads(
        uid: String?,
        username: String,
        page: Int = 1,
        nextPageUrl: String? = null
    ): ActionResult<SearchPageData> = runCatching {
        val cleanUid = uid?.trim().orEmpty()
        val cleanName = username.trim()
        val generation = sessionGeneration
        var resultUrl: String? = null
        suspend fun resultPage(url: String): String {
            val search = mirrorManager.buildUrl(url).toHttpUrlOrNull()
            require(search != null && mirrorManager.isMirrorHost(search.host) &&
                search.pathSegments.last() in setOf("search.php", "search.html")) { "个人主题分页链接无效" }
            val (body, finalUrl) = getPage(search.toString())
            checkAccount(generation)
            resultUrl = finalUrl
            return body
        }
        var html = if (!nextPageUrl.isNullOrBlank()) {
            resultPage(nextPageUrl)
        } else if (cleanUid.isNotBlank()) {
            resultPage("search.php?srchuid=$cleanUid&srchfid=all&srchfrom=0&searchsubmit=yes")
        } else if (cleanName.isNotBlank()) {
            val formHash = _cachedFormHash.value?.takeIf { it.isNotBlank() } ?: run {
                val searchHtml = getHtml("search.php")
                parser.extractFormHash(Jsoup.parse(searchHtml)).orEmpty().also {
                    if (it.isNotBlank()) _cachedFormHash.value = it
                }
            }
            postForm(
                "search.php?searchsubmit=yes",
                mapOf(
                    "formhash" to formHash,
                    "srchuname" to cleanName,
                    "srchtype" to "title",
                    "srchfilter" to "all",
                    "srchfrom" to "0",
                    "before" to "",
                    "orderby" to "lastpost",
                    "ascdesc" to "desc",
                    "srchfid[]" to "all",
                    "searchsubmit" to "true"
                )
            )
        } else {
            return ActionResult.Error("缺少用户信息，无法搜索个人主题")
        }

        parser.authorSearchRedirect(html, page)?.let { html = resultPage(it) }
        checkAccount(generation)
        val parsed = parser.parseSearchResults(html, cleanName.ifBlank { "UID:$cleanUid" }, page, resultUrl ?: "search.php")
        ActionResult.Success(parsed)
    }.getOrElse { ActionResult.Error(it.message ?: "搜索该用户主题失败", it) }

    suspend fun loadMyRecords(threads: Boolean, page: Int): ActionResult<SearchPageData> = runCatching {
        val generation = sessionGeneration
        val item = if (threads) "threads" else "posts"
        val html = getHtml("my.php?item=$item&page=$page")
        checkAccount(generation)
        ActionResult.Success(parser.parseMyRecordsPage(html, page, threads))
    }.getOrElse { ActionResult.Error(it.message ?: "加载记录失败", it) }

    suspend fun fetchRateForm(tid: String, pid: String): ActionResult<RateFormState> = runCatching {
        val raw = getHtml("misc.php?action=rate&tid=$tid&pid=$pid&inajax=1")
        val state = withContext(Dispatchers.Default) { parser.parseRateForm(raw, tid, pid) }
        if (state.formHash.isNotBlank()) _cachedFormHash.value = state.formHash
        ActionResult.Success(state)
    }.getOrElse { ActionResult.Error(it.message ?: "获取评分选项失败", it) }

    suspend fun submitRate(
        form: RateFormState,
        scores: Map<String, String>,
        reason: String,
        notifyAuthor: Boolean
    ): ActionResult<String> = runCatching {
        val fields = linkedMapOf<String, String>()
        fields.putAll(form.hiddenFields)
        fields["formhash"] = form.formHash.ifBlank { _cachedFormHash.value.orEmpty() }
        fields["tid"] = form.tid
        fields["pid"] = form.pid
        fields["referer"] = mirrorManager.buildUrl("viewthread.php?tid=${form.tid}")
        fields["ratesubmit"] = "true"
        scores.forEach { (field, value) ->
            val v = value.trim()
            if (v.isNotBlank() && v != "0" && v != "+0") {
                fields[field] = v
            }
        }
        fields["reason"] = reason.trim()
        if (notifyAuthor) {
            fields["sendreasonpm"] = "on"
        }

        // Strip inajax=1 from rate submit URL so Discuz! uses standard showmessage instead of fragile XML AJAX template
        val submitUrl = form.actionUrl
            .replace(Regex("""([?&])inajax=1&?"""), "$1")
            .trimEnd('?', '&')

        val resp = try {
            postForm(submitUrl, fields)
        } catch (e: IOException) {
            // Known server quirk: bbs.vefans.com commits the rating to DB and occasionally returns HTTP 500 in post-commit PHP hook
            if (e.message?.contains("HTTP 500") == true) {
                invalidateThreadCache(form.tid)
                return@runCatching ActionResult.Error("服务器响应异常，评分可能已生效，请刷新评分记录后再决定是否重试")
            }
            throw e
        }
        Submission.RATE.error(resp)?.let { return ActionResult.Error(it) }
        invalidateThreadCache(form.tid)
        ActionResult.Success("评分成功")
    }.getOrElse { ActionResult.Error(it.message ?: "提交评分失败", it) }

    suspend fun loadEditPostForm(
        editUrl: String,
        tid: String,
        pid: String,
        isFirstPost: Boolean
    ): ActionResult<EditPostFormState> = runCatching {
        val html = getHtml(editUrl)
        val parsed = parser.parseEditPostForm(html, tid, pid, isFirstPost)
        if (parsed.formHash.isNotBlank()) _cachedFormHash.value = parsed.formHash
        ActionResult.Success(parsed)
    }.getOrElse { ActionResult.Error(it.message ?: "获取编辑内容失败", it) }

    suspend fun submitEditPost(
        form: EditPostFormState,
        newSubject: String,
        newMessage: String
    ): ActionResult<String> = runCatching {
        val trimmedMessage = newMessage.trim()
        if (trimmedMessage.isBlank()) return ActionResult.Error("正文内容不能为空")
        if (form.isFirstPost && newSubject.trim().isBlank()) {
            return ActionResult.Error("主帖标题不能为空")
        }

        val fields = linkedMapOf<String, String>()
        fields.putAll(form.hiddenFields)
        fields["formhash"] = form.formHash.ifBlank { _cachedFormHash.value.orEmpty() }
        fields["tid"] = form.tid
        fields["pid"] = form.pid
        fields["subject"] = newSubject.trim()
        fields["message"] = trimmedMessage
        fields["editsubmit"] = "true"
        if (!form.typeId.isNullOrBlank()) {
            fields["typeid"] = form.typeId
        }
        fields["wysiwyg"] = "0"

        val submitUrl = if (form.actionUrl.contains("editsubmit=", ignoreCase = true)) {
            form.actionUrl
        } else {
            val sep = if (form.actionUrl.contains("?")) "&" else "?"
            "${form.actionUrl}${sep}editsubmit=yes"
        }

        val resp = postForm(submitUrl, fields)
        val doc = Jsoup.parse(resp)
        val alertErr = doc.selectFirst("div.alert_error")?.text()?.trim()
        val msgBox = doc.selectFirst("div.box.message p, div.alert_info")?.text()?.trim()
        val isExplicitFail = !alertErr.isNullOrBlank() ||
            (!msgBox.isNullOrBlank() && (
                msgBox.contains("对不起") || msgBox.contains("對不起") ||
                    msgBox.contains("没有权限") || msgBox.contains("沒有權限") ||
                    msgBox.contains("不能为空") || msgBox.contains("不能為空") ||
                    msgBox.contains("超过") || msgBox.contains("超過") ||
                    msgBox.contains("错误") || msgBox.contains("錯誤")
                ))

        if (isExplicitFail) {
            ActionResult.Error(alertErr ?: msgBox ?: "保存修改失败")
        } else {
            invalidateThreadCache(form.tid)
            ActionResult.Success("已保存修改")
        }
    }.getOrElse { ActionResult.Error(it.message ?: "保存修改失败", it) }

    data class PendingPost(
        val tid: String, val fid: String, val boundary: Long, val page: Int,
        val text: String, val imageCount: Int, val owner: String,
        val started: Long = System.currentTimeMillis()
    )

    // This path is also used by the "重新核实" button. No form submission is reachable here.
    suspend fun recheckPost(pending: PendingPost, automatic: Boolean = false): String? {
        val account = _session.value ?: return null
        val generation = sessionGeneration
        if (pending.owner != account.username || pending.boundary <= 0 ||
            System.currentTimeMillis() - pending.started !in 0L..1_800_000L) return null
        suspend fun readThread(tid: String, page: Int): ThreadDetailData? {
            checkAccount(generation)
            val result = loadThread(tid, page, forceRefresh = true)
            checkAccount(generation)
            return (result as? ActionResult.Success)?.data?.takeIf {
                it.accessDeniedMessage == null && it.tid == tid &&
                    (it.fid.isBlank() || pending.fid.isBlank() || it.fid == pending.fid)
            }
        }
        val waits = if (automatic) verificationWaits else listOf(0L)
        if (pending.tid.isNotEmpty()) {
            val codes = smileyPackCache.values.flatMap { it.items }
            return scanReplyPages(pending.page, waits = waits, read = { readThread(pending.tid, it) }) {
                it.findNewReply(pending.boundary, account, pending.text, codes, pending.imageCount)
            }?.also { invalidateThreadCache(pending.tid) }
        }

        val match = scanTopicPages(waits, {
            checkAccount(generation)
            val result = loadForum(pending.fid, 1, orderBy = "dateline", forceRefresh = true)
            checkAccount(generation)
            (result as? ActionResult.Success)?.data?.takeIf { it.fid == pending.fid }
        }) { it.findNewTopic(pending.boundary, account, pending.text) }
        if (match != null) return match

        // Use the UID route only. The name-only search would submit another form.
        val uid = account.uid?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: return null
        val records = loadUserPublishedThreads(uid, account.username)
        checkAccount(generation)
        val candidate = (records as? ActionResult.Success)?.data?.results?.singleOrNull {
            (it.tid.toLongOrNull() ?: 0) > pending.boundary && topicTitleMatches(it.title, pending.text)
        } ?: return null
        val detail = readThread(candidate.tid, 1) ?: return null
        val opener = detail.poll?.opener ?: detail.posts.firstOrNull() ?: return null
        return candidate.tid.takeIf {
            detail.fid == pending.fid && topicTitleMatches(detail.title, pending.text) &&
                isAccountAuthor(account, opener.author, opener.authorUid)
        }
    }

    data class ReplyReceipt(val notice: String, val pid: String?)

    suspend fun postReply(
        fid: String,
        tid: String,
        message: String,
        quotePid: String? = null,
        quoteAuthor: String? = null,
        quoteTime: String? = null,
        quoteExcerpt: String? = null,
        replyTargetFloor: Int? = null,
        replyTargetAuthor: String? = null,
        attachmentIds: List<String> = emptyList(),
        pendingFiles: List<PendingUploadFile> = emptyList(),
        onSubmission: suspend (PendingPost?) -> Unit
    ): ActionResult<ReplyReceipt> = runCatching {
        val generation = sessionGeneration
        val account = _session.value ?: return ActionResult.Error("请先登录")
        val postingAccount = account.username
        if (pendingFiles.size > 9) return ActionResult.Error("最多添加 9 个附件")
        if (pendingFiles.any { !it.localFile.isFile || it.localFile.length() == 0L })
            return ActionResult.Error("附件已失效，请重新选择")

        // Use the unfiltered thread even when the reader has selected only the original author.
        suspend fun fresh(page: Int): ThreadDetailData? {
            val result = loadThread(tid, page, forceRefresh = true)
            checkAccount(generation)
            return (result as? ActionResult.Success)?.data?.takeIf { it.posts.isNotEmpty() }
        }
        val first = fresh(1)
        val before = if (first != null && first.totalPages > 1) fresh(first.totalPages) else first
        val resolvedFid = fid.trim().ifBlank { first?.fid.orEmpty() }
        val formHash = first?.formHash?.takeIf { it.isNotBlank() } ?: _cachedFormHash.value.orEmpty()
        if (formHash.isBlank()) return ActionResult.Error("未获取到有效会话凭证，请先登录")

        val finalMessage = buildString {
            if (!quotePid.isNullOrBlank() && !quoteAuthor.isNullOrBlank()) {
                val excerpt = quoteExcerpt.orEmpty().take(180)
                val timePart = quoteTime?.takeIf { it.isNotBlank() }?.let { " 於 $it" }.orEmpty()
                append("[quote]原帖由 [i]$quoteAuthor[/i]$timePart 发表\n$excerpt[/quote]\n")
            } else if (replyTargetFloor != null && !replyTargetAuthor.isNullOrBlank()) {
                val atTag = "@$replyTargetAuthor"
                if (!message.contains(atTag)) {
                    append("$atTag ")
                }
            }
            val bodyText = message.trim()
            if (bodyText.isNotBlank()) {
                append(bodyText)
            } else if (pendingFiles.isNotEmpty()) {
                append("[图片]")
            }
            attachmentIds.forEach { aid ->
                append("\n[attach]$aid[/attach]")
            }
            pendingFiles.forEachIndexed { idx, _ ->
                val localNum = idx + 1
                if (!bodyText.contains("[local]$localNum[/local]") && !bodyText.contains("[localimg]$localNum[/localimg]")) {
                    append("\n[local]$localNum[/local]")
                }
            }
        }

        val replySubject = if (replyTargetFloor != null && !replyTargetAuthor.isNullOrBlank()) {
            "回复 #${replyTargetFloor} 的帖子"
        } else {
            ""
        }

        suspend fun submitOnce(fh: String): String {
            val fields = mutableMapOf(
                "formhash" to fh,
                "posttime" to (System.currentTimeMillis() / 1000L).toString(),
                "wysiwyg" to "0",
                "fid" to resolvedFid,
                "subject" to replySubject,
                "message" to finalMessage,
                "usesig" to "1",
                "replysubmit" to "true"
            )
            attachmentIds.forEach { aid ->
                fields["attachnew[$aid][description]"] = ""
            }
            val action = if (resolvedFid.isNotBlank()) {
                "post.php?action=reply&fid=$resolvedFid&tid=$tid&replysubmit=yes"
            } else {
                "post.php?action=reply&tid=$tid&replysubmit=yes"
            }
            return if (pendingFiles.isNotEmpty()) {
                postMultipartPostForm(action, fields, pendingFiles, refererPath = "viewthread.php?tid=$tid")
            } else {
                postForm(action, fields, refererPath = "viewthread.php?tid=$tid")
            }
        }

        // A lost response can follow a committed POST. Only GET requests may follow it.
        checkAccount(generation)
        val pending = PendingPost(tid, resolvedFid, before?.replyBoundary() ?: 0,
            before?.currentPage ?: 1, finalMessage, pendingFiles.count { it.isImage }, account.username)
        onSubmission(pending)
        checkAccount(generation)
        val respHtml = try {
            submitOnce(formHash)
        } catch (_: IOException) {
            ""
        }
        checkAccount(generation)
        val respDoc = Jsoup.parse(respHtml)
        var replyPid = receiptPid(respDoc)
        val error = Submission.REPLY.error(respHtml)
        if (error != null && !error.startsWith(Submission.REPLY.unknown)) {
            onSubmission(null)
            return ActionResult.Error(error)
        }
        invalidateThreadCache(tid)
        if (error != null) {
            // A direct redirect may already contain the new floor. Verify the thread ID first.
            val form = respDoc.selectFirst("form#fastpostform[action*=tid=]")?.attr("action")
            val direct = if (parser.extractTid(form) == tid && pending.boundary > 0) {
                val detail = parser.parseThread(respHtml, tid, pending.page)
                detail.findNewReply(pending.boundary, account, finalMessage,
                    smileyPackCache.values.flatMap { it.items }, pending.imageCount)
            } else null
            replyPid = direct ?: recheckPost(pending, automatic = true)
                ?: return ActionResult.Error(Submission.REPLY.unknown)
        }
        val msg = Submission.REPLY.receiptText(respHtml)
        if (resolvedFid == "43") runCatching { preferences.markNewbieCheckedIn(postingAccount) }
        val successText = if (Submission.moderated(msg)) {
            "回复已提交，等待版主审核"
        } else {
            attachmentNotice(respDoc, tid, pendingFiles, false, replyPid).removePrefix("，")
        }
        checkAccount(generation)
        ActionResult.Success(ReplyReceipt(successText, replyPid.takeUnless { Submission.moderated(msg) }))
    }.getOrElse {
        if (it is kotlinx.coroutines.CancellationException) throw it
        ActionResult.Error(it.message ?: "回复发送失败", it)
    }

    private fun receiptPid(receipt: org.jsoup.nodes.Document): String? {
        val link = receipt.selectFirst("div.box.message a[href*=viewthread], #messagetext a[href*=viewthread], .alert_info a[href*=viewthread]")
            ?.attr("href").orEmpty()
        return Regex("""(?:#pid|[?&]pid=)(\d+)""").find(link)?.groupValues?.get(1)
    }

    // A post receipt alone cannot confirm that Discuz accepted its files.
    private suspend fun attachmentNotice(
        receipt: org.jsoup.nodes.Document, tid: String?, files: List<PendingUploadFile>, firstPost: Boolean, confirmedPid: String? = null
    ): String {
        if (files.isEmpty()) return ""
        val unknown = "，附件请到原帖核对，勿重复提交"
        if (tid == null) return unknown
        val pid = confirmedPid ?: receiptPid(receipt)
        if (!firstPost && pid == null) return unknown
        val path = if (firstPost) "viewthread.php?tid=$tid" else "redirect.php?goto=findpost&ptid=$tid&pid=$pid"
        return runCatching {
            val html = getHtml(path)
            val doc = Jsoup.parse(html)
            val post = if (firstPost) doc.selectFirst("table[id^=pid]") else doc.getElementById("pid$pid")
            val content = post?.selectFirst("td.postcontent") ?: return@runCatching unknown
            val ids = content.select("[id^=attach_], a[href*=attachment], img[src*=attachment]").mapNotNull {
                Regex("""^attach_(\d+)$""").matchEntire(it.id())?.groupValues?.get(1)
                    ?: Regex("""[?&]aid=(\d+)""").find(it.attr("href") + it.attr("src"))?.groupValues?.get(1)
            }.distinct()
            when {
                content.text().contains("[local", ignoreCase = true) -> "，图片未正确嵌入，请查看楼层附件"
                ids.size < files.size -> unknown
                else -> ""
            }
        }.getOrDefault(unknown)
    }

    suspend fun fetchNewThreadForm(fid: String, poll: Boolean = false): ActionResult<NewThreadFormMeta> = runCatching {
        val generation = sessionGeneration
        val html = getHtml("post.php?action=newthread&fid=$fid" + if (poll) "&special=1" else "")
        checkAccount(generation)
        val doc = Jsoup.parse(html)
        val hasForm = doc.selectFirst("form#postform, form[action*=newthread]") != null
        if (!hasForm) {
            val err = doc.selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
            return ActionResult.Error(err ?: "当前账号无权在该板块发帖，请先登录")
        }
        val meta = parser.parseNewThreadFormMeta(html, fid, poll)
        if (poll && (meta.pollFields == null || meta.formHash.isBlank())) {
            return ActionResult.Error("当前板块或账号未开放投票发帖，或论坛未返回投票表单")
        }
        if (meta.formHash.isNotBlank()) _cachedFormHash.value = meta.formHash
        ActionResult.Success(meta)
    }.getOrElse { ActionResult.Error(it.message ?: "加载发帖表单失败", it) }

    suspend fun createNewThread(
        meta: NewThreadFormMeta,
        subject: String,
        message: String,
        typeId: String?,
        attachmentIds: List<String> = emptyList(),
        pendingFiles: List<PendingUploadFile> = emptyList(),
        poll: PollDraft? = null,
        options: NewThreadPostOptions = NewThreadPostOptions(),
        onSubmission: suspend (PendingPost?) -> Unit
    ): ActionResult<String?> = runCatching {
        val generation = sessionGeneration
        val account = _session.value ?: return ActionResult.Error("请先登录")
        require((poll != null) == (meta.pollFields != null)) { "请重新加载发帖表单" }
        val extra = poll?.let { requireNotNull(meta.pollFields).encode(it) }.orEmpty()
        val referer = "post.php?action=newthread&fid=${meta.fid}" + if (poll != null) "&special=1" else ""
        val target = if (poll == null) meta.actionUrl else {
            val url = mirrorManager.buildUrl(meta.actionUrl).toHttpUrlOrNull()
            require(url != null && mirrorManager.isMirrorHost(url.host) &&
                url.pathSegments.last() in setOf("post.php", "post.html") &&
                url.queryParameter("action") == "newthread" &&
                (url.queryParameter("fid") ?: meta.fid) == meta.fid) { "投票表单地址无效" }
            url.newBuilder().setQueryParameter("special", "1").build().toString()
        }
        if (pendingFiles.size > 9) return ActionResult.Error("最多添加 9 个附件")
        val trimmedSubject = subject.trim()
        val trimmedMsg = message.trim()
        val body = buildString {
            append(trimmedMsg)
            attachmentIds.forEach { aid ->
                if (!trimmedMsg.contains("[attach]$aid[/attach]")) {
                    append("\n[attach]$aid[/attach]")
                }
            }
            pendingFiles.forEachIndexed { idx, _ ->
                val localNum = idx + 1
                if (!trimmedMsg.contains("[local]$localNum[/local]") && !trimmedMsg.contains("[localimg]$localNum[/localimg]")) {
                    append("\n[local]$localNum[/local]")
                }
            }
        }
        val fields = mutableMapOf(
            "formhash" to meta.formHash,
            "posttime" to meta.postTime,
            "wysiwyg" to "0",
            "fid" to meta.fid,
            "subject" to trimmedSubject,
            "message" to body,
            "topicsubmit" to "true"
        )
        if (options.usesig) fields["usesig"] = "1"
        if (options.parseUrlOff) fields["parseurloff"] = "1"
        if (options.smileyOff) fields["smileyoff"] = "1"
        if (options.bbcodeOff) fields["bbcodeoff"] = "1"
        if (options.emailNotify && meta.hasEmailNotify) fields["emailnotify"] = "1"
        if (options.addToBlog && meta.hasAddToBlog) fields["addtoblog"] = "1"
        if (options.isAnonymous && meta.hasAnonymous) fields["isanonymous"] = "1"
        if (meta.hasReadPerm) {
            options.readPerm.filter(Char::isDigit).takeIf { it.isNotEmpty() && it != "0" }?.let {
                fields["readperm"] = it
            }
        }
        if (meta.hasPrice) {
            options.price.filter(Char::isDigit).takeIf { it.isNotEmpty() && it != "0" }?.let {
                fields["price"] = it
            }
        }
        if (meta.hasTags && options.tags.isNotBlank()) {
            fields["tags"] = options.tags.trim()
        }
        if (!typeId.isNullOrBlank()) fields["typeid"] = typeId
        attachmentIds.forEach { aid ->
            fields["attachnew[$aid][description]"] = ""
        }

        suspend fun freshForum(): ForumPageData? {
            val result = loadForum(meta.fid, page = 1, orderBy = "dateline", forceRefresh = true)
            checkAccount(generation)
            return (result as? ActionResult.Success)?.data
        }
        val before = freshForum()

        // A lost response or direct redirect to viewthread.php can follow a committed POST.
        // Only GET requests may follow it.
        checkAccount(generation)
        val pending = PendingPost("", meta.fid, before?.topicBoundary() ?: 0,
            1, trimmedSubject, 0, account.username)
        onSubmission(pending)
        checkAccount(generation)
        val respHtml = try {
            if (pendingFiles.isNotEmpty()) {
                postMultipartPostForm(
                    target, fields, pendingFiles, refererPath = referer, extraFields = extra
                )
            } else {
                postForm(target, fields, refererPath = referer, extraFields = extra)
            }
        } catch (_: IOException) {
            ""
        }
        checkAccount(generation)
        val doc = Jsoup.parse(respHtml)
        val error = Submission.TOPIC.error(respHtml)
        if (error != null && !error.startsWith(Submission.TOPIC.unknown)) {
            onSubmission(null)
            return ActionResult.Error(error)
        }
        forumCache.evictAll()
        portalCache = null

        val newTid: String?
        val moderated: Boolean
        if (error != null) {
            val confirmedTid = confirmTopicFromRedirect(before, respHtml, meta.fid, account, trimmedSubject, parser)
                ?: recheckPost(pending, automatic = true)
                ?: return ActionResult.Error(Submission.TOPIC.unknown)
            forumCache.evictAll()
            portalCache = null
            newTid = confirmedTid
            moderated = false
        } else {
            val msg = Submission.TOPIC.receiptText(respHtml)
            moderated = Submission.moderated(msg)
            val resultBox = doc.selectFirst("div.box.message, div.alert_info, #messagetext, .alert_right, .alert_success")
            newTid = if (moderated) null else parser.extractTid(resultBox?.selectFirst("a[href*=viewthread]")?.attr("href"))
        }
        val notice = if (moderated) "主题已提交，等待审核" else "主题发布成功" + attachmentNotice(doc, newTid, pendingFiles, true)
        checkAccount(generation)
        ActionResult.Success(newTid, notice)
    }.getOrElse {
        if (it is kotlinx.coroutines.CancellationException) throw it
        ActionResult.Error(it.message ?: "发布主题失败", it)
    }

    suspend fun purchasePaidContent(buyUrl: String, tid: String): ActionResult<String> = runCatching {
        val confirmHtml = getHtml(buyUrl)
        val doc = Jsoup.parse(confirmHtml)
        val form = doc.selectFirst("form[action*=pay]")
            ?: return ActionResult.Error("未找到购买确认表单，请刷新帖子查看购买状态")
        val formHash = form.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
        if (formHash.isBlank()) return ActionResult.Error("购买凭证无效，请刷新帖子")
        val submitAction = form.attr("action")
        if (parser.extractTid(submitAction)?.let { it != tid } == true ||
            form.select("input[name=tid]").any { it.attr("value") != tid }) {
            return ActionResult.Error("购买目标不一致，请重新打开帖子")
        }
        val fields = mutableMapOf(
            "formhash" to formHash,
            "tid" to tid,
            "paysubmit" to "true",
            "referer" to mirrorManager.buildUrl("viewthread.php?tid=$tid")
        )
        form.select("input[type=hidden]").forEach { input ->
            val n = input.attr("name")
            val v = input.attr("value")
            if (n.isNotBlank()) fields[n] = v
        }
        val resultHtml = postForm(submitAction, fields)
        invalidateThreadCache(tid)
        Submission.PURCHASE.error(resultHtml)?.let { return ActionResult.Error(it) }
        ActionResult.Success("购买成功，正在刷新解锁内容")
    }.getOrElse { ActionResult.Error(it.message ?: "购买请求失败", it) }

    data class DownloadedAttachmentResult(
        val fileName: String,
        val displayPath: String,
        val openUri: Uri,
        val mimeType: String,
        val sizeBytes: Long
    )

    suspend fun downloadAttachmentInApp(
        attachment: AttachmentItem,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): ActionResult<DownloadedAttachmentResult> = withContext(Dispatchers.IO) {
        var pendingMediaUri: Uri? = null
        var legacyFile: java.io.File? = null
        try {
            val url = mirrorManager.buildUrl(attachment.downloadUrl)
            val req = Request.Builder()
                .url(url)
                .header("Referer", mirrorManager.buildUrl("portal.php"))
                .get()
                .build()

            httpClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ActionResult.Error("下载失败 (HTTP ${resp.code})")
                }
                val contentType = resp.header("Content-Type").orEmpty()
                val body = resp.body ?: return@withContext ActionResult.Error("下载响应为空")
                if (contentType.contains("text/html", ignoreCase = true)) {
                    val errHtml = body.string()
                    val forumMsg = Jsoup.parse(errHtml)
                        .selectFirst("div.box.message p, div.alert_error, div.alert_info")
                        ?.text()?.trim()?.take(120)
                    return@withContext ActionResult.Error(
                        forumMsg?.takeIf { it.isNotBlank() } ?: "无法下载该附件，请确认已登录且拥有下载权限"
                    )
                }

                val safeName = attachment.fileName
                    .replace(Regex("""[\\/:*?"<>|]"""), "_")
                    .trim()
                    .ifBlank { "attachment_${attachment.aid}" }
                val ext = safeName.substringAfterLast('.', "").lowercase()
                val mimeType = when (ext) {
                    "apk" -> "application/vnd.android.package-archive"
                    "zip" -> "application/zip"
                    "7z" -> "application/x-7z-compressed"
                    "rar" -> "application/x-rar-compressed"
                    "pdf" -> "application/pdf"
                    else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        ?: contentType.substringBefore(';').takeIf { it.isNotBlank() }
                        ?: "application/octet-stream"
                }

                val total = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)

                val outStream: java.io.OutputStream
                val resultUri: Uri
                val displayPath: String

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VefansPocket")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext ActionResult.Error("无法在下载目录创建文件")
                    pendingMediaUri = uri
                    outStream = resolver.openOutputStream(uri)
                        ?: return@withContext ActionResult.Error("无法写入下载文件")
                    resultUri = uri
                    displayPath = "应用下载目录/$safeName"
                } else {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: throw IOException("无法访问应用下载目录")
                    val file = java.io.File(dir, safeName)
                    if (!file.createNewFile()) throw IOException("应用下载目录已存在同名文件")
                    legacyFile = file
                    outStream = file.outputStream()
                    resultUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    displayPath = "应用下载目录/$safeName"
                }

                body.byteStream().use { input ->
                    outStream.use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                        output.flush()
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pendingMediaUri != null) {
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    context.contentResolver.update(pendingMediaUri!!, doneValues, null, null)
                    pendingMediaUri = null
                }

                ActionResult.Success(
                    DownloadedAttachmentResult(
                        fileName = safeName,
                        displayPath = displayPath,
                        openUri = resultUri,
                        mimeType = mimeType,
                        sizeBytes = downloaded
                    )
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            pendingMediaUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            legacyFile?.let { runCatching { it.delete() } }
            throw e
        } catch (e: Exception) {
            pendingMediaUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            legacyFile?.let { runCatching { it.delete() } }
            ActionResult.Error(e.message ?: "下载失败", e)
        }
    }

    private fun applyLocalReads(items: List<PmItem>) =
        items.withPmReads(localPmReads, readThroughPmid)

    private fun saveArrivals(next: PmArrivals) {
        val owner = _session.value?.username ?: return
        if (next == arrivals) return
        arrivals = next
        profilePrefs.edit().putLong("pm_latest:$owner", next.latest)
            .putStringSet("pm_arrivals:$owner", next.pending).apply()
    }

    private fun inboxRows(rows: List<PmItem>, firstPage: Boolean): List<PmItem> {
        if (firstPage) saveArrivals(arrivals.observe(rows))
        return applyLocalReads(arrivals.flag(rows))
    }

    private suspend fun fetchInboxFirstPage(): String {
        for (path in listOf("pm.php?folder=inbox", "pm.php", "box.php")) {
            try {
                return getHtml(path)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (path == "box.php") throw e
            }
        }
        error("收件箱加载失败")
    }

    private fun parseInbox(html: String): List<PmItem>? {
        val rows = parser.parsePmList(html)
        if (rows.isNotEmpty()) return rows
        val doc = Jsoup.parse(html)
        // Login screens, error pages and incomplete rows are not a confirmed empty inbox.
        if (doc.selectFirst("tr[id^=pmrow_], a[id^=pm_view_]") != null) return null
        return rows.takeIf { doc.selectFirst("table#pmlist, .pm_list") != null }
    }

    private fun syncInbox(items: List<PmItem>) {
        unreadPmIds = items.filter { it.isUnread && !it.isFromMe }.mapTo(mutableSetOf()) { it.id }
        _unreadPmCount.value = unreadPmIds.size
    }

    // Only called by the resumed activity. A failed request must not erase the last known badge.
    suspend fun refreshMessageBadge() {
        val owner = _session.value?.username ?: return
        val generation = sessionGeneration
        inboxRequest++
        val request = inboxRequest
        try {
            val html = fetchInboxFirstPage()
            val (items, mentions) = withContext(Dispatchers.Default) {
                parseInbox(html)?.let { it to parser.parseAtMentions(html) }
            } ?: return
            if (generation != sessionGeneration || owner != _session.value?.username || request != inboxRequest) return
            val visible = inboxRows(items, firstPage = true)
            syncInbox(visible)
            _unreadAtCount.value = mentions.count { it.noticeId !in dismissedAtIds }
            _inboxUpdates.tryEmit(visible)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Retry on the next foreground refresh.
        }
    }

    private val _pmBodies = MutableStateFlow<Map<String, String>>(emptyMap())
    val pmBodies = _pmBodies.asStateFlow()
    private val pmLocks = Array(32) { Mutex() }
    private val pmPreviews = Semaphore(3)
    private val pmDiskCache = PmBodyCache(java.io.File(context.noBackupFilesDir, "pm_bodies"))

    data class PmHistory(
        val conversations: List<PmConversation> = emptyList(),
        val nextInbox: Int? = 1,
        val nextSent: Int? = 1,
        val partial: Boolean = false
    ) {
        val hasMore: Boolean get() = nextInbox != null || nextSent != null
    }

    suspend fun loadPmConversations(previous: PmHistory? = null): ActionResult<PmHistory> = runCatching {
        val generation = sessionGeneration
        val history = previous ?: PmHistory()
        if (history.nextInbox == 1) inboxRequest++
        val request = inboxRequest
        suspend fun fetch(folder: String, page: Int?): String? {
            if (page == null) return null
            val suffix = if (page == 1) "" else "&page=$page"
            return try {
                (if (folder == "inbox" && page == 1) fetchInboxFirstPage()
                 else getHtml("pm.php?folder=$folder$suffix")).takeIf { it.isNotBlank() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        val (inbox, sent) = coroutineScope {
            val incoming = async { fetch("inbox", history.nextInbox) }
            val outgoing = async { fetch("track", history.nextSent) }
            incoming.await() to outgoing.await()
        }
        checkAccount(generation)
        if (inbox == null && sent == null) return ActionResult.Error("私信加载失败，请重试")
        val (incomingItems, outgoingItems) = withContext(Dispatchers.Default) {
            inbox?.let { parseInbox(it) } to sent?.let { parser.parsePmList(it, isSentFolder = true) }.orEmpty()
        }
        checkAccount(generation)
        if (incomingItems == null && history.nextInbox != null && sent == null) {
            return ActionResult.Error("收件箱加载失败，请重试")
        }
        val inboxItems = enrichPmAvatars(inboxRows(incomingItems.orEmpty(),
            firstPage = incomingItems != null && history.nextInbox == 1 && request == inboxRequest))
        val sentItems = enrichPmAvatars(outgoingItems)
        val combined = (inboxItems + sentItems + history.conversations.flatMap { it.messages }).distinctBy { it.id }
        if (inbox != null && incomingItems != null && request == inboxRequest) {
            _unreadAtCount.value = unreadMentions(inbox).size
        }
        suspend fun next(html: String?, current: Int?): Int? {
            if (html == null || current == null) return current
            return withContext(Dispatchers.Default) { parser.nextPmPage(html, current) }
        }
        val nextInbox = next(inbox?.takeIf { incomingItems != null }, history.nextInbox)
        val nextSent = next(sent, history.nextSent)
        checkAccount(generation)
        val grouped = groupConversations(combined)
        if (incomingItems != null && request == inboxRequest) {
            if (history.nextInbox == 1) syncInbox(grouped.flatMap { it.messages })
            else {
                unreadPmIds = unreadPmIds + applyLocalReads(inboxItems).filter { it.isUnread }.map { it.id }
                _unreadPmCount.value = unreadPmIds.size
            }
        }
        ActionResult.Success(PmHistory(
            conversations = grouped,
            nextInbox = nextInbox,
            nextSent = nextSent,
            partial = (incomingItems == null && history.nextInbox != null) || (sent == null && history.nextSent != null)
        ))
    }.getOrElse { ActionResult.Error(it.message ?: "加载私信会话失败", it) }

    fun groupConversations(combined: List<PmItem>): List<PmConversation> =
        applyLocalReads(combined)
            .groupBy { it.sender.trim().ifBlank { "系统通知" } }
            .map { (peer, msgs) ->
                val sorted = msgs.sortedWith(
                    compareBy<PmItem>({ if (it.pmid > 0L) it.pmid else Long.MAX_VALUE }, { it.time })
                )
                val bestAvatar = sorted.firstNotNullOfOrNull { it.avatarUrl?.takeIf(String::isNotBlank) }
                val bestFallbacks = sorted.firstOrNull { it.fallbackAvatarUrls.isNotEmpty() }?.fallbackAvatarUrls.orEmpty()
                val bestUid = sorted.firstNotNullOfOrNull { it.senderUid?.takeIf(String::isNotBlank) }
                PmConversation(
                    peerName = peer,
                    peerUid = bestUid,
                    avatarUrl = bestAvatar,
                    fallbackAvatarUrls = bestFallbacks,
                    messages = sorted,
                    unreadCount = sorted.count { !it.isFromMe && it.isUnread }
                )
            }
            .sortedWith(compareByDescending<PmConversation> { it.unreadCount > 0 }
                .thenByDescending { it.latestMessage?.pmid ?: 0L })

    suspend fun loadPmDetailBody(item: PmItem, previewOnly: Boolean): String? {
        val account = _session.value ?: return null
        val owner = account.uid?.takeIf { it.isNotBlank() }?.let { "uid:$it" } ?: "name:" + account.username
        val generation = sessionGeneration
        val id = item.id
        if (id.startsWith("local_")) return item.preview
        return pmLocks[id.hashCode().and(31)].withLock {
            if (generation != sessionGeneration) return@withLock null
            _pmBodies.value[id]?.let { return@withLock it }
            val cached = withContext(Dispatchers.IO) { pmDiskCache.read(owner, id) }
            if (generation != sessionGeneration) return@withLock null
            val body = cached ?: run {
                // Viewing an unread PM can change the server's read flag.
                if (previewOnly && item.isUnread) return@withLock null
                val url = item.detailUrl?.toHttpUrlOrNull() ?: return@withLock null
                if (!mirrorManager.isMirrorHost(url.host) ||
                    url.pathSegments.last() !in setOf("pm.php", "pm.html", "box.php", "box.html") ||
                    url.queryParameter("action") !in listOf(null, "view") ||
                    url.queryParameter("pmid")?.toLongOrNull() != item.pmid) return@withLock null
                suspend fun fetch(): String? {
                    checkAccount(generation)
                    val html = getHtml(url.toString())
                    return withContext(Dispatchers.Default) { parser.parsePmDetailBody(html).takeIf { it.isNotBlank() } }
                }
                try {
                    if (previewOnly) pmPreviews.withPermit { fetch() } else fetch()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            } ?: return@withLock null
            if (generation != sessionGeneration) return@withLock null
            val updated = LinkedHashMap(_pmBodies.value)
            updated[id] = body
            if (updated.size > 256) updated.remove(updated.keys.first())
            _pmBodies.value = updated
            if (cached == null) withContext(Dispatchers.IO) { pmDiskCache.write(owner, id, body) }
            body
        }
    }

    fun markAllPmReadLocally(messages: List<PmItem>) {
        val account = _session.value ?: return
        // Discuz PM IDs increase across pages. Keep later arrivals unread.
        val latest = messages.filterNot { it.isFromMe }.maxOfOrNull { it.pmid } ?: return
        readThroughPmid = maxOf(readThroughPmid, latest)
        profilePrefs.edit().putLong("read_through_pm:" + account.username, readThroughPmid).apply()
        markPmReadLocally(messages.filter { it.pmid <= 0 })
        fun newer(id: String) = (id.removePrefix("r_").toLongOrNull() ?: Long.MAX_VALUE) > readThroughPmid
        saveArrivals(arrivals.copy(pending = arrivals.pending.filterTo(mutableSetOf(), ::newer)))
        unreadPmIds = unreadPmIds.filterTo(mutableSetOf(), ::newer)
        _unreadPmCount.value = unreadPmIds.size
        _session.value = account.copy(unreadPmCount = unreadPmIds.size)
    }

    fun markPmReadLocally(messages: List<PmItem>) {
        val account = _session.value ?: return
        val ids = applyLocalReads(messages).filter { !it.isFromMe && it.isUnread && it.id !in localPmReads }.map { it.id }.distinct()
        if (ids.isEmpty()) return
        localPmReads = (localPmReads + ids).toList().takeLast(500).toSet()
        profilePrefs.edit().putStringSet("read_pm:" + account.username, localPmReads).apply()
        saveArrivals(arrivals.copy(pending = arrivals.pending - ids.toSet()))
        unreadPmIds = unreadPmIds - ids.toSet()
        _unreadPmCount.value = unreadPmIds.size
        _session.value = account.copy(unreadPmCount = _unreadPmCount.value)
    }

    private fun restoreNotices(owner: String) {
        readThroughPmid = profilePrefs.getLong("read_through_pm:$owner", 0L)
        localPmReads = profilePrefs.getStringSet("read_pm:$owner", emptySet()).orEmpty().toSet()
        arrivals = PmArrivals(
            profilePrefs.getLong("pm_latest:$owner", if (readThroughPmid > 0) readThroughPmid else -1L),
            profilePrefs.getStringSet("pm_arrivals:$owner", emptySet()).orEmpty().toSet()
        )
        dismissedAtIds.clear()
        val key = "dismissed_at:$owner"
        val old = profilePrefs.getStringSet("dismissed_at_notice_ids", emptySet()).orEmpty()
        dismissedAtIds.addAll(profilePrefs.getStringSet(key, emptySet()).orEmpty())
        if (old.isNotEmpty()) {
            dismissedAtIds.addAll(old)
            profilePrefs.edit().putStringSet(key, dismissedAtIds.toSet()).remove("dismissed_at_notice_ids").apply()
        }
    }

    private fun unreadMentions(html: String) =
        parser.parseAtMentions(html).filterNot { it.noticeId in dismissedAtIds }

    private fun persistDismissedAtIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        dismissedAtIds.addAll(ids.filter { it.isNotBlank() })
        val owner = _session.value?.username ?: return
        profilePrefs.edit().putStringSet("dismissed_at:$owner", dismissedAtIds.toSet()).apply()
    }

    private suspend fun sendAtDismissRequest(dismissSpec: String) {
        if (dismissSpec.startsWith("POST|")) {
            val parts = dismissSpec.split("|", limit = 3)
            val url = parts.getOrNull(1).orEmpty()
            val kv = parts.getOrNull(2).orEmpty().split("=", limit = 2)
            if (url.isNotBlank() && kv.size == 2) {
                runCatching {
                    postForm(url, mapOf(kv[0] to kv[1]))
                }
            }
        } else {
            runCatching { getHtml(dismissSpec) }
        }
    }

    suspend fun loadAtMentions(): ActionResult<List<AtMentionItem>> = runCatching {
        val generation = sessionGeneration
        val html = getHtml("pm.php?folder=inbox")
        checkAccount(generation)
        val parsed = unreadMentions(html)
        _unreadAtCount.value = parsed.size
        if (parsed.isNotEmpty()) {
            triggerBackgroundAvatarResolution(parsed.map { it.sender })
        }
        ActionResult.Success(parsed)
    }.getOrElse { ActionResult.Error(it.message ?: "加载 @我的 提醒失败", it) }

    suspend fun dismissAtMention(item: AtMentionItem): ActionResult<Unit> = runCatching {
        persistDismissedAtIds(listOf(item.noticeId))
        _unreadAtCount.value = (_unreadAtCount.value - 1).coerceAtLeast(0)
        val spec = item.dismissUrl
        if (!spec.isNullOrBlank()) {
            sendAtDismissRequest(spec)
        }
        ActionResult.Success(Unit)
    }.getOrElse { ActionResult.Error(it.message ?: "标记已读失败", it) }

    suspend fun clearAllAtMentions(items: List<AtMentionItem>): ActionResult<Unit> = runCatching {
        persistDismissedAtIds(items.map { it.noticeId })
        _unreadAtCount.value = 0
        coroutineScope {
            items.mapNotNull { it.dismissUrl }.distinct().map { spec ->
                async(Dispatchers.IO) { sendAtDismissRequest(spec) }
            }.awaitAll()
        }
        ActionResult.Success(Unit)
    }.getOrElse { ActionResult.Error(it.message ?: "清空失败", it) }

    private fun triggerBackgroundAvatarResolution(usernames: List<String>) {
        val missingNames = usernames
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && it != "系统通知" && it != "车友" }
            .distinct()
            .filter { !userAvatarCache.containsKey(it) && inFlightAvatarLookups.add(it) }
            .take(16)
            .toList()

        if (missingNames.isEmpty()) return

        missingNames.forEach { username ->
            repoScope.launch {
                try {
                    val url = runCatching {
                        val encoded = URLEncoder.encode(username, "UTF-8")
                        val spaceHtml = getHtml("space.php?username=$encoded")
                        parser.parseAvatarFromSpaceHtml(spaceHtml).orEmpty()
                    }.getOrDefault("")
                    saveAvatarToCache(username, url)
                } finally {
                    inFlightAvatarLookups.remove(username)
                }
            }
        }
    }

    private fun enrichPmAvatars(items: List<PmItem>): List<PmItem> {
        triggerBackgroundAvatarResolution(items.filter { it.avatarUrl.isNullOrBlank() }.map { it.sender })
        return items.map { item ->
            if (!item.avatarUrl.isNullOrBlank()) {
                saveAvatarToCache(item.sender, item.avatarUrl)
                item
            } else {
                val cached = userAvatarCache[item.sender]?.takeIf { it.isNotBlank() }?.let { mirrorManager.buildUrl(it) }
                if (cached != null) item.copy(avatarUrl = cached) else item
            }
        }
    }

    private fun enrichChatAvatars(messages: List<ChatMessage>): List<ChatMessage> {
        triggerBackgroundAvatarResolution(messages.filter { it.avatarUrl.isNullOrBlank() }.map { it.author })
        return messages.map { msg ->
            if (!msg.avatarUrl.isNullOrBlank()) {
                saveAvatarToCache(msg.author, msg.avatarUrl)
                msg
            } else {
                val cached = userAvatarCache[msg.author]?.takeIf { it.isNotBlank() }?.let { mirrorManager.buildUrl(it) }
                if (cached != null) msg.copy(avatarUrl = cached) else msg
            }
        }
    }

    suspend fun sendPm(
        recipient: String,
        subject: String,
        message: String,
        recipientUid: String? = null
    ): ActionResult<String> = runCatching {
        var resolvedRecipient = recipient.trim()
        var fh = _cachedFormHash.value.orEmpty()

        // When UID is known (e.g. from thread floor), let Discuz pre-fill the exact DB username
        // (avoids failures when display name includes a nickname suffix like `961308780(下江コハル)`).
        if (!recipientUid.isNullOrBlank()) {
            runCatching {
                val formHtml = getHtml("pm.php?action=send&uid=$recipientUid")
                val formDoc = Jsoup.parse(formHtml)
                val serverMsgTo = formDoc.selectFirst("input[name=msgto]")?.attr("value")?.trim()
                if (!serverMsgTo.isNullOrBlank()) {
                    resolvedRecipient = serverMsgTo
                }
                val serverFh = parser.extractFormHash(formDoc)
                if (!serverFh.isNullOrBlank()) {
                    fh = serverFh
                    _cachedFormHash.value = serverFh
                }
            }
        }

        if (fh.isBlank()) {
            val h = getHtml("pm.php?action=send")
            fh = parser.extractFormHash(Jsoup.parse(h)).orEmpty()
        }
        if (fh.isBlank()) return ActionResult.Error("请先登录后再发送私信")

        suspend fun submitTo(targetUser: String): String {
            return postForm(
                "pm.php?action=send&pmsubmit=yes",
                mapOf(
                    "formhash" to fh,
                    "msgto" to targetUser,
                    "subject" to subject.trim().ifBlank { "站内私信" },
                    "message" to message.trim(),
                    "pmsubmit" to "true"
                )
            )
        }

        var html = submitTo(resolvedRecipient)
        val msg = Jsoup.parse(html).selectFirst("div.box.message p, div.alert_error")?.text()?.trim()

        // Fallback: if display name has a nickname in parentheses like `foo(bar)` and server says not found, retry with `foo`
        if (msg != null && msg.contains("不存在")) {
            val stripped = Regex("""^(.+?)\s*[(\（][^)）]+[)\）]\s*$""").find(resolvedRecipient)?.groupValues?.getOrNull(1)?.trim()
            if (!stripped.isNullOrBlank() && stripped != resolvedRecipient) {
                html = submitTo(stripped)
            }
        }

        Submission.PM.error(html)?.let { return ActionResult.Error(it) }
        ActionResult.Success("私信已发送")
    }.getOrElse { ActionResult.Error(it.message ?: "发送私信失败", it) }

    /**
     * Loads the Vefans online chatroom via the site's real `chat_ajax.php` endpoint
     * and enriches each speaker with their real avatar from `space.php?username=...` (cached).
     */
    suspend fun loadChatRoom(): ActionResult<ChatRoomState> = runCatching {
        val generation = sessionGeneration
        val currentName = _session.value?.username
        val html = getHtml("chat_ajax.php")
        val parsed = withContext(Dispatchers.Default) { parser.parseChatRoomHtml(html, currentName) }
        checkAccount(generation)
        recentChat = parsed.messages
        val enrichedMessages = if (parsed.messages.isNotEmpty()) {
            enrichChatAvatars(parsed.messages)
        } else {
            parsed.messages
        }
        ActionResult.Success(parsed.copy(messages = enrichedMessages))
    }.getOrElse { ActionResult.Error(it.message ?: "连接在线聊天室失败", it) }

    suspend fun sendChatMessage(content: String, sendEndpoint: String? = "chat_ajax.php"): ActionResult<String> =
        runCatching {
            val trimmed = content.trim()
            if (trimmed.isEmpty()) return ActionResult.Error("消息内容不能为空")
            val target = sendEndpoint?.takeIf { it.isNotBlank() } ?: "chat_ajax.php"
            val before = recentChat
            val generation = sessionGeneration
            val resp = postForm(target, mapOf("message" to trimmed)).trim()
            checkAccount(generation)
            val error = Submission.CHAT.error(resp)
            if (error != null) {
                // Some templates return the refreshed message list instead of a receipt.
                if (before == null || error != Submission.CHAT.unknown) return ActionResult.Error(error)
                val imagePath = trimmed.takeIf { it.startsWith("[img]./chat_images/") && it.endsWith("[/img]") }
                    ?.removePrefix("[img]./")?.removeSuffix("[/img]")
                fun matches(message: ChatMessage): Boolean = message.isSelf &&
                    (if (imagePath == null) message.content.trim() == trimmed
                     else message.imageUrls.any { it.endsWith("/$imagePath") })
                val after = when (val result = loadChatRoom()) {
                    is ActionResult.Success -> result.data.messages
                    is ActionResult.Error -> return ActionResult.Error(error)
                }
                checkAccount(generation)
                if (after.count(::matches) <= before.count(::matches)) return ActionResult.Error(error)
            }
            ActionResult.Success("已发送")
        }.getOrElse { ActionResult.Error(it.message ?: "消息发送失败", it) }

    /**
     * Uploads an image via the site's real `upload.php` chat image endpoint,
     * then sends `[img]./chat_images/...[/img]` to `chat_ajax.php`.
     */
    suspend fun uploadAndSendChatImage(uri: Uri): ActionResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            val staged = stageUpload(uri)
            try {
                val fileName = staged.fileName
                val mimeType = staged.mimeType
                val validMimes = setOf("image/jpeg", "image/jpg", "image/png", "image/gif")
                if (mimeType.lowercase() !in validMimes) {
                    return@runCatching ActionResult.Error("聊天室仅支持上传 JPG、PNG 或 GIF 图片")
                }
                val uploadUrl = mirrorManager.buildUrl("upload.php")
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", fileName, staged.localFile.asRequestBody(mimeType.toMediaTypeOrNull()))
                    .build()
                val req = Request.Builder().url(uploadUrl).post(body).build()
                val respText = httpClient.submitClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("上传图片失败 HTTP ${resp.code}")
                    resp.body?.string().orEmpty().trim()
                }
                if (respText.startsWith("./chat_images/")) {
                    sendChatMessage("[img]$respText[/img]")
                } else {
                    ActionResult.Error(respText.ifBlank { "上传失败：请确认已登录且图片格式有效" })
                }
            } finally {
                staged.localFile.delete()
            }
        }.getOrElse { ActionResult.Error(it.message ?: "上传聊天图片失败", it) }
    }

    /**
     * Fetches all 5 tabs of `memcp.php?action=profile` in parallel so the user can edit
     * Basic, Extended, Personalization, Notification, and Security settings cleanly in-app.
     */
    suspend fun loadProfileEditData(): ActionResult<ProfileEditData> = runCatching {
        val (h1, h2, h3, h4, h5) = coroutineScope {
            val d1 = async(Dispatchers.IO) { runCatching { getHtml("memcp.php?action=profile&typeid=1") }.getOrNull() }
            val d2 = async(Dispatchers.IO) { runCatching { getHtml("memcp.php?action=profile&typeid=2") }.getOrNull() }
            val d3 = async(Dispatchers.IO) { runCatching { getHtml("memcp.php?action=profile&typeid=3") }.getOrNull() }
            val d4 = async(Dispatchers.IO) { runCatching { getHtml("memcp.php?action=profile&typeid=4") }.getOrNull() }
            val d5 = async(Dispatchers.IO) { runCatching { getHtml("memcp.php?action=profile&typeid=5") }.getOrNull() }
            listOf(d1.await(), d2.await(), d3.await(), d4.await(), d5.await())
        }
        val required = listOf(
            listOf("oldpassword", "emailnew", "questionidnew"),
            listOf("gendernew"),
            listOf("field_12new"),
            listOf("signaturenew"),
            listOf("reply_notify", "newsletternew", "showemailnew")
        )
        listOf(h1, h2, h3, h4, h5).forEachIndexed { index, html ->
            val form = withContext(Dispatchers.Default) {
                Jsoup.parse(html.orEmpty()).selectFirst("form[name=reg], form[action*=action=profile]")
            }
            if (form == null || required[index].any { form.selectFirst("[name=$it]") == null } ||
                form.selectFirst("[name=formhash]")?.attr("value").isNullOrBlank() ||
                form.selectFirst("[name=editsubmit]") == null) {
                return ActionResult.Error("个人资料第 " + (index + 1) + " 页未完整加载，请刷新后再编辑")
            }
        }
        val data = withContext(Dispatchers.Default) { parser.parseProfileEditData(h1, h2, h3, h4, h5) }
        if (listOf(data.basicPassthrough, data.extPassthrough, data.personalPassthrough,
                data.optionsPassthrough, data.securityPassthrough).any { it["formhash"] != data.formHash }) {
            return ActionResult.Error("资料表单凭证不一致，请刷新后再编辑")
        }
        if (data.formHash.isBlank()) {
            return ActionResult.Error("请先登录后再编辑个人资料")
        }
        _cachedFormHash.value = data.formHash
        ActionResult.Success(data)
    }.getOrElse { ActionResult.Error(it.message ?: "加载个人资料表单失败", it) }

    private fun checkProfileSaveResponse(html: String): String? = Submission.PROFILE.error(html)

    suspend fun saveProfileBasic(
        current: ProfileEditData,
        nickname: String,
        customTitle: String,
        gender: String,
        birthday: String,
        location: String,
        site: String,
        qq: String
    ): ActionResult<String> = runCatching {
        val fields = current.basicPassthrough.toMutableMap()
        fields["formhash"] = current.formHash.ifBlank { _cachedFormHash.value.orEmpty() }
        if ("nicknamenew" in fields) fields["nicknamenew"] = nickname.trim()
        if ("cstatusnew" in fields) fields["cstatusnew"] = customTitle.trim()
        if (current.genderOptions.any { it.value == gender }) fields["gendernew"] = gender
        if ("bdaynew" in fields) fields["bdaynew"] = birthday.trim()
        if ("locationnew" in fields) fields["locationnew"] = location.trim()
        if ("sitenew" in fields) fields["sitenew"] = site.trim()
        if ("qqnew" in fields) fields["qqnew"] = qq.trim()
        fields["editsubmit"] = "true"
        val html = postForm("memcp.php?action=profile&typeid=2", fields, refererPath = "memcp.php?action=profile&typeid=2")
        checkProfileSaveResponse(html)?.let { return ActionResult.Error(it) }
        refreshProfile(force = true)
        ActionResult.Success("基本资料已保存")
    }.getOrElse { ActionResult.Error(it.message ?: "保存基本资料失败", it) }

    suspend fun saveProfilePersonalAndExt(
        current: ProfileEditData,
        devicePrefix: String,
        favWork1: String,
        favWork2: String,
        favWork3: String,
        avatarUrl: String,
        avatarWidth: String,
        avatarHeight: String,
        bio: String,
        signature: String,
        avatarUpload: PendingUploadFile? = null
    ): ActionResult<String> = runCatching {
        val fh = current.formHash.ifBlank { _cachedFormHash.value.orEmpty() }

        // 1. Save Extended Profile (typeid=3)
        val extFields = current.extPassthrough.toMutableMap()
        extFields["formhash"] = fh
        if ("field_12new" in extFields) extFields["field_12new"] = devicePrefix
        if ("field_16new" in extFields) extFields["field_16new"] = favWork1
        if ("field_17new" in extFields) extFields["field_17new"] = favWork2
        if ("field_18new" in extFields) extFields["field_18new"] = favWork3
        extFields["editsubmit"] = "true"
        val extHtml = postForm("memcp.php?action=profile&typeid=3", extFields, refererPath = "memcp.php?action=profile&typeid=3")
        checkProfileSaveResponse(extHtml)?.let { return ActionResult.Error("扩展资料保存失败：$it") }

        // 2. Save Personalization (typeid=4, multipart/form-data to support optional local avatar upload)
        val pFields = current.personalPassthrough.toMutableMap()
        pFields["formhash"] = fh
        if ("urlavatar" in pFields) pFields["urlavatar"] = avatarUrl.trim()
        if ("avatarwidthnew" in pFields) pFields["avatarwidthnew"] = avatarWidth.trim().ifBlank { "160" }
        if ("avatarheightnew" in pFields) pFields["avatarheightnew"] = avatarHeight.trim().ifBlank { "160" }
        if ("bionew" in pFields) pFields["bionew"] = bio
        if ("signaturenew" in pFields) pFields["signaturenew"] = signature
        pFields["editsubmit"] = "true"

        val personalHtml = withContext(Dispatchers.IO) {
            val mp = MultipartBody.Builder().setType(MultipartBody.FORM)
            pFields.forEach { (k, v) -> mp.addFormDataPart(k, v) }
            if (avatarUpload != null) {
                mp.addFormDataPart("customavatar", avatarUpload.fileName, avatarUpload.localFile.asRequestBody(avatarUpload.mimeType.toMediaTypeOrNull()))
            }
            val url = mirrorManager.buildUrl("memcp.php?action=profile&typeid=4")
            val req = Request.Builder()
                .url(url)
                .header("Referer", url)
                .post(mp.build())
                .build()
            httpClient.submitClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: ${resp.message}")
                resp.body?.string().orEmpty()
            }
        }
        checkProfileSaveResponse(personalHtml)?.let { return ActionResult.Error("个性化资料保存失败：$it") }

        refreshProfile(force = true)
        ActionResult.Success("个性与扩展资料已保存")
    }.getOrElse { ActionResult.Error(it.message ?: "保存个性与扩展资料失败", it) }

    suspend fun saveProfileOptions(
        current: ProfileEditData,
        replyNotify: String,
        showEmail: Boolean,
        newsletter: Boolean
    ): ActionResult<String> = runCatching {
        val fields = current.optionsPassthrough.toMutableMap()
        fields["formhash"] = current.formHash.ifBlank { _cachedFormHash.value.orEmpty() }
        fields["reply_notify"] = replyNotify
        if (showEmail) fields["showemailnew"] = "1" else fields.remove("showemailnew")
        if (newsletter) fields["newsletternew"] = "1" else fields.remove("newsletternew")
        fields["editsubmit"] = "true"
        val html = postForm("memcp.php?action=profile&typeid=5", fields, refererPath = "memcp.php?action=profile&typeid=5")
        checkProfileSaveResponse(html)?.let { return ActionResult.Error(it) }
        ActionResult.Success("提醒偏好已保存")
    }.getOrElse { ActionResult.Error(it.message ?: "保存提醒偏好失败", it) }

    suspend fun saveProfileSecurity(
        current: ProfileEditData,
        oldPassword: String,
        newPassword: String,
        newPasswordConfirm: String,
        email: String,
        questionId: String,
        answer: String
    ): ActionResult<String> = runCatching {
        if (oldPassword.isBlank()) return ActionResult.Error("修改密码、邮箱或安全提问时必须填写原密码")
        if (newPassword.isNotEmpty() && newPassword != newPasswordConfirm) {
            return ActionResult.Error("两次输入的新密码不一致")
        }
        val fields = current.securityPassthrough.toMutableMap()
        fields["formhash"] = current.formHash.ifBlank { _cachedFormHash.value.orEmpty() }
        fields["oldpassword"] = oldPassword
        fields["newpassword"] = newPassword
        fields["newpassword2"] = newPasswordConfirm
        fields["emailnew"] = email.trim()
        fields["questionidnew"] = questionId
        fields["answernew"] = answer.trim()
        fields["editsubmit"] = "true"
        val html = postForm("memcp.php?action=profile&typeid=1", fields, refererPath = "memcp.php?action=profile&typeid=1")
        checkProfileSaveResponse(html)?.let { return ActionResult.Error(it) }
        ActionResult.Success("账号安全设置已更新")
    }.getOrElse { ActionResult.Error(it.message ?: "更新账号安全设置失败", it) }
}

internal fun List<PmItem>.withPmReads(ids: Set<String>, through: Long): List<PmItem> =
    distinctBy { it.id }.map {
        if (it.isUnread && (it.isFromMe || it.id in ids || it.pmid in 1L..through))
            it.copy(isUnread = false)
        else it
    }

// Some Discuz skins have no unread icon. Establish a baseline only from a valid first page.
internal data class PmArrivals(val latest: Long = -1, val pending: Set<String> = emptySet()) {
    fun observe(rows: List<PmItem>): PmArrivals {
        val incoming = rows.filter { !it.isFromMe && it.pmid > 0 }
        if (rows.isNotEmpty() && incoming.isEmpty()) return this
        val next = pending.toMutableSet()
        for (item in incoming) {
            if (item.explicitlyRead) next.remove(item.id)
            else if (latest >= 0 && item.pmid > latest && !item.isUnread) next.add(item.id)
        }
        return PmArrivals(maxOf(latest, incoming.maxOfOrNull { it.pmid } ?: 0L), next.takeLastIds())
    }

    private fun Set<String>.takeLastIds() = if (size <= 500) toSet() else toList().takeLast(500).toSet()

    fun flag(rows: List<PmItem>) = rows.map {
        if (!it.isFromMe && !it.explicitlyRead && it.id in pending) it.copy(isUnread = true) else it
    }
}
