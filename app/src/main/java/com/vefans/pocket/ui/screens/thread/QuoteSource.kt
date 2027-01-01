package com.vefans.pocket.ui.screens.thread

import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.ThreadDetailData

internal fun quoteFloor(q: PostContentBlock.Quote): Int? =
    Regex("""(?:^|回复|回覆|引用|来自|來自)\s*(?:[#＃]|第)\s*(\d+)\s*(?:楼|樓|层|層|的帖子|$)""")
        .find(q.title)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

// Check actual floor numbers. Servers can use different page sizes or omit deleted posts.
internal suspend fun locateQuote(quote: PostContentBlock.Quote, read: suspend (Int) -> ThreadDetailData): Pair<Int, String>? {
    val number = quoteFloor(quote) ?: return null
    val first = read(1)
    var lo = 1
    var hi = first.totalPages
    var page = 1
    while (lo <= hi) {
        val detail = if (page == 1) first else read(page)
        val posts = if (page == 1) listOfNotNull(detail.poll?.opener) + detail.posts else detail.posts
        posts.firstOrNull { it.floorNumber == number }?.let { return page to it.pid }
        val min = posts.minOfOrNull { it.floorNumber } ?: return null
        val max = posts.maxOf { it.floorNumber }
        when {
            number < min -> hi = page - 1
            number > max -> lo = page + 1
            else -> return null
        }
        if (lo > hi) break
        page = if (page == 1) ((number - 1) / max.coerceAtLeast(1) + 1).coerceIn(lo, hi)
            else lo + (hi - lo) / 2
    }
    return null
}
