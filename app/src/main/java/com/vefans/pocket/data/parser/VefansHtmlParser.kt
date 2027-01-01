package com.vefans.pocket.data.parser

import com.vefans.pocket.data.model.AtMentionItem
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.BoardCategory
import com.vefans.pocket.data.model.BoardItem
import com.vefans.pocket.data.model.BoardRuleBlock
import com.vefans.pocket.data.model.ChatMessage
import com.vefans.pocket.data.model.ChatRoomState
import com.vefans.pocket.data.model.EditPostFormState
import com.vefans.pocket.data.model.ForumPageData
import com.vefans.pocket.data.model.ForumSmileyItem
import com.vefans.pocket.data.model.InlineLink
import com.vefans.pocket.data.model.LoginFormState
import com.vefans.pocket.data.model.NewThreadFormMeta
import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.model.PortalData
import com.vefans.pocket.data.model.PortalHighlightItem
import com.vefans.pocket.data.model.PortalPushItem
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.PostItem
import com.vefans.pocket.data.model.PostRatingItem
import com.vefans.pocket.data.model.ProfileEditData
import com.vefans.pocket.data.model.ProfileSelectOption
import com.vefans.pocket.data.model.RateCreditField
import com.vefans.pocket.data.model.RateFormState
import com.vefans.pocket.data.model.RichSpan
import com.vefans.pocket.data.model.SearchPageData
import com.vefans.pocket.data.model.SearchResultItem
import com.vefans.pocket.data.model.SmiliesAjaxPage
import com.vefans.pocket.data.model.TextAlignMode
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.model.ThreadSummary
import com.vefans.pocket.data.model.ThreadTypeFilter
import com.vefans.pocket.data.model.UserMedal
import com.vefans.pocket.data.model.UserThreadRecord
import com.vefans.pocket.data.model.VerifiedModBadge
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

