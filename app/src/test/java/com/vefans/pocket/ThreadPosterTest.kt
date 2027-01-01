package com.vefans.pocket

import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.PostItem
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.ui.components.threadPosterData
import org.junit.Assert.*
import org.junit.Test

class ThreadPosterTest {
    private val url = "https://bbs.vefans.com/viewthread.php?tid=7"
    private val opener = PostItem("11", 1, "1#", "楼主",
        avatarUrl = "avatar.jpg", postTime = "2027-01-01 12:16",
        blocks = listOf(PostContentBlock.Image("preview", originalUrl = "original")))
    private val first = ThreadDetailData("7", title = "地图", posts = listOf(opener))

    @Test fun posterUsesOriginalCoverAndSameLinkAsClipboard() {
        val poster = threadPosterData("7", "备用标题", url, first)
        assertEquals("地图", poster.title)
        assertEquals("楼主", poster.author)
        assertEquals("avatar.jpg", poster.avatarUrl)
        assertEquals(opener.postTime, poster.postTime)
        assertEquals("original", poster.coverImageUrl)
        assertEquals(url, poster.shareUrl)
    }

    @Test fun noReplyOrRestrictedPageCanSupplyPosterAuthorOrCover() {
        val pages = listOf(null, first.copy(tid = "8"), first.copy(accessDeniedMessage = "无权查看"),
            first.copy(posts = listOf(opener.copy(floorNumber = 2))))
        for (page in pages + (2..50).map { first.copy(currentPage = it) }) {
            val poster = threadPosterData("7", "备用标题", url, page)
            assertTrue(poster.author.isBlank())
            assertNull(poster.avatarUrl)
            assertTrue(poster.postTime.isBlank())
            assertNull(poster.coverImageUrl)
            assertEquals(url, poster.shareUrl)
        }
    }
}
