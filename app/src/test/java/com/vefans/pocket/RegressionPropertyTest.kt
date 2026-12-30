package com.vefans.pocket

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vefans.pocket.data.model.*
import com.vefans.pocket.data.repository.*
import com.vefans.pocket.data.update.AppUpdateManager
import com.vefans.pocket.ui.screens.search.SearchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class RegressionPropertyTest {
    private val account = AuthSession(username = "u", uid = "1")
    private val post = PostItem("100", 1, "1#", "u", "1")
    private val before = ThreadDetailData("7", title = "test", posts = listOf(post))
    private val topic = ThreadSummary(tid = "100", title = "abc", author = "u", authorUid = "1")
    private val forum = ForumPageData(fid = "8", forumName = "test", threads = listOf(topic))

    @Test fun newIdSameAccountSameTargetAndMatchingTextAreAllRequired() {
        for (id in listOf("bad", "0", "99", "100", "101", "9223372036854775807")) {
            for (uid in listOf("1", "2")) for (same in listOf(false, true)) for (body in listOf("abc", "abcd")) {
                val expected = (id.toLongOrNull() ?: 0) > 100 && uid == "1" && same && body == "abc"
                val block = PostContentBlock.RichParagraph(listOf(RichSpan(body)))
                val reply = post.copy(pid = id, authorUid = uid, blocks = listOf(block))
                val page = before.copy(tid = if (same) "7" else "9", posts = listOf(reply))
                assertEquals(expected, confirmsNewReply(before, page, account, "[quote]a[/quote][b]abc[/b]"))
                val row = topic.copy(tid = id, authorUid = uid, title = "[原] $body")
                val after = forum.copy(fid = if (same) "8" else "9", threads = listOf(row))
                assertEquals(id.takeIf { expected }, confirmsNewTopic(forum, after, account, "abc"))
                val invalid = forum.copy(threads = listOf(topic.copy(tid = "?")))
                assertNull(confirmsNewTopic(invalid, after, account, "abc"))
            }
        }
    }

    @Test fun delayedReadsStopAtFirstMatchOrFourthAttempt() = runBlocking {
        val block = PostContentBlock.RichParagraph(listOf(RichSpan("abc")))
        val newPage = before.copy(posts = listOf(post.copy(pid = "101", blocks = listOf(block))))
        val newForum = forum.copy(threads = listOf(topic.copy(tid = "101")))
        for (n in 0..80) {
            val trace = listOf(n % 3, n / 3 % 3, n / 9 % 3, n / 27)
            val reads = trace.indexOf(2).let { if (it < 0) 4 else it + 1 }
            var r = 0
            var t = 0
            assertEquals(2 in trace, verifyNewReply(before, account, "abc", emptyList(), {}) {
                listOf(null, before, newPage)[trace[r++]]
            })
            assertEquals("101".takeIf { 2 in trace }, verifyNewTopic(forum, account, "abc", {}) {
                listOf(null, forum, newForum)[trace[t++]]
            })
            assertEquals(reads, r)
            assertEquals(reads, t)
        }
    }

    @Test fun smileyIndexAgreesWithDistinctCodesRegardlessOfOrderAndMirror() {
        val rng = Random(12)
        repeat(400) {
            val items = List(rng.nextInt(15)) {
                val id = rng.nextInt(3)
                val code = rng.nextInt(2)
                id to ForumSmileyItem(":$code:", "https://a/images/smilies/$id.gif?ver=$it")
            }
            val codes = items.filter { it.first == 1 }.map { it.second.code }.toSet()
            val span = RichSpan(smileyUrl = "https://b/images/smilies/./1.gif#test")
            val block = PostContentBlock.RichParagraph(listOf(span))
            val page = before.copy(posts = listOf(post.copy(pid = "101", blocks = listOf(block))))
            assertEquals("trial $it", codes == setOf(":0:"),
                confirmsNewReply(before, page, account, ":0:", items.map { it.second }))
        }
    }

    @Test fun negativeReceiptsOverrideSuccessAndModeration() {
        for (kind in listOf(Submission.REPLY, Submission.TOPIC)) {
            for (denial in listOf("字数不足", "驗證串", "间隔", "未发布", "未發表", "拒绝", "登录", "失败")) {
                for (msg in listOf("发表成功", "等待审核", "感谢您的发帖")) {
                    for (text in listOf(msg + denial, denial + msg)) {
                        assertNotNull(text, kind.error("<div id='messagetext'>$text</div>"))
                    }
                }
            }
        }
    }

    @Test fun readMarkersAreIdempotentAndComposeByUnionAndMaximum() {
        val rng = Random(19)
        repeat(300) {
            val rows = List(40) {
                val id = rng.nextLong(20)
                PmItem("r_$id", "u", subject = "a", pmid = id, isFromMe = rng.nextBoolean(), isUnread = true)
            }
            val a = rng.nextLong(20)
            val b = rng.nextLong(20)
            val x = setOf("r_$a")
            val y = setOf("r_$b")
            val first = rows.withPmReads(x, b)
            assertEquals(first, first.withPmReads(x, b))
            assertEquals(rows.withPmReads(x + y, maxOf(a, b)), first.withPmReads(y, a))
            assertEquals(rows.map { it.id }.distinct(), first.map { it.id })
            assertTrue(first.all { it.isUnread == (!it.isFromMe && it.id !in x && it.pmid !in 1L..b) })
        }
    }

    @Test fun versionOrderingUsesNumericComponents() {
        val rng = Random(17)
        repeat(500) {
            val parts = List(3) { rng.nextInt(100) }
            val higher = parts.toMutableList()
            val i = rng.nextInt(3)
            higher[i]++
            for (j in i + 1..2) higher[j] = 0
            val a = parts.joinToString(".")
            val b = "v" + higher.joinToString(".")
            assertTrue(AppUpdateManager.isRemoteVersionNewer(a, b))
            assertFalse(AppUpdateManager.isRemoteVersionNewer(b, a))
        }
    }

    @Test fun returningFromThreadKeepsSearchPageUntilAnotherSearchSucceeds() = runBlocking {
        val entry = ViewModelStore()
        val factory = viewModelFactory { initializer { SearchState() } }
        fun screen(owner: String = "u") = ViewModelProvider.create(entry, factory)
            .get("search:$owner", SearchState::class)
        val page = SearchPageData("涂装", listOf(SearchResultItem("123", "公交涂装")),
            currentPage = 5, totalPages = 9, pageUrlTemplate = "search.php?searchid=77&page={page}")
        try {
            val first = screen()
            first.query = page.keyword
            first.runSearch { ActionResult.Success(page) }
            val version = first.resultVersion
            repeat(3) {
                val returned = screen()
                assertEquals("涂装", returned.query)
                assertSame(page, returned.result)
                assertEquals("search.php?searchid=77&page=6", returned.result!!.urlForPage(6))
                assertEquals(version, returned.resultVersion)
            }
            assertNull(screen("other").result)
            first.runSearch { ActionResult.Error("offline") }
            assertEquals(version, first.resultVersion)
            first.runSearch { ActionResult.Success(page.copy(currentPage = 6)) }
            assertEquals(version + 1, screen().resultVersion)
            assertEquals(6, screen().result!!.currentPage)
            entry.clear()
            assertNull(screen().result)
        } finally {
            entry.clear()
        }
    }

    @Test fun searchAlwaysReleasesBusyStateBeforeAnyScroll() = runBlocking {
        val state = SearchState()
        repeat(64) { n ->
            val attempt = runCatching {
                state.runSearch {
                    assertTrue(state.busy)
                    assertNull(state.error)
                    state.runSearch { fail("overlapping request"); ActionResult.Error("busy") }
                    when (n % 4) {
                        0 -> ActionResult.Success(SearchPageData("$n"))
                        1 -> ActionResult.Error("$n")
                        2 -> throw CancellationException()
                        else -> throw IllegalStateException()
                    }
                }
            }
            assertFalse(state.busy)
            when (n % 4) {
                0 -> { attempt.getOrThrow(); assertEquals("$n", state.result?.keyword) }
                1 -> { attempt.getOrThrow(); assertEquals("$n", state.error) }
                2 -> assertTrue(attempt.exceptionOrNull() is CancellationException)
                else -> assertTrue(attempt.exceptionOrNull() is IllegalStateException)
            }
        }
    }
}