class VefansHtmlParser(
    private val resolveUrl: (String) -> String
) {
    private val tidRegex = Regex("""tid=(\d+)""")
    private val fidRegex = Regex("""fid=(\d+)""")
    private val gidRegex = Regex("""gid=(\d+)""")
    private val uidRegex = Regex("""uid=(\d+)""")
    private val aidRegex = Regex("""aid=([a-zA-Z0-9_%+=/]+)""")
    private val typeIdRegex = Regex("""typeid=(\d+)""")
    private val pageRegex = Regex("""page=(\d+)""")
    private val formHashRegex = Regex("""formhash=([a-zA-Z0-9]+)""")
    private val imageExtRegex = Regex("""\.(jpe?g|png|gif|webp|bmp)(\?.*)?$""", RegexOption.IGNORE_CASE)
    private val stripHeavyBlocksRegex = Regex("""<(script|style)\b[^>]*>.*?</\1>|<!--.*?-->""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /**
     * Strips bulky inline CSS/JS/comments (40-60% of Discuz! HTML) before Jsoup parsing
     * so parsing 250KB+ threads finishes in ~15-30ms instead of 300ms+.
     */
    private fun parseCleanDoc(html: String): Document {
        val slim = if (html.length > 40_000) stripHeavyBlocksRegex.replace(html, "") else html
        val doc = Jsoup.parse(slim)
        decodeCfEmails(doc)
        return doc
    }

    private fun decodeCfEmails(doc: Document) {
        doc.select("span.__cf_email__[data-cfemail], a.__cf_email__[data-cfemail]").forEach { el ->
            val hex = el.attr("data-cfemail").trim()
            if (hex.length >= 4 && hex.length % 2 == 0) {
                runCatching {
                    val key = hex.substring(0, 2).toInt(16)
                    val bytes = ByteArray((hex.length - 2) / 2) { i ->
                        (hex.substring(2 + i * 2, 4 + i * 2).toInt(16) xor key).toByte()
                    }
                    val decoded = String(bytes, Charsets.UTF_8)
                    if (decoded.isNotBlank()) el.text(decoded)
                }
            }
        }
    }

    /**
     * Converts common Traditional Chinese forum UI terms from Discuz! 6 templates to Simplified Chinese.
     */
    fun toSimplifiedUiText(input: String): String {
        if (input.isBlank()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(TRAD_TO_SIMP_MAP[ch] ?: ch)
        }
        return sb.toString()
    }

    companion object {
        private val TRAD_TO_SIMP_MAP: Map<Char, Char> = mapOf(
            '當' to '当', '線' to '线', '離' to '离', '狀' to '状', '態' to '态',
            '會' to '会', '員' to '员', '編' to '编', '號' to '号', '總' to '总',
            '數' to '数', '註' to '注', '冊' to '册', '載' to '载', '匯' to '汇',
            '積' to '积', '華' to '华', '級' to '级', '駕' to '驾', '駛' to '驶',
            '個' to '个', '資' to '资', '訊' to '讯', '問' to '问', '訪' to '访',
            '發' to '发', '後' to '后', '時' to '时', '間' to '间', '錄' to '录',
            '權' to '权', '論' to '论', '壇' to '坛', '塊' to '块', '圖' to '图',
            '歐' to '欧', '車' to '车', '塗' to '涂', '裝' to '装', '題' to '题',
            '複' to '复', '復' to '复', '輯' to '辑', '於' to '于', '幣' to '币',
            '錢' to '钱', '貢' to '贡', '獻' to '献', '閱' to '阅', '讀' to '读',
            '組' to '组', '別' to '别', '銜' to '衔', '簽' to '签', '勳' to '勋',
            '頁' to '页', '來' to '来', '暱' to '昵', '稱' to '称', '義' to '义',
            '屬' to '属', '園' to '园', '區' to '区', '國' to '国', '產' to '产',
            '費' to '费', '轉' to '转', '創' to '创', '開' to '开', '關' to '关',
            '對' to '对', '無' to '无', '請' to '请', '試' to '试', '錯' to '错',
            '誤' to '误', '報' to '报', '導' to '导', '說' to '说', '話' to '话',
            '貼' to '帖', '頂' to '顶', '類' to '类', '網' to '网', '盤' to '盘',
            '點' to '点', '擊' to '击', '進' to '进', '還' to '还', '沒' to '没',
            '這' to '这', '為' to '为', '與' to '与', '從' to '从', '裡' to '里',
            '個' to '个', '們' to '们', '將' to '将', '應' to '应', '該' to '该',
            '體' to '体', '驗' to '验', '機' to '机', '動' to '动', '車' to '车'
        )
    }

    fun extractTid(url: String?): String? = url?.let { tidRegex.find(it)?.groupValues?.getOrNull(1) }
    fun extractFid(url: String?): String? = url?.let { fidRegex.find(it)?.groupValues?.getOrNull(1) }
    fun extractUid(url: String?): String? = url?.let { uidRegex.find(it)?.groupValues?.getOrNull(1) }

    fun extractFormHash(doc: Document): String? {
        doc.selectFirst("input[name=formhash]")?.attr("value")?.takeIf { it.isNotBlank() }?.let { return it }
        doc.select("a[href*=formhash=]").firstOrNull()?.attr("href")?.let { href ->
            formHashRegex.find(href)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    private fun isValidUsername(raw: String?): Boolean {
        val t = raw?.trim().orEmpty()
        if (t.isBlank() || t.length > 48) return false
        val lower = t.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) return false
        if (lower.contains("space.php") || lower.contains("space.html")) return false
        val forbidden = setOf(
            "空间首页", "空間首頁", "文集", "登录", "登錄", "退出", "游客", "遊客", "注册", "註冊",
            "個人空間", "个人空间", "个人资料", "個人資料", "个人信息", "個人信息",
            "控制面板", "个人中心", "個人中心", "基本资料", "基本資料", "编辑资料", "編輯資料",
            "我的积分", "我的積分", "短消息", "好友列表", "我的话题", "我的話題"
        )
        if (t in forbidden) return false
        return true
    }

    private fun extractSpaceAvatarUrl(doc: Document): String? {
        fun isUsableAvatarSrc(src: String): Boolean {
            val l = src.trim().lowercase()
            if (l.isBlank()) return false
            if (l.contains("mspace/") || l.contains("sendmail.gif") || l.contains("buddy.gif")) return false
            if (l.contains("images/common/") || l.contains("images/smilies/") || l.contains("attachicons/")) return false
            return true
        }
        val selectors = listOf(
            "#module_userinfo .info img",
            "#module_userinfo a[href*=viewpro] img",
            "div.avatar img",
            "td.postauthor img[src*=customavatars]",
            "img[src*=customavatars]",
            "img.pic",
            "img[src*=avatar]"
        )
        for (sel in selectors) {
            val match = doc.select(sel).firstOrNull { img ->
                val src = img.attr("data-src").ifBlank { img.attr("src") }
                isUsableAvatarSrc(src)
            }
            if (match != null) {
                val raw = match.attr("data-src").ifBlank { match.attr("src") }.trim()
                if (raw.isNotBlank()) return resolveUrl(raw)
            }
        }
        return null
    }

    fun parseCurrentSession(doc: Document): AuthSession? {
        // Logged-in Discuz! pages show logout link instead of guest login form
        val hasLogout = doc.select("a[href*=action=logout]").isNotEmpty()
        if (!hasLogout) return null

        // Query in strict priority order so DOM-earlier spaceurl links never shadow the real user link
        val priorityLinkSelectors = listOf(
            "#menu cite a[href*=space]",
            "#umenu cite a[href*=space]",
            ".umenu cite a[href*=space]",
            "#header cite a[href*=space]",
            "#userinfo cite a[href*=space]",
            "#userinfo a[href*=space]",
            "#menu_top a[href*=space]"
        )
        var userLink: Element? = null
        for (sel in priorityLinkSelectors) {
            val candidate = doc.select(sel).firstOrNull { a ->
                !a.hasClass("spaceurl") && a.closest(".headerurl") == null && isValidUsername(a.text())
            }
            if (candidate != null) {
                userLink = candidate
                break
            }
        }
        if (userLink == null) {
            userLink = doc.select("a[href*=space.php?uid=], a[href*=space.html?uid=]").firstOrNull { a ->
                !a.hasClass("spaceurl") && a.closest(".headerurl") == null && isValidUsername(a.text())
            }
        }

        val username = userLink?.text()?.trim()?.takeIf(::isValidUsername)
            ?: doc.selectFirst("#menu cite, #umenu cite, #userinfo cite")?.text()?.trim()?.takeIf(::isValidUsername)
            ?: doc.selectFirst("#module_userinfo .username, #module_userinfo div.username")?.text()?.trim()?.takeIf(::isValidUsername)
            ?: return null

        val uid = extractUid(userLink?.attr("href"))
            ?: doc.selectFirst("#menu a[href*=uid=], #umenu a[href*=uid=], #userinfo a[href*=uid=], #menu_top a[href*=uid=]")
                ?.attr("href")?.let(::extractUid)

        val unreadPm = doc.select("a[href*=pm.php], a[href*=pm.html], a[href*=box.php]")
            .firstOrNull { it.text().contains("新") || it.hasClass("new") }
            ?.text()
            ?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() }
            ?: 0

        return AuthSession(
            username = username,
            uid = uid,
            unreadPmCount = unreadPm
        )
    }

    // Discuz places shortcut buttons in the same paragraph as the board description.
    private fun boardDescription(paragraph: Element): String {
        if (paragraph.selectFirst(".daily a[href], a.daily[href]") == null) return paragraph.text().trim()
        val copy = paragraph.clone()
        copy.select(".daily a[href], a.daily[href]").remove()
        return copy.text().trim()
    }

    fun parsePortal(html: String): PortalData {
        val doc = parseCleanDoc(html)
        val session = parseCurrentSession(doc)
        val formHash = extractFormHash(doc)

        // 0. Parse 版主即时推送 4 featured cards (`#plugin-view-1 .card-content`)
        val moderatorPushes = doc.select("#plugin-view-1 .card-content, .card-item .card-content").mapNotNull { card ->
            val link = card.selectFirst("a[href]") ?: return@mapNotNull null
            val rawHref = link.attr("href").trim()
            if (rawHref.isBlank()) return@mapNotNull null
            val resolvedUrl = resolveUrl(rawHref)
            val tid = extractTid(rawHref)
            val title = card.selectFirst("p")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: link.text().trim()
            if (title.isBlank()) return@mapNotNull null
            val rawImg = card.selectFirst("img")?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }.trim()
            }.orEmpty()
            val imageUrl = if (rawImg.isNotBlank()) resolveUrl(rawImg) else ""
            PortalPushItem(
                tid = tid,
                url = resolvedUrl,
                title = title,
                imageUrl = imageUrl
            )
        }.distinctBy { it.tid ?: it.url }

        // 1. Parse #toplist 3 thread columns (最新文章, 最新评论, 热门)
        val topRow = doc.selectFirst("#toplist tr#category_HS, #toplist tr[summary=categoryHS]")
        val topCells = topRow?.select("> td") ?: emptyList()

        fun parseTopColumn(cell: Element?): List<PortalHighlightItem> {
            if (cell == null) return emptyList()
            return cell.select("a[href*=viewthread], a[href*=redirect.php][href*=tid=], a[href*=redirect.html][href*=tid=]").mapNotNull { link ->
                val tid = extractTid(link.attr("href")) ?: return@mapNotNull null
                val tooltip = link.attr("title")
                val fullTitle = Regex("""主题标题:\s*(.+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim()
                    ?: link.text().trim()
                if (fullTitle.isBlank()) return@mapNotNull null

                val forumName = Regex("""所在论坛:\s*(.+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val author = Regex("""主题作者:\s*(.+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim()
                    ?: link.parent()?.selectFirst("span.fifthhome a")?.text()?.trim()?.removeSurrounding("[", "]").orEmpty()
                val publishTime = Regex("""发表时间:\s*(.+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val views = Regex("""浏览次数:\s*(\d+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val replies = Regex("""回复次数:\s*(\d+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val lastPostTime = Regex("""最后回复:\s*(.+)""").find(tooltip)?.groupValues?.getOrNull(1)?.trim().orEmpty()

                PortalHighlightItem(
                    tid = tid,
                    title = fullTitle,
                    author = author,
                    forumName = forumName,
                    publishTime = publishTime,
                    views = views,
                    replies = replies,
                    lastPostTime = lastPostTime
                )
            }.distinctBy { it.tid }
        }

        // Columns: [0] shopx iframe, [1] 最新文章, [2] 最新评论, [3] 热门
        val latestThreads = parseTopColumn(topCells.getOrNull(1))
        val latestReplies = parseTopColumn(topCells.getOrNull(2))
        val hotThreads = parseTopColumn(topCells.getOrNull(3))

        // 2. Parse forum categories & boards
        val categories = mutableListOf<BoardCategory>()
        val categoryBoxes = doc.select("div.mainbox.forumlist[id^=category_]")
        for (box in categoryBoxes) {
            if (box.id() == "toplist") continue
            val headerLink = box.selectFirst("h3 a[href*=gid=], h3 a")
            val gid = gidRegex.find(headerLink?.attr("href").orEmpty())?.groupValues?.getOrNull(1)
                ?: box.id().removePrefix("category_")
            val catName = headerLink?.text()?.trim()?.removePrefix("»")?.trim()
                ?: box.selectFirst("h3")?.text()?.trim()?.removePrefix("»")?.trim()
                ?: continue

            val moderators = box.select("span.headactions a[href*=space]").map { it.text().trim() }.filter { it.isNotBlank() }

            val boards = mutableListOf<BoardItem>()
            // Vefans uses <th width="50%"> cells per board (sometimes malformed attribute `width="50%"}` which Jsoup repairs cleanly!)
            val boardCells = box.select("table th").filter { th ->
                th.selectFirst("a[href*=forumdisplay]") != null
            }
            for (cell in boardCells) {
                val titleLink = cell.selectFirst("h2 a[href*=forumdisplay]")
                    ?: cell.select("a[href*=forumdisplay]").firstOrNull { it.text().isNotBlank() }
                    ?: continue
                val fid = extractFid(titleLink.attr("href")) ?: continue
                val boardName = titleLink.text().trim()
                if (boardName.isBlank()) continue

                val todayRaw = cell.selectFirst("h2 em")?.text()?.trim().orEmpty()
                val todayCount = Regex("""\d+""").find(todayRaw)?.value.orEmpty()

                val iconImg = cell.selectFirst("img.iconabre, img[data-src], img[src*=pic/]")
                val rawIcon = iconImg?.attr("data-src")?.takeIf { it.isNotBlank() }
                    ?: iconImg?.attr("src")?.takeIf { it.isNotBlank() }
                val iconUrl = rawIcon?.let { resolveUrl(it) }

                val paragraphs = cell.select("p")
                var desc = ""
                var lastTitle = ""
                var lastTid: String? = null
                var lastAuthor = ""
                for (p in paragraphs) {
                    val pText = p.text().trim()
                    if (pText.startsWith("最後發表") || pText.startsWith("最后发表")) {
                        val lastLink = p.select("a[href*=redirect], a[href*=viewthread]")
                            .firstOrNull { it.text().isNotBlank() }
                        lastTitle = lastLink?.text()?.trim().orEmpty()
                        lastTid = extractTid(lastLink?.attr("href"))
                        lastAuthor = p.selectFirst("a[href*=space]")?.text()?.trim().orEmpty()
                    } else if (desc.isBlank() && pText.isNotBlank() && !pText.startsWith("版主")) {
                        desc = boardDescription(p)
                    }
                }

                boards.add(
                    BoardItem(
                        fid = fid,
                        name = boardName,
                        description = desc,
                        todayPosts = todayCount,
                        iconUrl = iconUrl,
                        lastPostTitle = lastTitle,
                        lastPostTid = lastTid,
                        lastPostAuthor = lastAuthor
                    )
                )
            }

            if (boards.isNotEmpty()) {
                categories.add(
                    BoardCategory(
                        gid = gid,
                        name = catName,
                        moderators = moderators,
                        boards = boards.distinctBy { it.fid }
                    )
                )
            }
        }

        return PortalData(
            moderatorPushes = moderatorPushes,
            latestThreads = latestThreads,
            latestReplies = latestReplies,
            hotThreads = hotThreads,
            categories = categories,
            currentUser = session,
            formHash = formHash
        )
    }

    fun parseForum(html: String, fid: String, currentPage: Int): ForumPageData {
        val doc = parseCleanDoc(html)
        val formHash = extractFormHash(doc)

        // Check Discuz! error/permission message box
        val msgBox = doc.selectFirst("div.box.message p, div.alert_info, div.alert_error")
        val hasThreadsOrSub = doc.select("tbody[id^=normalthread_], tbody[id^=stickthread_], table[id^=subforum_]").isNotEmpty()
        if (!hasThreadsOrSub && msgBox != null) {
            val msg = msgBox.text().trim()
            if (msg.isNotBlank()) {
                return ForumPageData(
                    fid = fid,
                    forumName = doc.title().substringBefore(" - ").trim().ifBlank { "板块 #$fid" },
                    accessDeniedMessage = msg,
                    formHash = formHash
                )
            }
        }

        val nav = doc.selectFirst("#foruminfo #nav")
        val forumName = (nav?.selectFirst("p") ?: nav)?.ownText()?.replace("»", "")?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.title().substringBefore(" - ").trim().ifBlank { "板块 #$fid" }

        // 1. Sub-forums
        val subForums = mutableListOf<BoardItem>()
        for (row in doc.select("table[id^=subforum_] tbody tr")) {
            val link = row.selectFirst("h2 a[href*=forumdisplay]") ?: continue
            val subFid = extractFid(link.attr("href")) ?: continue
            val iconImg = row.selectFirst("img[data-src], img[src*=pic/]")
            val rawIcon = iconImg?.attr("data-src")?.takeIf { it.isNotBlank() } ?: iconImg?.attr("src")
            val today = Regex("""\d+""").find(row.selectFirst("h2 em")?.text().orEmpty())?.value.orEmpty()
            val desc = row.select("th p, td p")
                .map(::boardDescription)
                .firstOrNull { it.isNotBlank() && !it.startsWith("版主") && !it.startsWith("子版") }
                .orEmpty()
            val lastLink = row.select("td.lastpost a[href*=redirect], td.lastpost a[href*=viewthread]")
                .firstOrNull { it.text().isNotBlank() }
            val lastAuthor = row.selectFirst("td.lastpost a[href*=space]")?.text()?.trim().orEmpty()
            subForums.add(
                BoardItem(
                    fid = subFid,
                    name = toSimplifiedUiText(link.text().trim()),
                    description = toSimplifiedUiText(desc),
                    todayPosts = today,
                    iconUrl = rawIcon?.let(resolveUrl),
                    lastPostTitle = lastLink?.text()?.trim().orEmpty(),
                    lastPostTid = extractTid(lastLink?.attr("href")),
                    lastPostAuthor = lastAuthor
                )
            )
        }

        // 2. Type filters (exclude pagination links like `filter=type&typeid=...&page=2` whose text is "2")
        val typeFilters = doc.select("a[href*=filter=type][href*=typeid=]")
            .mapNotNull { a ->
                val href = a.attr("href")
                if (href.contains("page=", ignoreCase = true) || a.closest("div.pages, .pages") != null) {
                    return@mapNotNull null
                }
                val typeId = typeIdRegex.find(href)?.groupValues?.getOrNull(1) ?: return@mapNotNull null
                val name = a.text().trim().removeSurrounding("[", "]")
                if (name.isBlank() || name.all(Char::isDigit) || name in setOf("上一页", "下一页", "上一頁", "下一頁", "‹‹", "››")) {
                    null
                } else {
                    ThreadTypeFilter(typeId = typeId, name = name)
                }
            }
            .distinctBy { it.typeId }

        // 3. Threads
        val threads = mutableListOf<ThreadSummary>()
        val threadBodies = doc.select("tbody[id^=stickthread_], tbody[id^=normalthread_]")
        // Desktop and mobile rows may share a tid. Only the desktop row carries the poll icon.
        val pollIds = threadBodies.filter { it.selectFirst("img[src*=pollsmall], td.icon img[alt=投票]") != null }
            .map { it.id().substringAfter("_") }.toSet()
        for (tbody in threadBodies) {
            val idAttr = tbody.id()
            val isSticky = idAttr.startsWith("stickthread_")
            val tid = idAttr.substringAfter("_").takeIf { (it.toLongOrNull() ?: 0L) > 0 }
                ?: extractTid(tbody.selectFirst("a[href*=viewthread]")?.attr("href"))
                    ?.takeIf { (it.toLongOrNull() ?: 0L) > 0 }
                ?: continue

            val titleSpan = tbody.selectFirst("span[id=thread_$tid]") ?: tbody.selectFirst("th")
            val titleLink = titleSpan?.select("a[href*=viewthread]")
                ?.firstOrNull { !it.attr("href").contains("page=") || it.text().length > 3 }
                ?: tbody.selectFirst("a[href*=viewthread]")
                ?: continue
            val title = titleLink.text().trim()
            if (title.isBlank()) continue
            val (titleColorHex, titleBold, titleItalic, titleUnderline) = extractTitleHighlight(titleLink)

            val typeName = titleSpan?.selectFirst("em a[href*=typeid=], div.titlem a")?.text()?.trim()
                ?.removeSurrounding("[", "]")

            // Author + publish date (Vefans puts publish date in `<td class="author"> cite p`, fallback `td.author em`)
            val authorCiteLink = tbody.selectFirst("th cite a[href*=space], td.author cite a[href*=space]")
            val rawAuthorText = authorCiteLink?.text()?.trim().orEmpty()
            val authorParts = rawAuthorText.split("・", "·")
            val author = authorParts.firstOrNull()?.trim().orEmpty().ifBlank {
                tbody.selectFirst("td.author a[href*=space]")?.text()?.trim().orEmpty()
            }
            val postDate = authorParts.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
                ?: tbody.selectFirst("td.author cite p, td.author p, td.author em")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: Regex("""\d{4}-\d{1,2}-\d{1,2}""").find(tbody.selectFirst("td.author")?.text().orEmpty())?.value.orEmpty()
            val authorUid = extractUid(authorCiteLink?.attr("href"))

            // Replies / views
            val repliesSpan = tbody.selectFirst("span.threadreplies")?.text()?.trim()
            val (replies, views) = if (!repliesSpan.isNullOrBlank() && repliesSpan.contains("/")) {
                val p = repliesSpan.split("/")
                p[0].trim() to p.getOrElse(1) { "0" }.trim()
            } else {
                val numsTd = tbody.selectFirst("td.nums")
                val r = numsTd?.selectFirst("strong")?.text()?.trim() ?: "0"
                val v = numsTd?.selectFirst("em")?.text()?.trim() ?: "0"
                r to v
            }

            val lastPostTd = tbody.selectFirst("td.lastpost")
            val lastPostTime = lastPostTd?.selectFirst("em a, em")?.text()?.trim().orEmpty()
            val lastPoster = lastPostTd?.selectFirst("cite a, cite")?.text()?.trim()?.removePrefix("by")?.trim().orEmpty()

            val thHtml = tbody.selectFirst("th")?.html().orEmpty()
            val stickyLabel = if (isSticky) {
                when {
                    thHtml.contains("pin_3", ignoreCase = true) || thHtml.contains("全局置顶") || thHtml.contains("全局置頂") -> "全局置顶"
                    thHtml.contains("pin_2", ignoreCase = true) || thHtml.contains("分类置顶") || thHtml.contains("分類置頂") -> "分类置顶"
                    else -> "本版置顶"
                }
            } else null
            val isDigest = thHtml.contains("digest", ignoreCase = true) || thHtml.contains("精华") || thHtml.contains("精華")
            val hasAttach = thHtml.contains("attach", ignoreCase = true) || thHtml.contains("附件")
            val hasImage = thHtml.contains("image_s", ignoreCase = true) || thHtml.contains("图片附件")
            val priceMatch = Regex("""售价\s*(\d+)|售價\s*(\d+)|\[(\d+)\s*模""").find(tbody.text())
            val price = priceMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }

            threads.add(
                ThreadSummary(
                    isPoll = tid in pollIds,
                    tid = tid,
                    title = title,
                    typeName = typeName,
                    author = author.ifBlank { "匿名" },
                    authorUid = authorUid,
                    postDate = postDate,
                    replies = replies,
                    views = views,
                    lastPoster = lastPoster,
                    lastPostTime = lastPostTime,
                    isSticky = isSticky,
                    stickyLabel = stickyLabel,
                    isDigest = isDigest,
                    hasAttachment = hasAttach,
                    hasImage = hasImage,
                    price = price,
                    titleColorHex = titleColorHex,
                    titleBold = titleBold,
                    titleItalic = titleItalic,
                    titleUnderline = titleUnderline
                )
            )
        }

        val totalPages = parseTotalPages(doc, currentPage)
        val activeOrderBy = doc.selectFirst("select[name=orderby] option[selected]")?.attr("value")?.trim().orEmpty()

        return ForumPageData(
            fid = fid,
            forumName = forumName,
            subForums = subForums,
            typeFilters = typeFilters,
            threads = threads.distinctBy { it.tid },
            rules = if (currentPage == 1) parseBoardRules(doc.selectFirst("td#rules, div#rules")) else emptyList(),
            currentPage = currentPage,
            totalPages = totalPages,
            formHash = formHash,
            activeOrderBy = activeOrderBy
        )
    }

    private fun extractInlineStyle(el: Element, parent: InlineStyleState): InlineStyleState {
        var s = parent
        val tag = el.tagName().lowercase()
        when (tag) {
            "b", "strong" -> s = s.copy(bold = true)
            "i", "em" -> s = s.copy(italic = true)
            "u", "ins" -> s = s.copy(underline = true)
            "s", "strike", "del" -> s = s.copy(strikethrough = true)
            "h1" -> s = s.copy(bold = true, fontScale = 1.38f)
            "h2" -> s = s.copy(bold = true, fontScale = 1.26f)
            "h3" -> s = s.copy(bold = true, fontScale = 1.15f)
            "h4" -> s = s.copy(bold = true, fontScale = 1.08f)
            "font" -> {
                el.attr("color").trim().takeIf { it.isNotBlank() }?.let { c ->
                    parseCssColorToHex(c)?.let { s = s.copy(colorHex = it) }
                }
                el.attr("size").trim().toIntOrNull()?.let { sz ->
                    val scale = when {
                        sz <= 1 -> 0.85f
                        sz == 2 -> 0.94f
                        sz == 3 -> 1.02f
                        sz == 4 -> 1.16f
                        sz == 5 -> 1.30f
                        else -> 1.42f
                    }
                    s = s.copy(fontScale = scale)
                }
            }
        }

        val styleAttr = el.attr("style")
        if (styleAttr.isNotBlank()) {
            if (Regex("""font-weight\s*:\s*(bold|[6-9]00)""", RegexOption.IGNORE_CASE).containsMatchIn(styleAttr)) {
                s = s.copy(bold = true)
            }
            if (Regex("""font-style\s*:\s*italic""", RegexOption.IGNORE_CASE).containsMatchIn(styleAttr)) {
                s = s.copy(italic = true)
            }
            if (Regex("""text-decoration[^;]*underline""", RegexOption.IGNORE_CASE).containsMatchIn(styleAttr)) {
                s = s.copy(underline = true)
            }
            if (Regex("""text-decoration[^;]*line-through""", RegexOption.IGNORE_CASE).containsMatchIn(styleAttr)) {
                s = s.copy(strikethrough = true)
            }
            Regex("""(?:^|;)\s*color\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE).find(styleAttr)
                ?.groupValues?.getOrNull(1)?.trim()?.let { rawColor ->
                    parseCssColorToHex(rawColor)?.let { s = s.copy(colorHex = it) }
                }
            Regex("""font-size\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE).find(styleAttr)
                ?.groupValues?.getOrNull(1)?.trim()?.lowercase()?.let { rawSize ->
                    val scale = when {
                        rawSize.contains("xx-large") -> 1.40f
                        rawSize.contains("x-large") -> 1.28f
                        rawSize.contains("large") -> 1.16f
                        rawSize.contains("small") -> 0.90f
                        else -> Regex("""(\d+(?:\.\d+)?)px""").find(rawSize)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.let { px ->
                            (px / 15f).coerceIn(0.85f, 1.45f)
                        }
                    }
                    if (scale != null) s = s.copy(fontScale = scale)
                }
        }
        return s
    }

    private fun extractAlignment(el: Element, fallback: TextAlignMode): TextAlignMode {
        if (el.tagName().equals("center", true)) return TextAlignMode.CENTER
        val alignAttr = el.attr("align").lowercase()
        if (alignAttr == "left") return TextAlignMode.START
        if (alignAttr == "center") return TextAlignMode.CENTER
        if (alignAttr == "right") return TextAlignMode.END
        val style = el.attr("style").lowercase()
        return when {
            style.contains("text-align:left") || style.contains("text-align: left") -> TextAlignMode.START
            style.contains("text-align:center") || style.contains("text-align: center") -> TextAlignMode.CENTER
            style.contains("text-align:right") || style.contains("text-align: right") -> TextAlignMode.END
            else -> fallback
        }
    }

    fun parseBoardRules(html: String): List<BoardRuleBlock> =
        parseBoardRules(parseCleanDoc(html).selectFirst("td#rules, div#rules"))

    private fun parseBoardRules(cell: Element?): List<BoardRuleBlock> {
        val root = cell?.clone() ?: return emptyList()
        root.select("script,style,noscript,iframe,svg,button,select,input,textarea,.headactions,#rules_img,#rules_link").remove()
        // Some boards use replies instead of lastpost. Ignore any board sort control.
        val sortLink = Regex("""(?i)(?:^|/)forumdisplay\.(?:php|html?)\?[^#]*\borderby=""")
        val sortImage = Regex("""(?i)(?:^|/)images/button[23]\.png(?:[?#].*)?$""")
        root.select("a[href]").filter { sortLink.containsMatchIn(it.attr("href")) }.forEach { it.remove() }
        root.select("img").filter { sortImage.containsMatchIn(it.attr("src")) ||
            sortImage.containsMatchIn(it.attr("file")) }.forEach { it.remove() }
        root.select("h3").filter { it.text().trim() in setOf("本版規則", "本版规则", "版规", "版規") }.forEach { it.remove() }
        val result = mutableListOf<BoardRuleBlock>()
        val line = mutableListOf<RichSpan>()
        val hiddenStyle = Regex("""(?i)(display\s*:\s*none|visibility\s*:\s*hidden)""")
        fun flush(align: TextAlignMode) {
            val spans = trimRichSpans(line)
            if (spans.any { it.text.isNotBlank() }) result.add(BoardRuleBlock.Paragraph(spans, align))
            line.clear()
        }
        fun link(raw: String) = raw.trim().takeIf { it.isNotEmpty() && !it.startsWith("#") }
            ?.let(resolveUrl)?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        fun visit(node: org.jsoup.nodes.Node, style: InlineStyleState, align: TextAlignMode) {
            if (node is TextNode) {
                val text = node.text().replace('\u00a0', ' ')
                if (text.isNotBlank() || line.isNotEmpty()) line.add(RichSpan(text, style.bold, style.italic,
                    style.underline, style.strikethrough, style.colorHex, style.fontScale, style.linkUrl))
                return
            }
            if (node !is Element || node.hasAttr("hidden") ||
                hiddenStyle.containsMatchIn(node.attr("style"))) return
            val tag = node.normalName()
            if (tag == "br" || tag == "hr") return flush(align)
            if (tag == "img") {
                val url = link(node.attr("file")) ?: link(node.attr("src")) ?: return
                flush(align)
                result.add(BoardRuleBlock.Image(url, link(node.attr("original"))))
                return
            }
            val block = node.isBlock || tag == "center"
            if (block) flush(align)
            val alignment = extractAlignment(node, align)
            var next = extractInlineStyle(node, style)
            if (tag == "a") link(node.attr("href"))?.let { next = next.copy(linkUrl = it, underline = true) }
            if (tag == "li") {
                val prefix = if (node.parent()?.normalName() == "ol") {
                    val start = node.parent()?.attr("start")?.toIntOrNull() ?: 1
                    "${start + node.elementSiblingIndex()}. "
                } else "• "
                line.add(RichSpan(prefix))
            }
            node.childNodes().forEach { visit(it, next, alignment) }
            if (block) flush(alignment)
        }
        root.childNodes().forEach { visit(it, InlineStyleState(), TextAlignMode.START) }
        flush(TextAlignMode.START)
        return result
    }

    data class RatingPage(val entries: List<PostRatingItem>, val lastPage: Int)

    fun ratingPage(html: String, page: Int): RatingPage {
        val doc = parseCleanDoc(html)
        val table = doc.selectFirst("table[summary*=評分], table[summary*=评分]")
            ?: doc.select("div.mainbox table").firstOrNull {
                val head = it.selectFirst("tr")?.text().orEmpty()
                ("用户名" in head || "用戶名" in head) && ("积分" in head || "積分" in head)
            }
            ?: error(doc.selectFirst("div.box.message p,.alert_error")?.text()?.take(100)
                ?: "无法读取评分记录，请稍后重试")
        val pattern = Regex("""^(.+?)\s*([+−-]?\s*\d+(?:\.\d+)?)\s*[\u3400-\u9fff]*$""")
        val entries = table.select("tr").mapNotNull { row ->
            val cells = row.children().filter { it.normalName() == "td" }
            if (cells.size < 4 || row.parent()?.normalName() == "thead") return@mapNotNull null
            val score = pattern.matchEntire(cells.first().text().replace('\u00a0', ' ').trim())
                ?: if (row.selectFirst("a[href*=uid]") != null) error("无法识别评分数值") else return@mapNotNull null
            val user = row.selectFirst("td.user") ?: cells[1]
            val anchor = user.selectFirst("a[href*=uid],a[href*=space]")
            val uid = extractUid(anchor?.attr("href"))
            val delta = score.groupValues[2].replace(" ", "").replace('−', '-')
            PostRatingItem(
                rater = (anchor?.text() ?: user.text()).ifBlank { "匿名" },
                raterUid = uid,
                avatarUrl = uid?.let { resolveUrl("customavatars/$it.jpg") },
                creditName = score.groupValues[1].trim(),
                scoreDelta = if (delta.first().isDigit()) "+$delta" else delta,
                time = (row.selectFirst("td.time") ?: cells[2]).text(),
                reason = cells.last().text()
            )
        }
        // The receipt may include the original post and its own navigation.
        val pageParam = Regex("""(?:^|[?&])page=(\d+)(?:[&#]|$)""")
        val last = doc.select("div.pages a[href]").mapNotNull { a ->
            val href = a.attr("href")
            if (href.contains("action=viewratings") || href.startsWith("?page=")) {
                pageParam.find(href)?.groupValues?.get(1)?.toIntOrNull()
            } else null
        }.maxOrNull() ?: page
        return RatingPage(entries, maxOf(page, last))
    }

    private fun imageZoomUrl(img: Element): String? =
        img.attr("zoomfile").trim().takeIf { it.isNotBlank() }
            ?: Regex("""zoom\(\s*this\s*,\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
                .find(img.attr("onclick"))?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }

    fun parseThread(html: String, tid: String, currentPage: Int): ThreadDetailData {
        val doc = parseCleanDoc(html)
        val formHash = extractFormHash(doc)

        val postTables = doc.select("table[id^=pid]")
        val poll = parseThreadPoll(doc, tid, resolveUrl) { message ->
            buildList { parseMessageElement(message, tid, this) }
        }
        if (postTables.isEmpty() && poll == null) {
            val msg = doc.selectFirst("div.box.message p, div.alert_info, div.alert_error")?.text()?.trim()
            return ThreadDetailData(
                tid = tid,
                title = doc.title().substringBefore(" - ").trim().ifBlank { "主题 #$tid" },
                accessDeniedMessage = msg ?: "未能读取该主题内容，可能需要登录或该帖已删除。",
                formHash = formHash
            )
        }

        val navLinks = doc.select("#foruminfo #nav a[href*=forumdisplay]")
        val lastBoardLink = navLinks.lastOrNull()
        val fid = extractFid(lastBoardLink?.attr("href")).orEmpty()
        val forumName = lastBoardLink?.text()?.trim().orEmpty()

        val title = (if (poll != null) doc.selectFirst(".pollthread h1") else null)?.text()
            ?: doc.selectFirst("div.postmessage h2, #nav h1, div.mainbox.viewthread h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.title().substringBefore(" - ").trim()

        var threadAuthorUid: String? = poll?.opener?.authorUid
        val posts = mutableListOf<PostItem>()

        for ((index, table) in postTables.withIndex()) {
            val pid = table.id().removePrefix("pid")
            val authorCell = table.selectFirst("td.postauthor")
            val contentCell = table.selectFirst("td.postcontent") ?: continue

            val authorLink = authorCell?.selectFirst("cite a[href*=space], cite a")
            val author = authorLink?.text()?.trim().orEmpty().ifBlank { "匿名" }
            val uid = extractUid(authorLink?.attr("href"))
            val firstFloor = currentPage == 1 && index == 0 && poll == null
            if (firstFloor) {
                threadAuthorUid = uid
            }

            val avatarRaw = authorCell?.selectFirst("div.avatar img, img.pic")?.attr("src")
            val avatarUrl = avatarRaw?.takeIf { it.isNotBlank() }?.let(resolveUrl)

            // 1. Parse desktop medals (正版用户/周年纪念勋章 in div.scrolling)
            val medals = authorCell?.select("div.scrolling img")?.mapNotNull { img ->
                val rawSrc = img.attr("data-src").ifBlank { img.attr("src") }.trim()
                if (rawSrc.isBlank()) null else {
                    val title = img.attr("title").ifBlank { img.attr("alt") }.trim().ifBlank { "社区勋章" }
                    UserMedal(iconUrl = resolveUrl(rawSrc), title = title)
                }
            }.orEmpty().distinctBy { it.iconUrl }

            // 2. Parse verified Mod shop badges (div.shop-verified-badge)
            val verifiedBadges = authorCell?.select("div.shop-verified-badge")?.mapNotNull { badge ->
                val link = badge.selectFirst("a")
                val badgeTitle = badge.selectFirst(".badge-title")?.text()?.trim()
                    ?: link?.attr("title")?.trim()
                    ?: return@mapNotNull null
                val style = badge.attr("style")
                val bgUrl = Regex("""url\(['"]?([^'")]+)['"]?\)""").find(style)?.groupValues?.getOrNull(1)
                    ?.let(resolveUrl)
                val href = link?.attr("href")?.takeIf { it.isNotBlank() }?.let(resolveUrl)
                VerifiedModBadge(title = badgeTitle, imageUrl = bgUrl, url = href)
            }.orEmpty()

            // 3. Parse desktop dl.profile stats (會員編號 / 帖子總數 / 下载积分 / 模载通汇 / 註冊日期)
            val profileDl = authorCell?.selectFirst("dl.profile")
            val authorStats = mutableListOf<Pair<String, String>>()
            if (profileDl != null) {
                val dts = profileDl.select("dt")
                val dds = profileDl.select("dd")
                for (i in 0 until minOf(dts.size, dds.size)) {
                    val k = dts[i].text().replace("\u00A0", "").trim()
                    val v = dds[i].text().replace("\u00A0", "").trim()
                    if (k.isNotBlank() && v.isNotBlank()) {
                        authorStats.add(toSimplifiedUiText(k) to toSimplifiedUiText(v))
                    }
                }
            }

            // 4. Parse user group badge (e.g., 模载管理委员会 inside dl.profile > span)
            val userGroup = toSimplifiedUiText(
                profileDl?.select("> span")?.firstOrNull { it.text().trim().length in 2..20 }
                    ?.text()?.trim()
                    ?: authorCell?.selectFirst("p em, p.customstatus")?.text()?.trim().orEmpty()
            )
            val credits = authorStats.joinToString(" · ") { "${it.first}:${it.second}" }

            val locationTag = authorCell?.select("span[style*=sticker.png]")?.firstOrNull()?.text()?.trim()

            // Post info header
            val postInfo = contentCell.selectFirst("div.postinfo")
            val floorStrong = postInfo?.selectFirst("strong")?.text()?.trim().orEmpty()
            val floorNum = Regex("""(\d+)""").find(floorStrong)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: ((currentPage - 1) * 15 + index + if (poll == null) 1 else 2)
            val floorLabel = floorStrong.ifBlank { "#$floorNum" }

            val postInfoText = postInfo?.text().orEmpty()
            val postTime = Regex("""\d{4}-\d{1,2}-\d{1,2}\s+\d{1,2}:\d{2}""").find(postInfoText)?.value.orEmpty()
            val quoteUrl = postInfo?.selectFirst("a[href*=repquote=]")?.attr("href")?.let(resolveUrl)
            val pmUrl = postInfo?.selectFirst("a[href*=box.php], a[href*=pm.php]")?.attr("href")?.let(resolveUrl)
            val editUrl = table.selectFirst("a[href*=post.php][href*=action=edit], a[href*=post.html][href*=action=edit]")?.attr("href")?.let(resolveUrl)

            val deviceTag = contentCell.selectFirst("p.systemshow")?.text()?.trim()

            // Extract last edit info (`[ 本帖最後由 xxx 於 2026-2-7 19:22 編輯 ]` or `i.pstatus`)
            val editPair = extractLastEditInfo(contentCell)
            val lastEditInfo = editPair?.first
            val lastEditTime = editPair?.second

            // Parse message blocks
            val messageDiv = contentCell.selectFirst("div[id=postmessage_$pid], div.t_msgfont")
            val blocks = mutableListOf<PostContentBlock>()
            // Parse attachments upfront so inline [attach] file attachments can be placed at their exact original position
            val allAttachments = parseAttachments(contentCell, tid)
            val attachmentsByAid = allAttachments.associateBy { it.aid }
            val inlineEmittedAids = mutableSetOf<String>()

            if (messageDiv != null) {
                parseMessageElement(messageDiv, tid, blocks, attachmentsByAid, inlineEmittedAids)
            }

            // Strip duplicated inline `[ 本帖最後由 ... 編輯 ]` trailer from parsed text blocks if already extracted
            if (lastEditInfo != null) {
                stripTrailingEditStampFromBlocks(blocks)
            }

            // Also detect notice / pay / locked boxes outside postmessage_div
            val lockedBoxes = contentCell.select("div.notice, div.locked, div.showhide, div.pay_info")
            for (locked in lockedBoxes) {
                if (messageDiv != null && locked.parents().contains(messageDiv)) continue
                parseSpecialBlock(locked, tid, blocks, attachmentsByAid, inlineEmittedAids)
            }

            // Parse post ratings / score awards (`<fieldset><div class="newrank">...`)
            val ratings = parsePostRatings(contentCell)

            // Auto-expand all free image attachments directly into post blocks so attached photos show inline
            val existingImgUrls = blocks.filterIsInstance<PostContentBlock.Image>().map { it.url }.toMutableSet()

            // 1. Any direct <img> inside postattachlist (not already in postmessage)
            contentCell.select("div.postattachlist img, dl.t_attachlist img").forEach { img ->
                val attrSrc = img.attr("src").trim()
                val attrFile = img.attr("file").ifBlank { img.attr("data-src") }.trim()
                val isPlaceholderSrc = attrSrc.isBlank() ||
                    attrSrc.contains("none.gif", true) ||
                    attrSrc.contains("attachimg.gif", true) ||
                    attrSrc.contains("images/common/", true) ||
                    attrSrc.contains("attachicons", true)
                val raw = when {
                    !isPlaceholderSrc && attrSrc.contains(".thumb.", true) -> attrSrc
                    attrFile.isNotBlank() -> attrFile
                    else -> attrSrc
                }
                if (raw.isNotBlank() &&
                    !raw.contains("attachicons", true) &&
                    !raw.contains("attachimg.gif", true) &&
                    !raw.contains("images/common/", true)
                ) {
                    val resolved = resolveUrl(raw)
                    val fullRaw = imageZoomUrl(img) ?: attrFile.takeIf { it.isNotBlank() && it != raw }
                    val resolvedOriginal = fullRaw?.let(resolveUrl)
                        ?: resolved.replace(Regex("""\.thumb\.(jpe?g|png|gif|webp)$""", RegexOption.IGNORE_CASE), "")
                            .takeIf { it != resolved }
                    if (existingImgUrls.add(resolved)) {
                        val cap = img.attr("title").ifBlank { img.attr("alt") }.takeIf { it.isNotBlank() }
                        blocks.add(PostContentBlock.Image(url = resolved, caption = cap, originalUrl = resolvedOriginal))
                    }
                }
            }

            // 2. Link-only image attachments (e.g., <a href="attachment.php?aid=...">shot.png</a>)
            val remainingAttachments = mutableListOf<AttachmentItem>()
            for (attach in allAttachments) {
                if (attach.aid in inlineEmittedAids) continue
                if (attach.isImage && !attach.needsPurchase) {
                    val imgUrl = attach.previewImageUrl ?: attach.downloadUrl
                    if (existingImgUrls.add(imgUrl)) {
                        val cap = buildString {
                            append(attach.fileName)
                            if (attach.sizeText.isNotBlank()) append(" (${attach.sizeText})")
                        }
                        blocks.add(PostContentBlock.Image(url = imgUrl, caption = cap, originalUrl = attach.downloadUrl))
                    }
                } else {
                    remainingAttachments.add(attach)
                }
            }

            posts.add(
                PostItem(
                    pid = pid,
                    floorNumber = floorNum,
                    floorLabel = floorLabel,
                    author = author,
                    authorUid = uid,
                    avatarUrl = avatarUrl,
                    userGroup = userGroup,
                    credits = credits,
                    authorStats = authorStats,
                    medals = medals,
                    verifiedBadges = verifiedBadges,
                    locationTag = locationTag,
                    deviceTag = deviceTag,
                    postTime = postTime,
                    lastEditInfo = lastEditInfo,
                    lastEditTime = lastEditTime,
                    isAuthor = (uid != null && uid == threadAuthorUid) || firstFloor ||
                        (threadAuthorUid == null && author == poll?.opener?.author),
                    blocks = blocks,
                    ratings = ratings,
                    hasRatingLink = contentCell.select("a[href*=viewratings]").any { link ->
                        link.attr("href").substringAfter("pid=", "").takeWhile { it.isDigit() } == pid
                    },
                    attachments = remainingAttachments,
                    quoteUrl = quoteUrl,
                    pmUrl = pmUrl,
                    editUrl = editUrl
                )
            )
        }

        val totalPages = parseTotalPages(doc, currentPage)
        val totalReplies = doc.selectFirst("div.pages em")?.text()?.trim()?.toIntOrNull() ?: (posts.size - 1).coerceAtLeast(0)
        val quickReplyForm = doc.selectFirst("form#postform, form[action*=action=reply]")
        val quickReplyAction = quickReplyForm?.attr("action")?.takeIf { it.isNotBlank() }?.let(resolveUrl)

        return ThreadDetailData(
            tid = tid,
            fid = fid,
            forumName = forumName,
            title = title,
            currentPage = currentPage,
            totalPages = totalPages,
            totalReplies = totalReplies,
            authorUid = threadAuthorUid,
            posts = posts,
            formHash = formHash,
            poll = poll,
            quickReplyAction = quickReplyAction
        )
    }

    private data class InlineStyleState(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
        val colorHex: String? = null,
        val fontScale: Float = 1.0f,
        val linkUrl: String? = null
    )

    private fun parseMessageElement(
        root: Element,
        tid: String,
        out: MutableList<PostContentBlock>,
        attachmentsByAid: Map<String, AttachmentItem> = emptyMap(),
        inlineEmittedAids: MutableSet<String> = mutableSetOf()
    ) {
        val spanBuffer = mutableListOf<RichSpan>()
        var currentAlign = TextAlignMode.START

        fun flushRichParagraph(
            align: TextAlignMode = currentAlign,
            bgImage: String? = null,
            isBanner: Boolean = false
        ) {
            val cleaned = trimRichSpans(spanBuffer)
            if (cleaned.isNotEmpty()) {
                out.add(
                    PostContentBlock.RichParagraph(
                        spans = cleaned,
                        alignment = align,
                        backgroundImageUrl = bgImage,
                        isBannerCard = isBanner
                    )
                )
            }
            spanBuffer.clear()
        }

        fun appendNewlineIfNeeded() {
            val last = spanBuffer.lastOrNull()
            if (last != null && !last.text.endsWith("\n")) {
                spanBuffer.add(RichSpan(text = "\n"))
            }
        }

        fun isHiddenNode(el: Element): Boolean {
            val style = el.attr("style").replace(" ", "").lowercase()
            if (style.contains("display:none") || style.contains("visibility:hidden")) return true
            if (el.hasClass("t_attach") || el.id().startsWith("attach_") && el.id().endsWith("_menu")) return true
            if (el.tagName().equals("span", true) && el.id().startsWith("attach_")) return true
            return false
        }

        fun walk(node: org.jsoup.nodes.Node, style: InlineStyleState) {
            when (node) {
                is TextNode -> {
                    val t = node.text().replace("\u00A0", " ")
                    if (t.isNotEmpty()) {
                        spanBuffer.add(
                            RichSpan(
                                text = t,
                                bold = style.bold,
                                italic = style.italic,
                                underline = style.underline,
                                strikethrough = style.strikethrough,
                                colorHex = style.colorHex,
                                fontScale = style.fontScale,
                                linkUrl = style.linkUrl
                            )
                        )
                    }
                }
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag in setOf("script", "style", "noscript", "iframe", "svg", "button")) return

                    // Emit inline [attach] file attachments at their exact original position in the post
                    if (tag == "span" && node.id().startsWith("attach_") && !node.id().endsWith("_menu")) {
                        val link = node.selectFirst("a[href*=attachment.php], a[href*=attachment.html]")
                        val aid = link?.attr("href")?.let { aidRegex.find(it)?.groupValues?.getOrNull(1) ?: it.hashCode().toString() }
                        val attach = aid?.let { attachmentsByAid[it] }
                        if (attach != null && (!attach.isImage || attach.needsPurchase)) {
                            flushRichParagraph()
                            if (inlineEmittedAids.add(attach.aid)) {
                                out.add(PostContentBlock.Attachment(attach))
                            }
                            return
                        }
                    }

                    if (isHiddenNode(node)) return

                    // Real Discuz! code container (<div class="blockcode"><h5>原始碼:</h5><code>...</code></div> or <pre>)
                    if (node.hasClass("blockcode") || tag == "pre" || (tag == "code" && (node.selectFirst("br") != null || node.wholeText().contains('\n') || node.text().length > 24))) {
                        flushRichParagraph()
                        val rawTitle = node.selectFirst("h5")?.text()?.replace("\u00A0", " ")?.trim()
                            ?.trimEnd(':', '：')?.takeIf { it.isNotBlank() } ?: "代码"
                        val normalizedTitle = when (rawTitle) {
                            "原始碼", "原始码", "代码", "代碼" -> "代码"
                            else -> rawTitle
                        }
                        val codeText = extractCodeBlockText(node)
                        if (codeText.isNotBlank()) {
                            out.add(PostContentBlock.CodeBlock(title = normalizedTitle, code = codeText))
                        }
                        return
                    }

                    // Real Discuz! quote container (<div class="quote"><h5>...</h5><blockquote>...</blockquote></div>)
                    if (node.hasClass("quote") || (tag == "blockquote" && node.parent()?.hasClass("quote") != true)) {
                        flushRichParagraph()
                        val rawTitle = node.selectFirst("h5")?.text()?.replace("\u00A0", " ")?.trim()
                            ?.trimEnd(':', '：').orEmpty()
                        val qTitle = when {
                            rawTitle.isBlank() || rawTitle == "引用框" -> "引用"
                            else -> rawTitle
                        }
                        val qContainer = node.selectFirst("blockquote") ?: node
                        val rawQuoteText = extractPreservedText(qContainer)
                        val quoteLines = rawQuoteText.lines()
                        val hasMidLineColumns = quoteLines.any { line ->
                            val trimmedLine = line.trim()
                            trimmedLine.contains('\t') || Regex("""\S[ ]{3,}\S""").containsMatchIn(trimmedLine)
                        }
                        val hasConfigTags = Regex("""(?m)^\s*\[[a-zA-Z0-9_.-]+\]\s*$""").containsMatchIn(rawQuoteText)
                        val hasLongProseLine = quoteLines.any { it.trim().length > 85 && !it.trim().contains('\t') && !Regex("""\S[ ]{3,}\S""").containsMatchIn(it.trim()) }
                        val isStructured = (hasMidLineColumns || hasConfigTags) && !hasLongProseLine
                        val qSpans = collectInlineSpans(qContainer, InlineStyleState(), preserveSpaces = isStructured)
                        if (qSpans.isNotEmpty() || rawQuoteText.isNotBlank()) {
                            out.add(
                                PostContentBlock.Quote(
                                    title = qTitle,
                                    spans = if (qSpans.isNotEmpty()) qSpans else listOf(RichSpan(text = rawQuoteText)),
                                    content = if (isStructured) rawQuoteText else qSpans.joinToString("") { it.text },
                                    preserveFormatting = isStructured,
                                    sourceUrl = node.select("a[href]").firstOrNull { link ->
                                        val href = link.attr("href")
                                        link.closest(".quote, blockquote")?.let { it == node || it == qContainer } == true &&
                                            Regex("""(?i)(?:[?&]pid=|#pid|#post_)\d+""").containsMatchIn(href) &&
                                            (link.closest("h5") != null || href.contains("goto=findpost") ||
                                                link.selectFirst("img") != null)
                                    }?.attr("href")?.let { resolveUrl(it) }
                                )
                            )
                        }
                        return
                    }

                    // Real Discuz! content table (<table class="t_table">)
                    if (tag == "table" && (node.hasClass("t_table") || node.select("tr").size >= 2)) {
                        val rows = node.select("tr").mapNotNull { tr ->
                            val cells = tr.select("> th, > td").map { it.text().replace("\u00A0", " ").trim() }
                            if (cells.any { it.isNotBlank() }) cells else null
                        }
                        if (rows.size >= 2 && rows.any { it.size >= 2 }) {
                            flushRichParagraph()
                            out.add(PostContentBlock.Table(rows = rows))
                            return
                        }
                    }

                    // Special hidden / notice / unlocked / paid blocks (Discuz! 6 uses div.notice + div.rankbg!)
                    if (node.hasClass("notice") || node.hasClass("locked") || node.hasClass("showhide") || node.hasClass("pay_info")) {
                        flushRichParagraph()
                        parseSpecialBlock(node, tid, out, attachmentsByAid, inlineEmittedAids)
                        return
                    }

                    // Styled banner container (e.g., <div style="background: url('history/rr.jpg') ...">)
                    val nodeStyle = node.attr("style")
                    val bgImgMatch = Regex("""background[^;]*url\(\s*['"&]*([^'")&]+)['"&]*\s*\)""", RegexOption.IGNORE_CASE).find(nodeStyle)
                    if (tag == "div" && bgImgMatch != null && node.select("img:not([smilieid])").isEmpty()) {
                        flushRichParagraph()
                        val rawBg = bgImgMatch.groupValues[1].replace("&quot;", "").trim()
                        val resolvedBg = resolveUrl(rawBg)
                        val bannerSpans = collectInlineSpans(node, extractInlineStyle(node, style))
                        if (bannerSpans.isNotEmpty()) {
                            out.add(
                                PostContentBlock.RichParagraph(
                                    spans = bannerSpans,
                                    alignment = extractAlignment(node, TextAlignMode.START),
                                    backgroundImageUrl = resolvedBg,
                                    isBannerCard = true
                                )
                            )
                        }
                        return
                    }

                    if (tag == "img") {
                        val attrSrc = node.attr("src").trim()
                        val attrFile = node.attr("file").ifBlank { node.attr("data-src") }.trim()
                        val isPlaceholderSrc = attrSrc.isBlank() ||
                            attrSrc.contains("none.gif", true) ||
                            attrSrc.contains("attachimg.gif", true) ||
                            attrSrc.contains("images/common/", true) ||
                            attrSrc.contains("images/attachicons/", true)
                        // Prefer server thumbnail for fast initial preview if available, keep full-res in originalUrl
                        val rawSrc = when {
                            !isPlaceholderSrc && attrSrc.contains(".thumb.", true) -> attrSrc
                            attrFile.isNotBlank() -> attrFile
                            else -> attrSrc
                        }
                        if (rawSrc.isBlank()) return
                        // Ignore UI icons & attach hover icons
                        if (rawSrc.contains("attachimg.gif", true) || rawSrc.contains("images/attachicons/", true)) return

                        val resolved = resolveUrl(rawSrc)
                        val isSmiley = node.hasAttr("smilieid") ||
                            rawSrc.contains("smilies", ignoreCase = true) ||
                            rawSrc.contains("images/common/", ignoreCase = true)
                        if (isSmiley) {
                            spanBuffer.add(RichSpan(text = "", smileyUrl = resolved))
                        } else {
                            flushRichParagraph()
                            val caption = node.attr("title").ifBlank { node.attr("alt") }.takeIf { it.isNotBlank() }
                            val zoomSrc = imageZoomUrl(node)
                            val parentHref = node.parent()?.takeIf { it.tagName().equals("a", true) }
                                ?.attr("href")?.trim()?.takeIf {
                                    it.isNotBlank() && (imageExtRegex.containsMatchIn(it) || it.contains("attachment.php", true))
                                }
                            val rawOriginal = zoomSrc ?: attrFile.takeIf { it.isNotBlank() && it != rawSrc } ?: parentHref
                            val resolvedOriginal = rawOriginal?.let(resolveUrl)
                                ?: resolved.replace(Regex("""\.thumb\.(jpe?g|png|gif|webp)$""", RegexOption.IGNORE_CASE), "")
                                    .takeIf { it != resolved }
                            out.add(
                                PostContentBlock.Image(
                                    url = resolved,
                                    caption = caption,
                                    originalUrl = resolvedOriginal
                                )
                            )
                        }
                        return
                    }

                    if (tag == "a") {
                        val href = node.attr("href").trim()
                        val imgInside = node.selectFirst("img")
                        if (imgInside != null && node.text().isBlank()) {
                            walk(imgInside, style)
                            return
                        }
                        val validHref = if (href.isNotBlank() && !href.startsWith("javascript:") && href != "#" && href != "###") {
                            resolveUrl(href)
                        } else null
                        val linkStyle = extractInlineStyle(node, style).copy(
                            linkUrl = validHref ?: style.linkUrl,
                            underline = if (validHref != null) true else style.underline
                        )
                        for (child in node.childNodes()) {
                            walk(child, linkStyle)
                        }
                        return
                    }

                    if (tag == "br") {
                        spanBuffer.add(RichSpan(text = "\n"))
                        return
                    }

                    if (tag == "hr") {
                        flushRichParagraph()
                        out.add(PostContentBlock.Divider())
                        return
                    }

                    val nextStyle = extractInlineStyle(node, style)
                    val nextAlign = extractAlignment(node, currentAlign)
                    val isBlock = tag in setOf("p", "div", "li", "tr", "blockquote", "center", "h1", "h2", "h3", "h4", "h5", "h6")

                    if (isBlock && nextAlign != currentAlign) {
                        flushRichParagraph()
                        val prevAlign = currentAlign
                        currentAlign = nextAlign
                        for (child in node.childNodes()) walk(child, nextStyle)
                        flushRichParagraph(align = nextAlign)
                        currentAlign = prevAlign
                        return
                    }

                    if (tag == "li") {
                        appendNewlineIfNeeded()
                        spanBuffer.add(RichSpan(text = "• ", bold = true))
                    } else if (isBlock) {
                        appendNewlineIfNeeded()
                    }

                    for (child in node.childNodes()) {
                        walk(child, nextStyle)
                    }

                    if (isBlock) {
                        appendNewlineIfNeeded()
                    }
                }
            }
        }

        walk(root, InlineStyleState())
        flushRichParagraph()
    }

    private fun extractCodeBlockText(container: Element): String {
        val clone = container.clone()
        clone.select("h5, .headactions, script, style, button").remove()
        val listItems = clone.select("ol > li")
        if (listItems.isNotEmpty()) {
            return listItems.joinToString("\n") { li ->
                extractPreservedText(li).trimEnd('\n', '\r')
            }.trim('\n', '\r')
        }
        val codeEl = clone.selectFirst("code, pre") ?: clone
        return extractPreservedText(codeEl).trim('\n', '\r')
    }

    private fun extractPreservedText(container: Element): String {
        val sb = StringBuilder()
        fun walkRaw(n: org.jsoup.nodes.Node) {
            when (n) {
                is TextNode -> {
                    sb.append(n.wholeText.replace("\u00A0", " ").replace("\r\n", "\n").replace("\r", "\n"))
                }
                is Element -> {
                    val t = n.tagName().lowercase()
                    if (t in setOf("script", "style", "noscript", "button")) return
                    if (t == "br") {
                        sb.append('\n')
                        return
                    }
                    val isBlock = t in setOf("p", "div", "li", "tr")
                    if (isBlock && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                    for (c in n.childNodes()) walkRaw(c)
                    if (isBlock && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                }
            }
        }
        walkRaw(container)
        return sb.toString()
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim('\n', '\r')
    }

    private fun collectInlineSpans(
        container: Element,
        initialStyle: InlineStyleState,
        preserveSpaces: Boolean = false
    ): List<RichSpan> {
        val tempBlocks = mutableListOf<PostContentBlock>()
        // Walk into a lightweight inline buffer
        val spans = mutableListOf<RichSpan>()
        fun walkInline(node: org.jsoup.nodes.Node, style: InlineStyleState) {
            when (node) {
                is TextNode -> {
                    val rawText = if (preserveSpaces) node.wholeText else node.text()
                    val t = rawText.replace("\u00A0", " ")
                    if (t.isNotEmpty()) {
                        spans.add(
                            RichSpan(
                                text = t,
                                bold = style.bold,
                                italic = style.italic,
                                underline = style.underline,
                                strikethrough = style.strikethrough,
                                colorHex = style.colorHex,
                                fontScale = style.fontScale,
                                linkUrl = style.linkUrl
                            )
                        )
                    }
                }
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag in setOf("script", "style", "noscript", "button")) return
                    if (tag == "br") {
                        spans.add(RichSpan(text = "\n"))
                        return
                    }
                    if (tag == "img") {
                        val raw = node.attr("file").ifBlank { node.attr("data-src") }.ifBlank { node.attr("src") }.trim()
                        if (raw.isNotBlank() && (node.hasAttr("smilieid") || raw.contains("smilies", true))) {
                            spans.add(RichSpan(text = "", smileyUrl = resolveUrl(raw)))
                        }
                        return
                    }
                    var next = style
                    if (tag in setOf("b", "strong")) next = next.copy(bold = true)
                    if (tag in setOf("i", "em")) next = next.copy(italic = true)
                    if (tag in setOf("u", "ins")) next = next.copy(underline = true)
                    if (tag == "font") {
                        parseCssColorToHex(node.attr("color"))?.let { next = next.copy(colorHex = it) }
                        node.attr("size").toIntOrNull()?.let { sz ->
                            if (sz >= 4) next = next.copy(fontScale = 1.15f)
                        }
                    }
                    val st = node.attr("style")
                    if (st.isNotBlank()) {
                        Regex("""(?:^|;)\s*color\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE).find(st)
                            ?.groupValues?.getOrNull(1)?.let { parseCssColorToHex(it) }?.let {
                                next = next.copy(colorHex = it)
                            }
                        if (Regex("""font-weight\s*:\s*(bold|[6-9]00)""", RegexOption.IGNORE_CASE).containsMatchIn(st)) {
                            next = next.copy(bold = true)
                        }
                    }
                    if (tag == "a") {
                        val href = node.attr("href").trim()
                        if (href.isNotBlank() && !href.startsWith("javascript:") && href != "#") {
                            next = next.copy(linkUrl = resolveUrl(href), underline = true)
                        }
                    }
                    val isBlock = tag in setOf("p", "div", "blockquote", "li", "tr")
                    if (isBlock && spans.isNotEmpty() && !spans.last().text.endsWith("\n")) {
                        spans.add(RichSpan(text = "\n"))
                    }
                    for (c in node.childNodes()) walkInline(c, next)
                    if (isBlock && spans.isNotEmpty() && !spans.last().text.endsWith("\n")) {
                        spans.add(RichSpan(text = "\n"))
                    }
                }
            }
        }
        walkInline(container, initialStyle)
        tempBlocks.clear()
        return trimRichSpans(spans, preserveSpaces = preserveSpaces)
    }

    private fun trimRichSpans(raw: List<RichSpan>, preserveSpaces: Boolean = false): List<RichSpan> {
        if (raw.isEmpty()) return emptyList()
        val collapsed = mutableListOf<RichSpan>()
        var consecutiveNewlines = 0
        for (span in raw) {
            if (span.smileyUrl != null) {
                consecutiveNewlines = 0
                collapsed.add(span)
                continue
            }
            val normalizedText = span.text.replace("\r\n", "\n").replace("\r", "\n").let {
                if (preserveSpaces) it else it.replace(Regex("""[ \t]{2,}"""), " ")
            }
            if (normalizedText.isEmpty()) continue
            if (normalizedText == "\n") {
                if (collapsed.isEmpty() || consecutiveNewlines >= 2) continue
                consecutiveNewlines++
                collapsed.add(span.copy(text = "\n"))
            } else {
                val cleaned = normalizedText.replace(Regex("""\n{3,}"""), "\n\n")
                consecutiveNewlines = if (cleaned.endsWith("\n")) 1 else 0
                collapsed.add(span.copy(text = cleaned))
            }
        }
        // Trim leading/trailing whitespace-only text spans
        while (collapsed.isNotEmpty() && collapsed.first().smileyUrl == null && collapsed.first().text.isBlank()) {
            collapsed.removeAt(0)
        }
        while (collapsed.isNotEmpty() && collapsed.last().smileyUrl == null && collapsed.last().text.isBlank()) {
            collapsed.removeAt(collapsed.lastIndex)
        }
        if (collapsed.isNotEmpty() && collapsed.first().smileyUrl == null) {
            collapsed[0] = collapsed[0].copy(
                text = if (preserveSpaces) collapsed[0].text.trimStart('\n') else collapsed[0].text.trimStart('\n', ' ')
            )
        }
        if (collapsed.isNotEmpty() && collapsed.last().smileyUrl == null) {
            val lastIdx = collapsed.lastIndex
            collapsed[lastIdx] = collapsed[lastIdx].copy(text = collapsed[lastIdx].text.trimEnd('\n', ' '))
        }
        return collapsed.filter { it.smileyUrl != null || it.text.isNotEmpty() }
    }

    private fun parseCssColorToHex(raw: String?): String? {
        val c = raw?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
        if (c.startsWith("#")) {
            val hex = c.removePrefix("#")
            if (hex.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
            return when (hex.length) {
                3 -> "#${hex[0]}${hex[0]}${hex[1]}${hex[1]}${hex[2]}${hex[2]}"
                6 -> "#$hex"
                else -> null
            }
        }
        val rgb = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*[\d.]+)?\s*\)""").find(c)
        if (rgb != null) {
            val r = rgb.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val g = rgb.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val b = rgb.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
            return String.format("#%02x%02x%02x", r, g, b)
        }
        return CSS_NAMED_COLORS[c]
    }

    private val CSS_NAMED_COLORS = mapOf(
        "red" to "#e03131",
        "darkred" to "#8b0000",
        "firebrick" to "#b22222",
        "crimson" to "#dc143c",
        "indianred" to "#cd5c5c",
        "tomato" to "#ff6347",
        "coral" to "#ff7f50",
        "orangered" to "#ff4500",
        "darkorange" to "#ff8c00",
        "orange" to "#e8590c",
        "gold" to "#d4a017",
        "goldenrod" to "#daa520",
        "darkgoldenrod" to "#b8860b",
        "yellow" to "#d4a017",
        "olive" to "#808000",
        "olivedrab" to "#6b8e23",
        "yellowgreen" to "#7cb342",
        "green" to "#2b8a3e",
        "darkgreen" to "#006400",
        "forestgreen" to "#228b22",
        "seagreen" to "#2e8b57",
        "mediumseagreen" to "#3cb371",
        "limegreen" to "#32cd32",
        "lime" to "#2fb344",
        "springgreen" to "#00a86b",
        "teal" to "#008080",
        "darkcyan" to "#008b8b",
        "cyan" to "#0891b2",
        "aqua" to "#0891b2",
        "turquoise" to "#14b8a6",
        "darkturquoise" to "#00ced1",
        "deepskyblue" to "#0ea5e9",
        "dodgerblue" to "#1e90ff",
        "cornflowerblue" to "#6495ed",
        "steelblue" to "#4682b4",
        "royalblue" to "#4169e1",
        "blue" to "#1971c2",
        "mediumblue" to "#0000cd",
        "darkblue" to "#00008b",
        "navy" to "#000080",
        "midnightblue" to "#191970",
        "slateblue" to "#6a5acd",
        "darkslateblue" to "#483d8b",
        "indigo" to "#4b0082",
        "purple" to "#7048e8",
        "rebeccapurple" to "#663399",
        "blueviolet" to "#8a2be2",
        "darkviolet" to "#9400d3",
        "darkorchid" to "#9932cc",
        "mediumorchid" to "#ba55d3",
        "mediumpurple" to "#9370db",
        "orchid" to "#da70d6",
        "violet" to "#c026d3",
        "plum" to "#a855f7",
        "magenta" to "#d946ef",
        "fuchsia" to "#d946ef",
        "darkmagenta" to "#8b008b",
        "deeppink" to "#ff1493",
        "hotpink" to "#ec4899",
        "palevioletred" to "#db7093",
        "pink" to "#f472b6",
        "maroon" to "#800000",
        "brown" to "#a52a2a",
        "sienna" to "#a0522d",
        "saddlebrown" to "#8b4513",
        "chocolate" to "#d2691e",
        "peru" to "#cd853f",
        "sandybrown" to "#e08e45",
        "burlywood" to "#b8860b",
        "tan" to "#b08d57",
        "wheat" to "#f5deb3",
        "gray" to "#868e96",
        "grey" to "#868e96",
        "dimgray" to "#696969",
        "dimgrey" to "#696969",
        "slategray" to "#708090",
        "slategrey" to "#708090",
        "darkgray" to "#a9a9a9",
        "darkgrey" to "#a9a9a9",
        "silver" to "#c0c0c0",
        "lightgray" to "#d3d3d3",
        "lightgrey" to "#d3d3d3",
        "white" to "#ffffff",
        "black" to "#1a1a1a"
    )

    private fun parseSpecialBlock(
        node: Element,
        tid: String,
        out: MutableList<PostContentBlock>,
        attachmentsByAid: Map<String, AttachmentItem> = emptyMap(),
        inlineEmittedAids: MutableSet<String> = mutableSetOf()
    ) {
        val text = extractPreservedText(node)
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        if (text.isBlank() && node.select("span[id^=attach_], a[href*=attachment], img").isEmpty()) return
        val buyLink = node.selectFirst("a[href*=misc.php][href*=action=pay], a[href*=misc.html][href*=action=pay], a[href*=buy]")
        val isPaid = buyLink != null || text.contains("购买") || text.contains("購買") || text.contains("售价") || text.contains("售價")
        val isUnlocked = text.contains("您已可查看") || text.contains("已可查看本帖隐藏") || text.contains("已可查看本帖隱藏")
        val isLoginRequired = text.contains("不登陆无法") || text.contains("不登录无法") || text.contains("不登陸無法") || text.contains("请先登录") || text.contains("請先登錄")
        val isReplyHide = text.contains("回帖后才可看到") || text.contains("回帖後才可看到") ||
            text.contains("回复") || text.contains("回復") || text.contains("回覆") ||
            text.contains("隐藏") || text.contains("隱藏")

        when {
            node.hasClass("showhide") -> {
                out.add(PostContentBlock.UnlockedNotice(message = "本帖隐藏内容已解锁"))
                parseMessageElement(
                    node.clone().removeClass("showhide"),
                    tid,
                    out,
                    attachmentsByAid,
                    inlineEmittedAids
                )
            }
            isUnlocked -> {
                out.add(PostContentBlock.UnlockedNotice(message = text))
                if (node.select("span[id^=attach_], a[href*=attachment], a[href^=http], img").isNotEmpty()) {
                    val inner = node.clone()
                        .removeClass("notice")
                        .removeClass("locked")
                        .removeClass("pay_info")
                    parseMessageElement(inner, tid, out, attachmentsByAid, inlineEmittedAids)
                }
            }
            isPaid -> {
                val priceText = Regex("""\d+\s*[\u4e00-\u9fa5A-Za-z]+""").find(text)?.value ?: "付费内容"
                out.add(
                    PostContentBlock.PaidContent(
                        message = text,
                        priceText = priceText,
                        buyUrl = buyLink?.attr("href")?.let(resolveUrl) ?: resolveUrl("misc.php?action=pay&tid=$tid"),
                        tid = tid
                    )
                )
            }
            isLoginRequired -> {
                out.add(PostContentBlock.HiddenReplyRequired(message = text, requiresLogin = true))
            }
            isReplyHide -> {
                out.add(PostContentBlock.HiddenReplyRequired(message = text, requiresLogin = false))
            }
            else -> {
                out.add(PostContentBlock.Quote(title = "提示", spans = listOf(RichSpan(text = text))))
            }
        }
    }

    private val lastEditRegex = Regex(
        """\[?\s*本帖最[後后]由\s+(.+?)\s+[於于]\s+(\d{4}-\d{1,2}-\d{1,2}(?:\s+\d{1,2}:\d{2})?)\s+[編编][輯辑]\s*\]?"""
    )

    private fun extractLastEditInfo(contentCell: Element): Pair<String, String>? {
        val statusText = contentCell.selectFirst("i.pstatus, p.pstatus")?.text()?.trim()
        val match = (statusText?.let { lastEditRegex.find(it) })
            ?: lastEditRegex.find(contentCell.text())
            ?: return null
        val editor = match.groupValues[1].trim()
        val time = match.groupValues[2].trim()
        if (editor.isBlank() || time.isBlank()) return null
        return "最后由 $editor 于 $time 编辑" to time
    }

    private fun stripTrailingEditStampFromBlocks(blocks: MutableList<PostContentBlock>) {
        val iter = blocks.listIterator()
        while (iter.hasNext()) {
            val b = iter.next()
            if (b is PostContentBlock.RichParagraph && lastEditRegex.containsMatchIn(b.plainText)) {
                val combined = b.plainText
                if (lastEditRegex.replace(combined, "").trim().isEmpty()) {
                    iter.remove()
                } else {
                    // Clean inline trailer from individual spans while preserving preceding formatting
                    val cleanedSpans = mutableListOf<RichSpan>()
                    var i = 0
                    while (i < b.spans.size) {
                        val s = b.spans[i]
                        // Pattern often spans 3 nodes: "[" + <i> 本帖最後由 ... 編輯 </i> + "]"
                        val next1 = b.spans.getOrNull(i + 1)
                        val next2 = b.spans.getOrNull(i + 2)
                        if (s.text.trimEnd().endsWith("[") && next1 != null && lastEditRegex.containsMatchIn(next1.text)) {
                            val prefix = s.text.trimEnd().removeSuffix("[").trimEnd('\n', ' ')
                            if (prefix.isNotEmpty()) cleanedSpans.add(s.copy(text = prefix))
                            i += if (next2 != null && next2.text.trimStart().startsWith("]")) 3 else 2
                            if (next2 != null && next2.text.trimStart().startsWith("]")) {
                                val rem = next2.text.trimStart().removePrefix("]").trimStart('\n', ' ')
                                if (rem.isNotEmpty()) cleanedSpans.add(next2.copy(text = rem))
                            }
                            continue
                        }
                        if (lastEditRegex.containsMatchIn(s.text)) {
                            val rem = lastEditRegex.replace(s.text, "").trimEnd('\n', ' ')
                            if (rem.isNotEmpty()) cleanedSpans.add(s.copy(text = rem))
                        } else {
                            cleanedSpans.add(s)
                        }
                        i++
                    }
                    val trimmed = trimRichSpans(cleanedSpans)
                    if (trimmed.isEmpty()) iter.remove() else iter.set(b.copy(spans = trimmed))
                }
            }
        }
    }

    private fun parsePostRatings(contentCell: Element): List<PostRatingItem> {
        val items = mutableListOf<PostRatingItem>()
        val timeRegex = Regex("""\d{4}-\d{1,2}-\d{1,2}(?:\s+\d{1,2}:\d{2})?""")
        val scoreRegex = Regex("""^([+-]\s*\d+(?:\.\d+)?)$""")

        // 1. Vefans / Discuz! 6 standard `<fieldset><div class="newrank"><ul><li>...</li></ul></div></fieldset>`
        val ratingRows = contentCell.select("fieldset div.newrank ul li, fieldset ul li, div.postratings ul li")
        for (li in ratingRows) {
            val raterLink = li.selectFirst("cite a")
                ?: li.select("a[href*=space]").firstOrNull { it.text().isNotBlank() }
                ?: continue
            val rater = raterLink.text().trim()
            if (rater.isBlank()) continue
            val raterUid = extractUid(raterLink.attr("href"))

            val rawAvatar = li.selectFirst("img")?.attr("src")?.trim()
                ?.takeIf { it.isNotBlank() && !it.contains("noavatar", true) && !it.contains("images/common/", true) }
            val avatarUrl = rawAvatar?.let(resolveUrl)
                ?: raterUid?.let { resolveUrl("customavatars/$it.jpg") }

            val ems = li.select("em")
            var scoreDelta = ""
            var reason = ""
            for (em in ems) {
                val t = em.text().trim()
                if (t.isBlank()) continue
                if (scoreDelta.isEmpty() && scoreRegex.matches(t)) {
                    scoreDelta = t.replace(" ", "")
                } else if (reason.isEmpty()) {
                    reason = t
                }
            }

            // Fallback score search if not inside <em>
            val liText = li.text().replace("\u00A0", " ").trim()
            if (scoreDelta.isEmpty()) {
                scoreDelta = Regex("""([+-]\d+)""").find(liText)?.groupValues?.getOrNull(1).orEmpty()
            }
            if (scoreDelta.isEmpty()) continue

            val time = timeRegex.find(liText)?.value.orEmpty()

            // Extract credit name (text right before scoreDelta after removing rater name)
            val withoutRater = liText.removePrefix(rater).trim()
            val creditName = Regex("""^([^\d+\-\s]+)\s*${Regex.escape(scoreDelta)}""")
                .find(withoutRater)?.groupValues?.getOrNull(1)?.trim()
                ?.ifBlank { "积分" }
                ?: "积分"

            items.add(
                PostRatingItem(
                    rater = rater,
                    raterUid = raterUid,
                    avatarUrl = avatarUrl,
                    creditName = creditName,
                    scoreDelta = scoreDelta,
                    time = time,
                    reason = reason
                )
            )
        }

        // 2. Fallback: Discuz! table-based rating log (`table.ratl tbody tr`)
        if (items.isEmpty()) {
            contentCell.select("table.ratl tbody tr").forEach { tr ->
                val tds = tr.select("td")
                if (tds.size < 3) return@forEach
                val raterLink = tr.selectFirst("a[href*=space]") ?: return@forEach
                val rater = raterLink.text().trim()
                if (rater.isBlank()) return@forEach
                val raterUid = extractUid(raterLink.attr("href"))
                val scoreCell = tds.getOrNull(1)?.text()?.trim().orEmpty()
                val m = Regex("""([^\d+\-\s]*)\s*([+-]\d+)""").find(scoreCell) ?: return@forEach
                val creditName = m.groupValues[1].trim().ifBlank { "积分" }
                val scoreDelta = m.groupValues[2].trim()
                val reason = tds.lastOrNull()?.text()?.trim().orEmpty()
                items.add(
                    PostRatingItem(
                        rater = rater,
                        raterUid = raterUid,
                        avatarUrl = raterUid?.let { resolveUrl("customavatars/$it.jpg") },
                        creditName = creditName,
                        scoreDelta = scoreDelta,
                        reason = reason
                    )
                )
            }
        }

        return items
    }

    private fun parseAttachments(contentCell: Element, tid: String): List<AttachmentItem> {
        val items = mutableListOf<AttachmentItem>()
        val seenAids = mutableSetOf<String>()

        fun extractAttachmentFrom(
            link: Element,
            fullText: String,
            buyLink: Element?,
            directImgUrl: String?
        ) {
            val href = link.attr("href")
            if (href.contains("action=attachpay", true) || href.contains("action=pay", true)) return
            val aid = aidRegex.find(href)?.groupValues?.getOrNull(1) ?: href.hashCode().toString()
            if (!seenAids.add(aid)) return

            val fileName = link.text().trim().ifBlank { "附件_$aid" }
            val sizeText = Regex("""([\d.]+\s*[KMGTP]?B)\b""", RegexOption.IGNORE_CASE)
                .find(fullText)?.groupValues?.getOrNull(1).orEmpty()
            val dlText = Regex("""下载次数:\s*(\d+)|下載次數:\s*(\d+)""")
                .find(fullText)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.let { "下载 $it 次" }.orEmpty()
            val priceText = Regex("""(?:售价|售價)\s*[:：]\s*([^,，|\[\(\n]+)""")
                .find(fullText)?.groupValues?.getOrNull(1)?.trim()
                ?.replace(Regex("""\s*(?:购买|購買|查看记录|查看記錄|记录|記錄|下载|下載).*$"""), "")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let(::toSimplifiedUiText)

            val isImage = directImgUrl != null || imageExtRegex.containsMatchIn(fileName)
            val resolvedDownload = resolveUrl(href)
            // For Discuz! attachment.php links without direct img, append &nothumb=yes if not present for crisp image display
            val imageFallbackUrl = if (isImage && directImgUrl == null && !resolvedDownload.contains("nothumb=")) {
                if (resolvedDownload.contains("?")) "$resolvedDownload&nothumb=yes" else "$resolvedDownload?nothumb=yes"
            } else {
                directImgUrl ?: resolvedDownload
            }

            items.add(
                AttachmentItem(
                    aid = aid,
                    fileName = fileName,
                    downloadUrl = resolvedDownload,
                    previewImageUrl = if (isImage) imageFallbackUrl else null,
                    sizeText = sizeText,
                    downloadsText = dlText,
                    priceText = priceText,
                    isImage = isImage,
                    needsPurchase = buyLink != null,
                    buyUrl = buyLink?.attr("href")?.let(resolveUrl)
                )
            )
        }

        // 1. Standard bottom attachment list blocks (plus non-menu inline div.t_attach blocks)
        val attachBlocks = contentCell.select("div.postattachlist dl.t_attachlist, div.t_attachlist, dl.t_attachlist, div.postattachlist div.t_attach, div.t_attach:not([id$=_menu])")
        for (block in attachBlocks) {
            val link = block.selectFirst("a[href*=attachment.php], a[href*=attachment.html]") ?: continue
            val buyLink = block.selectFirst("a[href*=action=attachpay], a[href*=action=pay]")
            val directImg = block.select("img").firstOrNull { img ->
                val s = (img.attr("file").ifBlank { img.attr("data-src") }.ifBlank { img.attr("src") }).lowercase()
                s.isNotBlank() && !s.contains("attachicons") && !s.contains("attachimg.gif") && !s.contains("images/common/")
            }
            val directImgUrl = directImg?.let { img ->
                val zoomSrc = imageZoomUrl(img)
                val raw = zoomSrc ?: img.attr("file").ifBlank { img.attr("data-src") }.ifBlank { img.attr("src") }
                raw.takeIf { it.isNotBlank() }?.let(resolveUrl)
            }
            extractAttachmentFrom(link, block.text(), buyLink, directImgUrl)
        }

        // 2. Inline [attach] file attachments embedded inside post body (<span id="attach_123"> + companion #attach_123_menu)
        for (span in contentCell.select("span[id^=attach_]")) {
            val spanId = span.id()
            if (spanId.endsWith("_menu")) continue
            val link = span.selectFirst("a[href*=attachment.php], a[href*=attachment.html]") ?: continue
            val menu = contentCell.selectFirst("#${spanId}_menu")
            val combinedText = buildString {
                append(span.text())
                if (menu != null) {
                    append(' ')
                    append(menu.text())
                }
            }
            val buyLink = span.selectFirst("a[href*=action=attachpay], a[href*=action=pay]")
                ?: menu?.selectFirst("a[href*=action=attachpay], a[href*=action=pay]")
            extractAttachmentFrom(link, combinedText, buyLink, directImgUrl = null)
        }

        // 3. Fallback: any remaining direct attachment.php links inside post body (e.g. unlocked paid attachments)
        for (link in contentCell.select("a[href*=attachment.php], a[href*=attachment.html]")) {
            if (link.parents().any { it.id().endsWith("_menu") }) continue
            val label = link.text().trim()
            if (label.isBlank() || label == "下载" || label == "下載") continue
            val containerText = link.parent()?.text().orEmpty()
            val buyLink = link.parent()?.selectFirst("a[href*=action=attachpay], a[href*=action=pay]")
            extractAttachmentFrom(link, containerText, buyLink, directImgUrl = null)
        }

        return items
    }

    fun parseSearchResults(html: String, keyword: String, currentPage: Int, resultUrl: String? = null): SearchPageData {
        val doc = Jsoup.parse(html)
        val results = mutableListOf<SearchResultItem>()

        for (row in doc.select("div.searchlist tbody tr, div.threadlist tbody tr, table.datatable tbody tr")) {
            val link = row.selectFirst("a[href*=viewthread]") ?: continue
            val tid = extractTid(link.attr("href")) ?: continue
            val title = link.text().trim()
            if (title.isBlank()) continue
            val forumName = row.selectFirst("a[href*=forumdisplay]")?.text()?.trim().orEmpty()
            val author = row.selectFirst("a[href*=space]")?.text()?.trim().orEmpty()
            val nums = row.selectFirst("td.nums")?.text()?.trim().orEmpty()
            val parts = nums.split("/")
            val replies = parts.getOrNull(0)?.trim().orEmpty()
            val views = parts.getOrNull(1)?.trim().orEmpty()
            val lastTime = row.selectFirst("td.lastpost em")?.text()?.trim().orEmpty()

            results.add(
                SearchResultItem(
                    tid = tid,
                    title = title,
                    forumName = forumName,
                    author = author,
                    replies = replies,
                    views = views,
                    lastPostTime = lastTime
                )
            )
        }

        // Fallback: collect any viewthread links if table layout differs
        if (results.isEmpty()) {
            doc.select("div.wrap a[href*=viewthread]").forEach { a ->
                val tid = extractTid(a.attr("href")) ?: return@forEach
                val title = a.text().trim()
                if (title.length >= 2) {
                    results.add(SearchResultItem(tid = tid, title = title))
                }
            }
        }

        val notice = if (results.isEmpty()) {
            doc.selectFirst("div.box.message p, div.alert_info, div.alert_error")?.text()?.trim()
        } else null

        if (resultUrl != null) {
            return topicPage(doc, keyword, results.distinctBy { it.tid }, currentPage, notice, resultUrl)
        }
        // Keep keyword searches compatible with the forum's explicit next/last links.
        val nextUrl = doc.selectFirst("div.pages a.next")?.attr("href")?.let(resolveUrl)
        val samplePageHref = doc.selectFirst("div.pages a[href*=page=]")?.attr("href")?.let(resolveUrl)
            ?: nextUrl
        val pageUrlTemplate = samplePageHref?.let { href ->
            when {
                Regex("""([?&])page=\d+""", RegexOption.IGNORE_CASE).containsMatchIn(href) ->
                    href.replace(Regex("""([?&])page=\d+""", RegexOption.IGNORE_CASE), "$1page={page}")
                href.contains("?") -> "$href&page={page}"
                else -> "$href?page={page}"
            }
        }
        return SearchPageData(
            keyword = keyword,
            results = results.distinctBy { it.tid },
            currentPage = currentPage,
            totalPages = parseTotalPages(doc, currentPage),
            nextPageUrl = nextUrl,
            pageUrlTemplate = pageUrlTemplate,
            noticeMessage = notice
        )
    }

    fun authorSearchRedirect(html: String, page: Int): String? {
        val content = Jsoup.parse(html).selectFirst("meta[http-equiv=refresh]")?.attr("content") ?: return null
        val raw = Regex("""(?i)url\s*=\s*(.+)""").find(content)?.groupValues?.get(1)
            ?.trim(' ', '\'', '"')?.substringBefore('#') ?: return null
        if (!Regex("""(?i)[?&]searchid=""").containsMatchIn(raw)) return null
        val url = if (raw.startsWith("?")) "search.php$raw" else raw
        if (page <= 1) return url
        val param = Regex("""(?i)([?&])page=\d+(?=&|$)""")
        return if (param.containsMatchIn(url)) param.replace(url, "$1page=$page") else "$url&page=$page"
    }

    fun parseMyRecordsPage(html: String, page: Int, threads: Boolean): SearchPageData {
        val doc = Jsoup.parse(html)
        val records = parseUserThreadRecords(doc).map {
            SearchResultItem(tid = it.tid, title = it.title, forumName = it.forumName, lastPostTime = it.postTime)
        }
        val item = if (threads) "threads" else "posts"
        val notice = doc.selectFirst("div.box.message p, div.alert_info, div.alert_error")?.text()
        return topicPage(doc, item, records, page, notice, "my.php?item=$item")
    }

    private fun topicPage(
        doc: Document, keyword: String, rows: List<SearchResultItem>, current: Int,
        notice: String?, resultUrl: String
    ): SearchPageData {
        val param = Regex("""(?i)([?&])page=(\d+)(?=&|$)""")
        val own = resultUrl.startsWith("my.php?item=")
        val links = doc.select(".pages a[href], .pagination a[href], .pg a[href], a[rel=next], a[rel=prev]")
            .map { it.attr("href").trim().substringBefore('#') }
            .filter { href ->
                val path = href.substringBefore('?').substringAfterLast('/').substringBefore('.')
                (path.isEmpty() || path == (if (own) "my" else "search")) && param.containsMatchIn(href)
            }
        val last = links.mapNotNull { param.find(it)?.groupValues?.get(2)?.toIntOrNull() }.maxOrNull() ?: current
        // A bare ?page= link must retain the original searchid or my.php item.
        val base = links.firstOrNull { it.contains("searchid=", true) || it.contains("item=") }
            ?: resultUrl
        val template = base.substringBefore('#').let { url ->
            val absolute = resolveUrl(if (url.startsWith("?")) "search.php$url" else url)
            if (param.containsMatchIn(absolute)) param.replace(absolute, "$1page={page}")
            else absolute + (if ('?' in absolute) "&" else "?") + "page={page}"
        }
        // Discuz may show only a window of page links. Use its result count on full author pages.
        val count = if (!own && rows.size == 30) {
            doc.select(".pages em, .pagination em").firstOrNull { em ->
                em.closest("table tr") == null
            }?.text()?.trim()?.replace(",", "")?.toIntOrNull()
        } else null
        val total = maxOf(current, last, count?.let { (it - 1) / 30 + 1 } ?: current)
        val hasNext = total > current || (count == null && links.isEmpty() && rows.size == 30)
        return SearchPageData(
            keyword = keyword, results = rows, currentPage = current,
            totalPages = total,
            nextPageUrl = if (hasNext) template.replace("{page}", (current + 1).toString()) else null,
            pageUrlTemplate = template, noticeMessage = notice
        )
    }

    fun parseLoginForm(html: String): LoginFormState {
        val doc = Jsoup.parse(html)
        val form = doc.selectFirst("form[name=login], form#loginform, form[action*=logging]")
        val formHash = form?.selectFirst("input[name=formhash]")?.attr("value")
            ?: extractFormHash(doc).orEmpty()
        val action = form?.attr("action")?.takeIf { it.isNotBlank() }?.let(resolveUrl)
            ?: resolveUrl("logging.php?action=login&loginsubmit=true")

        val questions = doc.select("select[name=questionid] option").mapNotNull { opt ->
            val v = opt.attr("value")
            val t = opt.text().trim()
            if (v.isNotBlank() && t.isNotBlank()) v to t else null
        }.ifEmpty { LoginFormState.defaultSecurityQuestions }

        val seccodeImg = doc.selectFirst("img[src*=seccode]")?.attr("src")?.let(resolveUrl)
        val secqaa = doc.selectFirst("span#secqaa, div#secqaa")?.text()?.trim()?.takeIf { it.isNotBlank() }

        return LoginFormState(
            formHash = formHash,
            actionUrl = action,
            securityQuestions = questions,
            seccodeImageUrl = seccodeImg,
            secqaaQuestion = secqaa
        )
    }

    fun parseUserProfile(
        html: String,
        fallbackSession: AuthSession? = null,
        isViewingOtherUser: Boolean = false
    ): AuthSession? {
        val doc = parseCleanDoc(html)
        val base = if (isViewingOtherUser) fallbackSession else (parseCurrentSession(doc) ?: fallbackSession)
        val rawSpaceName = doc.selectFirst("#module_userinfo .username, #module_userinfo div.username")
            ?.text()?.replace("\u00A0", " ")?.trim().orEmpty()
        val embeddedGroupFromName = when {
            rawSpaceName.contains("所屬") -> rawSpaceName.substringAfter("所屬").trim()
            rawSpaceName.contains("所属") -> rawSpaceName.substringAfter("所属").trim()
            else -> ""
        }
        val cleanSpaceUsername = rawSpaceName
            .substringBefore("所屬")
            .substringBefore("所属")
            .trim()
            .takeIf(::isValidUsername)
        val headingUsername = listOf("div#profile h1", "h1.mt", "div.side h2", "#profile h2")
            .firstNotNullOfOrNull { sel ->
                doc.selectFirst(sel)?.text()?.replace("\u00A0", " ")
                    ?.substringBefore("所屬")?.substringBefore("所属")?.trim()?.takeIf(::isValidUsername)
            }

        val username = if (isViewingOtherUser) {
            cleanSpaceUsername
                ?: fallbackSession?.username?.takeIf(::isValidUsername)
                ?: headingUsername
                ?: return null
        } else {
            cleanSpaceUsername
                ?: fallbackSession?.username?.takeIf(::isValidUsername)
                ?: base?.username?.takeIf(::isValidUsername)
                ?: headingUsername
                ?: return null
        }

        val uid = if (isViewingOtherUser) {
            fallbackSession?.uid?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("#module_userinfo a[href*=uid=], #profile a[href*=uid=]")?.attr("href")?.let(::extractUid)
        } else {
            base?.uid?.takeIf { it.isNotBlank() }
                ?: fallbackSession?.uid?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("a[href*=space][href*=uid=]")?.attr("href")?.let(::extractUid)
        }

        val avatar = extractSpaceAvatarUrl(doc)
        val onlineStatus = toSimplifiedUiText(doc.selectFirst("#module_userinfo .status span")?.text()?.trim().orEmpty())

        // Collect structured key-value rows from desktop Discuz! viewpro / memcp tables (both th+td and td+td) & <dl> lists
        val rawPairs = mutableListOf<Pair<String, String>>()
        doc.select("table tr").forEach { tr ->
            val ths = tr.select("> th")
            val tds = tr.select("> td")
            if (ths.isNotEmpty() && tds.isNotEmpty()) {
                for (i in 0 until minOf(ths.size, tds.size)) {
                    val k = ths[i].text().replace("\u00A0", " ").trim().trimEnd(':', '：')
                    val v = tds[i].text().replace("\u00A0", " ").trim()
                    if (k.isNotBlank() && k.length <= 16 && v.isNotBlank() && v.length <= 120) {
                        rawPairs.add(k to v)
                    }
                }
            } else if (ths.isEmpty() && tds.size >= 2) {
                if (tds.size % 2 == 0) {
                    var i = 0
                    while (i + 1 < tds.size) {
                        val k = tds[i].text().replace("\u00A0", " ").trim().trimEnd(':', '：')
                        val v = tds[i + 1].text().replace("\u00A0", " ").trim()
                        if (k.isNotBlank() && k.length <= 16 && v.isNotBlank() && v.length <= 120) {
                            rawPairs.add(k to v)
                        }
                        i += 2
                    }
                } else {
                    // Handle 3-column Discuz! layout rows (label td + value td + trailing spacer/action td)
                    val k = tds[0].text().replace("\u00A0", " ").trim().trimEnd(':', '：')
                    val v = tds[1].text().replace("\u00A0", " ").trim()
                    if (k.isNotBlank() && k.length <= 16 && v.isNotBlank() && v.length <= 120) {
                        rawPairs.add(k to v)
                    }
                }
            }
        }
        doc.select("dl").forEach { dl ->
            val dts = dl.select("> dt")
            val dds = dl.select("> dd")
            for (i in 0 until minOf(dts.size, dds.size)) {
                val k = dts[i].text().replace("\u00A0", " ").trim().trimEnd(':', '：')
                val v = dds[i].text().replace("\u00A0", " ").trim()
                if (k.isNotBlank() && k.length <= 16 && v.isNotBlank() && v.length <= 120) {
                    rawPairs.add(k to v)
                }
            }
        }

        fun cleanGroupValue(v: String): String {
            return v.replace("\u00A0", " ")
                .replace(Regex("""\s*(?:有效期至|到期时间|到期時間).*$"""), "")
                .trim()
        }

        fun isValidGroupValue(v: String): Boolean {
            val t = cleanGroupValue(v)
            if (t.isBlank() || t.length > 24) return false
            val bad = listOf("收费", "收費", "先令", "购买", "購買", "加入", "切换", "切換", "升级", "升級", "权限", "權限", "模载", "模載")
            if (bad.any { t.contains(it) }) return false
            if (Regex("""^\d+\s""").containsMatchIn(t)) return false
            return true
        }

        val exactGroupKeys = setOf("用户组", "用戶組", "当前用户组", "當前用戶組", "会员级别", "會員級別", "级别", "級別", "头衔", "頭銜")
        var group = rawPairs.firstOrNull { (k, v) ->
            k in exactGroupKeys && isValidGroupValue(v)
        }?.second?.let(::cleanGroupValue).orEmpty()
        if (group.isBlank() && isValidGroupValue(embeddedGroupFromName)) {
            group = embeddedGroupFromName
        }
        if (group.isBlank()) {
            group = doc.select("li, p")
                .firstNotNullOfOrNull { el ->
                    val t = el.text().replace("\u00A0", " ").trim()
                    val m = Regex("""^(?:当前|當前|会员|會員)?(?:用户组|用戶組|级别|級別)\s*[:：]\s*([^\s,;，；]{1,18})""").find(t)
                    m?.groupValues?.getOrNull(1)?.trim()?.takeIf(::isValidGroupValue)
                }
                .orEmpty()
        }

        val customTitle = rawPairs.firstOrNull { (k, v) ->
            (k.contains("自定义头衔") || k.contains("自定義頭銜") || k.contains("管理头衔") || k.contains("管理頭銜")) && isValidGroupValue(v)
        }?.second.orEmpty()

        fun canonicalCreditLabel(raw: String): String = when (raw.trim().trimEnd(':', '：')) {
            "積分", "积分" -> "积分"
            "下載積分", "下载积分" -> "下载积分"
            "模載通匯", "模载通汇" -> "模载通汇"
            "模匯", "模汇" -> "模汇"
            "模載幣", "模载币" -> "模载币"
            "威望" -> "威望"
            "金錢", "金钱" -> "金钱"
            "貢獻", "贡献" -> "贡献"
            "主題", "主题", "主题数", "主題數" -> "主题"
            "帖子", "帖數", "帖数", "帖子總數", "帖子总数", "发帖数", "發帖數" -> "帖子"
            "精華", "精华", "精华帖", "精華帖" -> "精华"
            "閱讀權限", "阅读权限" -> "阅读权限"
            else -> raw.trim().trimEnd(':', '：')
        }

        // Longest labels first so `下载积分` matches before `积分`
        val creditLabels = listOf(
            "下载积分", "下載積分", "模载通汇", "模載通匯", "帖子总数", "帖子總數", "阅读权限", "閱讀權限",
            "模载币", "模載幣", "模汇", "模匯", "威望", "金钱", "金錢", "贡献", "貢獻",
            "积分", "積分", "主题", "主題", "帖子", "精华", "精華"
        )
        val credits = mutableListOf<Pair<String, String>>()
        fun addCredit(label: String, value: String) {
            val normLabel = canonicalCreditLabel(label)
            val cleanVal = value.trim()
            if (normLabel.isBlank() || cleanVal.isBlank()) return
            if (credits.none { it.first == normLabel }) {
                credits.add(normLabel to cleanVal)
            }
        }
        // Prefer structured table/<dl> pairs first
        rawPairs.forEach { (k, v) ->
            val matchedKey = creditLabels.firstOrNull { k == it }
            if (matchedKey != null && Regex("""[+-]?\d""").containsMatchIn(v)) {
                addCredit(matchedKey, v.take(24))
            }
        }
        // Fallback regex scan across <li>, <td>, <tr>, <dd>, <p> with negative lookbehind so `下载积分` never triggers `积分`
        doc.select("li, td, tr, dd, p").forEach { el ->
            val text = el.text().replace("\u00A0", " ").trim()
            if (text.length > 260) return@forEach
            for (k in creditLabels) {
                val m = Regex("""(?<![\u4e00-\u9fa5])$k\s*[:：]?\s*([+-]?\d[\d.,]*(?:\s*(?:分|先令|个|個|次|篇))?)""").find(text)
                if (m != null) {
                    addCredit(k, toSimplifiedUiText(m.groupValues[1].trim()))
                }
            }
        }

        // Desktop profile details (registration date, last visit, online time, bio fields, etc.)
        val detailKeywords = listOf(
            "UID", "会员编号", "會員編號", "注册日期", "註冊日期", "上次访问", "上次訪問",
            "最后登录", "最後登錄", "最后发表", "最後發表", "在线时间", "在線時間",
            "页面访问量", "頁面訪問量", "空間訪問量", "空间访问量",
            "发帖数级别", "發帖數級別", "平均每日发帖", "平均每日發帖",
            "性别", "性別", "生日", "来自", "來自", "个人主页", "個人主頁", "QQ", "昵称", "暱稱"
        )
        val profileDetails = mutableListOf<Pair<String, String>>()
        fun canonicalDetailLabel(raw: String): String = when (raw.trim().trimEnd(':', '：')) {
            "會員編號", "会员编号", "UID" -> "会员编号"
            "註冊日期", "注册日期" -> "注册日期"
            "上次訪問", "上次访问" -> "上次访问"
            "最後登錄", "最后登录" -> "最后登录"
            "最後發表", "最后发表" -> "最后发表"
            "在線時間", "在线时间" -> "在线时间"
            "空間訪問量", "空间访问量", "页面访问量", "頁面訪問量" -> "页面访问量"
            "發帖數級別", "发帖数级别" -> "发帖数级别"
            "性別", "性别" -> "性别"
            "來自", "来自" -> "来自"
            "個人主頁", "个人主页" -> "个人主页"
            else -> raw.trim().trimEnd(':', '：')
        }
        fun addDetail(k: String, v: String) {
            val ck = canonicalDetailLabel(k)
            val cv = v.trim()
            if (ck.isBlank() || cv.isBlank() || cv == "-" || cv == "保密") return
            if (profileDetails.none { it.first == ck }) {
                profileDetails.add(ck to cv)
            }
        }
        rawPairs.forEach { (k, v) ->
            if (detailKeywords.any { k.equals(it, true) || k.contains(it) }) {
                addDetail(k, v)
            }
        }
        // Fallback scan for inline `注册日期: 2021-5-12` in <li>/<p>/<td>/<tr>
        doc.select("li, p, td, tr").forEach { el ->
            val text = el.text().replace("\u00A0", " ").trim()
            if (text.length > 140) return@forEach
            val m = Regex("""(注册日期|註冊日期|上次访问|上次訪問|最后发表|最後發表|在线时间|在線時間|页面访问量|頁面訪問量|发帖数级别|發帖數級別)\s*[:：]\s*([^\s,;，；]+(?:\s+\d{1,2}:\d{2}|\s*小[时時])?)""").find(text)
            if (m != null) {
                addDetail(m.groupValues[1], m.groupValues[2])
            }
        }
        if (uid != null && profileDetails.none { it.first == "会员编号" }) {
            profileDetails.add(0, "会员编号" to uid)
        }

        // Medals on desktop viewpro / memcp (both explicit medal rows and img[src*=medal])
        val medals = mutableListOf<UserMedal>()
        fun addMedalImg(img: Element) {
            val src = img.attr("data-src").ifBlank { img.attr("src") }.trim()
            if (src.isBlank() || src.contains("star_level", true) || src.contains("online_", true) || src.contains("sendmail", true)) return
            val resolved = resolveUrl(src)
            val title = img.attr("alt").ifBlank { img.attr("title") }.trim().ifBlank { "勋章" }
            if (medals.none { it.iconUrl == resolved }) {
                medals.add(UserMedal(iconUrl = resolved, title = title))
            }
        }
        doc.select("table tr").forEach { tr ->
            val cells = tr.select("> th, > td")
            if (cells.size >= 2) {
                val label = cells[0].text().replace("\u00A0", " ").trim().trimEnd(':', '：')
                if (label == "勋章" || label == "勳章") {
                    cells[1].select("img").forEach(::addMedalImg)
                }
            }
        }
        doc.select("img[src*=medal], div.scrolling img, td img[src*=images/common/]").forEach { img ->
            val src = img.attr("data-src").ifBlank { img.attr("src") }.trim()
            if (!src.contains("medal", true) && img.closest("div.scrolling") == null) return@forEach
            addMedalImg(img)
        }

        // Signature / self-introduction
        val signature = rawPairs.firstOrNull { (k, _) ->
            k.contains("签名") || k.contains("簽名") || k.contains("自我介绍") || k.contains("自我介紹")
        }?.second?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("div.sign, div#signature")?.text()?.trim().orEmpty()

        // Recent threads / blogs on personal space (`#module_myblogs`)
        val recentPosts = mutableListOf<UserThreadRecord>()
        val blogContainer = doc.selectFirst("#module_myblogs")
        if (blogContainer != null) {
            val subjects = blogContainer.select("div.center_subject")
            val metas = blogContainer.select("div.center_lastpost")
            for (i in subjects.indices) {
                val link = subjects[i].selectFirst("a[href*=tid=]") ?: continue
                val tid = extractTid(link.attr("href")) ?: continue
                val title = link.text().trim()
                if (title.isBlank()) continue
                val meta = metas.getOrNull(i)
                val forumName = meta?.selectFirst("a[href*=forumdisplay]")?.text()?.trim().orEmpty()
                val time = Regex("""\d{4}-\d{1,2}-\d{1,2}""").find(meta?.text().orEmpty())?.value.orEmpty()
                recentPosts.add(UserThreadRecord(tid = tid, title = title, forumName = forumName, postTime = time))
            }
        }

        return AuthSession(
            username = username,
            uid = uid,
            avatarUrl = avatar ?: base?.avatarUrl ?: fallbackSession?.avatarUrl,
            userGroup = toSimplifiedUiText(group.ifBlank { base?.userGroup.orEmpty().ifBlank { fallbackSession?.userGroup.orEmpty() } }),
            customTitle = toSimplifiedUiText(customTitle.ifBlank { fallbackSession?.customTitle.orEmpty() }),
            onlineStatus = toSimplifiedUiText(onlineStatus.ifBlank { fallbackSession?.onlineStatus.orEmpty() }),
            creditsSummary = credits.take(10).ifEmpty { fallbackSession?.creditsSummary.orEmpty() }
                .map { (k, v) -> toSimplifiedUiText(k) to toSimplifiedUiText(v) },
            profileDetails = profileDetails.take(12).ifEmpty { fallbackSession?.profileDetails.orEmpty() }
                .map { (k, v) -> toSimplifiedUiText(k) to toSimplifiedUiText(v) },
            medals = medals.ifEmpty { fallbackSession?.medals.orEmpty() },
            signature = signature.ifBlank { fallbackSession?.signature.orEmpty() },
            recentPosts = recentPosts.distinctBy { it.tid }.take(8).ifEmpty { fallbackSession?.recentPosts.orEmpty() },
            unreadPmCount = base?.unreadPmCount ?: fallbackSession?.unreadPmCount ?: 0
        )
    }

    fun parseUserThreadRecords(html: String) = parseUserThreadRecords(Jsoup.parse(html))

    private fun parseUserThreadRecords(doc: Document): List<UserThreadRecord> {
        return doc.select("table tr").mapNotNull { row ->
            val link = row.selectFirst("a[href*=viewthread]") ?: return@mapNotNull null
            val tid = extractTid(link.attr("href")) ?: return@mapNotNull null
            val title = link.text().trim()
            if (title.isBlank()) return@mapNotNull null
            val forum = row.selectFirst("a[href*=forumdisplay]")?.text()?.trim().orEmpty()
            val time = Regex("""\d{4}-\d{1,2}-\d{1,2}(?:\s+\d{1,2}:\d{2})?""").find(row.text())?.value.orEmpty()
            UserThreadRecord(tid = tid, title = title, forumName = forum, postTime = time)
        }.distinctBy { it.tid }
    }

    fun nextPmPage(html: String, page: Int): Int? {
        val doc = Jsoup.parse(html)
        val next = doc.select("div.pages a[href], .pagination a[href]").any {
            pageRegex.find(it.attr("href"))?.groupValues?.get(1)?.toIntOrNull()?.let { n -> n > page } == true
        }
        return if (next) page + 1 else null
    }

    private val pmBold = Regex("""font-weight\s*:\s*(?:bold|[7-9]00)\b""", RegexOption.IGNORE_CASE)

    fun parsePmList(html: String, isSentFolder: Boolean = false): List<PmItem> {
        val doc = Jsoup.parse(html)
        val items = mutableListOf<PmItem>()
        val pmidRegex = Regex("""pmid=(\d+)""", RegexOption.IGNORE_CASE)
        for (row in doc.select("table#pmlist tbody tr[id^=pmrow_], table tr, ul.pm_list li, div.pm_list li")) {
            val link = row.selectFirst("a[id^=pm_view_]") ?: row.selectFirst("a[href*=action=view]")
                ?: row.selectFirst("a[href*=pmid=]") ?: continue
            val subject = link.text().trim()
            if (subject.isBlank() || subject in setOf("发私信", "发送", "删除", "返回", "發短消息")) continue
            val senderLink = row.selectFirst("a[href*=space], td.user a, cite a[href*=uid=]")
            val sender = senderLink?.text()?.trim().orEmpty().ifBlank { "系统通知" }
            val senderUid = extractUid(senderLink?.attr("href")) ?: extractUid(link.attr("href"))
            val href = link.attr("href")
            val pmid = row.id().removePrefix("pmrow_").toLongOrNull()
                ?: link.id().removePrefix("pm_view_").toLongOrNull()
                ?: pmidRegex.find(href)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: 0L

            // 1. Prefer explicit avatar <img> inside the row (excluding small status icons)
            val rawRowAvatar = row.select("img").firstOrNull { img ->
                val src = (img.attr("data-src").ifBlank { img.attr("src") }).lowercase()
                src.contains("customavatars") || src.contains("avatar") || src.contains("attachments/")
            }?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }
            }?.takeIf { it.isNotBlank() }?.let(resolveUrl)

            // 2. Fallback to Vefans standard customavatars/{uid}.png -> .jpg -> .gif
            val uidCandidates = if (!senderUid.isNullOrBlank()) {
                listOf(
                    resolveUrl("customavatars/$senderUid.png"),
                    resolveUrl("customavatars/$senderUid.jpg"),
                    resolveUrl("customavatars/$senderUid.gif")
                )
            } else {
                emptyList()
            }
            val primaryAvatar = rawRowAvatar ?: uidCandidates.firstOrNull()
            val fallbacks = if (rawRowAvatar != null) uidCandidates else uidCandidates.drop(1)

            val time = Regex("""\d{4}-\d{1,2}-\d{1,2}(?:\s+\d{1,2}:\d{2})?""").find(row.text())?.value.orEmpty()
            val status = row.select("img").map {
                it.attr("src").substringBefore('?').substringAfterLast('/').substringBeforeLast('.').lowercase()
            }
            val unread = row.hasClass("new") || row.hasClass("unread") || row.hasClass("pm_new") ||
                row.selectFirst(".unread, .pm_new, .newpm, .pm_unread, td.new, a.new, img[alt*=未读], img[alt*=未讀], img[title*=未读], img[title*=未讀]") != null ||
                status.any { it in setOf("pm_unread", "pmunread", "pm_new", "newpm", "new_pm", "new", "unread") }
            val read = !unread && (row.hasClass("read") || row.hasClass("pm_read") ||
                status.any { it in setOf("pm_read", "pmread", "read") } ||
                row.selectFirst(".pm_read, img[alt*=已读], img[alt*=已讀], img[title*=已读], img[title*=已讀]") != null)
            val bold = link.closest("strong, b, .bold") != null || link.selectFirst("strong, b") != null ||
                listOfNotNull(row, link.parent(), link).any { pmBold.containsMatchIn(it.attr("style")) }
            val isUnread = !isSentFolder && (unread || (!read && bold))
            val uniqueId = if (pmid > 0L) "${if (isSentFolder) "s" else "r"}_$pmid" else "${if (isSentFolder) "s" else "r"}_${href.hashCode()}"
            items.add(
                PmItem(
                    id = uniqueId,
                    sender = sender,
                    senderUid = senderUid,
                    avatarUrl = primaryAvatar,
                    fallbackAvatarUrls = fallbacks,
                    subject = subject,
                    preview = sequenceOf(
                        link.attr("data-preview"), row.attr("data-preview"),
                        row.selectFirst(".pm_preview, .pm-preview, .pmmessage, [id^=pm_content_]")?.text().orEmpty()
                    ).firstOrNull { it.isNotBlank() && it.trim() != subject }
                        ?.let { stripDiscuzPmOriginalQuote(decodeNotifB64IfPresent(it.trim())) }.orEmpty(),
                    time = time,
                    isUnread = isUnread,
                    explicitlyRead = read,
                    detailUrl = resolveUrl(
                        if (pmid > 0 && !pmidRegex.containsMatchIn(href) && link.id().startsWith("pm_view_"))
                            "pm.php?action=view&pmid=$pmid" else href
                    ),
                    pmid = pmid,
                    isFromMe = isSentFolder
                )
            )
        }
        return items.distinctBy { it.id }
    }

    /**
     * Extracts the full message body text from `pm.php?action=view&folder=...&pmid=...`.
     */
    fun parsePmDetailBody(html: String): String {
        val unwrapped = Regex("""<!\[CDATA\[(.*?)]]>""", setOf(RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1) ?: html
        val doc = parseCleanDoc(unwrapped)
        val bodyEl = doc.selectFirst("div.pmmessage, td.pmmessage, div.t_msgfont, div#pm_content, div.postmessage")
            ?: doc.selectFirst("table.pm_view td:not(.selector)")
        if (bodyEl != null) {
            bodyEl.select("script, style, div.pm_actions, p.pm_action").remove()
            // Remove Discuz auto-appended quote block when replying to a PM, preserving fallback if body is empty
            val cleanedEl = bodyEl.clone()
            cleanedEl.select("div.quote, blockquote").remove()
            val cleanedRaw = decodeNotifB64IfPresent(normalizePmBodyText(cleanedEl.wholeText()))
            val stripped = stripDiscuzPmOriginalQuote(cleanedRaw)
            if (stripped.isNotBlank()) return stripped
            val fallback = stripDiscuzPmOriginalQuote(decodeNotifB64IfPresent(normalizePmBodyText(bodyEl.wholeText())))
            if (fallback.isNotBlank()) return fallback
        }
        return ""
    }

    private fun decodeNotifB64IfPresent(text: String): String {
        val marker = "NOTIF_B64:"
        val idx = text.indexOf(marker)
        if (idx < 0) return text
        val prefix = text.substring(0, idx).trim()
        val after = text.substring(idx + marker.length)
        val b64Clean = Regex("""[A-Za-z0-9+/=\s]+""").find(after)?.value
            ?.replace(Regex("""\s+"""), "")
            .orEmpty()
        if (b64Clean.length < 16) return text
        val decodedHtml = runCatching {
            String(java.util.Base64.getMimeDecoder().decode(b64Clean), Charsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return text

        val frag = Jsoup.parseBodyFragment(decodedHtml)
        frag.select("script, style").remove()
        frag.select("br").before("\n")
        frag.select("p, div").after("\n")
        val decodedText = frag.body().wholeText()
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
        if (decodedText.isBlank()) return text
        return if (prefix.isNotBlank()) "$prefix\n$decodedText" else decodedText
    }

    private fun normalizePmBodyText(raw: String): String =
        raw.replace("\r\n", "\n")
            .lines()
            .map { it.trimEnd() }
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }
            .joinToString("\n")
            .trim()

    private fun stripDiscuzPmOriginalQuote(text: String): String {
        val cutOriginal = Regex("""\s*(?:原始短消息|原始短訊息)\s*[:：][\s\S]*$""")
            .replace(text, "")
            .trim()
        val cutQuoteBox = Regex("""\s*引用框\s*[:：][\s\S]*$""")
            .replace(cutOriginal, "")
            .trim()
        return cutQuoteBox.ifBlank { text }
    }

    fun parseAvatarFromSpaceHtml(html: String): String? {
        val doc = Jsoup.parse(html)
        return extractSpaceAvatarUrl(doc)
    }

    fun parseNewThreadFormMeta(html: String, fid: String, poll: Boolean = false): NewThreadFormMeta {
        val doc = Jsoup.parse(html)
        val form = doc.selectFirst("form#postform, form[action*=post]")
        val formHash = form?.selectFirst("input[name=formhash]")?.attr("value") ?: extractFormHash(doc).orEmpty()
        val action = form?.attr("action")?.takeIf { it.isNotBlank() }?.let(resolveUrl)
            ?: resolveUrl("post.php?action=newthread&fid=$fid&topicsubmit=yes")
        val forumName = doc.select("#nav a[href*=forumdisplay]").lastOrNull()?.text()?.trim() ?: "板块 #$fid"
        val types = doc.select("select[name=typeid] option").mapNotNull { opt ->
            val v = opt.attr("value").trim()
            val t = opt.text().trim()
            if (v.isNotBlank() && v != "0" && t.isNotBlank()) ThreadTypeFilter(v, t) else null
        }
        val postTime = form?.selectFirst("input[name=posttime]")?.attr("value").orEmpty()
        val uid = form?.selectFirst("input[name=uid]")?.attr("value").orEmpty()
        val hash = form?.selectFirst("input[name=hash]")?.attr("value").orEmpty()

        val canUploadAttach = form?.selectFirst("input[name='attach[]'], #attachbody") != null
        val hasAttachPerm = form?.selectFirst("[name='attachperm[]']") != null
        val hasAttachPrice = form?.selectFirst("[name='attachprice[]']") != null
        val hasReadPerm = form?.selectFirst("[name=readperm]") != null
        val hasPrice = form?.selectFirst("[name=price]") != null
        val hasTags = form?.selectFirst("[name=tags]") != null
        val hasEmailNotify = form?.selectFirst("input[name=emailnotify]") != null
        val hasAddToBlog = form?.selectFirst("input[name=addtoblog]") != null
        val hasAnonymous = form?.selectFirst("input[name=isanonymous]") != null
        val defaultUseSig = form?.selectFirst("input[name=usesig]")?.hasAttr("checked") ?: true

        val formText = form?.text().orEmpty()
        val maxAttachSizeKb = Regex("""文件尺寸[:：]?\s*小[于於]\s*(\d+(?:\.\d+)?)\s*kb""", RegexOption.IGNORE_CASE)
            .find(formText)?.groupValues?.get(1)?.toDoubleOrNull()?.let { kotlin.math.round(it).toInt() }
        val allowedAttachExts = Regex("""可用[扩擴]展名[:：]\s*([a-zA-Z0-9,\s]+)""")
            .find(formText)?.groupValues?.get(1)
            ?.split(',')
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotEmpty() && it.length <= 8 }
            .orEmpty()
        val maxPrice = form?.selectFirst("[name=price]")?.parent()?.text()?.let { text ->
            Regex("""最高\s*(\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        }

        return NewThreadFormMeta(
            pollFields = if (poll && form != null) pollFields(form) else null,
            fid = fid,
            forumName = forumName,
            formHash = formHash,
            actionUrl = action,
            typeOptions = types,
            canUploadAttach = canUploadAttach,
            postTime = postTime,
            uid = uid,
            hash = hash,
            hasAttachPerm = hasAttachPerm,
            hasAttachPrice = hasAttachPrice,
            hasReadPerm = hasReadPerm,
            hasPrice = hasPrice,
            hasTags = hasTags,
            hasEmailNotify = hasEmailNotify,
            hasAddToBlog = hasAddToBlog,
            hasAnonymous = hasAnonymous,
            defaultUseSig = defaultUseSig,
            maxAttachSizeKb = maxAttachSizeKb,
            allowedAttachExts = allowedAttachExts,
            maxPrice = maxPrice
        )
    }

    fun parseChatRoomHtml(html: String, currentUsername: String?): ChatRoomState {
        val trimmed = html.trim()
        if (trimmed.isEmpty()) {
            return ChatRoomState(
                messages = emptyList(),
                statusNote = "聊天室暂时很安静，发一条消息打个招呼吧",
                requiresLogin = currentUsername.isNullOrBlank(),
                requiresLoginToSend = currentUsername.isNullOrBlank()
            )
        }

        // Exact live response from chat_ajax.php when unauthenticated: "请先登录"
        if (trimmed.length < 80 && (trimmed.contains("请先登录") || trimmed.contains("請先登錄") || trimmed.contains("未登录"))) {
            return ChatRoomState(
                messages = emptyList(),
                statusNote = "原站在线聊天室需要先登录模载账号才能查看实时消息与发言。",
                requiresLogin = true,
                requiresLoginToSend = true
            )
        }

        val doc = Jsoup.parseBodyFragment(trimmed)
        val body = doc.body()
        val formHash = extractFormHash(doc)
        val messages = mutableListOf<ChatMessage>()

        // Candidate message containers returned by chat_ajax.php
        val blockElements: List<Element> = run {
            val direct = body.children().filter { el ->
                el.tagName().lowercase() in setOf("div", "p", "li", "tr") &&
                    (el.text().isNotBlank() || el.select("img").isNotEmpty())
            }
            if (direct.isNotEmpty()) {
                direct
            } else {
                // Fallback: split <br>-delimited HTML lines into synthetic <div> elements
                trimmed.split(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { Jsoup.parseBodyFragment(it).body() }
            }
        }

        val timeRegex = Regex(
            """(?:\d{4}[-/年]\d{1,2}[-/月]\d{1,2}日?\s+|\d{1,2}[-/月]\d{1,2}日?\s+|(?:今天|昨天|前天)\s*)?\d{1,2}:\d{2}(?::\d{2})?|(?:刚刚|\d+\s*(?:秒|分钟|小时)前)"""
        )

        val occurrences = mutableMapOf<String, Int>()
        for (rawEl in blockElements) {
            val el = rawEl.clone()

            // Extract timestamp early (from explicit tags, attributes, raw text before stripping controls, or JS params)
            var extractedTime = el.selectFirst(".time, .chat-time, .timestamp, time, small, em, i")
                ?.let { tEl ->
                    val candidate = tEl.text().trim()
                    val m = timeRegex.find(candidate)
                    if (m != null) {
                        tEl.remove()
                        m.value
                    } else null
                }.orEmpty()

            if (extractedTime.isBlank()) {
                val attrSource = buildList {
                    add(el.attr("data-time"))
                    add(el.attr("data-timestamp"))
                    add(el.attr("title"))
                    el.select("[title], [data-time], [data-timestamp]").forEach { node ->
                        add(node.attr("data-time"))
                        add(node.attr("data-timestamp"))
                        add(node.attr("title"))
                    }
                }.firstOrNull { it.isNotBlank() && (timeRegex.containsMatchIn(it) || it.trim().matches(Regex("""\d{10,13}"""))) }
                if (!attrSource.isNullOrBlank()) {
                    val trimmedAttr = attrSource.trim()
                    extractedTime = timeRegex.find(trimmedAttr)?.value ?: run {
                        val epoch = trimmedAttr.toLongOrNull()
                        if (epoch != null) {
                            val ms = if (epoch < 100_000_000_000L) epoch * 1000L else epoch
                            java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date(ms))
                        } else ""
                    }
                }
            }

            if (extractedTime.isBlank()) {
                // Check full raw text BEFORE removing buttons/user tags (in case time is inside them)
                extractedTime = timeRegex.find(rawEl.text())?.value.orEmpty()
            }

            if (extractedTime.isBlank()) {
                // Last resort: check raw outerHtml (e.g., onclick="quoteMsg(...)" or data attributes), ignoring URLs
                val htmlNoUrls = rawEl.outerHtml().replace(Regex("""https?://[^\s"'<>]+"""), "")
                extractedTime = Regex("""\d{4}[-/]\d{1,2}[-/]\d{1,2}\s+\d{1,2}:\d{2}(?::\d{2})?|\d{1,2}[-/]\d{1,2}\s+\d{1,2}:\d{2}""")
                    .find(htmlNoUrls)?.value.orEmpty()
            }

            // Extract uid from onclick="quoteMsg('Author|123456: ...')" before stripping action buttons
            val quoteMsgOnclick = el.selectFirst("[onclick*=quoteMsg]")?.attr("onclick").orEmpty()
            val quoteMsgUid = Regex("""quoteMsg\(\s*['"][^|'"]+\|(\d+)\s*:""").find(quoteMsgOnclick)?.groupValues?.getOrNull(1)

            // Remove interactive action buttons like quoteMsg / deleteMsg controls
            el.select("button, a[onclick*=quoteMsg], a[onclick*=deleteMsg], span[onclick*=quoteMsg], span[onclick*=deleteMsg]").remove()

            // Extract quote block BEFORE extracting main body images so quoted images stay in quoteImageUrl
            var quoteText: String? = null
            var quoteImageUrl: String? = null
            val quoteEl = el.selectFirst(".quote, blockquote, .chat-quote")
                ?: el.select("div").firstOrNull { div ->
                    div != el && (
                        div.attr("style").contains("quotebg", ignoreCase = true) ||
                            div.attr("style").contains("quotesolid", ignoreCase = true) ||
                            div.attr("style").contains("border-left", ignoreCase = true)
                        )
                }
            if (quoteEl != null) {
                quoteEl.selectFirst("img")?.let { qImg ->
                    val rawSrc = qImg.attr("data-src").ifBlank { qImg.attr("src") }.trim()
                    if (rawSrc.isNotBlank() && !rawSrc.contains("smilies", ignoreCase = true)) {
                        quoteImageUrl = resolveUrl(rawSrc)
                    }
                    qImg.remove()
                }
                val rawQuote = quoteEl.text().trim()
                val cleanedQuote = rawQuote.replace(Regex("""^([^:：\s|]{1,32})\|\d+(\s*[:：])"""), "$1$2")
                quoteText = cleanedQuote.takeIf { it.isNotBlank() }
                quoteEl.remove()
            }

            // Extract images vs smilies
            val imageUrls = mutableListOf<String>()
            val smileyUrls = mutableListOf<String>()
            var explicitAvatar: String? = null

            el.select("img").forEach { img ->
                val rawSrc = img.attr("data-src").ifBlank { img.attr("src") }.trim()
                if (rawSrc.isNotBlank()) {
                    val resolved = resolveUrl(rawSrc)
                    when {
                        rawSrc.contains("customavatars", ignoreCase = true) || rawSrc.contains("avatar", ignoreCase = true) -> {
                            if (explicitAvatar == null) explicitAvatar = resolved
                        }
                        rawSrc.contains("smilies", ignoreCase = true) -> {
                            smileyUrls.add(resolved)
                        }
                        else -> {
                            imageUrls.add(resolved)
                        }
                    }
                }
                img.remove()
            }

            // Extract author & uid (handles <a>, <strong>/<b>, styled <span>/<font>, `Name: msg`, `Name msg`, or solo name before image/smiley)
            val userAnchor = el.selectFirst("a[href*=space], a[href*=uid=]")
            val explicitUserTag = userAnchor ?: el.selectFirst(".author, .user, .username, strong, b")
            val uid = extractUid(userAnchor?.attr("href")) ?: quoteMsgUid
            var author = explicitUserTag?.text()?.trim()?.removeSuffix(":")?.removeSuffix("：").orEmpty()
            if (explicitUserTag != null && author.isNotBlank()) {
                explicitUserTag.remove()
            }

            // If no explicit tag, inspect leading child <span>/<font> elements (skipping pure timestamps/controls)
            if (author.isBlank()) {
                val candidateSpan = el.select("span, font").firstOrNull { sp ->
                    val t = sp.text().trim()
                    t.length in 1..28 &&
                        !timeRegex.matches(t.removeSurrounding("[", "]").removeSurrounding("(", ")")) &&
                        t !in setOf("引用", "删除", "×", "[引用]", "[删除]") &&
                        !sp.hasClass("quote") &&
                        sp.select("img").isEmpty()
                }
                if (candidateSpan != null) {
                    val spanText = candidateSpan.text().trim().removeSuffix(":").removeSuffix("：")
                    // Only treat as author if it's a compact username-like token (not a full long sentence)
                    if (spanText.isNotBlank() && !spanText.contains("\n") && spanText.length <= 24) {
                        author = spanText
                        candidateSpan.remove()
                    }
                }
            }

            var remaining = el.text().trim()

            // Extract timestamp (prefer early attribute/tag match, fallback to inline text)
            val timeMatch = timeRegex.find(remaining)
            val timestamp = extractedTime.ifBlank { timeMatch?.value.orEmpty() }
            if (timeMatch != null) {
                remaining = remaining.replaceFirst(timeMatch.value, "").trim()
                    .removePrefix("[").removePrefix("]").removePrefix("(").removePrefix(")").trim()
            }

            // Fallback text-based author extraction when chat_ajax.php outputs plain `username message` or `username` + image
            if (author.isBlank() && remaining.isNotBlank()) {
                val colonMatch = Regex("""^([^\s:：\[\]()]{1,24})\s*[:：]\s*(.*)$""").find(remaining)
                if (colonMatch != null) {
                    author = colonMatch.groupValues[1].trim()
                    remaining = colonMatch.groupValues[2].trim()
                } else if (!remaining.contains(" ") && remaining.length <= 24 && (imageUrls.isNotEmpty() || smileyUrls.isNotEmpty())) {
                    // Image-only or smiley-only message where only the username precedes the media (e.g. `buctsxk` + <img>)
                    author = remaining
                    remaining = ""
                } else {
                    val spaceMatch = Regex("""^([^\s:：\[\]()]{1,24})\s+(.+)$""").find(remaining)
                    if (spaceMatch != null) {
                        author = spaceMatch.groupValues[1].trim()
                        remaining = spaceMatch.groupValues[2].trim()
                    }
                }
            }

            // Clean leading colons / brackets left after removing author/time
            remaining = remaining.trimStart(':', '：', '-', ' ', ']', ')').trim()

            // Parse inline [quote]...[/quote] if server didn't render HTML quote
            val inlineQuote = Regex("""\[quote](.*?)\[/quote]""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(remaining)
            if (inlineQuote != null && quoteText == null) {
                var rawInline = inlineQuote.groupValues[1].trim()
                val imgTag = Regex("""\[img](.*?)\[/img]""", RegexOption.IGNORE_CASE).find(rawInline)
                if (imgTag != null) {
                    val imgSrc = imgTag.groupValues[1].trim()
                    if (imgSrc.isNotBlank() && quoteImageUrl == null) {
                        quoteImageUrl = resolveUrl(imgSrc)
                    }
                    rawInline = rawInline.replace(imgTag.value, "[图片]").trim()
                }
                quoteText = rawInline.replace(Regex("""^([^:：\s|]{1,32})\|\d+(\s*[:：])"""), "$1$2")
                    .takeIf { it.isNotBlank() }
                remaining = remaining.replace(inlineQuote.value, "").trim()
            }

            // If quote references [图片] / [圖片] without an embedded URL, resolve from the quoted author's latest prior image message
            if (quoteImageUrl == null && !quoteText.isNullOrBlank() && (quoteText.contains("[图片]") || quoteText.contains("[圖片]"))) {
                val quotedAuthor = Regex("""^([^:：\s|]{1,32})\s*[:：]""").find(quoteText)?.groupValues?.getOrNull(1)?.trim()
                if (!quotedAuthor.isNullOrBlank()) {
                    quoteImageUrl = messages.lastOrNull { prev ->
                        prev.author.equals(quotedAuthor, ignoreCase = true) && prev.imageUrls.isNotEmpty()
                    }?.imageUrls?.firstOrNull()
                }
            }

            if (remaining.isBlank() && imageUrls.isEmpty() && smileyUrls.isEmpty() && quoteText.isNullOrBlank()) {
                continue
            }

            val uidCandidates = if (!uid.isNullOrBlank()) {
                listOf(
                    resolveUrl("customavatars/$uid.png"),
                    resolveUrl("customavatars/$uid.jpg"),
                    resolveUrl("customavatars/$uid.gif")
                )
            } else {
                emptyList()
            }
            val primaryAvatar = explicitAvatar ?: uidCandidates.firstOrNull()
            val fallbacks = if (explicitAvatar != null) uidCandidates else uidCandidates.drop(1)

            val finalAuthor = author.ifBlank { "车友" }
            // The server returns a sliding window. A row index changes when the oldest message expires.
            val fingerprint = listOf(finalAuthor, timestamp, remaining, quoteText, imageUrls, smileyUrls).hashCode()
            val serverId = rawEl.attr("data-id").ifBlank { rawEl.attr("data-msgid") }
                .ifBlank { rawEl.id().takeIf { it.matches(Regex("""(?:msg|chat)_?[0-9]+""")) }.orEmpty() }
            val key = if (serverId.isBlank()) "chat_$fingerprint" else "server_$serverId"
            val occurrence = occurrences.getOrDefault(key, 0)
            occurrences[key] = occurrence + 1
            messages.add(
                ChatMessage(
                    id = "${key}_$occurrence",
                    author = finalAuthor,
                    uid = uid,
                    avatarUrl = primaryAvatar,
                    fallbackAvatarUrls = fallbacks,
                    content = remaining,
                    quoteText = quoteText,
                    quoteImageUrl = quoteImageUrl,
                    imageUrls = imageUrls,
                    smileyUrls = smileyUrls,
                    timestamp = timestamp,
                    isSelf = !currentUsername.isNullOrBlank() && finalAuthor.equals(currentUsername, ignoreCase = true)
                )
            )
        }

        val onlineCount = Regex("""在线\s*[:：]?\s*(\d+)""").find(doc.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
        return ChatRoomState(
            messages = messages,
            onlineCount = onlineCount,
            sendEndpoint = "chat_ajax.php",
            formHash = formHash,
            statusNote = if (messages.isEmpty()) "聊天室暂时没有消息，发一条打个招呼吧" else null,
            requiresLogin = false,
            requiresLoginToSend = currentUsername.isNullOrBlank()
        )
    }

    fun parseRateForm(rawHtml: String, tid: String, pid: String): RateFormState {
        val unwrapped = Regex("""<!\[CDATA\[(.*?)]]>""", setOf(RegexOption.DOT_MATCHES_ALL))
            .find(rawHtml)?.groupValues?.getOrNull(1) ?: rawHtml
        val doc = Jsoup.parse(unwrapped)
        val form = doc.selectFirst("form#rateform, form[action*=action=rate], form[name=rateform]")
        if (form == null) {
            val msg = doc.selectFirst("div.alert_error, div.alert_info, div.box.message p, p.alert_btnleft")
                ?.text()?.trim()
                ?: doc.body().text().trim().take(120).ifBlank { "当前无法对该楼层评分" }
            return RateFormState(
                tid = tid,
                pid = pid,
                actionUrl = resolveUrl("misc.php?action=rate&ratesubmit=yes&inajax=1"),
                formHash = extractFormHash(doc).orEmpty(),
                errorMessage = msg
            )
        }

        val actionUrl = form.attr("action").takeIf { it.isNotBlank() }?.let(resolveUrl)
            ?: resolveUrl("misc.php?action=rate&ratesubmit=yes&inajax=1")
        val hiddenFields = linkedMapOf<String, String>()
        form.select("input[type=hidden]").forEach { inp ->
            val n = inp.attr("name").trim()
            if (n.isNotBlank()) hiddenFields[n] = inp.attr("value")
        }
        val formHash = hiddenFields["formhash"]?.takeIf { it.isNotBlank() } ?: extractFormHash(doc).orEmpty()

        val creditFields = mutableListOf<RateCreditField>()
        val formText = form.text().replace("\u00A0", " ")
        val globalRemaining = Regex("""今日[还還]能[评評]分\s*(\d+)\s*分?""").find(formText)?.groupValues?.getOrNull(1).orEmpty()

        // Discuz! 6 style: <select name="extcredits"> + <input name="score"> OR per-credit <input/select name="scoreN">
        val scoreControls = form.select("input[name^=score], select[name^=score]")
        val seenFields = mutableSetOf<String>()
        for (ctrl in scoreControls) {
            val fieldName = ctrl.attr("name").trim()
            if (fieldName.isBlank() || !seenFields.add(fieldName)) continue
            val row = ctrl.closest("tr")
            val cells = row?.select("th, td").orEmpty()
            val extSelect = form.selectFirst("select[name=extcredits], select[name=scoretype]")
            val selectedExtLabel = extSelect?.selectFirst("option[selected]")?.text()?.trim()
                ?: extSelect?.selectFirst("option")?.text()?.trim()
            val creditName = toSimplifiedUiText(
                selectedExtLabel?.takeIf { it.isNotBlank() }
                    ?: cells.firstOrNull()?.text()?.trim()?.trimEnd(':', '：')?.takeIf { it.isNotBlank() && it != "评分" && it != "評分" }
                    ?: "下载积分"
            )

            // Extract options from <select> or Discuz! dropdown <ul id="scoreoption_...">
            val options = mutableListOf<String>()
            if (ctrl.tagName().equals("select", true)) {
                ctrl.select("option").forEach { opt ->
                    val v = opt.attr("value").ifBlank { opt.text() }.trim()
                    if (v.isNotBlank() && v != "0" && v != "+0") options.add(v)
                }
            } else {
                val idSuffix = fieldName.removePrefix("score")
                doc.select("#scoreoption_$idSuffix li, ul[id*=score$idSuffix] li, #score_${idSuffix}_menu li").forEach { li ->
                    val v = li.text().trim()
                    if (v.isNotBlank() && v != "0" && v != "+0") options.add(v)
                }
            }

            // Parse range text (e.g. `-5 ~ +5` or `1 ~ 10`) and remaining quota from sibling cells
            var rangeText = ""
            var remainingText = globalRemaining
            var minVal = -999
            var maxVal = globalRemaining.toIntOrNull() ?: 999
            cells.drop(1).forEach { cell ->
                val t = cell.text().trim()
                val rangeMatch = Regex("""([+-]?\d+)\s*[~～-]\s*([+-]?\d+)""").find(t)
                if (rangeMatch != null && rangeText.isBlank()) {
                    rangeText = rangeMatch.value
                    minVal = rangeMatch.groupValues[1].toIntOrNull() ?: minVal
                    maxVal = rangeMatch.groupValues[2].toIntOrNull() ?: maxVal
                } else if (t.matches(Regex("""\d+""")) && remainingText.isBlank()) {
                    remainingText = t
                } else if ((t.contains("剩余") || t.contains("剩餘") || t.contains("還能評分") || t.contains("还能评分")) && remainingText.isBlank()) {
                    remainingText = Regex("""\d+""").find(t)?.value ?: t
                }
            }
            if (options.isNotEmpty() && rangeText.isBlank()) {
                val nums = options.mapNotNull { it.removePrefix("+").toIntOrNull() }
                if (nums.isNotEmpty()) {
                    minVal = nums.min()
                    maxVal = nums.max()
                    rangeText = "$minVal ~ ${if (maxVal > 0) "+$maxVal" else "$maxVal"}"
                }
            }

            creditFields.add(
                RateCreditField(
                    fieldName = fieldName,
                    creditName = creditName,
                    rangeText = rangeText,
                    remainingText = remainingText,
                    options = options.distinct(),
                    minVal = minVal,
                    maxVal = maxVal
                )
            )
        }

        // Parse quick reason presets from any reason <select> or #reasonselect list in the rating form
        val reasonSelectOptions = form.select("select").firstOrNull { sel ->
            val name = sel.attr("name").lowercase()
            val id = sel.id().lowercase()
            val txt = sel.text()
            id.contains("reason") || name.contains("reason") ||
                txt.contains("自定義") || txt.contains("自定义") ||
                txt.contains("感谢分享") || txt.contains("感謝分享") ||
                txt.contains("--------")
        }?.select("option").orEmpty()

        val quickReasons = buildList {
            reasonSelectOptions.forEach { opt ->
                val t = toSimplifiedUiText(opt.text().trim())
                if (t.isNotBlank() && t != "自定义" && !t.startsWith("---")) add(t)
            }
            if (isEmpty()) {
                form.select("#reasonselect li, ul.reasonselect li").forEach { el ->
                    val t = toSimplifiedUiText(el.text().trim())
                    if (t.isNotBlank() && t != "自定义" && !t.startsWith("---")) add(t)
                }
            }
        }.distinct().ifEmpty {
            listOf("感谢分享", "活动操作", "很给力！", "支持原创")
        }

        val notifyDefault = form.selectFirst("input[name=sendreasonpm]")?.hasAttr("checked") == true

        return RateFormState(
            tid = tid,
            pid = pid,
            actionUrl = actionUrl,
            formHash = formHash,
            hiddenFields = hiddenFields,
            creditFields = creditFields,
            quickReasons = quickReasons,
            notifyDefault = notifyDefault,
            errorMessage = if (creditFields.isEmpty()) "当前用户组暂无可用评分项" else null
        )
    }

    /**
     * Parses `digest.php` thread list (36+ latest threads with author avatars, board tags, replies/views, and timestamps).
     */
    fun parseDigestThreads(html: String): List<PortalHighlightItem> {
        val doc = Jsoup.parse(html)
        val items = mutableListOf<PortalHighlightItem>()
        for (tbody in doc.select("tbody")) {
            val subjectLink = tbody.selectFirst("a.subjects[href*=viewthread], span[id^=thread_] a[href*=viewthread]")
                ?: continue
            val tid = extractTid(subjectLink.attr("href")) ?: continue
            val title = subjectLink.text().trim()
            if (title.isBlank()) continue
            val (titleColorHex, titleBold, titleItalic, titleUnderline) = extractTitleHighlight(subjectLink)

            val forumName = tbody.selectFirst("div.titlem a")?.text()?.trim().orEmpty()
            val avatarRaw = tbody.selectFirst("div.author img")?.attr("src")?.trim()
            val avatarUrl = avatarRaw?.takeIf { it.isNotBlank() && !it.contains("noavatar", true) }?.let(resolveUrl)

            // Format inside <cite>: `介介介石・2026-12-13`
            val authorDateText = tbody.selectFirst("th cite a[href*=space]")?.text()?.trim().orEmpty()
            val splitParts = authorDateText.split("・", "·", "\u30FB")
            val author = splitParts.firstOrNull()?.trim().orEmpty()
            val publishTime = splitParts.getOrNull(1)?.trim().orEmpty()

            val replies = tbody.selectFirst("td.nums strong")?.text()?.trim().orEmpty()
            val views = tbody.selectFirst("td.nums em")?.text()?.trim().orEmpty()
            val lastPostTime = tbody.selectFirst("td.lastpost em a, td.lastpost em")?.text()?.trim().orEmpty()

            items.add(
                PortalHighlightItem(
                    tid = tid,
                    title = title,
                    author = author,
                    authorAvatarUrl = avatarUrl,
                    forumName = forumName,
                    publishTime = publishTime,
                    views = views,
                    replies = replies,
                    lastPostTime = lastPostTime,
                    titleColorHex = titleColorHex,
                    titleBold = titleBold,
                    titleItalic = titleItalic,
                    titleUnderline = titleUnderline
                )
            )
        }
        return items.distinctBy { it.tid }
    }

    private data class TitleHighlight(
        val colorHex: String? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false
    )

    private fun extractTitleHighlight(link: Element): TitleHighlight {
        val parentStyle = link.parent()?.attr("style").orEmpty()
        val style = listOf(parentStyle, link.attr("style")).filter { it.isNotBlank() }.joinToString(";")
        val fontChild = link.selectFirst("font[color]") ?: link.parent()?.selectFirst("font[color]")
        val rawColor = Regex("""(?:^|;)\s*color\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
            .findAll(style).lastOrNull()?.groupValues?.getOrNull(1)?.trim()
            ?: fontChild?.attr("color")?.trim()
        val colorHex = rawColor?.let(::parseCssColorToHex)
        val bold = Regex("""font-weight\s*:\s*(bold|[6-9]00)""", RegexOption.IGNORE_CASE).containsMatchIn(style) ||
            link.selectFirst("b, strong") != null ||
            link.parent()?.tagName()?.lowercase() in setOf("b", "strong")
        val italic = Regex("""font-style\s*:\s*italic""", RegexOption.IGNORE_CASE).containsMatchIn(style) ||
            link.selectFirst("i, em") != null
        val underline = Regex("""text-decoration[^;]*underline""", RegexOption.IGNORE_CASE).containsMatchIn(style) ||
            link.selectFirst("u") != null
        return TitleHighlight(colorHex = colorHex, bold = bold, italic = italic, underline = underline)
    }

    fun parseJavascriptModFeed(jsBody: String, defaultForumName: String): List<PortalHighlightItem> {
        val raw = jsBody.trim()
        if (raw.isEmpty()) return emptyList()
        val unwrapped = Regex("""document\.write\(\s*"([\s\S]*)"\s*\)\s*;?""")
            .find(raw)?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\'", "'")
            ?.replace("\\/", "/")
            ?.replace("\\&nbsp;", "'")
            ?: raw
        val doc = Jsoup.parseBodyFragment(unwrapped)
        return doc.select("a[href*=viewthread]").mapNotNull { a ->
            val tid = extractTid(a.attr("href")) ?: return@mapNotNull null
            val fullTitle = a.attr("title").ifBlank { a.text() }
                .replace("\u00A0", " ")
                .replace("\\&nbsp;", "'")
                .trim()
            if (fullTitle.isBlank()) return@mapNotNull null
            PortalHighlightItem(
                tid = tid,
                title = fullTitle,
                author = "",
                forumName = defaultForumName
            )
        }.distinctBy { it.tid }
    }

    fun parseSmiliesAjaxPage(rawXmlOrHtml: String, requestedTypeId: String): SmiliesAjaxPage {
        val cdata = Regex("""<!\[CDATA\[([\s\S]*?)]]>""").find(rawXmlOrHtml)?.groupValues?.getOrNull(1)
            ?: rawXmlOrHtml
        val doc = Jsoup.parse(cdata)
        val packName = doc.selectFirst("#_popup_smileytypes, h4 span")?.text()?.trim()
            ?.takeIf { it.isNotBlank() } ?: "本地表情"
        val items = doc.select("table[summary=smilies] img, td img[src*=smilies]").mapNotNull { img ->
            val src = img.attr("src").trim()
            val code = img.attr("alt").trim()
            if (src.isBlank() || code.isBlank()) return@mapNotNull null
            ForumSmileyItem(code = code, imageUrl = resolveUrl(src))
        }.distinctBy { it.code }

        val stypeRegex = Regex("""stypeid=(\d+)""")
        val otherPacks = doc.select("#_popup_smileytypes_menu a[href*=stypeid=]").mapNotNull { a ->
            val id = stypeRegex.find(a.attr("href"))?.groupValues?.getOrNull(1) ?: return@mapNotNull null
            val name = a.text().trim()
            if (name.isBlank()) null else id to name
        }
        val totalPages = parseTotalPages(doc, 1)
        return SmiliesAjaxPage(
            stypeId = requestedTypeId,
            packName = packName,
            items = items,
            totalPages = totalPages,
            otherPacks = otherPacks
        )
    }

    private fun parseTotalPages(doc: Document, currentPage: Int): Int {
        val pagesDiv = doc.selectFirst("div.pages") ?: return currentPage
        var maxPage = currentPage
        pagesDiv.select("a.last").firstOrNull()?.let { last ->
            Regex("""(\d+)""").find(last.text())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                if (it > maxPage) maxPage = it
            }
            pageRegex.find(last.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                if (it > maxPage) maxPage = it
            }
        }
        pagesDiv.select("a[href*=page=]").forEach { a ->
            pageRegex.find(a.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                if (it > maxPage) maxPage = it
            }
        }
        return maxPage
    }

    fun parseEditPostForm(html: String, tid: String, pid: String, isFirstPost: Boolean): EditPostFormState {
        val doc = parseCleanDoc(html)
        val form = doc.selectFirst("form#postform, form[action*=action=edit]")
        if (form == null) {
            val errMsg = doc.selectFirst("div.box.message p, div.alert_error, div.alert_info")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let(::toSimplifiedUiText)
                ?: "无法加载编辑表单，可能没有编辑权限或登录已过期"
            return EditPostFormState(
                tid = tid,
                pid = pid,
                actionUrl = resolveUrl("post.php?action=edit&editsubmit=yes"),
                formHash = extractFormHash(doc).orEmpty(),
                isFirstPost = isFirstPost,
                errorMessage = errMsg
            )
        }

        val actionAttr = form.attr("action").ifBlank { "post.php?action=edit&editsubmit=yes" }
        val resolvedAction = resolveUrl(actionAttr)
        val hiddenFields = linkedMapOf<String, String>()
        form.select("input[type=hidden]").forEach { input ->
            val name = input.attr("name").trim()
            if (name.isNotBlank()) {
                hiddenFields[name] = input.attr("value")
            }
        }
        form.select("input[type=checkbox][checked]").forEach { cb ->
            val name = cb.attr("name").trim()
            if (name.isNotBlank() && name != "delete") {
                hiddenFields[name] = cb.attr("value").ifBlank { "1" }
            }
        }

        val formHash = hiddenFields["formhash"].orEmpty().ifBlank { extractFormHash(doc).orEmpty() }
        val subjectVal = form.selectFirst("input[name=subject]")?.attr("value").orEmpty()
        val messageVal = form.selectFirst("textarea[name=message]")?.wholeText().orEmpty()
        val selectedTypeId = form.selectFirst("select[name=typeid] option[selected]")?.attr("value")
            ?.takeIf { it.isNotBlank() }
            ?: hiddenFields["typeid"]?.takeIf { it.isNotBlank() }

        val existingAttachments = linkedMapOf<String, AttachmentItem>()
        form.select("a[href*=attachment.php?aid=], a[href*=aid=]").forEach { link ->
            val href = link.attr("href")
            val aid = Regex("""[?&]aid=(\d+)""").find(href)?.groupValues?.get(1) ?: return@forEach
            if (aid in existingAttachments) return@forEach
            val name = link.text().trim().ifBlank { "附件 #$aid" }
            val ext = name.substringAfterLast('.', "").lowercase()
            val isImg = ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
            val downloadUrl = resolveUrl(href)
            existingAttachments[aid] = AttachmentItem(
                aid = aid,
                fileName = name,
                downloadUrl = downloadUrl,
                previewImageUrl = if (isImg) downloadUrl else null,
                isImage = isImg
            )
        }
        form.select("input[name='attachdelete[]'], input[name^=attachdesc]").forEach { input ->
            val aid = if (input.attr("name") == "attachdelete[]") {
                input.attr("value").trim()
            } else {
                Regex("""attachdesc\[(\d+)]""").find(input.attr("name"))?.groupValues?.get(1).orEmpty()
            }
            if (aid.isBlank() || !aid.all(Char::isDigit) || aid in existingAttachments) return@forEach
            val row = input.closest("tr") ?: input.parent()
            val rowLink = row?.selectFirst("a[href*=attachment], a[href*=aid=$aid]")
            val name = rowLink?.text()?.trim().orEmpty().ifBlank { "附件 #$aid" }
            val ext = name.substringAfterLast('.', "").lowercase()
            val isImg = ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp") ||
                row?.selectFirst("img[src*=attachments/]") != null
            val url = row?.selectFirst("img[src*=attachments/]")?.attr("src")?.takeIf { it.isNotBlank() }
                ?.let(resolveUrl)
                ?: resolveUrl("attachment.php?aid=$aid&noupdate=yes")
            existingAttachments[aid] = AttachmentItem(
                aid = aid,
                fileName = name,
                downloadUrl = resolveUrl("attachment.php?aid=$aid"),
                previewImageUrl = if (isImg) url else null,
                isImage = isImg
            )
        }

        return EditPostFormState(
            tid = tid,
            pid = pid,
            actionUrl = resolvedAction,
            formHash = formHash,
            isFirstPost = isFirstPost || subjectVal.isNotBlank(),
            subject = subjectVal,
            message = messageVal,
            typeId = selectedTypeId,
            hiddenFields = hiddenFields,
            existingAttachments = existingAttachments.values.toList()
        )
    }

    /**
     * Parses global server-rendered `@了你` notifications (`#atNoticeBoxContainer .at-float-tip-item`)
     * present on logged-in pages (portal.php, pm.php, viewthread.php, etc.).
     */
    fun parseAtMentions(html: String): List<AtMentionItem> {
        val doc = parseCleanDoc(html)
        val container = doc.selectFirst("#atNoticeBoxContainer, div.at-float-tip") ?: return emptyList()

        // Try to extract the exact server AJAX URL & HTTP method inside inline `function readAtNotice(...)`
        val readAtScriptBlock = Regex(
            """function\s+readAtNotice\s*\([^)]*\)\s*\{[\s\S]{0,1400}\}""",
            RegexOption.IGNORE_CASE
        ).find(html)?.value.orEmpty()
        val rawAjaxPath = Regex("""['"]([^'"\s]+\.php(?:\?[^'"\s]*)?)['"]""")
            .find(readAtScriptBlock)?.groupValues?.getOrNull(1)
        val isPostMethod = Regex("""\bPOST\b|\$\.post\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(readAtScriptBlock)
        val postParamName = Regex("""['"]([a-zA-Z0-9_]+)=\s*['"]\s*\+|\b([a-zA-Z0-9_]+)\s*:\s*(?:id|nid|noticeId)\b""")
            .find(readAtScriptBlock)
            ?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
            ?.takeIf { it.isNotBlank() }
            ?: "id"

        val ptidRegex = Regex("""(?:ptid|tid)=(\d+)""", RegexOption.IGNORE_CASE)
        val pidRegex = Regex("""(?:pid=|#pid|#post_)(\d+)""", RegexOption.IGNORE_CASE)
        val noticeIdRegex = Regex("""readAtNotice\(\s*['"]?(\d+)['"]?""")

        val results = mutableListOf<AtMentionItem>()
        for (item in container.select(".at-float-tip-item")) {
            val link = item.selectFirst("a[href*=redirect.php], a[href*=viewthread.php], a[href*=redirect.html], a[href*=viewthread.html]") ?: continue
            val href = link.attr("href").trim()
            val tid = ptidRegex.find(href)?.groupValues?.getOrNull(1) ?: continue
            val pid = pidRegex.find(href)?.groupValues?.getOrNull(1)

            val closeOnClick = item.selectFirst("a.close-btn, a[onclick*=readAtNotice]")?.attr("onclick").orEmpty()
            val noticeId = item.id().removePrefix("atNoticeBox_").takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                ?: noticeIdRegex.find(closeOnClick)?.groupValues?.getOrNull(1)
                ?: "${tid}_${pid.orEmpty()}"

            val sender = item.selectFirst("strong")?.text()?.trim().orEmpty().ifBlank { "车友" }
            val spanText = item.selectFirst("span")?.text()?.replace("\u00A0", " ")?.trim().orEmpty()
            val cleanMsg = spanText
                .removePrefix(sender)
                .replace("点击直达回帖", "")
                .replace("點擊直達回帖", "")
                .trim()
                .trimEnd('，', ',')
                .ifBlank { "在回帖 @ 了你" }

            val dismissUrl = rawAjaxPath?.let { path ->
                if (isPostMethod) {
                    "POST|${resolveUrl(path)}|$postParamName=$noticeId"
                } else {
                    val urlWithId = when {
                        path.endsWith("=") -> "$path$noticeId"
                        path.contains("id=", true) -> path
                        path.contains("?") -> "$path&$postParamName=$noticeId"
                        else -> "$path?$postParamName=$noticeId"
                    }
                    resolveUrl(urlWithId)
                }
            }

            results.add(
                AtMentionItem(
                    noticeId = noticeId,
                    sender = sender,
                    message = toSimplifiedUiText(cleanMsg),
                    tid = tid,
                    pid = pid,
                    targetUrl = resolveUrl(href),
                    dismissUrl = dismissUrl
                )
            )
        }
        return results.distinctBy { it.noticeId }
    }

    /**
     * Extracts all form fields (inputs, checked radios/checkboxes, selected options, textareas)
     * and select option lists from a `memcp.php?action=profile&typeid=<N>` page.
     */
    fun parseProfileFormSnapshot(html: String): Pair<Map<String, String>, Map<String, List<ProfileSelectOption>>> {
        val doc = Jsoup.parse(html)
        val form = doc.selectFirst("form[name=reg], form[action*=action=profile]") ?: doc.body()
        val fields = linkedMapOf<String, String>()
        val selects = linkedMapOf<String, List<ProfileSelectOption>>()
        val genders = form.select("input[name=gendernew][type=radio]").mapNotNull { radio ->
            val value = radio.attr("value").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (radio.hasAttr("disabled")) return@mapNotNull null
            val label = radio.closest("label")?.text()?.takeIf { it.isNotBlank() }
                ?: form.select("label[for]").firstOrNull { radio.id().isNotEmpty() && it.attr("for") == radio.id() }?.text()
                ?: (radio.nextSibling() as? TextNode)?.text()?.takeIf { it.isNotBlank() }
                ?: radio.nextElementSibling()?.takeIf { it.tagName() in setOf("span", "label") }?.text()
                ?: radio.attr("title")
            val text = Regex("^(男|女|保密|不公開|不公开|秘密)").find(label.trim())?.value ?: return@mapNotNull null
            ProfileSelectOption(value, toSimplifiedUiText(text))
        }
        if (genders.size >= 2 && genders.distinctBy { it.value }.size == genders.size &&
            genders.distinctBy { it.label }.size == genders.size) selects["gendernew"] = genders

        form.select("input[name]").forEach { input ->
            val name = input.attr("name").trim()
            if (name.isBlank() || name == "editsubmit") return@forEach
            val type = input.attr("type").lowercase()
            when (type) {
                "file", "submit", "button", "reset" -> Unit
                "radio" -> {
                    if (input.hasAttr("checked")) {
                        fields[name] = input.attr("value")
                    }
                }
                "checkbox" -> {
                    if (input.hasAttr("checked")) {
                        fields[name] = input.attr("value").ifBlank { "1" }
                    }
                }
                else -> {
                    fields[name] = input.attr("value")
                }
            }
        }
        form.select("textarea[name]").forEach { ta ->
            val name = ta.attr("name").trim()
            if (name.isNotBlank()) {
                fields[name] = ta.wholeText()
            }
        }
        form.select("select[name]").forEach { sel ->
            val name = sel.attr("name").trim()
            if (name.isBlank()) return@forEach
            val opts = sel.select("option").map { opt ->
                ProfileSelectOption(
                    value = opt.attr("value"),
                    label = toSimplifiedUiText(opt.text().trim())
                )
            }
            selects[name] = opts
            val selected = sel.selectFirst("option[selected]")?.attr("value")
                ?: opts.firstOrNull()?.value.orEmpty()
            fields[name] = selected
        }
        return fields to selects
    }

    fun parseProfileEditData(
        htmlType1: String?,
        htmlType2: String?,
        htmlType3: String?,
        htmlType4: String?,
        htmlType5: String?
    ): ProfileEditData {
        val (f1, s1) = htmlType1?.let(::parseProfileFormSnapshot) ?: (emptyMap<String, String>() to emptyMap())
        val (f2, s2) = htmlType2?.let(::parseProfileFormSnapshot) ?: (emptyMap<String, String>() to emptyMap())
        val (f3, s3) = htmlType3?.let(::parseProfileFormSnapshot) ?: (emptyMap<String, String>() to emptyMap())
        val (f4, _) = htmlType4?.let(::parseProfileFormSnapshot) ?: (emptyMap<String, String>() to emptyMap())
        val (f5, _) = htmlType5?.let(::parseProfileFormSnapshot) ?: (emptyMap<String, String>() to emptyMap())

        val formHash = listOf(f2["formhash"], f3["formhash"], f4["formhash"], f5["formhash"], f1["formhash"])
            .firstOrNull { !it.isNullOrBlank() }
            .orEmpty()

        return ProfileEditData(
            formHash = formHash,
            nickname = f2["nicknamenew"].orEmpty(),
            customTitle = f2["cstatusnew"].orEmpty(),
            gender = f2["gendernew"].orEmpty(),
            genderOptions = s2["gendernew"].orEmpty(),
            birthday = f2["bdaynew"].orEmpty(),
            location = f2["locationnew"].orEmpty(),
            site = f2["sitenew"].orEmpty(),
            qq = f2["qqnew"].orEmpty(),
            basicPassthrough = f2,
            devicePrefix = f3["field_12new"].orEmpty(),
            favWork1 = f3["field_16new"].orEmpty(),
            favWork2 = f3["field_17new"].orEmpty(),
            favWork3 = f3["field_18new"].orEmpty(),
            favWork1Options = s3["field_16new"].orEmpty(),
            favWork2Options = s3["field_17new"].orEmpty(),
            favWork3Options = s3["field_18new"].orEmpty(),
            extPassthrough = f3,
            avatarUrl = f4["urlavatar"].orEmpty(),
            avatarWidth = f4["avatarwidthnew"]?.ifBlank { "160" } ?: "160",
            avatarHeight = f4["avatarheightnew"]?.ifBlank { "160" } ?: "160",
            bio = f4["bionew"].orEmpty(),
            signature = f4["signaturenew"].orEmpty(),
            personalPassthrough = f4,
            replyNotify = f5["reply_notify"]?.takeIf { it in setOf("0", "1") } ?: "1",
            showEmail = f5.containsKey("showemailnew"),
            newsletter = f5.containsKey("newsletternew"),
            optionsPassthrough = f5,
            email = f1["emailnew"].orEmpty(),
            questionId = f1["questionidnew"]?.ifBlank { "0" } ?: "0",
            securityQuestions = s1["questionidnew"].orEmpty(),
            securityPassthrough = f1
        )
    }
}
