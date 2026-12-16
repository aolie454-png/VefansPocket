package com.vefans.pocket

import com.vefans.pocket.data.model.AuthSession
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
}
