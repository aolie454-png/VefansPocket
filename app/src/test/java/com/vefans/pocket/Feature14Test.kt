package com.vefans.pocket

import com.vefans.pocket.data.model.*
import com.vefans.pocket.ui.components.keywordRanges
import com.vefans.pocket.ui.components.posterCovers
import com.vefans.pocket.ui.library.*
import com.vefans.pocket.ui.screens.thread.*
import com.vefans.pocket.ui.screens.messages.forMessageTab
import com.vefans.pocket.ui.screens.messages.messageCategories
import com.vefans.pocket.ui.screens.post.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Feature14Test {
    private fun post(vararg blocks: PostContentBlock) = PostItem("50", 1, "1#", "甲", blocks = blocks.toList())
    private fun text(value: String) = PostContentBlock.RichParagraph(listOf(RichSpan(value)))

    @Test fun codesStayWithTheirOwnLinkAndFloor() {
        val source = post(
            PostContentBlock.RichParagraph(listOf(RichSpan("百度链接", linkUrl = "https://pan.baidu.com/s/1abc"))),
            text("提取码：aB27  解压密码：test"),
            text("https://www.lanzoux.com/s/123 密码: b35D"),
            text("https://pan.quark.cn/s/1?pwd=abcd 提取码：aaaa"),
            text("https://pan.baidu.com/s/2 解压密码 5678"),
            text("https://pan.baidu.com.bad.test/s/1 提取码：aaaa")
        )
        assertEquals("aB27", cloudPasscode(source, "https://pan.baidu.com/s/1abc"))
        assertEquals("b35D", cloudPasscode(source, "https://www.lanzoux.com/s/123"))
        assertEquals("abcd", cloudPasscode(source, "https://pan.quark.cn/s/1?pwd=abcd"))
        assertNull(cloudPasscode(source, "https://pan.baidu.com/s/2"))
        assertNull(cloudPasscode(source, "https://pan.baidu.com.bad.test/s/1"))
        assertNull(cloudPasscode(post(text("提取码：zzzz")), "https://pan.baidu.com/s/1abc"))
    }

    @Test fun hiddenOrAmbiguousPasscodesAreNotCopied() {
        val url = "https://pan.baidu.com/s/1"
        assertNull(cloudPasscode(post(PostContentBlock.HiddenReplyRequired("$url 提取码：abcd")), url))
        assertNull(cloudPasscode(post(text("$url 提取码：abcd"), text("$url 提取码：efgh")), url))
    }

    @Test fun downloadsUseAttachmentIdAcrossMirrors() {
        val file = AttachmentItem("30", "地图.zip", "url", needsPurchase = true)
        assertEquals(file.downloadKey, file.copy(downloadUrl = "other").downloadKey)
    }

    @Test fun savedDatesUseCalendarOrderAndMissingDatesComeLast() {
        val a = Visit("1", "一", saved = 1, forum = "A", postTime = "2026-10-1 1:02")
        val b = Visit("2", "二", saved = 2, forum = "B", postTime = "2026-2-23 16:33")
        val c = Visit("3", "三", saved = 3)
        val rows = listOf(b, c, a)
        assertEquals(listOf(a,b,c), rows.orderedBy(SavedOrder.POSTED))
        assertEquals(listOf(a,b,c), rows.orderedBy(SavedOrder.FORUM))
        assertEquals(listOf(c,b,a), rows.orderedBy(SavedOrder.SAVED))
    }

    @Test fun keywordHighlightEscapesPunctuation() {
        assertEquals(listOf(0..2, 4..6, 8..10), keywordRanges("A+B a+b Bus", "a+b bus"))
        assertTrue(keywordRanges("test", "  ").isEmpty())
    }

    @Test fun pinnedTermsSurviveClearingAndRotation() {
        val pinned = setOf("地图")
        var rows = listOf("地图")
        repeat(100) { rows = historyTerms(rows, pinned, it.toString()) }
        assertEquals(21, rows.size)
        assertEquals("地图", rows.first())
        assertEquals(listOf("地图"), historyTerms(rows, pinned, null))
    }

    @Test fun coversAreUniqueAndFromTheOpener() {
        val image = PostContentBlock.Image("tiny", originalUrl = "full")
        val first = post(image, image, PostContentBlock.Image("second"))
        val page = ThreadDetailData("7", title = "A", posts = listOf(first, post(PostContentBlock.Image("other")).copy(floorNumber = 2)))
        assertEquals(listOf("full", "second"), posterCovers(page, "7"))
        assertTrue(posterCovers(page.copy(accessDeniedMessage = "无权限"), "7").isEmpty())
    }

    @Test fun dragKeepsAllPhotosAndEditorSlots() {
        for (count in 2..9) for (from in 0 until count) for (to in 0 until count) {
            val files = (1..count).map { PendingUploadFile("$it", "$it.png", "image/png", File("$it.png")) }
            val moved = movePhoto(files, from, to)
            assertEquals(files, movePhoto(moved, to, from))
            val state = WysiwygEditorState(files.map { EditorBlock.LocalAttachment(fileId = it.id) })
            state.reorderPhotos(files, moved)
            assertEquals(moved.map { it.id }, state.blocks.map { (it as EditorBlock.LocalAttachment).fileId })
            assertEquals((1..count).toList(), Regex("""\[local](\d+)""").findAll(state.toBbcode(moved)).map { it.groupValues[1].toInt() }.toList())
        }
    }

    @Test fun unreadCategoriesPartitionWithoutDuplication() {
        val plain = PmItem("a", "甲", subject = "Re: 站内私信", isUnread = true)
        val sys = plain.copy(id = "b", sender = "系统通知", subject = "积分变化")
        val reply = sys.copy(id = "c", subject = "有人回复了你的帖子")
        val groups = listOf(PmConversation("甲", messages = listOf(plain)),
            PmConversation("系统通知", messages = listOf(sys, reply)))
        val tabs = listOf(0,2,3).flatMap { groups.forMessageTab(it) }
        assertEquals(listOf(plain, sys, reply), tabs.flatMap { it.messages })
        assertEquals(3, tabs.sumOf { it.unreadCount })
    }

    @Test fun messagePartitionPreservesOrderAndIncomingUnreadCounts() {
        val random = kotlin.random.Random(2026)
        repeat(100) {
            val groups = List(6) { peer ->
                val name = if (peer == 0) "系统通知" else "用户$peer"
                PmConversation(name, messages = List(30) { i ->
                    PmItem("$peer-$i", name, subject = listOf("回复了你", "你好", "回帖通知", "积分变化").random(random),
                        isUnread = random.nextBoolean(), isFromMe = random.nextBoolean(), pmid = i.toLong())
                })
            }
            val rows = groups.flatMap { it.messages }
            val result = groups.messageCategories()
            assertTrue(result.keys.all { it in setOf(0, 2, 3) })
            val parts = result.values.flatten()
            assertEquals(rows.map { it.id }.sorted(), parts.flatMap { it.messages }.map { it.id }.sorted())
            assertEquals(rows.count { it.isUnread && !it.isFromMe }, parts.sumOf { it.unreadCount })
            for (part in parts) assertTrue(part.messages.zipWithNext().all { (a,b) -> a.pmid < b.pmid })
            for (tab in result.values) assertTrue(tab.zipWithNext().all { (a,b) ->
                if ((a.unreadCount > 0) != (b.unreadCount > 0)) a.unreadCount > 0
                else a.messages.last().pmid >= b.messages.last().pmid
            })
        }
    }
}
