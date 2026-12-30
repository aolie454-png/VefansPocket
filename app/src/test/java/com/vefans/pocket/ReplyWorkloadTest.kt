package com.vefans.pocket

import com.vefans.pocket.data.model.*
import com.vefans.pocket.data.repository.confirmsNewReply
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureNanoTime

class ReplyWorkloadTest {
    @Test fun confirmAcrossMirrorPaths() {
        val account = AuthSession(username = "u", uid = "1")
        val original = PostItem("1", 1, "1#", "u", "1")
        val before = ThreadDetailData("1", title = "test", posts = listOf(original))
        val pack = List(512) { ForumSmileyItem(":$it:", "https://bbs.vefans.com/images/smilies/set/$it.gif?v=1") }
        for (count in listOf(1, 16, 256)) {
            val spans = List(count) { RichSpan(smileyUrl = "https://bbs.kingto.info/images/smilies/set/$it.gif#img") }
            val reply = original.copy(pid = "2", blocks = listOf(PostContentBlock.RichParagraph(spans)))
            val after = before.copy(posts = listOf(reply))
            val body = pack.take(count).joinToString("") { it.code }
            fun checkReply() = assertTrue(confirmsNewReply(before, after, account, body, pack))
            checkReply()
            if (System.getenv("VEFANS_BENCH") == "1") {
                repeat(15) { checkReply() }
                val times = List(21) { measureNanoTime { repeat(3) { checkReply() } } / 3 }
                println("spans=$count medianNs=" + times.sorted()[10])
            }
        }
    }
}
