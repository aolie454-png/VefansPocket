package com.vefans.pocket

import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.repository.Submission
import com.vefans.pocket.data.update.AppUpdateManager
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.RichSpan
import com.vefans.pocket.ui.screens.thread.copyablePostText
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SubmissionTest {
    private fun message(text: String) = "<div class='box message'><p>$text</p></div>"

    @Test
    fun unknownResponsesNeverClearDrafts() {
        for (action in Submission.values()) {
            for (response in listOf("", "<form action='logging.php'></form>",
                "<a href='viewthread.php?tid=11'>其他主题</a>", message("操作未成功"),
                "<div class='alert_error'>错误</div>" + message("回复成功"))) {
                assertNotNull(action.error(response))
            }
        }
    }

    @Test
    fun requireConfirmationForTheRequestedAction() {
        assertNull(Submission.TOPIC.error(message("您的主题已经发布")))
        assertNull(Submission.REPLY.error(message("您的回复已提交，等待审核")))
        assertNull(Submission.PURCHASE.error(message("购买成功")))
        assertNull(Submission.RATE.error(message("感謝您的參與")))
        assertNull(Submission.PM.error(message("短消息已经发送")))
        assertNull(Submission.PROFILE.error(message("个人资料已更新")))
        assertNull(Submission.CHAT.error("ok"))
        assertNotNull(Submission.PM.error(message("购买成功")))
        assertNotNull(Submission.PURCHASE.error(message("积分不足，无法购买")))
        assertNotNull(Submission.CHAT.error("请先登录"))
        assertNotNull(Submission.RATE.error("HTTP 500"))
        assertNotNull(Submission.REPLY.error(message("未通过审核")))
    }

    @Test
    fun rejectUntrustedMirrorSettings() {
        assertEquals("https://bbs.kingto.info", AppPreferences.normalizeMirrorUrl("bbs.kingto.info"))
        for (url in listOf("http://bbs.kingto.info", "https://bbs.kingto.info.example.org",
            "https://other.example.org@bbs.kingto.info", "https://bbs.kingto.info:8443")) {
            assertNull(AppPreferences.normalizeMirrorUrl(url))
        }
    }

    @Test
    fun copyFloorPreservesVisibleTextAndSkipsLockedContent() {
        val blocks = listOf(
            PostContentBlock.RichParagraph(listOf(RichSpan("正文"), RichSpan("链接", linkUrl = "https://example.org"))),
            PostContentBlock.Image("image.jpg"),
            PostContentBlock.Quote("引用", listOf(RichSpan("原文"))),
            PostContentBlock.CodeBlock(code = "  x = 1"),
            PostContentBlock.Table(listOf(listOf("车名", "价格"), listOf("A", "10"))),
            PostContentBlock.HiddenReplyRequired("回复可见"),
            PostContentBlock.PaidContent("购买后显示", "10")
        )
        assertEquals("正文链接\n\n引用\n原文\n\n  x = 1\n\n车名\t价格\nA\t10", copyablePostText(blocks))
    }

    @Test
    fun apkNeedsMoreThanZipPrefix() {
        val temp = File.createTempFile("update", ".apk")
        try {
            temp.writeBytes("PK".toByteArray() + ByteArray(110000))
            assertTrue(runCatching { AppUpdateManager.verifyApk(temp, temp.length()) }.isFailure)
            assertTrue(runCatching { AppUpdateManager.verifyApk(temp, temp.length() + 1) }.isFailure)
        } finally {
            temp.delete()
        }
    }
}
