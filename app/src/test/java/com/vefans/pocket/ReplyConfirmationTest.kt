package com.vefans.pocket

import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.ForumSmileyItem
import com.vefans.pocket.data.repository.verifyNewReply
import kotlinx.coroutines.runBlocking
import com.vefans.pocket.data.parser.VefansHtmlParser
import com.vefans.pocket.data.repository.Submission
import com.vefans.pocket.data.repository.confirmsNewReply
import org.junit.Assert.*
import org.junit.Test

class ReplyConfirmationTest {
    private val account = AuthSession(username = "tester", uid = "42")
    private val parser = VefansHtmlParser { it }
    private fun row(pid: Int, uid: Int = 42, text: String = "感谢分享") = """
        <table id="pid$pid"><tr><td class="postauthor"><cite>
        <a href="space.php?action=viewpro&amp;uid=$uid">tester</a></cite></td>
        <td class="postcontent"><div id="postmessage_$pid" class="t_msgfont">$text</div></td></tr></table>
    """
    private val before = parser.parseThread(row(100), "9", 1)

    @Test fun directRedirectRequiresNewMatchingFloor() {
        val page = row(100) + row(101) + row(102, 51)
        assertEquals(Submission.REPLY.unknown, Submission.REPLY.error(page))
        assertTrue(confirmsNewReply(before, parser.parseThread(page, "9", 1), account, "感谢分享"))
        assertTrue(confirmsNewReply(before, parser.parseThread(row(101), "9", 2), account,
            "[quote]原帖[/quote][b]感谢分享[/b][local]1[/local]"))
    }

    @Test fun oldDuplicateOtherAuthorAndPartialTextAreInsufficient() {
        for (html in listOf(row(100), row(101, 51), row(102, text = "感谢分享更多内容"), "")) {
            assertFalse(confirmsNewReply(before, parser.parseThread(html, "9", 1), account, "感谢分享"))
        }
        assertFalse(confirmsNewReply(null, before, account, "感谢分享"))
        assertFalse(confirmsNewReply(before, parser.parseThread(row(101), "8", 1), account, "感谢分享"))
    }

    @Test fun receiptsDistinguishRedirectFromSuccessAndRejection() {
        assertNull(Submission.REPLY.error("<div id='messagetext'>感谢您的回帖，正在转入主题</div>"))
        assertNull(Submission.REPLY.error("<div class='alert_success'>您的回覆已成功發表</div>"))
        assertEquals("字数不足", Submission.REPLY.error("<div class='alert_error'>字数不足</div>"))
        assertNotNull(Submission.REPLY.error("<div class='box message'><p>正在转入</p></div>"))
    }

    @Test fun delayedFloorAfterStaleAndUnavailablePageIsConfirmed() = runBlocking {
        val waits = mutableListOf<Long>()
        var reads = 0
        val confirmed = verifyNewReply(before, account, "感谢分享", emptyList(), { waits.add(it) }) {
            assertEquals(1, it)
            when (++reads) {
                1 -> before
                2 -> null
                else -> parser.parseThread(row(101), "9", 1)
            }
        }
        assertTrue(confirmed)
        assertEquals(3, reads)
        assertEquals(listOf(600L, 1500L), waits)
    }

    @Test fun newLastPageIsCheckedWithoutFurtherRetries() = runBlocking {
        val reads = mutableListOf<Int>()
        val confirmed = verifyNewReply(before, account, "感谢分享", emptyList(), { fail("unexpected retry") }) { page ->
            reads.add(page)
            if (page == 1) before.copy(totalPages = 2) else parser.parseThread(row(101), "9", 2)
        }
        assertTrue(confirmed)
        assertEquals(listOf(1, 2), reads)
    }

    @Test fun repeatedOldFloorNeverClearsDraftAsSuccess() = runBlocking {
        var reads = 0
        assertFalse(verifyNewReply(before, account, "感谢分享", emptyList(), {}) { reads++; before })
        assertEquals(3, reads)
        assertFalse(verifyNewReply(null, account, "感谢分享", emptyList(), {}) { error("no baseline") })
    }

    @Test fun renderedSmileyMatchesOnlyTheOriginalCodeAcrossMirrors() {
        val img = """<img src="images/smilies/general/az.jpg" smilieid="491" border="0" alt="" />"""
        val after = parser.parseThread(row(101, text = "感谢分享$img"), "9", 1)
        val codes = listOf(ForumSmileyItem(":az:", "https://bbs.vefans.com/images/smilies/general/az.jpg"))
        assertTrue(confirmsNewReply(before, after, account, "感谢分享 :az:", codes))
        assertFalse(confirmsNewReply(before, after, account, "感谢分享 :other:", codes))
        assertFalse(confirmsNewReply(before, after, account, "感谢分享", codes))
        assertTrue(confirmsNewReply(before, parser.parseThread(row(101, text = img), "9", 1), account, ":az:", codes))
    }
}
