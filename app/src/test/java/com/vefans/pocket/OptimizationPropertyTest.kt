package com.vefans.pocket

import com.vefans.pocket.data.local.boardIds
import com.vefans.pocket.ui.components.isBilibiliVideoUrl
import com.vefans.pocket.ui.components.extractBilibiliDisplayId
import com.vefans.pocket.ui.components.videoLink
import com.vefans.pocket.ui.library.*
import com.vefans.pocket.ui.navigation.*
import com.vefans.pocket.ui.screens.post.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class OptimizationPropertyTest {
    @Test fun twoSpanDomainMatchesCharacterModel() {
        val plain = InlineStyle()
        val styles = listOf(plain, InlineStyle(bold = true), InlineStyle(italic = true))
        val spans = (-1..4).flatMap { a -> (-1..4).flatMap { b -> styles.map { InlineStyleSpan(a, b, it) } } }
        fun normalize(source: List<InlineStyleSpan>) =
            WysiwygDocument.updateSpansForTextEdit("abc", "abc", source, plain)
        for (x in spans) for (y in spans) {
            val source = listOf(x, y)
            val result = normalize(source)
            assertEquals(result, normalize(result))
            assertTrue(result.all { it.start >= 0 && it.start < it.end && it.end <= 3 && !it.style.isPlain })
            assertTrue(result.zipWithNext().all { (a,b) -> a.end < b.start || a.end == b.start && a.style != b.style })
            for (i in 0..2) {
                assertEquals(source.lastOrNull { !it.style.isPlain && i in it.start until it.end }?.style,
                    result.singleOrNull { i in it.start until it.end }?.style)
            }
            for (a in 0..3) for (b in 0..3) for (style in styles) {
                val expected = a < b && (a until b).all { i ->
                    (source.firstOrNull { i in it.start until it.end }?.style ?: plain) == style
                }
                assertEquals(expected, WysiwygDocument.rangeHasStyle(source, a, b) { it == style })
            }
        }
    }

    @Test fun packedDatesRespectChronologyAndCopies() {
        val random = Random(16)
        val blank = Visit("0", "", postTime = "未知")
        repeat(5000) {
            val year = random.nextInt(1000, 10000)
            val month = random.nextInt(1,13)
            val day = random.nextInt(1,29)
            val hour = random.nextInt(24)
            val minute = random.nextInt(60).toString().padStart(2, '0')
            val v = blank.copy(postTime = "$year/$month/$day $hour:$minute")
            val canonical = "%04d%02d%02d%02d%s".format(java.util.Locale.ROOT, year, month, day, hour, minute)
            assertEquals(canonical.toLong(), v.postKey)
            assertEquals(dateKey("$year-$month-$day 00:00"), dateKey("$year/$month/$day"))
            assertTrue(v.postKey > blank.postKey)
            assertEquals(listOf(2L,1L), listOf(v.copy(saved = 1), v.copy(saved = 2)).orderedBy(SavedOrder.POSTED).map { it.saved })
        }
    }

    @Test fun duplicateBoardIdsAndSearchPinTransitions() {
        val random = Random(99)
        var terms = (0..20).map { it.toString() }
        var pins = setOf("0")
        assertEquals(20, limitedHistory(terms, emptySet()).size)
        repeat(2000) {
            val raw = List(12) { random.nextInt(5).toString() }
            val ids = boardIds(raw.joinToString(" , , "))
            assertEquals(raw.distinct(), ids)
            assertEquals(ids, boardIds(ids.joinToString(",")))
            val key = random.nextInt(40).toString()
            if (key in terms && random.nextBoolean()) {
                pins = if (key in pins) pins - key else pins + key
                terms = limitedHistory(terms, pins)
            } else terms = historyTerms(terms, pins, key)
            assertEquals(terms.distinct(), terms)
            assertEquals(pins, terms.take(pins.size).toSet())
            assertTrue(terms.size - pins.size <= 20)
            assertEquals(terms.take(pins.size), historyTerms(terms, pins, null))
        }
    }

    @Test fun routeOnlyTopLevelIdentifiers() {
        for (host in listOf("bbs.vefans.com", "bbs.kingto.info", "local.example")) {
            fun parse(path: String) = parseVefansClipboardLink("分享 https://$host/$path", setOf("LOCAL.EXAMPLE"))
            for (n in 1..100) {
                val id = n.toString()
                val expected = ClipboardTarget.Thread(id, n, id, false)
                assertEquals(expected, parse("thread-$n-$n-1.html#pid$n"))
                assertEquals(expected, parse("redirect.php?goto=findpost&ptid=$n&page=$n&pid=$n"))
                assertEquals(ClipboardTarget.Post(id), parse("redirect.php?goto=findpost&pid=$n"))
                assertEquals(ClipboardTarget.Board(id), parse("forum-$n-1.html"))
                assertEquals(ClipboardTarget.User(id, ""), parse("space.php?uid=$n"))
                assertNull(parse("viewthread.php?tid=" + id + "abc"))
                assertNull(parse("index.php?next=https://example.org/viewthread.php?tid=$n"))
                assertNull(parse("index.php?next=thread-$n-1-1.html"))
                assertTrue(isBilibiliVideoUrl("https://www.bilibili.com/video/av$n"))
                assertTrue(isBilibiliVideoUrl("https://b23.tv/$n"))
                assertFalse(isBilibiliVideoUrl("https://notbilibili.com/video/av$n"))
                assertFalse(isBilibiliVideoUrl("https://example.org/b23.tv/$n"))
            }
        }
    }

    @Test fun linkBoundariesPreserveNamesAndRejectForeignHosts() {
        val base = "https://bbs.vefans.com/"
        fun parse(raw: String) = parseVefansClipboardLink(raw, emptySet())
        assertEquals(ClipboardTarget.User("", "车友(甲)"), parse(base + "space.php?username=车友(甲)"))
        assertEquals(ClipboardTarget.User("", "车友(甲)"), forumLinkTarget(base + "space.php?username=车友(甲)", emptySet()))
        assertEquals(ClipboardTarget.Thread("93", 2, "48", false), parse("($base" + "thread-93-2-1.html#post_48)."))
        assertEquals(ClipboardTarget.Thread("93", 1, "", true), parse(base + "viewthread.php?tid=93&goto=lastpost"))
        assertNull(parse(base + "spaceship.php?uid=7"))
        assertNull(parse("https://bbs.vefans.com.example.org/viewthread.php?tid=93"))
        assertNull(forumLinkTarget("https://example.org/viewthread.php?tid=93", emptySet()))
    }

    @Test fun videoPathWinsOverQueryAndFragment() {
        val bv = "BV1Ab2Cd3Ef4"
        for (prefix in listOf("//", "https://", "http://", "")) {
            val url = prefix + "www.bilibili.com/video/av123?next=" + bv
            assertTrue(isBilibiliVideoUrl(url))
            assertEquals("av123", extractBilibiliDisplayId(url))
            assertEquals(bv, extractBilibiliDisplayId(prefix + "m.bilibili.com/video/bv1Ab2Cd3Ef4/"))
            assertTrue(isBilibiliVideoUrl(prefix + "b23.tv/abc"))
        }
        assertEquals("https://b23.tv/abc", videoLink("//b23.tv/abc"))
        assertFalse(isBilibiliVideoUrl("https://www.bilibili.com/video/other#vid=" + bv))
        assertFalse(isBilibiliVideoUrl("https://www.bilibili.com@other.example/video/" + bv))
    }

    @Test fun normalizedStylesAreIndependentSnapshots() {
        val input = mutableListOf(InlineStyleSpan(0, 1, InlineStyle(bold = true)))
        val result = WysiwygDocument.updateSpansForTextEdit("a", "a", input, InlineStyle())
        input.clear()
        assertTrue(result.single().style.bold)
    }
}
