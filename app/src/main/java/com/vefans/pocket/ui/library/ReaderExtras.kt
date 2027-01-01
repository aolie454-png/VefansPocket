package com.vefans.pocket.ui.library

import com.vefans.pocket.data.model.*
import org.json.JSONObject

internal data class DownloadRecord(
    val key: String, val tid: String, val title: String, val name: String,
    val uri: String, val mime: String, val time: Long
) {
    fun json() = JSONObject().put("key", key).put("tid", tid).put("title", title)
        .put("name", name).put("uri", uri).put("mime", mime).put("time", time)
    companion object {
        fun read(j: JSONObject) = DownloadRecord(j.getString("key"), j.getString("tid"),
            j.getString("title"), j.getString("name"), j.getString("uri"), j.getString("mime"), j.getLong("time"))
    }
}

internal val AttachmentItem.downloadKey: String get() =
    aid.takeIf { it.isNotBlank() && it != "0" } ?: downloadUrl

internal enum class SavedOrder(val label: String) {
    SAVED("收藏时间"), POSTED("发布时间"), FORUM("板块")
}

private val postDate = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:\s+(\d{1,2}):(\d{2}))?""")

internal fun dateKey(raw: String): Long {
    if (raw.isEmpty()) return -1
    val match = postDate.find(raw) ?: return -1
    var key = 0L
    for (i in 1..5) key = key * 100 + (match.groupValues[i].toIntOrNull() ?: 0)
    return key
}

internal fun List<Visit>.orderedBy(order: SavedOrder): List<Visit> = when (order) {
    SavedOrder.SAVED -> sortedByDescending { it.saved }
    SavedOrder.POSTED -> sortedWith { a, b ->
        val byDate = b.postKey.compareTo(a.postKey)
        if (byDate != 0) byDate else b.saved.compareTo(a.saved)
    }
    SavedOrder.FORUM -> sortedWith(compareBy<Visit> { it.forum.isBlank() }
        .thenBy { it.forum }.thenByDescending { it.saved })
}

internal fun historyTerms(old: List<String>, pinned: Set<String>, term: String?): List<String> {
    if (term == null) return old.filter { it in pinned }.distinct()
    return limitedHistory(if (term in pinned) old else listOf(term) + old, pinned)
}

internal fun limitedHistory(terms: List<String>, pinned: Set<String>): List<String> {
    val (fixed, recent) = terms.distinct().partition { it in pinned }
    return fixed + recent.take(20)
}
