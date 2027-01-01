package com.vefans.pocket

import com.vefans.pocket.ui.library.*
import com.vefans.pocket.ui.screens.post.*
import kotlin.random.Random
import kotlin.system.measureNanoTime
import org.junit.Assert.*
import org.junit.Test

class LocalWorkloadTest {
    @Volatile private var sink: Any? = null

    private fun measure(name: String, block: () -> Any) {
        if (System.getenv("VEFANS_BENCH") != "1") return
        val start = System.nanoTime()
        do { sink = block() } while (System.nanoTime() - start < 600_000_000L)
        val samples = List(21) { measureNanoTime { sink = block() } }.sorted()
        println("$name medianNs=" + samples[10] + " p90Ns=" + samples[18])
    }

    @Test fun bookmarksAndEditor() {
        val random = Random(314)
        val rows = List(1000) { n ->
            Visit(n.toString(), "帖子$n", saved = n.toLong(),
                postTime = "2026-" + random.nextInt(1,13) + "-" + random.nextInt(1,29) + " " + random.nextInt(24) + ":00")
        }
        val spans = List(1000) { InlineStyleSpan(it * 10, it * 10 + 10, InlineStyle(bold = true, italic = it % 2 == 0)) }
        val body = listOf(EditorBlock.Paragraph(text = "文".repeat(10000), spans = spans))
        assertTrue(WysiwygDocument.rangeHasStyle(spans, 0, 10000) { it.bold })
        assertEquals(rows.toSet(), rows.orderedBy(SavedOrder.POSTED).toSet())
        fun legacyKey(value: String): String {
            val match = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:\s+(\d{1,2}):(\d{2}))?""").find(value) ?: return ""
            return match.groupValues.drop(1).joinToString("") { it.padStart(2, '0') }
        }
        fun legacySort() = rows.sortedWith(compareByDescending<Visit> { legacyKey(it.postTime) }.thenByDescending { it.saved })
        fun legacyStyle() = (0 until 10000).all { pos ->
            (spans.firstOrNull { pos in it.start until it.end }?.style ?: InlineStyle()).bold
        }
        assertEquals(legacySort(), rows.orderedBy(SavedOrder.POSTED))
        assertTrue(legacyStyle())
        measure("legacySort1000") { legacySort() }
        measure("legacyStyle10000") { legacyStyle() }
        measure("sort1000") { rows.orderedBy(SavedOrder.POSTED) }
        measure("style10000") { WysiwygDocument.rangeHasStyle(spans, 0, 10000) { it.bold } }
        measure("serialize10000") { WysiwygDocument.toBbcode(body, emptyList()) }
    }
}
