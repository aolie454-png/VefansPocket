package com.vefans.pocket.data.repository

import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.model.ForumSmileyItem
import kotlinx.coroutines.delay

private val quote = Regex("""(?is)^\[quote].*?\[/quote]\s*""")
private val markup = Regex("""(?i)\[(?:localimg|local|attach)]\d+\[/(?:localimg|local|attach)]|\[/?(?:b|i|u|color|size|font|url)(?:=[^\]]+)?]""")
private fun String.compact() = filterNot { it.isWhitespace() || it == '\u200b' }

internal fun confirmsNewReply(
    before: ThreadDetailData?,
    after: ThreadDetailData?,
    account: AuthSession,
    submitted: String,
    smileys: List<ForumSmileyItem> = emptyList()
): Boolean {
    if (before == null || after == null || before.tid != after.tid ||
        before.currentPage != before.totalPages) return false
    val lastPid = before.posts.maxOfOrNull { it.pid.toLongOrNull() ?: return false } ?: return false
    val expected = submitted.replace(quote, "").replace(markup, "").compact()
    if (expected.isEmpty() || lastPid <= 0) return false
    return after.posts.any { post ->
        val mine = if (!account.uid.isNullOrBlank() && !post.authorUid.isNullOrBlank()) {
            account.uid == post.authorUid
        } else {
            account.username.isNotBlank() && post.author == account.username && post.author != "匿名"
        }
        if (!mine || (post.pid.toLongOrNull() ?: 0) <= lastPid) return@any false
        val rendered = StringBuilder()
        for (block in post.blocks.filterIsInstance<PostContentBlock.RichParagraph>()) {
            for (span in block.spans) {
                val image = span.smileyUrl
                if (image == null) {
                    rendered.append(span.text)
                } else {
                    // Forum mirrors share image paths. A missing or ambiguous code is not a match.
                    val code = smileys.filter { it.imageUrl.smileyPath() == image.smileyPath() }
                        .map { it.code }.distinct().singleOrNull() ?: return@any false
                    rendered.append(code)
                }
            }
        }
        rendered.toString().compact() == expected
    }
}

private fun String.smileyPath() = substringBefore('?').substringBefore('#')
    .substringAfter("/smilies/").removePrefix("./")

// Only the reader is passed into this routine. Never replay a POST after an uncertain receipt.
internal suspend fun verifyNewReply(
    before: ThreadDetailData?,
    account: AuthSession,
    submitted: String,
    smileys: List<ForumSmileyItem>,
    pause: suspend (Long) -> Unit = { delay(it) },
    read: suspend (Int) -> ThreadDetailData?
): Boolean {
    if (before == null || before.currentPage != before.totalPages || before.posts.isEmpty()) return false
    fun matches(page: ThreadDetailData?) = confirmsNewReply(before, page, account, submitted, smileys)
    for (wait in listOf(0L, 600L, 1500L)) {
        if (wait > 0) pause(wait)
        val tail = read(before.currentPage) ?: continue
        if (matches(tail)) return true
        if (tail.totalPages > before.currentPage && matches(read(tail.totalPages))) return true
    }
    return false
}
