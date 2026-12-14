package com.vefans.pocket.data.repository

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.LruCache
import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.ChatMessage
import com.vefans.pocket.data.model.ChatRoomState
import com.vefans.pocket.data.model.ForumPageData
import com.vefans.pocket.data.model.ForumSmileyPack
import com.vefans.pocket.data.model.LoginFormState
import com.vefans.pocket.data.model.NewThreadFormMeta
import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.model.PortalData
import com.vefans.pocket.data.model.SearchPageData
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.model.UserThreadRecord
import com.vefans.pocket.data.network.VefansHttpClient
import com.vefans.pocket.data.parser.VefansHtmlParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    private val userAvatarCache = ConcurrentHashMap<String, String>()
    private val inFlightAvatarLookups = ConcurrentHashMap.newKeySet<String>()
    private val _avatarCache = MutableStateFlow<Map<String, String>>(emptyMap())
    val avatarCache: StateFlow<Map<String, String>> = _avatarCache.asStateFlow()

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

    private fun <T> TimedEntry<T>?.isFresh(ttlMs: Long): Boolean =
        this != null && (System.currentTimeMillis() - savedAtMs) <= ttlMs

    fun getCachedPortal(): PortalData? = portalCache?.data
    fun getCachedForum(
        fid: String,
        page: Int,
        typeId: String?,
        digest: Boolean,
        orderBy: String = "lastpost"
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

    private suspend fun postForm(pathOrUrl: String, fields: Map<String, String>): String = withContext(Dispatchers.IO) {
        val url = mirrorManager.buildUrl(pathOrUrl)
        val bodyBuilder = FormBody.Builder(Charsets.UTF_8)
        fields.forEach { (k, v) -> bodyBuilder.add(k, v) }
        val req = Request.Builder().url(url).post(bodyBuilder.build()).build()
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
        val (html, omsi1, omsi2, ets1, ets2) = coroutineScope {
            val portalDef = async(Dispatchers.IO) { getHtml("portal.php") }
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
            listOf(portalDef.await(), omsi1Def.await(), omsi2Def.await(), ets1Def.await(), ets2Def.await())
        }
        val data = withContext(Dispatchers.Default) {
            val base = parser.parsePortal(html)
            val omsiMods = (parser.parseJavascriptModFeed(omsi1, "OMSI 2 mod区") +
                parser.parseJavascriptModFeed(omsi2, "OMSI 2 mod区")).distinctBy { it.tid }
            val ets2Mods = (parser.parseJavascriptModFeed(ets1, "欧卡2mod区") +
                parser.parseJavascriptModFeed(ets2, "欧卡2mod区")).distinctBy { it.tid }
            base.copy(
                omsiLatestMods = omsiMods,
                ets2LatestMods = ets2Mods
            )
        }
        portalCache = TimedEntry(data)
        data.formHash?.let { _cachedFormHash.value = it }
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
        orderBy: String = "lastpost",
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
            val html = if (!nextPageUrl.isNullOrBlank() && page > 1) {
                getHtml(nextPageUrl)
            } else {
                val formHash = _cachedFormHash.value ?: run {
                    val searchHtml = getHtml("search.php")
                    parser.extractFormHash(Jsoup.parse(searchHtml)).orEmpty()
                }
                postForm(
                    "search.php?searchsubmit=yes",
                    mapOf(
                        "formhash" to formHash,
                        "srchtxt" to keyword,
                        "srchtype" to "title",
                        "searchsubmit" to "true"
                    )
                )
            }
            val parsed = parser.parseSearchResults(html, keyword, page)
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
        _session.value = null
        ActionResult.Success(Unit, "已退出登录")
    }.getOrElse {
        httpClient.cookieJar.clearAll()
        _session.value = null
        ActionResult.Success(Unit, "已清除本地登录状态")
    }

    suspend fun refreshProfile(): ActionResult<AuthSession?> = runCatching {
        val current = _session.value
        val uid = current?.uid?.takeIf { it.isNotBlank() }
        var merged = current

        // 1. Personal space (`space.php?uid=...`): reliable username, avatar, online status & recent space posts
        val primaryPath = if (uid != null) "space.php?uid=$uid" else "memcp.php"
        val primaryHtml = getHtml(primaryPath)
        parser.parseUserProfile(primaryHtml, merged)?.let { merged = it }

        // 2. Desktop full profile (`space.php?action=viewpro&uid=...`): user group, credits, medals, regdate, last visit, signature
        val resolvedUid = merged?.uid?.takeIf { it.isNotBlank() }
        if (resolvedUid != null) {
            runCatching {
                val viewproHtml = getHtml("space.php?action=viewpro&uid=$resolvedUid")
                parser.parseUserProfile(viewproHtml, merged)?.let { merged = it }
            }
        }

        // 3. Fallback control panel (`memcp.php`) if credits or desktop details are still sparse
        if (merged != null && (merged.creditsSummary.isEmpty() || merged.profileDetails.size <= 1)) {
            runCatching {
                val memcpHtml = getHtml("memcp.php")
                parser.parseUserProfile(memcpHtml, merged)?.let { merged = it }
            }
        }

        if (merged != null) {
            _session.value = merged
            if (merged.username.isNotBlank() && !merged.avatarUrl.isNullOrBlank()) {
                saveAvatarToCache(merged.username, merged.avatarUrl)
            }
        }
        ActionResult.Success(_session.value)
    }.getOrElse { ActionResult.Error(it.message ?: "获取个人资料失败", it) }

    suspend fun loadMyThreads(): ActionResult<List<UserThreadRecord>> = runCatching {
        val html = getHtml("my.php?item=threads")
        ActionResult.Success(parser.parseUserThreadRecords(html))
    }.getOrElse { ActionResult.Error(it.message ?: "加载我的主题失败", it) }

    suspend fun loadMyReplies(): ActionResult<List<UserThreadRecord>> = runCatching {
        val html = getHtml("my.php?item=posts")
        ActionResult.Success(parser.parseUserThreadRecords(html))
    }.getOrElse { ActionResult.Error(it.message ?: "加载我的回复失败", it) }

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
        val formHash = _cachedFormHash.value ?: run {
            val t = getHtml("viewthread.php?tid=$tid")
            parser.extractFormHash(Jsoup.parse(t)).orEmpty()
        }
        if (formHash.isBlank()) return ActionResult.Error("未获取到有效会话凭证，请先登录")

        val finalMessage = buildString {
            if (!quotePid.isNullOrBlank() && !quoteAuthor.isNullOrBlank()) {
                val excerpt = quoteExcerpt.orEmpty().take(180)
                val timePart = quoteTime?.takeIf { it.isNotBlank() }?.let { " 於 $it" }.orEmpty()
                append("[quote]原帖由 [i]$quoteAuthor[/i]$timePart 发表\n$excerpt[/quote]\n")
            } else if (replyTargetFloor != null && !replyTargetAuthor.isNullOrBlank()) {
                append("[b]回复 #${replyTargetFloor} $replyTargetAuthor：[/b]\n")
            }
            append(message.trim())
            attachmentIds.forEach { aid ->
                append("\n[attach]$aid[/attach]")
            }
        }

        val fields = mutableMapOf(
            "formhash" to formHash,
            "subject" to "",
            "message" to finalMessage,
            "usesig" to "1",
            "replysubmit" to "true"
        )
        attachmentIds.forEach { aid ->
            fields["attachnew[$aid][description]"] = ""
        }

        val action = "post.php?action=reply&fid=$fid&tid=$tid&replysubmit=yes"
        val respHtml = postForm(action, fields)
        val msg = Jsoup.parse(respHtml).selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
        if (msg != null && (msg.contains("无权") || msg.contains("錯誤") || msg.contains("错误") || msg.contains("不能") || msg.contains("请先登录") || msg.contains("請先登錄"))) {
            ActionResult.Error(msg)
        } else {
            invalidateThreadCache(tid)
            if (fid == "43") {
                preferences.setNewbieCheckedIn(true)
            }
            ActionResult.Success("回复已发表")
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

        val respHtml = postForm(meta.actionUrl, fields)
        val doc = Jsoup.parse(respHtml)
        val newTid = parser.extractTid(doc.selectFirst("a[href*=viewthread]")?.attr("href"))
        val err = doc.selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
        if (newTid == null && err != null && (err.contains("无权") || err.contains("错误") || err.contains("錯誤") || err.contains("不能为空") || err.contains("不能為空") || err.contains("登录"))) {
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

    suspend fun loadPmInbox(): ActionResult<List<PmItem>> = runCatching {
        val html = runCatching { getHtml("pm.php?filter=privatepm") }
            .recoverCatching { getHtml("pm.php") }
            .recoverCatching { getHtml("box.php") }
            .getOrThrow()
        val parsed = parser.parsePmList(html)
        val enriched = enrichPmAvatars(parsed)
        ActionResult.Success(enriched)
    }.getOrElse { ActionResult.Error(it.message ?: "加载短消息失败", it) }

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

    suspend fun sendPm(recipient: String, subject: String, message: String): ActionResult<String> = runCatching {
        val fh = _cachedFormHash.value ?: run {
            val h = getHtml("pm.php?action=new")
            parser.extractFormHash(Jsoup.parse(h)).orEmpty()
        }
        if (fh.isBlank()) return ActionResult.Error("请先登录后再发送私信")
        val html = postForm(
            "pm.php?action=send&pmsubmit=yes",
            mapOf(
                "formhash" to fh,
                "msgto" to recipient.trim(),
                "subject" to subject.trim().ifBlank { "站内私信" },
                "message" to message.trim(),
                "pmsubmit" to "true"
            )
        )
        val msg = Jsoup.parse(html).selectFirst("div.box.message p, div.alert_error")?.text()?.trim()
        if (msg != null && (msg.contains("失败") || msg.contains("不存在") || msg.contains("错误") || msg.contains("无权"))) {
            ActionResult.Error(msg)
        } else {
            ActionResult.Success("私信已发送给 $recipient")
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
}
