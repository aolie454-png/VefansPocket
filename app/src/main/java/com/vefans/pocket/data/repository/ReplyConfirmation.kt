package com.vefans.pocket.data.repository

import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.ThreadDetailData

private val quote = Regex("""(?is)^\[quote].*?\[/quote]\s*""")
private val markup = Regex("""(?i)\[(?:localimg|local|attach)]\d+\[/(?:localimg|local|attach)]|\[/?(?:b|i|u|color|size|font|url)(?:=[^\]]+)?]""")
private fun String.compact() = filterNot { it.isWhitespace() || it == '\u200b' }

internal fun confirmsNewReply(
    before: ThreadDetailData?,
    after: ThreadDetailData?,
    account: AuthSession,
    submitted: String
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
        mine && (post.pid.toLongOrNull() ?: 0) > lastPid &&
            post.blocks.filterIsInstance<PostContentBlock.RichParagraph>()
                .joinToString("") { it.plainText }.compact() == expected
    }
}
