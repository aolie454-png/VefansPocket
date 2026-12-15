package com.vefans.pocket.data.repository

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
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
import com.vefans.pocket.data.model.PmConversation
import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.model.PortalData
import com.vefans.pocket.data.model.ProfileEditData
import com.vefans.pocket.data.model.PostContentBlock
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
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.IOException

sealed interface ActionResult<out T> {
    data class Success<T>(val data: T, val message: String? = null) : ActionResult<T>
    data class Error(val message: String, val cause: Throwable? = null) : ActionResult<Nothing>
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
    private val _unreadPmCount = MutableStateFlow(0)
    val unreadPmCount: StateFlow<Int> = _unreadPmCount.asStateFlow()
    private val _unreadAtCount = MutableStateFlow(0)
    val unreadAtCount: StateFlow<Int> = _unreadAtCount.asStateFlow()
    private val dismissedAtIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var lastProfileRefreshMs: Long = 0L

    init {
        // Hydrate dismissed @mention notice IDs so cleared notices never reappear after restart
        profilePrefs.getStringSet("dismissed_at_notice_ids", emptySet())
            ?.filter { it.isNotBlank() }
            ?.let { dismissedAtIds.addAll(it) }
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

    private fun extractThreadPreview(detail: ThreadDetailData): ThreadPreviewMeta {
        val op = detail.posts.firstOrNull()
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
            totalImageCount = images.size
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
                        // Pre-warm thread cache so opening this thread from Home is instant
                        if (detail.posts.isNotEmpty()) {
                            threadCache.put("$tid:1:", TimedEntry(detail))
                        }
                        val meta = extractThreadPreview(detail)
                        threadPreviewCache.put(tid, meta)
                        val opName = detail.posts.firstOrNull()?.author?.ifBlank { authorHint } ?: authorHint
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
                    inFlightPreviews.remove(tid)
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
        threadCache.snapshot().keys.filter { it.startsWith("$tid:") }.forEach { threadCache.remove(it) }
    }

    private suspend fun getHtml(pathOrUrl: String): String = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        val req = Request.Builder().url(url).get().build()
        httpClient.okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${resp.message}")
            }
            resp.body?.string().orEmpty()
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
        refererPath: String? = null
    ): String = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        val bodyBuilder = FormBody.Builder(Charsets.UTF_8)
        fields.forEach { (k, v) -> bodyBuilder.add(k, v) }
        val reqBuilder = Request.Builder().url(url).post(bodyBuilder.build())
        if (!refererPath.isNullOrBlank()) {
            reqBuilder.header("Referer", mirrorManager.buildUrl(refererPath))
        }
        val req = reqBuilder.build()
        httpClient.okHttpClient.newCall(req).execute().use { resp ->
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
        if (!forceRefresh && portalCache.isFresh(90_000L)) {
            return@runCatching ActionResult.Success(portalCache!!.data)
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
            val digestThreads = if (digestHtml.isNotBlank()) parser.parseDigestThreads(digestHtml) else emptyList()
            val omsiMods = (parser.parseJavascriptModFeed(omsi1, "OMSI 2 mod区") +
                parser.parseJavascriptModFeed(omsi2, "OMSI 2 mod区")).distinctBy { it.tid }
            val ets2Mods = (parser.parseJavascriptModFeed(ets1, "欧卡2mod区") +
                parser.parseJavascriptModFeed(ets2, "欧卡2mod区")).distinctBy { it.tid }
            base.copy(
                latestThreads = if (digestThreads.isNotEmpty()) digestThreads else base.latestThreads,
                omsiLatestMods = omsiMods,
                ets2LatestMods = ets2Mods
            )
        }
        data.latestThreads.forEach { item ->
            if (item.author.isNotBlank() && !item.authorAvatarUrl.isNullOrBlank()) {
                saveAvatarToCache(item.author, item.authorAvatarUrl)
            }
        }
        portalCache = TimedEntry(data)
        data.formHash?.let { _cachedFormHash.value = it }
        // Sync unread @mention count and unread PM count directly from portal HTML (0 extra requests)
        val portalAtCount = runCatching {
            parser.parseAtMentions(html).count { it.noticeId !in dismissedAtIds }
        }.getOrDefault(0)
        _unreadAtCount.value = portalAtCount
        if (data.currentUser != null) {
            if (data.currentUser.unreadPmCount > 0) {
                _unreadPmCount.value = data.currentUser.unreadPmCount
            }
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
        val cacheKey = "$fid:$page:${typeId.orEmpty()}:$filterDigest:$orderBy"
        if (!forceRefresh) {
            val cached = forumCache.get(cacheKey)
            if (cached.isFresh(60_000L)) {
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
        if (data.accessDeniedMessage == null) {
            forumCache.put(cacheKey, TimedEntry(data))
        }
        data.formHash?.let { _cachedFormHash.value = it }
        ActionResult.Success(data)
    }.getOrElse { ActionResult.Error(it.message ?: "加载板块失败", it) }

    suspend fun loadThread(
        tid: String,
        page: Int = 1,
        authorUidOnly: String? = null,
        forceRefresh: Boolean = false
    ): ActionResult<ThreadDetailData> = runCatching {
        val cacheKey = "$tid:$page:${authorUidOnly.orEmpty()}"
        if (!forceRefresh) {
            val cached = threadCache.get(cacheKey)
            if (cached.isFresh(90_000L)) {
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
        if (data.accessDeniedMessage == null && data.posts.isNotEmpty()) {
            threadCache.put(cacheKey, TimedEntry(data))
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

    suspend fun searchThreads(keyword: String, page: Int = 1, nextPageUrl: String? = null): ActionResult<SearchPageData> =
        runCatching {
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
            preferences.addSearchHistory(keyword)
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
            _session.value = session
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
        clearPersistedProfile()
        _session.value = null
        _unreadPmCount.value = 0
        _unreadAtCount.value = 0
        dismissedAtIds.clear()
        profilePrefs.edit().remove("dismissed_at_notice_ids").apply()
        ActionResult.Success(Unit, "已退出登录")
    }.getOrElse {
        httpClient.cookieJar.clearAll()
        clearPersistedProfile()
        _session.value = null
        _unreadPmCount.value = 0
        _unreadAtCount.value = 0
        dismissedAtIds.clear()
        profilePrefs.edit().remove("dismissed_at_notice_ids").apply()
        ActionResult.Success(Unit, "已清除本地登录状态")
    }

    suspend fun refreshProfile(force: Boolean = true): ActionResult<AuthSession?> = runCatching {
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

        val finalMerged = merged
        if (finalMerged != null) {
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
        val cleanUid = uid?.takeIf { it.isNotBlank() }
        val cleanName = username.trim()
        val key = cleanUid?.let { "uid:$it" } ?: "name:$cleanName"
        if (!forceRefresh) {
            val cached = userProfileCache.get(key)
            if (cached.isFresh(120_000L)) {
                return@runCatching ActionResult.Success(cached.data)
            }
        }
        var merged: AuthSession? = AuthSession(
            username = cleanName.ifBlank { "用户" },
            uid = cleanUid,
            avatarUrl = userAvatarCache[cleanName]?.takeIf { it.isNotBlank() }
        )
        if (cleanUid != null) {
            val (spaceHtml, viewproHtml, threadsHtml) = coroutineScope {
                val spaceDef = async(Dispatchers.IO) { runCatching { getHtml("space.php?uid=$cleanUid") }.getOrNull() }
                val viewproDef = async(Dispatchers.IO) { runCatching { getHtmlAllowServerError("space.php?action=viewpro&uid=$cleanUid") }.getOrNull() }
                val threadsDef = async(Dispatchers.IO) { runCatching { getHtml("space.php?$cleanUid/mythreads") }.getOrNull() }
                Triple(spaceDef.await(), viewproDef.await(), threadsDef.await())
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
        } else if (cleanName.isNotBlank()) {
            val enc = URLEncoder.encode(cleanName, "UTF-8")
            val (spaceHtml, viewproHtml) = coroutineScope {
                val spaceDef = async(Dispatchers.IO) { runCatching { getHtml("space.php?username=$enc") }.getOrNull() }
                val viewproDef = async(Dispatchers.IO) { runCatching { getHtmlAllowServerError("space.php?action=viewpro&username=$enc") }.getOrNull() }
                spaceDef.await() to viewproDef.await()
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
        }
        val finalProfile = merged ?: throw IOException("未找到该用户的资料")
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
        var html = if (!nextPageUrl.isNullOrBlank()) {
            getHtml(nextPageUrl)
        } else if (cleanUid.isNotBlank()) {
            getHtml("search.php?srchuid=$cleanUid&srchfid=all&srchfrom=0&searchsubmit=yes")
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

        val metaRefreshUrl = Regex(
            """<meta[^>]*http-equiv=["']?refresh["']?[^>]*content=["'][^"']*url=([^"'\s>]+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")?.trim()
        if (!metaRefreshUrl.isNullOrBlank() && metaRefreshUrl.contains("searchid=", ignoreCase = true)) {
            html = getHtml(metaRefreshUrl)
        }

        val parsed = parser.parseSearchResults(html, cleanName.ifBlank { "UID:$cleanUid" }, page)
        if (parsed.results.isEmpty()) {
            val boxMsg = Jsoup.parse(html)
                .selectFirst("div.box.message p, div.alert_error, div.alert_info")
                ?.text()?.trim()
            if (!boxMsg.isNullOrBlank()) {
                return ActionResult.Success(parsed.copy(noticeMessage = boxMsg))
            }
        }
        ActionResult.Success(parsed)
    }.getOrElse { ActionResult.Error(it.message ?: "搜索该用户主题失败", it) }

    suspend fun loadMyThreads(): ActionResult<List<UserThreadRecord>> = runCatching {
        val html = getHtml("my.php?item=threads")
        ActionResult.Success(parser.parseUserThreadRecords(html))
    }.getOrElse { ActionResult.Error(it.message ?: "加载我的主题失败", it) }

    suspend fun loadMyReplies(): ActionResult<List<UserThreadRecord>> = runCatching {
        val html = getHtml("my.php?item=posts")
        ActionResult.Success(parser.parseUserThreadRecords(html))
    }.getOrElse { ActionResult.Error(it.message ?: "加载我的回复失败", it) }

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
                return@runCatching ActionResult.Success("评分已提交")
            }
            throw e
        }
        val unwrapped = Regex("""<!\[CDATA\[(.*?)]]>""", setOf(RegexOption.DOT_MATCHES_ALL))
            .find(resp)?.groupValues?.getOrNull(1) ?: resp
        val doc = Jsoup.parse(unwrapped)
        val alertErr = doc.selectFirst("div.alert_error")?.text()?.trim()
        val bodyText = doc.body().text().trim()
        val isSuccess = unwrapped.contains("succeedhandle", ignoreCase = true) ||
            bodyText.contains("感谢您的参与") ||
            bodyText.contains("感謝您的參與") ||
            bodyText.contains("评分成功") ||
            bodyText.contains("評分成功")

        if (!alertErr.isNullOrBlank() && !isSuccess) {
            ActionResult.Error(alertErr)
        } else if (!isSuccess && (bodyText.contains("对不起") || bodyText.contains("對不起") || bodyText.contains("没有权限") || bodyText.contains("沒有權限") || bodyText.contains("超出") || bodyText.contains("不能"))) {
            ActionResult.Error(bodyText.take(120))
        } else {
            invalidateThreadCache(form.tid)
            ActionResult.Success("评分成功")
        }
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
        attachmentIds: List<String> = emptyList()
    ): ActionResult<String> = runCatching {
        var resolvedFid = fid.trim()
        var formHash = _cachedFormHash.value.orEmpty()
        if (formHash.isBlank() || resolvedFid.isBlank()) {
            val t = getHtml("viewthread.php?tid=$tid")
            val tDoc = Jsoup.parse(t)
            if (formHash.isBlank()) {
                formHash = parser.extractFormHash(tDoc).orEmpty()
                if (formHash.isNotBlank()) _cachedFormHash.value = formHash
            }
            if (resolvedFid.isBlank()) {
                resolvedFid = parser.extractFid(
                    tDoc.selectFirst("a[href*=post.php?action=reply], a[href*=forumdisplay]")?.attr("href")
                ).orEmpty()
            }
        }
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
            append(message.trim())
            attachmentIds.forEach { aid ->
                append("\n[attach]$aid[/attach]")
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
            return postForm(action, fields, refererPath = "viewthread.php?tid=$tid")
        }

        var respHtml = submitOnce(formHash)
        var respDoc = Jsoup.parse(respHtml)
        var msg = respDoc.selectFirst("div.box.message p, div.alert_error, div.alert_info")?.text()?.trim()

        // If Discuz rejects due to stale formhash / referer, refresh formhash from thread and retry once
        if (msg != null && (msg.contains("来路") || msg.contains("來路") || msg.contains("验证串") || msg.contains("驗證串") || msg.contains("formhash", true))) {
            val freshHtml = getHtml("viewthread.php?tid=$tid")
            val freshFh = parser.extractFormHash(Jsoup.parse(freshHtml)).orEmpty()
            if (freshFh.isNotBlank() && freshFh != formHash) {
                formHash = freshFh
                _cachedFormHash.value = freshFh
                respHtml = submitOnce(formHash)
                respDoc = Jsoup.parse(respHtml)
                msg = respDoc.selectFirst("div.box.message p, div.alert_error, div.alert_info")?.text()?.trim()
            }
        }

        val isPositiveReplyMsg = msg != null && (
            msg.contains("感谢") || msg.contains("感謝") ||
                msg.contains("已经发布") || msg.contains("已經發佈") ||
                msg.contains("成功") || msg.contains("正在转入") || msg.contains("正在轉入") ||
                msg.contains("审核") || msg.contains("審核")
            )
        val returnedReplyForm = respDoc.selectFirst("form#postform, form[action*=action=reply]") != null &&
            respDoc.selectFirst("table[id^=pid]") == null

        if (msg != null && !isPositiveReplyMsg) {
            ActionResult.Error(msg)
        } else if (returnedReplyForm) {
            ActionResult.Error("回复未提交成功，请检查登录状态、字数限制或稍后重试")
        } else {
            invalidateThreadCache(tid)
            if (resolvedFid == "43") {
                preferences.setNewbieCheckedIn(true)
            }
            val successText = if (msg != null && (msg.contains("审核") || msg.contains("審核"))) {
                "回复已提交，等待版主审核"
            } else {
                "回复已发表"
            }
            ActionResult.Success(successText)
        }
    }.getOrElse { ActionResult.Error(it.message ?: "回复发送失败", it) }

    suspend fun fetchNewThreadForm(fid: String): ActionResult<NewThreadFormMeta> = runCatching {
        val html = getHtml("post.php?action=newthread&fid=$fid")
        val doc = Jsoup.parse(html)
        val hasForm = doc.selectFirst("form#postform, form[action*=newthread]") != null
        if (!hasForm) {
            val err = doc.selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
            return ActionResult.Error(err ?: "当前账号无权在该板块发帖，请先登录")
        }
        val meta = parser.parseNewThreadFormMeta(html, fid)
        if (meta.formHash.isNotBlank()) _cachedFormHash.value = meta.formHash
        ActionResult.Success(meta)
    }.getOrElse { ActionResult.Error(it.message ?: "加载发帖表单失败", it) }

    suspend fun createNewThread(
        meta: NewThreadFormMeta,
        subject: String,
        message: String,
        typeId: String?,
        attachmentIds: List<String> = emptyList()
    ): ActionResult<String?> = runCatching {
        val body = buildString {
            append(message.trim())
            attachmentIds.forEach { aid ->
                if (!message.contains("[attach]$aid[/attach]")) {
                    append("\n[attach]$aid[/attach]")
                }
            }
        }
        val fields = mutableMapOf(
            "formhash" to meta.formHash,
            "posttime" to meta.postTime,
            "subject" to subject.trim(),
            "message" to body,
            "usesig" to "1",
            "topicsubmit" to "true"
        )
        if (!typeId.isNullOrBlank()) fields["typeid"] = typeId
        attachmentIds.forEach { aid ->
            fields["attachnew[$aid][description]"] = ""
        }

        val respHtml = postForm(meta.actionUrl, fields, refererPath = "post.php?action=newthread&fid=${meta.fid}")
        val doc = Jsoup.parse(respHtml)
        val newTid = parser.extractTid(doc.selectFirst("a[href*=viewthread]")?.attr("href"))
        val err = doc.selectFirst("div.box.message p, div.alert_error, div.alert_info")?.text()?.trim()
        val isPositive = err != null && (err.contains("感谢") || err.contains("感謝") || err.contains("已经发布") || err.contains("已經發佈") || err.contains("成功") || err.contains("审核") || err.contains("審核"))
        if (newTid == null && err != null && !isPositive) {
            ActionResult.Error(err)
        } else {
            ActionResult.Success(newTid, "主题发布成功")
        }
    }.getOrElse { ActionResult.Error(it.message ?: "发布主题失败", it) }

    suspend fun uploadAttachment(
        fid: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        uid: String = "",
        hash: String = ""
    ): ActionResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            val uploadUrl = mirrorManager.buildUrl("misc.php?action=swfupload&operation=upload&fid=$fid")
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("uid", uid.ifBlank { _session.value?.uid.orEmpty() })
                .addFormDataPart("hash", hash.ifBlank { _cachedFormHash.value.orEmpty() })
                .addFormDataPart(
                    "Filedata",
                    fileName,
                    bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                )
                .build()
            val req = Request.Builder().url(uploadUrl).post(body).build()
            val respText = httpClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("上传失败 HTTP ${resp.code}")
                resp.body?.string().orEmpty().trim()
            }
            // Discuz! swfupload returns either numeric aid or `DISCUZUPLOAD|0|<aid>|...`
            val aid = when {
                respText.startsWith("DISCUZUPLOAD") -> respText.split("|").getOrNull(2)?.takeIf { it.all(Char::isDigit) && it != "0" }
                respText.all(Char::isDigit) && respText.isNotEmpty() && respText != "0" -> respText
                else -> Regex("""aid[=:]"?(\d+)""").find(respText)?.groupValues?.getOrNull(1)
            }
            if (aid != null) {
                ActionResult.Success(aid, "上传成功：$fileName")
            } else {
                ActionResult.Error("服务器未返回附件 ID（可能需登录或文件格式/大小受限）")
            }
        }.getOrElse { ActionResult.Error(it.message ?: "上传附件失败", it) }
    }

    suspend fun purchasePaidContent(buyUrl: String, tid: String): ActionResult<String> = runCatching {
        val confirmHtml = getHtml(buyUrl)
        val doc = Jsoup.parse(confirmHtml)
        val form = doc.selectFirst("form[action*=pay]")
        val formHash = form?.selectFirst("input[name=formhash]")?.attr("value")
            ?: parser.extractFormHash(doc)
            ?: _cachedFormHash.value.orEmpty()
        if (formHash.isBlank()) {
            val err = doc.selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
            return ActionResult.Error(err ?: "无法确认购买，请先登录账号")
        }
        val submitAction = form?.attr("action")?.takeIf { it.isNotBlank() }
            ?: "misc.php?action=pay&paysubmit=yes"
        val fields = mutableMapOf(
            "formhash" to formHash,
            "tid" to tid,
            "paysubmit" to "true",
            "referer" to mirrorManager.buildUrl("viewthread.php?tid=$tid")
        )
        form?.select("input[type=hidden]")?.forEach { input ->
            val n = input.attr("name")
            val v = input.attr("value")
            if (n.isNotBlank()) fields[n] = v
        }
        val resultHtml = postForm(submitAction, fields)
        val msg = Jsoup.parse(resultHtml).selectFirst("div.box.message p, div.alert_info, div.alert_error")?.text()?.trim()
        if (msg != null && (msg.contains("不足") || msg.contains("无法") || msg.contains("错误") || msg.contains("錯誤"))) {
            ActionResult.Error(msg)
        } else {
            invalidateThreadCache(tid)
            ActionResult.Success(msg ?: "购买成功，正在刷新解锁内容")
        }
    }.getOrElse { ActionResult.Error(it.message ?: "购买请求失败", it) }

    fun enqueueAttachmentDownload(attachment: AttachmentItem): ActionResult<Long> = runCatching {
        val url = mirrorManager.buildUrl(attachment.downloadUrl)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(attachment.fileName)
            .setDescription("掌上Vefans 附件下载")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .addRequestHeader("User-Agent", VefansHttpClient.DESKTOP_USER_AGENT)
            .addRequestHeader("Referer", mirrorManager.buildUrl("portal.php"))
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Vefans/${attachment.fileName}")
        val cookieHeader = httpClient.cookieJar.getMirrorCookieHeader()
        if (cookieHeader.isNotBlank()) {
            request.addRequestHeader("Cookie", cookieHeader)
        }
        val downloadId = dm.enqueue(request)
        ActionResult.Success(downloadId, "已加入系统下载：${attachment.fileName}")
    }.getOrElse { ActionResult.Error(it.message ?: "启动下载失败", it) }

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
                    displayPath = "Download/VefansPocket/$safeName"
                } else {
                    @Suppress("DEPRECATION")
                    val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "VefansPocket")
                    dir.mkdirs()
                    val file = java.io.File(dir, safeName)
                    legacyFile = file
                    outStream = file.outputStream()
                    resultUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    displayPath = "Download/VefansPocket/$safeName"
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

    private val pmDetailCache = ConcurrentHashMap<String, String>()

    suspend fun loadPmConversations(): ActionResult<List<PmConversation>> = runCatching {
        val (inboxHtml, sentHtml) = coroutineScope {
            val inboxDef = async(Dispatchers.IO) {
                runCatching { getHtml("pm.php?folder=inbox") }
                    .recoverCatching { getHtml("pm.php") }
                    .recoverCatching { getHtml("box.php") }
                    .getOrThrow()
            }
            val sentDef = async(Dispatchers.IO) {
                runCatching { getHtml("pm.php?folder=track") }.getOrDefault("")
            }
            inboxDef.await() to sentDef.await()
        }

        val inboxItems = enrichPmAvatars(parser.parsePmList(inboxHtml, isSentFolder = false))
        val sentItems = if (sentHtml.isNotBlank()) {
            enrichPmAvatars(parser.parsePmList(sentHtml, isSentFolder = true))
        } else {
            emptyList()
        }

        _unreadPmCount.value = inboxItems.count { it.isUnread }
        _unreadAtCount.value = parser.parseAtMentions(inboxHtml).size

        val combined = (inboxItems + sentItems)
        val grouped = combined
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
            .sortedByDescending { conv ->
                conv.latestMessage?.pmid ?: 0L
            }

        ActionResult.Success(grouped)
    }.getOrElse { ActionResult.Error(it.message ?: "加载私信会话失败", it) }

    suspend fun loadPmDetailBody(detailUrl: String): String? {
        pmDetailCache[detailUrl]?.let { return it }
        return runCatching {
            val html = getHtml(detailUrl)
            val body = parser.parsePmDetailBody(html)
            if (body.isNotBlank()) {
                pmDetailCache[detailUrl] = body
                body
            } else null
        }.getOrNull()
    }

    suspend fun loadPmInbox(): ActionResult<List<PmItem>> = runCatching {
        val html = runCatching { getHtml("pm.php?filter=privatepm") }
            .recoverCatching { getHtml("pm.php") }
            .recoverCatching { getHtml("box.php") }
            .getOrThrow()
        val parsed = parser.parsePmList(html)
        val enriched = enrichPmAvatars(parsed)
        _unreadPmCount.value = enriched.count { it.isUnread }
        _unreadAtCount.value = parser.parseAtMentions(html).size
        ActionResult.Success(enriched)
    }.getOrElse { ActionResult.Error(it.message ?: "加载短消息失败", it) }

    fun markPmReadLocally() {
        _unreadPmCount.value = (_unreadPmCount.value - 1).coerceAtLeast(0)
        _session.value = _session.value?.let { s ->
            s.copy(unreadPmCount = (s.unreadPmCount - 1).coerceAtLeast(0))
        }
    }

    private fun persistDismissedAtIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        dismissedAtIds.addAll(ids.filter { it.isNotBlank() })
        val trimmed = if (dismissedAtIds.size > 500) {
            dismissedAtIds.sortedByDescending { it.toLongOrNull() ?: 0L }.take(500).toSet()
        } else {
            dismissedAtIds.toSet()
        }
        profilePrefs.edit().putStringSet("dismissed_at_notice_ids", trimmed).apply()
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
        val html = getHtml("pm.php?folder=inbox")
        val parsed = parser.parseAtMentions(html).filter { it.noticeId !in dismissedAtIds }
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
        var msg = Jsoup.parse(html).selectFirst("div.box.message p, div.alert_error")?.text()?.trim()

        // Fallback: if display name has a nickname in parentheses like `foo(bar)` and server says not found, retry with `foo`
        if (msg != null && msg.contains("不存在")) {
            val stripped = Regex("""^(.+?)\s*[(\（][^)）]+[)\）]\s*$""").find(resolvedRecipient)?.groupValues?.getOrNull(1)?.trim()
            if (!stripped.isNullOrBlank() && stripped != resolvedRecipient) {
                html = submitTo(stripped)
                msg = Jsoup.parse(html).selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
            }
        }

        if (msg != null && (msg.contains("失败") || msg.contains("失敗") || msg.contains("不存在") || msg.contains("错误") || msg.contains("錯誤") || msg.contains("无权") || msg.contains("無權"))) {
            ActionResult.Error(msg)
        } else {
            ActionResult.Success("私信已发送给 $resolvedRecipient")
        }
    }.getOrElse { ActionResult.Error(it.message ?: "发送私信失败", it) }

    /**
     * Loads the Vefans online chatroom via the site's real `chat_ajax.php` endpoint
     * and enriches each speaker with their real avatar from `space.php?username=...` (cached).
     */
    suspend fun loadChatRoom(): ActionResult<ChatRoomState> = runCatching {
        val currentName = _session.value?.username
        val html = getHtml("chat_ajax.php")
        val parsed = withContext(Dispatchers.Default) { parser.parseChatRoomHtml(html, currentName) }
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
            val resp = postForm(target, mapOf("message" to trimmed)).trim()
            if (resp.contains("请先登录") || resp.contains("請先登錄")) {
                ActionResult.Error("请先登录后再在聊天室发言")
            } else {
                ActionResult.Success("已发送")
            }
        }.getOrElse { ActionResult.Error(it.message ?: "消息发送失败", it) }

    /**
     * Uploads an image via the site's real `upload.php` chat image endpoint,
     * then sends `[img]./chat_images/...[/img]` to `chat_ajax.php`.
     */
    suspend fun uploadAndSendChatImage(
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): ActionResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            val validMimes = setOf("image/jpeg", "image/jpg", "image/png", "image/gif")
            if (mimeType.lowercase() !in validMimes) {
                return@runCatching ActionResult.Error("聊天室仅支持上传 JPG、PNG 或 GIF 图片")
            }
            val uploadUrl = mirrorManager.buildUrl("upload.php")
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
                .build()
            val req = Request.Builder().url(uploadUrl).post(body).build()
            val respText = httpClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("上传图片失败 HTTP ${resp.code}")
                resp.body?.string().orEmpty().trim()
            }
            if (respText.startsWith("./chat_images/")) {
                sendChatMessage("[img]$respText[/img]")
            } else {
                ActionResult.Error(respText.ifBlank { "上传失败：请确认已登录且图片格式有效" })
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
        if (listOf(h1, h2, h3, h4, h5).all { it.isNullOrBlank() }) {
            return ActionResult.Error("无法加载个人资料表单，请确认已登录")
        }
        val data = parser.parseProfileEditData(h1, h2, h3, h4, h5)
        if (data.formHash.isBlank()) {
            return ActionResult.Error("请先登录后再编辑个人资料")
        }
        _cachedFormHash.value = data.formHash
        ActionResult.Success(data)
    }.getOrElse { ActionResult.Error(it.message ?: "加载个人资料表单失败", it) }

    private fun checkProfileSaveResponse(html: String): String? {
        val msg = Jsoup.parse(html)
            .selectFirst("div.box.message p, div.alert_error, div.alert_info")
            ?.text()?.trim()
        if (msg.isNullOrBlank()) return null
        val isSuccess = msg.contains("成功") || msg.contains("更新") || msg.contains("已保存") || msg.contains("感謝") || msg.contains("感谢")
        return if (isSuccess) null else msg
    }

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
        fields["nicknamenew"] = nickname.trim()
        fields["cstatusnew"] = customTitle.trim()
        fields["gendernew"] = gender
        fields["bdaynew"] = birthday.trim()
        fields["locationnew"] = location.trim()
        fields["sitenew"] = site.trim()
        fields["qqnew"] = qq.trim()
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
        avatarUpload: Triple<String, String, ByteArray>? = null
    ): ActionResult<String> = runCatching {
        val fh = current.formHash.ifBlank { _cachedFormHash.value.orEmpty() }

        // 1. Save Extended Profile (typeid=3)
        val extFields = current.extPassthrough.toMutableMap()
        extFields["formhash"] = fh
        extFields["field_12new"] = devicePrefix
        extFields["field_16new"] = favWork1
        extFields["field_17new"] = favWork2
        extFields["field_18new"] = favWork3
        extFields["editsubmit"] = "true"
        val extHtml = postForm("memcp.php?action=profile&typeid=3", extFields, refererPath = "memcp.php?action=profile&typeid=3")
        checkProfileSaveResponse(extHtml)?.let { return ActionResult.Error("扩展资料保存失败：$it") }

        // 2. Save Personalization (typeid=4, multipart/form-data to support optional local avatar upload)
        val pFields = current.personalPassthrough.toMutableMap()
        pFields["formhash"] = fh
        pFields["urlavatar"] = avatarUrl.trim()
        pFields["avatarwidthnew"] = avatarWidth.trim().ifBlank { "160" }
        pFields["avatarheightnew"] = avatarHeight.trim().ifBlank { "160" }
        pFields["bionew"] = bio
        pFields["signaturenew"] = signature
        pFields["editsubmit"] = "true"

        val personalHtml = withContext(Dispatchers.IO) {
            val mp = MultipartBody.Builder().setType(MultipartBody.FORM)
            pFields.forEach { (k, v) -> mp.addFormDataPart(k, v) }
            if (avatarUpload != null) {
                val (fileName, mimeType, bytes) = avatarUpload
                mp.addFormDataPart("customavatar", fileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            }
            val url = mirrorManager.buildUrl("memcp.php?action=profile&typeid=4")
            val req = Request.Builder()
                .url(url)
                .header("Referer", url)
                .post(mp.build())
                .build()
            httpClient.okHttpClient.newCall(req).execute().use { resp ->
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
