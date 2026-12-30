package com.vefans.pocket.data.repository

import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.ForumPageData
import com.vefans.pocket.data.parser.VefansHtmlParser
import kotlinx.coroutines.delay
import org.jsoup.Jsoup

private val leadingBracketTag = Regex("""^\[[^\]]{1,24}]\s*""")
private fun String.compact() = filterNot { it.isWhitespace() || it == '\u200b' }

internal fun topicTitleMatches(actual: String, submitted: String): Boolean {
    val expected = submitted.compact()
    if (expected.isEmpty()) return false
    val candidate = actual.compact()
    if (candidate == expected) return true
    val stripped = actual.trim().replace(leadingBracketTag, "").compact()
    return stripped.isNotEmpty() && stripped == expected
}

internal fun isAccountAuthor(account: AuthSession, author: String, authorUid: String?): Boolean {
    return if (!account.uid.isNullOrBlank() && !authorUid.isNullOrBlank()) {
        account.uid == authorUid
    } else {
        account.username.isNotBlank() && author == account.username && author != "匿名"
    }
}

// An empty or denied page is not evidence that the board had no older topics.
internal fun ForumPageData.topicBoundary(): Long? {
    if (accessDeniedMessage != null || currentPage != 1) return null
    return threads.mapNotNull { it.tid.toLongOrNull()?.takeIf { id -> id > 0 } }.maxOrNull()
}

internal fun confirmTopicFromRedirect(
    before: ForumPageData?,
    respHtml: String,
    fid: String,
    account: AuthSession,
    submittedSubject: String,
    parser: VefansHtmlParser
): String? {
    if (before == null || before.fid != fid || respHtml.isBlank()) return null
    val doc = Jsoup.parse(respHtml)
    val isThreadPage = doc.selectFirst("table[id^=pid] td.postcontent") != null ||
        doc.selectFirst(".pollthread") != null
    if (!isThreadPage) return null

    val tid = parser.extractTid(
        doc.selectFirst("form#fastpostform[action*=tid=], form[action*=post.php][action*=tid=], form[action*=viewthread][action*=tid=]")
            ?.attr("action")
    ) ?: doc.selectFirst("input[name=tid]")?.attr("value")?.trim()
        ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?: parser.extractTid(doc.selectFirst("a[href*=post.php?action=reply][href*=tid=]")?.attr("href"))
        ?: parser.extractTid(doc.selectFirst("a[href*=viewthread.php?tid=]")?.attr("href"))
        ?: return null

    val tidLong = tid.toLongOrNull() ?: return null
    val maxBeforeTid = before.topicBoundary() ?: return null
    if (tidLong <= 0L || tidLong <= maxBeforeTid) return null

    val detail = parser.parseThread(respHtml, tid, 1)
    if (detail.accessDeniedMessage != null) return null
    if (detail.fid.isNotBlank() && detail.fid != fid) return null
    if (!topicTitleMatches(detail.title, submittedSubject)) return null

    val openerAuthor = detail.posts.firstOrNull()?.author ?: detail.poll?.opener?.author.orEmpty()
    val openerUid = detail.posts.firstOrNull()?.authorUid ?: detail.poll?.opener?.authorUid ?: detail.authorUid
    return if (isAccountAuthor(account, openerAuthor, openerUid)) tid else null
}

internal fun confirmsNewTopic(
    before: ForumPageData?,
    after: ForumPageData?,
    account: AuthSession,
    submittedSubject: String
): String? {
    if (before == null || after == null || before.fid != after.fid) return null
    return after.findNewTopic(before.topicBoundary() ?: return null, account, submittedSubject)
}

internal fun ForumPageData.findNewTopic(maxBeforeTid: Long, account: AuthSession, submittedSubject: String): String? {
    if (accessDeniedMessage != null || maxBeforeTid <= 0 || submittedSubject.compact().isEmpty()) return null
    return threads.singleOrNull { thread ->
        val tidLong = thread.tid.toLongOrNull() ?: return@singleOrNull false
        tidLong > 0L &&
            tidLong > maxBeforeTid &&
            isAccountAuthor(account, thread.author, thread.authorUid) &&
            topicTitleMatches(thread.title, submittedSubject)
    }?.tid
}

// Only the reader is passed into this routine. Never replay a POST after an uncertain receipt.
internal suspend fun verifyNewTopic(
    before: ForumPageData?,
    account: AuthSession,
    submittedSubject: String,
    pause: suspend (Long) -> Unit = { delay(it) },
    read: suspend () -> ForumPageData?
): String? {
    if (before?.topicBoundary() == null || submittedSubject.compact().isEmpty()) return null
    return scanTopicPages(verificationWaits, read, pause) {
        confirmsNewTopic(before, it, account, submittedSubject)
    }
}

internal suspend fun scanTopicPages(
    waits: List<Long>,
    read: suspend () -> ForumPageData?,
    pause: suspend (Long) -> Unit = { delay(it) },
    match: (ForumPageData) -> String?
): String? {
    for (wait in waits) {
        if (wait > 0) pause(wait)
        val page = read() ?: continue
        match(page)?.let { return it }
    }
    return null
}
