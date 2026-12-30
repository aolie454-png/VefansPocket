package com.vefans.pocket.data.repository

import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.model.ForumSmileyItem
import com.vefans.pocket.data.model.smileyPath
import kotlinx.coroutines.delay

private val quote = Regex("""(?is)^\[quote].*?\[/quote]\s*""")
private val markup = Regex("""(?i)\[(?:localimg|local|attach)]\d+\[/(?:localimg|local|attach)]|\[/?(?:b|i|u|s|strike|del|color|size|font|url|align|float|email)(?:=[^\]]+)?]""")
private val localImage = Regex("""(?i)\[(localimg|local)](\d+)\[/\1]""")
internal val verificationWaits = listOf(0L, 600L, 1500L, 3000L)

internal fun ThreadDetailData.replyBoundary(): Long? {
    if (accessDeniedMessage != null || currentPage != totalPages || currentPage < 1) return null
    return posts.maxOfOrNull { it.pid.toLongOrNull()?.takeIf { n -> n > 0 } ?: return null }
}

private fun String.compact() = filterNot { it.isWhitespace() || it == '\u200b' }

internal fun confirmsNewReply(
    before: ThreadDetailData?,
    after: ThreadDetailData?,
    account: AuthSession,
    submitted: String,
    smileys: List<ForumSmileyItem> = emptyList()
): Boolean = matchingReplyPid(before, after, account, submitted, smileys) != null

internal fun matchingReplyPid(
    before: ThreadDetailData?,
    after: ThreadDetailData?,
    account: AuthSession,
    submitted: String,
    smileys: List<ForumSmileyItem>
): String? {
    if (before == null || after == null || before.tid != after.tid) return null
    return after.findNewReply(before.replyBoundary() ?: return null, account, submitted, smileys)
}

internal fun ThreadDetailData.findNewReply(
    lastPid: Long, account: AuthSession, submitted: String, smileys: List<ForumSmileyItem>,
    expectedImages: Int? = null
): String? {
    if (accessDeniedMessage != null || lastPid <= 0) return null
    val body = submitted.replace(quote, "")
    val expected = body.replace(markup, "").compact()
    val imageOnly = expected.isEmpty() || expected == "[图片]"
    val count = if (imageOnly) expectedImages ?: localImage.findAll(body)
        .map { it.groupValues[2] }.distinct().count() else 0
    if (imageOnly && count == 0 && expected.isEmpty()) return null
    // Build only on the first rendered smiley. Null means conflicting codes.
    val codes by lazy(LazyThreadSafetyMode.NONE) {
        val index = HashMap<String, String?>(smileys.size * 4 / 3 + 1)
        for (item in smileys) {
            val path = item.path
            if (path !in index) index[path] = item.code
            else if (index[path] != item.code) index[path] = null
        }
        index
    }
    return posts.singleOrNull { post ->
        if (!isAccountAuthor(account, post.author, post.authorUid) || (post.pid.toLongOrNull() ?: 0) <= lastPid) return@singleOrNull false
        val rendered = StringBuilder()
        for (block in post.blocks.filterIsInstance<PostContentBlock.RichParagraph>()) {
            for (span in block.spans) {
                val image = span.smileyUrl
                if (image == null) {
                    rendered.append(span.text)
                } else {
                    rendered.append(codes[image.smileyPath()] ?: return@singleOrNull false)
                }
            }
        }
        val text = rendered.toString().compact()
        if (imageOnly && count > 0) {
            val images = post.blocks.filterIsInstance<PostContentBlock.Image>().map { it.originalUrl ?: it.url }
                .filter { it.isNotBlank() }.distinct()
            val files = (post.attachments + post.blocks.filterIsInstance<PostContentBlock.Attachment>().map { it.item })
                .filter { it.isImage }.distinctBy { it.aid }
            !account.uid.isNullOrBlank() && post.authorUid == account.uid &&
                (text.isEmpty() || text == expected) && maxOf(images.size, files.size) == count &&
                post.blocks.all { it is PostContentBlock.Image || it is PostContentBlock.RichParagraph ||
                    (it is PostContentBlock.Attachment && it.item.isImage) }
        } else text == expected
    }?.pid
}

// Only the reader is passed into this routine. Never replay a POST after an uncertain receipt.
internal suspend fun verifyNewReply(
    before: ThreadDetailData?,
    account: AuthSession,
    submitted: String,
    smileys: List<ForumSmileyItem>,
    pause: suspend (Long) -> Unit = { delay(it) },
    read: suspend (Int) -> ThreadDetailData?
): Boolean {
    if (before?.replyBoundary() == null) return false
    return scanReplyPages(before.currentPage, pause = pause, read = read) { page ->
        matchingReplyPid(before, page, account, submitted, smileys)
    } != null
}

internal suspend fun scanReplyPages(
    start: Int,
    waits: List<Long> = verificationWaits,
    pause: suspend (Long) -> Unit = { delay(it) },
    read: suspend (Int) -> ThreadDetailData?,
    match: (ThreadDetailData) -> String?
): String? {
    for (wait in waits) {
        if (wait > 0) pause(wait)
        val tail = read(start) ?: continue
        match(tail)?.let { return it }
        if (tail.totalPages > start) {
            read(tail.totalPages)?.let { match(it) }?.let { return it }
        }
    }
    return null
}
