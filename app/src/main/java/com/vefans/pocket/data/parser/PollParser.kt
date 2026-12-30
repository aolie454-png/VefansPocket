package com.vefans.pocket.data.parser

import com.vefans.pocket.data.model.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

private val limitPattern = Regex("""最多\s*(?:可|能)?\s*(?:[选選][择擇]?|投)?\s*[:：]?\s*(\d+)""")
private val numberPattern = Regex("""^(?:作品|编号|編號|第)?\s*[(（【\[]?\s*0*(\d{1,4})\s*[)）】\].、号號:：]?(?:作品)?$""")
private val percentPattern = Regex("""(\d+(?:\.\d+)?)\s*[%％]""")

private val numberedCaption = Regex("""^(?:作品|编号|編號|第)?\s*[(（【\[]?\s*0*(\d{1,4})\s*(?:[)）】\]、号號]|[.：:]\s+).+$""")
private fun number(label: String): Int? {
    val text = label.trim()
    return (numberPattern.matchEntire(text) ?: numberedCaption.matchEntire(text))?.groupValues?.get(1)?.toIntOrNull()
}

private fun Element.imageUrl(resolve: (String) -> String): String? {
    val url = listOf("file", "zoomfile", "data-src", "src").firstNotNullOfOrNull {
        attr(it).trim().takeIf(String::isNotEmpty)
    } ?: return null
    if ("smilies/" in url || "images/common/" in url || url.startsWith("data:")) return null
    return resolve(url).takeIf { it.startsWith("https://") || it.startsWith("http://") }
}

// Only move pictures with a unique, explicit work number. Never shift later entries across a missing photo.
private fun pairWorks(message: Element, options: List<PollOption>, resolve: (String) -> String): List<PollOption> {
    data class Work(val marker: TextNode, val image: Element, val url: String)
    val works = mutableMapOf<Int, MutableList<Work>>()
    var marker: TextNode? = null
    fun visit(node: Node) {
        if (node is TextNode && node.text().isNotBlank()) {
            marker = node.takeIf { numberPattern.matches(it.text().trim()) }
        } else if (node is Element && node.normalName() == "img") {
            val label = marker ?: return
            marker = null
            val id = number(label.text()) ?: return
            val url = node.imageUrl(resolve) ?: return
            works.getOrPut(id) { mutableListOf() }.add(Work(label, node, url))
        } else if (node is Element && node.normalName() !in setOf("blockquote", "script", "style")) {
            node.childNodes().forEach(::visit)
        }
    }
    visit(message)
    val counts = options.groupingBy { number(it.label) }.eachCount()
    return options.map { option ->
        val id = number(option.label) ?: return@map option
        val work = works[id]?.singleOrNull() ?: return@map option
        if (counts[id] != 1 || option.images.isNotEmpty()) return@map option
        work.marker.remove()
        work.image.remove()
        option.copy(images = listOf(work.url))
    }
}

// Discuz renders the initiator outside table[id^=pid]. Keep this header out of the reply list.
private fun pollOpener(root: Element, intro: List<PostContentBlock>, resolve: (String) -> String): PostItem? {
    val cell = root.selectFirst("td.postauthor:has(dl)") ?: return null
    val labels = cell.select("dl dt")
    val authorRow = labels.firstOrNull { it.text().trimEnd(':', '：') in setOf("發起人", "发起人") }
        ?.nextElementSibling()
    val link = authorRow?.selectFirst("a") ?: cell.selectFirst("dd a[href*=space], cite a[href*=space]")
    val name = (link?.text() ?: authorRow?.text())?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val time = labels.firstOrNull { it.text().trimEnd(':', '：') in setOf("開始時間", "开始时间", "發表時間", "发表时间") }
        ?.nextElementSibling()?.text().orEmpty()
    val avatar = cell.selectFirst(".avatar img, img.pic")
    val src = avatar?.attr("data-src").orEmpty().ifBlank { avatar?.attr("src").orEmpty() }
    val uid = Regex("""[?&]uid=(\d+)(?:[&#]|$)""").find(link?.attr("href").orEmpty())?.groupValues?.get(1)
    val group = labels.firstOrNull { it.text().isNotBlank() && it.nextElementSibling()?.text()?.isBlank() == true }
        ?.text().orEmpty()
    return PostItem(
        pid = "", floorNumber = 1, floorLabel = "#1", isAuthor = true,
        author = name, authorUid = uid, avatarUrl = src.takeIf { it.isNotBlank() }?.let(resolve),
        userGroup = group, postTime = time, blocks = intro
    )
}

