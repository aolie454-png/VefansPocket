package com.vefans.pocket

import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.ForumPageData
import com.vefans.pocket.data.model.ThreadSummary
import com.vefans.pocket.data.parser.VefansHtmlParser
import com.vefans.pocket.data.repository.Submission
import com.vefans.pocket.data.repository.confirmTopicFromRedirect
import com.vefans.pocket.data.repository.confirmsNewTopic
import com.vefans.pocket.data.repository.topicTitleMatches
import com.vefans.pocket.data.repository.verifyNewTopic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TopicConfirmationTest {
    private val account = AuthSession(username = "tester", uid = "42")
    private val parser = VefansHtmlParser { it }

    private fun threadSummary(
        tid: String,
        title: String,
        author: String = "tester",
        authorUid: String? = "42"
    ) = ThreadSummary(tid = tid, title = title, author = author, authorUid = authorUid)

    private val before = ForumPageData(
        fid = "7",
        forumName = "综合讨论",
        threads = listOf(
            threadSummary("100", "旧主题"),
            threadSummary("99", "重复标题测试")
        )
    )

    private fun redirectThreadHtml(
        tid: Int,
        title: String,
        fid: Int = 7,
        uid: Int = 42,
        author: String = "tester"
    ) = """
        <html><head><title>$title - 综合讨论 - 模载联合支援站</title></head><body>
        <div id="foruminfo"><div id="nav"><a href="forumdisplay.php?fid=$fid">综合讨论</a></div></div>
        <form id="fastpostform" action="post.php?action=reply&amp;fid=$fid&amp;tid=$tid"></form>
        <div class="mainbox viewthread"><h1>$title</h1>
        <table id="pid500"><tr>
          <td class="postauthor"><cite><a href="space.php?action=viewpro&amp;uid=$uid">$author</a></cite></td>
          <td class="postcontent"><div id="postmessage_500" class="t_msgfont">正文内容</div></td>
        </tr></table></div></body></html>
    """

    @Test
    fun topicReceiptsDistinguishRedirectFromSuccessAndRejection() {
        assertNull(Submission.TOPIC.error("<div id='messagetext'>感谢您的发帖，正在转入主题</div>"))
        assertNull(Submission.TOPIC.error("<div class='alert_success'>您的主題已成功發表</div>"))
        assertEquals("标题太短", Submission.TOPIC.error("<div class='alert_error'>标题太短</div>"))
        assertEquals(Submission.TOPIC.unknown, Submission.TOPIC.error(redirectThreadHtml(101, "新帖标题")))
    }

    @Test
    fun titleMatchingHandlesCategoryPrefixWithoutSubstringFalsePositives() {
        assertTrue(topicTitleMatches("测试主题", "测试主题"))
        assertTrue(topicTitleMatches("[讨论] 测试主题", "测试主题"))
        assertTrue(topicTitleMatches("  [求助]   测 试 主 题 ", "测试主题"))
        assertFalse(topicTitleMatches("测试主题补充", "测试主题"))
        assertFalse(topicTitleMatches("", "测试主题"))
        assertFalse(topicTitleMatches("测试主题", "   "))
    }

    @Test
    fun directRedirectConfirmsMatchingNewThread() {
        val html = redirectThreadHtml(101, "[讨论] 新帖标题")
        assertEquals(
            "101",
            confirmTopicFromRedirect(before, html, "7", account, "新帖标题", parser)
        )
    }

    @Test
    fun directRedirectRejectsOldOtherAuthorWrongForumOrNoBaseline() {
        assertNull(confirmTopicFromRedirect(before, redirectThreadHtml(100, "旧主题"), "7", account, "旧主题", parser))
        assertNull(confirmTopicFromRedirect(before, redirectThreadHtml(101, "新帖标题", uid = 51, author = "other"), "7", account, "新帖标题", parser))
        assertNull(confirmTopicFromRedirect(before, redirectThreadHtml(101, "新帖标题", fid = 8), "7", account, "新帖标题", parser))
        assertNull(confirmTopicFromRedirect(before, redirectThreadHtml(101, "不同标题"), "7", account, "新帖标题", parser))
        assertNull(confirmTopicFromRedirect(null, redirectThreadHtml(101, "新帖标题"), "7", account, "新帖标题", parser))
    }

    @Test
    fun boardFallbackConfirmsDelayedTopicAndRejectsDuplicates() = runBlocking {
        val waits = mutableListOf<Long>()
        var reads = 0
        val after = before.copy(
            threads = listOf(threadSummary("101", "[分享] 新帖标题")) + before.threads
        )
        val confirmedTid = verifyNewTopic(before, account, "新帖标题", { waits.add(it) }) {
            when (++reads) {
                1 -> before
                2 -> null
                else -> after
            }
        }
        assertEquals("101", confirmedTid)
        assertEquals(3, reads)
        assertEquals(listOf(600L, 1500L), waits)

        assertNull(confirmsNewTopic(before, before, account, "重复标题测试"))
        assertNull(confirmsNewTopic(before, before.copy(threads = listOf(threadSummary("101", "新帖标题", "other", "99"))), account, "新帖标题"))
        assertNull(confirmsNewTopic(before, after.copy(fid = "8"), account, "新帖标题"))
        assertNull(verifyNewTopic(null, account, "新帖标题", {}) { error("no baseline") })
    }
}
