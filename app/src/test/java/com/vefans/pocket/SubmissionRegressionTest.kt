package com.vefans.pocket
import com.vefans.pocket.data.network.singleSubmission
import com.vefans.pocket.data.model.*
import com.vefans.pocket.data.parser.VefansHtmlParser
import com.vefans.pocket.data.repository.*
import com.vefans.pocket.ui.screens.messages.mergeMessages
import com.vefans.pocket.ui.screens.chat.alignChatRows
import org.junit.Test
import org.junit.Assert.*
class SubmissionRegressionTest {
    val parser = VefansHtmlParser { it }
    val user = AuthSession(username="tester",uid="42")
    fun forum(id:String) = parser.parseForum("""
        <table><tbody id="normalthread_$id"><tr>
        <th><a href="viewthread.php?tid=100">我的分享</a></th>
        <td class="author"><cite><a href="space.php?uid=42">tester</a></cite></td>
        </tr></tbody></table>""", "7", 1)
    @Test fun deniedPageCannotProveNewTopic() {
        val denied = parser.parseForum("<div class='alert_error'>请先登录</div>", "7", 1)
        assertNotNull(denied.accessDeniedMessage)
        val old = forum("100")
        assertNull(confirmsNewTopic(denied,old,user,"我的分享"))
    }
    @Test fun malformedBaseline() {
        val bad = forum("")
        assertEquals("100",bad.threads.single().tid)
        val after = forum("100")
        assertNull(confirmsNewTopic(bad,after,user,"我的分享"))
    }
    @Test fun replyBody() {
        val post=PostItem("100",1,"1#","tester","42")
        val before=ThreadDetailData("7",title="test",posts=listOf(post))
        fun check(submitted:String, block:PostContentBlock){
            val after=before.copy(posts=listOf(post.copy(pid="101",blocks=listOf(block))))
            assertTrue(confirmsNewReply(before,after,user,submitted))
        }
        check("[图片]\n[local]1[/local]",PostContentBlock.Image("pic.jpg"))
        check("[s]文字[/s]",PostContentBlock.RichParagraph(listOf(RichSpan("文字",strikethrough=true))))
    }
    @Test fun privateMessages() {
        fun pm(id:String,n:Long,text:String)=PmItem(id,"peer",subject="Re: 站内私信",preview=text,pmid=n,isFromMe=true)
        val old=listOf(pm("local_1",11,"消息甲"),pm("local_2",12,"消息乙"))
        val result=mergeMessages(old,listOf(pm("s_20",20,"消息甲")))
        assertEquals(listOf("消息甲","消息乙"),result.map { it.preview })
        assertEquals(result, mergeMessages(result, listOf(pm("s_20",20,"消息甲"))))
    }
    @Test fun negativeReceiptIsRejected() {
        val msg="<div id='messagetext'>您的回复并没有发布成功</div>"
        assertEquals("您的回复并没有发布成功", Submission.REPLY.error(msg))
    }

    @Test fun duplicatesSurviveSlidingWindow() {
        fun row(id: String) = ChatMessage(id, "a", content = "same", timestamp = "10:00")
        val last = row("other").copy(content = "other")
        val old = listOf(row("0"), row("1"), last)
        val next = alignChatRows(old, listOf(row("0"), last, row("1")))
        assertEquals("1", next.first().id)
        assertEquals(3, next.distinctBy { it.id }.size)
        assertEquals(next, alignChatRows(next, listOf(row("0"), last, row("1"))))
    }

    @Test fun pureImageNeedsMatchingUidAndCount() {
        val post = PostItem("101", 2, "2#", "tester", "42", blocks = listOf(PostContentBlock.Image("a")))
        for (uid in listOf("42", "43", null)) for (count in 1..9) {
            val page = ThreadDetailData("7", title="test", posts=listOf(post.copy(authorUid=uid)))
            assertEquals(uid == "42" && count == 1,
                page.findNewReply(100, user, "[图片]", emptyList(), count) != null)
        }
    }

    @Test fun formAndAttachmentWritesAreOneShot() {
        val form = okhttp3.FormBody.Builder().add("message","内容").build()
        val multipart = okhttp3.MultipartBody.Builder().addFormDataPart("attach[]","a").build()
        for (body in listOf<okhttp3.RequestBody>(form, multipart)) {
            val wrapped = body.singleSubmission()
            assertTrue(wrapped.isOneShot())
            assertEquals(body.contentType(), wrapped.contentType())
            assertEquals(body.contentLength(), wrapped.contentLength())
            assertEquals(okio.Buffer().also { body.writeTo(it) }, okio.Buffer().also { wrapped.writeTo(it) })
        }
    }

    @Test fun ambiguousReceiptsRequireReadBack() {
        for (kind in listOf(Submission.TOPIC, Submission.REPLY)) {
            for (text in listOf("服务器错误", "未能确认是否发表成功", "账号需要审核", "网络超时")) {
                assertEquals(kind.unknown, kind.error("<div id='messagetext'>$text</div>"))
            }
            assertNotNull(kind.error("<div id='messagetext'><p>感谢您的发帖</p><p>实际没有发表成功</p></div>"))
            assertNull(kind.error("<div id='messagetext'>感谢您的发帖，如果没有自动跳转请点击这里</div>"))
        }
    }
}