internal fun parseThreadPoll(
    doc: Document, tid: String, resolve: (String) -> String,
    parseIntro: (Element) -> List<PostContentBlock>
): ThreadPoll? {
    val root = doc.selectFirst(".viewthread.pollthread, .specialthread:has(form#poll)") ?: return null
    val panel = root.selectFirst(".pollpanel") ?: return null
    val form = panel.closest("form")
    val action = form?.attr("action").orEmpty()
    val hash = form?.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
    val field = panel.selectFirst("input[name^=pollanswers]")?.attr("name").orEmpty()
    val header = panel.selectFirst("h4")?.text().orEmpty()
    val timing = root.selectFirst("td.postcontent > label")?.text().orEmpty()
    val expired = Regex("已.*(?:結束|结束|截止|過期|过期)").containsMatchIn(timing)
    val voted = Regex("(?:您|你)已(?:經|经)?(?:參與|参与|投過|投过|投票)").containsMatchIn(header + timing + panel.select("td[colspan]").text())
    val participants = Regex("""[參参][與与]人[數数]\s*[:：]?\s*([\d,]+)""")
        .find(header)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
    val limit = limitPattern.find(header)?.groupValues?.get(1)?.toIntOrNull()
    val multiple = panel.selectFirst("input[type=checkbox]") != null || header.contains("多選") || header.contains("多选")
    val options = panel.select("table tr").mapNotNull { row ->
        val cells = row.children().filter { it.normalName() == "td" }
        if (cells.size < 2) return@mapNotNull null
        val input = row.selectFirst("input[name^=pollanswers]")
        // Discuz places its submit controls in a final row, sometimes with multiple cells.
        if (input == null && (field.isNotEmpty() ||
                row.selectFirst("button, input[type=submit], input[type=image], [name=pollsubmit]") != null)) {
            return@mapNotNull null
        }
        val value = input?.attr("value")?.takeIf { id ->
            id.isNotEmpty() && id.all(Char::isDigit) && !input.hasAttr("disabled") && input.attr("name") == field
        }
        val first = cells.firstOrNull { it.text().isNotBlank() || it.selectFirst("img") != null } ?: cells.first()
        val label = first.text().replaceFirst(Regex("""^\s*\d+[.、]\s*(?=[（(【\[]|\s)"""), "").trim()
        val images = first.select("img").mapNotNull { it.imageUrl(resolve) }
        if (label.isBlank() && images.isEmpty()) return@mapNotNull null
        val result = cells.dropWhile { it != first }.drop(1).joinToString(" ") { it.text() }.replace(",", "")
        val pct = percentPattern.find(result)?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(0f, 100f)
        val votes = Regex("""\d+""").find(percentPattern.replace(result, ""))?.value?.toIntOrNull()
        PollOption(label, value, votes, pct, images)
    }
    if (options.isEmpty()) return null
    val intro = root.selectFirst(".postmessage")?.clone() ?: Element("div")
    intro.select("form, .pollpanel, script, style").remove()
    val subject = root.selectFirst("h1")?.text()?.ifBlank { null } ?: doc.title().substringBefore(" - ")
    val board = doc.select("#foruminfo #nav a[href*=forumdisplay]").lastOrNull()?.text().orEmpty()
    val photo = Regex("截图|截圖|摄影|攝影|照片")
    val competition = Regex("""大[赛賽]|比[赛賽]|作品|[评評][选選]|\d+\s*期""")
    val contest = (photo.containsMatchIn(subject) || photo.containsMatchIn(board)) &&
        (competition.containsMatchIn(subject) || competition.containsMatchIn(board))
    val paired = if (contest) pairWorks(intro, options, resolve) else options
    val total = paired.sumOf { it.votes?.toLong() ?: 0L }
    val results = if (total > 0 && paired.all { it.votes != null && it.percent == null }) {
        paired.map { it.copy(percent = kotlin.math.round(requireNotNull(it.votes) * 1000f / total) / 10f) }
    } else paired
    val submit = form?.selectFirst("[name=pollsubmit], button[type=submit], input[type=submit]")
    val allowed = !expired && !voted && hash.isNotBlank() && field in setOf("pollanswers[]", "pollanswers") &&
        Regex("""[?&]action=votepoll(?:&|$)""").containsMatchIn(action) &&
        Regex("""[?&]tid=${Regex.escape(tid)}(?:&|$)""").containsMatchIn(action) &&
        submit?.hasAttr("disabled") != true && options.any { it.value != null }
    val blocks = parseIntro(intro)
    return ThreadPoll(
        results, if (multiple) limit?.takeIf { it > 0 }?.coerceAtMost(options.size) ?: options.size else 1,
        participants, timing, pollOpener(root, blocks, resolve),
        when {
            expired -> "投票已结束"
            voted -> "已参与投票"
            allowed -> ""
            results.any { it.votes != null || it.percent != null } -> "投票结果"
            else -> "当前无法投票"
        },
        blocks, field, hash, submit?.attr("value").orEmpty().ifBlank { "true" }, allowed
    )
}

internal fun pollFields(form: Element): PollFields? {
    val option = form.select("input[name], textarea[name]").firstOrNull {
        it.attr("name") in setOf("polloptions", "polloptions[]") && !it.hasAttr("disabled")
    } ?: return null
    val multiple = form.selectFirst(
        "input[name=multiplepoll][type=checkbox], input[name=multiple][type=checkbox], input[name=multiple][value=1]"
    )
    val visible = form.selectFirst(
        "input[name=visiblepoll][type=checkbox], input[name=visibilitypoll][type=checkbox]"
    )
    val limit = Regex("""最多\s*(?:可)?(?:填写|填寫|设置|設置|允许|允許|添加)?\s*(\d+)\s*(?:个|個)?(?:投票)?[选選][项項]""")
        .find(form.text())?.groupValues?.get(1)?.toIntOrNull()
    return PollFields(
        optionName = option.attr("name"),
        multipleName = multiple?.attr("name"),
        multipleValue = multiple?.attr("value").orEmpty().ifBlank { "1" },
        hasMaxChoices = form.selectFirst("[name=maxchoices]:not([disabled])") != null,
        hasExpiration = form.selectFirst("[name=expiration]:not([disabled])") != null,
        limit = limit,
        visiblePollName = visible?.attr("name")
    )
}
