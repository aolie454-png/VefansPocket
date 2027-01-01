package com.vefans.pocket

import com.vefans.pocket.data.model.*
import com.vefans.pocket.data.repository.matchingReplyPid
import com.vefans.pocket.ui.components.buildPaginationTokens
import com.vefans.pocket.ui.components.PaginationToken
import com.vefans.pocket.ui.screens.messages.followsNewMessages
import com.vefans.pocket.ui.screens.messages.mergeMessages
import com.vefans.pocket.ui.screens.post.ReplyTarget
import com.vefans.pocket.ui.screens.profile.replaceProfileSection
import org.junit.Assert.*
import org.junit.Test

class InteractionTest {
    @Test fun refreshPreservesEveryUnsavedSectionAndEditsMadeDuringSubmission() {
        for (saved in -1..3) for (section in 0..3) {
            val sameSection = section == saved
            assertFalse(replaceProfileSection(sameSection, false, true))
            assertEquals(sameSection, replaceProfileSection(sameSection, true, true))
            assertTrue(replaceProfileSection(sameSection, true, false))
        }
    }

    @Test fun onlyAnIdleReaderAtTheEndFollowsNewMessages() {
        assertTrue(followsNewMessages(false, false))
        assertFalse(followsNewMessages(true, false))
        assertFalse(followsNewMessages(false, true))
        assertFalse(followsNewMessages(true, true))
    }

    @Test fun incomingWindowKeepsOlderMessagesAndUpdatesReadFlags() {
        fun message(n: Int) = PmItem("r_$n", "user", subject = "test", pmid = n.toLong(), isUnread = true)
        val old = (1..40).map(::message)
        for (start in 1..41) {
            val incoming = (start..50).map { message(it).copy(isUnread = false) }
            val merged = mergeMessages(old, incoming)
            assertEquals((1L..50L).toList(), merged.map { it.pmid })
            assertEquals(start - 1, merged.count { it.isUnread })
            assertEquals(merged, mergeMessages(merged, incoming))
        }
    }

    @Test fun quotesRetainTheirTargetAndOnlyTheExcerptNeededByTheForum() {
        val post = PostItem("101", 12, "12#", "user", "42", postTime = "10:00",
            blocks = listOf(PostContentBlock.RichParagraph(listOf(RichSpan("帖".repeat(300))))))
        val quote = ReplyTarget.from(post, true)
        assertEquals("帖".repeat(180), quote.excerpt)
        assertEquals("101", quote.pid)
        assertEquals(12, quote.floorNumber)
        assertEquals("user", quote.author)
        assertEquals("", ReplyTarget.from(post, false).excerpt)
    }

    @Test fun replyShortcutLocatesTheMatchingFloorEvenWhenAnotherReplyFollows() {
        val post = PostItem("100", 1, "1#", "user", "42",
            blocks = listOf(PostContentBlock.RichParagraph(listOf(RichSpan("test")))))
        val before = ThreadDetailData("7", title = "first", posts = listOf(post))
        val after = before.copy(posts = listOf(post, post.copy(pid = "101"), post.copy(pid = "102", authorUid = "2")))
        val user = AuthSession(username = "user", uid = "42")
        assertEquals("101", matchingReplyPid(before, after, user, "test", emptyList()))
        assertNull(matchingReplyPid(before, after, user, "other", emptyList()))
    }

    @Test fun pagerFollowsBothDirectionsAndKeepsBothNeighbours() {
        fun numbers(page: Int, total: Int) = buildPaginationTokens(page, total)
            .map { (it as? PaginationToken.Page)?.number }
        assertEquals(listOf(2, 3, 4, null, 619), numbers(3, 619))
        assertEquals(listOf(3, 4, 5, null, 619), numbers(4, 619))
        assertEquals(listOf(1, null, 617, 618, 619), numbers(619, 619))
        assertEquals(listOf(1, null, 617, 618, 619), numbers(618, 619))
        assertEquals(listOf(1, null, 616, 617, 618), numbers(617, 619))
        assertEquals(listOf(1, null, 615, 616, 617), numbers(616, 619))
        for (total in (2..30) + listOf(619, 10000)) for (page in 1..total) {
            val slots = numbers(page, total)
            val pages = slots.filterNotNull()
            assertEquals(minOf(5, total), slots.size)
            assertEquals(pages.distinct().sorted(), pages)
            assertTrue(page in pages)
            assertTrue(pages.all { it in 1..total })
            if (page > 1) assertTrue(page - 1 in pages)
            if (page < total) assertTrue(page + 1 in pages)
            if (total > 5) assertEquals(1, slots.count { it == null })
        }
    }
}
