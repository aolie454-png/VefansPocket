package com.vefans.pocket

import com.vefans.pocket.data.model.*
import com.vefans.pocket.ui.library.*
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.forBrowsing
import com.vefans.pocket.data.repository.ForumHttpError
import com.vefans.pocket.ui.screens.thread.*
import com.vefans.pocket.ui.screens.search.SearchRequest
import com.vefans.pocket.ui.screens.search.SearchState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReaderFeaturesTest {
    private fun post(n: Int, author: String = "Alice", body: String = "楼层$n") = PostItem(
        (1000 + n).toString(), n, "$n#", author,
        blocks = listOf(PostContentBlock.RichParagraph(listOf(RichSpan(body))))
    )

    @Test fun quoteLookupChecksRealFloorsAcrossPageSizesAndGaps() = runBlocking {
        for (size in listOf(7, 15, 20, 30)) {
            fun read(page: Int): ThreadDetailData {
                val from = (page - 1) * size + 1
                val posts = (from until from + size).filter { it != 17 && it <= 203 }.map { post(it) }
                return ThreadDetailData("8", title = "test", currentPage = page,
                    totalPages = (203 + size - 1) / size, posts = posts)
            }
            for (floor in 0..206) {
                var reads = 0
                val result = locateQuote(PostContentBlock.Quote("第" + floor + "楼", emptyList())) { reads++; read(it) }
                if (floor !in 1..203 || floor == 17) assertNull(result)
                else {
                    assertEquals((floor - 1) / size + 1, result?.first)
                    assertEquals((floor + 1000).toString(), result?.second)
                }
                assertTrue(reads <= 9)
            }
        }
    }

    @Test fun accountsAndDraftTargetsCannotCollide() {
        val names = listOf("", "小明", "明", "a:b", "b", "99:b", "a")
        for (a in names) for (b in names) {
            if (a != b) assertFalse(libraryKey(a).startsWith(libraryKey(b)))
            for (key in listOf("topic:1", "reply:2", "edit:2:99")) {
                assertEquals(a == b && b.isNotEmpty(), draftTarget("$key:$a", b) != null)
                assertNull(draftTarget("pending:$key:$a", b))
            }
        }
    }

    @Test fun deletingHistoryPreservesBookmarks() {
        val entry = Visit("77", "地图", seen = 123, folder = "模组", saved = 42)
        assertEquals(entry.copy(seen = 0), entry.forget())
        assertEquals(entry.forget(), entry.forget().forget())
    }

    @Test fun quotedFloorMustBeExplicit() {
        fun quote(title: String) = PostContentBlock.Quote(title, listOf(RichSpan("原帖由司机发表\n内容")))
        assertEquals(12, quoteFloor(quote("回复 #12 的帖子")))
        assertEquals(28, quoteFloor(quote("第28楼")))
        assertNull(quoteFloor(quote("原帖由司机 2026 年发表")))
    }

    @Test fun networkErrorsAloneAllowReaderFallback() {
        val offline: ActionResult<String> = ActionResult.Error("offline", java.io.IOException())
        assertEquals("previous", (offline.forBrowsing { "previous" } as ActionResult.Success).data)
        assertSame(offline, offline.forBrowsing { null })
        val denied: ActionResult<String> = ActionResult.Error("denied")
        assertSame(denied, denied.forBrowsing { "private" })
        for (code in listOf(401, 403, 404, 410)) {
            val http: ActionResult<String> = ActionResult.Error("blocked", ForumHttpError(code, ""))
            assertSame(http, http.forBrowsing { error("no fallback") })
        }
        val ok = ActionResult.Success("fresh")
        assertSame(ok, ok.forBrowsing { error("cache not needed") })
    }

    @Test fun offlineSearchNeverSubstitutesAnotherKeywordOrPage() = runBlocking {
        val state = SearchState()
        val lost = ActionResult.Error("断网", java.io.IOException())
        for (n in 1..14) {
            state.request = SearchRequest("地图", n, null)
            state.runSearch { ActionResult.Success(SearchPageData("地图", currentPage = n)) }
        }
        state.request = SearchRequest("车辆", 7, null)
        state.runSearch { lost }
        assertEquals("断网", state.error)
        assertEquals(14, state.result?.currentPage)
        state.request = SearchRequest("地图", 1, null)
        state.runSearch { lost }
        assertEquals("断网", state.error)
        state.request = SearchRequest("地图", 7, null)
        state.runSearch { lost }
        assertEquals(7, state.result?.currentPage)
        assertTrue(state.error.orEmpty().contains("缓存"))
        val version = state.resultVersion
        state.runSearch { lost }
        assertEquals(version, state.resultVersion)
    }
}
