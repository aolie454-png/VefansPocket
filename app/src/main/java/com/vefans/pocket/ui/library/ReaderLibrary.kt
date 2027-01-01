package com.vefans.pocket.ui.library

import android.content.Context
import androidx.compose.runtime.*
import com.vefans.pocket.data.model.*
import org.json.JSONObject

internal val LocalLibrary = staticCompositionLocalOf<ReaderLibrary> { error("Missing reader library") }

internal data class Topic(val id: String, val title: String)
internal fun PortalHighlightItem.topic() = Topic(tid, title)

internal data class Visit(
    val id: String, val title: String, val seen: Long = 0,
    val folder: String = "", val saved: Long = 0,
    val forum: String = "", val postTime: String = ""
) {
    val postKey = dateKey(postTime)
    fun forget() = copy(seen = 0L)

    fun encode() = JSONObject().put("title", title).put("seen", seen)
        .put("folder", folder).put("saved", saved).put("forum", forum).put("postTime", postTime).toString()
}

internal fun libraryKey(owner: String) = owner.length.toString() + ":" + owner + ":"

internal class ReaderLibrary(context: Context, val owner: String) {
    private val prefs = context.getSharedPreferences("reader_library", 0)
    private val prefix = libraryKey(owner)
    private val entries = prefix + "item:"
    val items = mutableStateMapOf<String, Visit>()
    var folders by mutableStateOf(prefs.getStringSet(prefix + "folders", null).orEmpty().toSet())
        private set
    var hidden by mutableStateOf(prefs.getBoolean(prefix + "hidden", false))
        private set
    // Keep list-only styling and counts in this account's memory, never in history storage.
    private val summaries = android.util.LruCache<String, PortalHighlightItem>(120)

    fun rememberSummary(item: PortalHighlightItem) {
        if (!hidden) summaries.put(item.tid, item)
    }

    fun summary(row: Visit): PortalHighlightItem =
        summaries.get(row.id)?.copy(title = row.title) ?: PortalHighlightItem(row.id, row.title, "")

    var share by mutableStateOf<Topic?>(null)
    var menu by mutableStateOf<Topic?>(null)
    private fun strings(key: String) = runCatching {
        val array = org.json.JSONArray(prefs.getString(prefix + key, "[]"))
        List(array.length()) { array.getString(it) }
    }.getOrDefault(emptyList())

    private val initialTerms = strings("search")
    var pins by mutableStateOf(strings("pins").toSet().intersect(initialTerms.toSet()))
        private set
    var searches by mutableStateOf(limitedHistory(initialTerms, pins))
        private set
    var phrases by mutableStateOf(strings("phrases"))
        private set
    var downloads by mutableStateOf(runCatching {
        val array = org.json.JSONArray(prefs.getString(prefix + "downloads", "[]"))
        List(array.length()) { DownloadRecord.read(array.getJSONObject(it)) }
    }.getOrDefault(emptyList()))
        private set

    fun saveDownloads(rows: List<DownloadRecord>) {
        downloads = rows.distinctBy { it.key }
        prefs.edit().putString(prefix + "downloads", org.json.JSONArray(downloads.map { it.json() }).toString()).apply()
    }

    fun savePhrases(rows: List<String>) {
        phrases = rows.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        prefs.edit().putString(prefix + "phrases", org.json.JSONArray(phrases).toString()).apply()
    }

    fun manageSearch(term: String, delete: Boolean) {
        if (term !in searches) return
        pins = if (delete || term in pins) pins - term else pins + term
        searches = limitedHistory(if (delete) searches - term else searches, pins)
        prefs.edit().putString(prefix + "pins", org.json.JSONArray(pins).toString())
            .putString(prefix + "search", org.json.JSONArray(searches).toString()).apply()
    }

    fun details(id: String, forum: String, time: String) {
        val row = items[id] ?: return
        if (row.saved == 0L) return
        save(row.copy(forum = forum.removeSurrounding("「", "」").ifBlank { row.forum },
            postTime = time.ifBlank { row.postTime }))
    }

    init {
        val migration = prefs.edit()
        for ((key, raw) in prefs.all) if (key.startsWith(entries)) runCatching {
            val id = key.removePrefix(entries)
            val j = JSONObject(raw as String)
            val visit = Visit(id, j.getString("title"), j.optLong("seen"), j.optString("folder"), j.optLong("saved"),
                j.optString("forum"), j.optString("postTime"))
            items[id] = visit
            // Drop legacy metadata without touching timestamps or bookmarks.
            if (j.has("page") || j.has("replies")) migration.putString(key, visit.encode())
        }
        migration.apply()
    }

    fun privacy(value: Boolean) {
        if (value) summaries.evictAll()
        hidden = value
        prefs.edit().putBoolean(prefix + "hidden", value).apply()
    }

    fun search(term: String?) {
        if (term != null && hidden) return
        searches = historyTerms(searches, pins, term)
        prefs.edit().putString(prefix + "search", org.json.JSONArray(searches).toString()).apply()
    }

    private fun save(v: Visit) {
        if (v.id.isBlank() || items[v.id] == v) return
        val edit = prefs.edit()
        if (v.seen == 0L && v.saved == 0L) {
            summaries.remove(v.id)
            items.remove(v.id)
            edit.remove(entries + v.id)
        } else {
            items[v.id] = v
            edit.putString(entries + v.id, v.encode())
        }
        edit.apply()
    }

    fun visit(topic: Topic) {
        if (hidden) return
        val old = items[topic.id] ?: Visit(topic.id, topic.title)
        save(old.copy(title = topic.title.ifBlank { old.title }, seen = System.currentTimeMillis()))
    }

    fun clearHistory(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val edit = prefs.edit()
        for (id in ids.toList()) {
            val old = items[id] ?: continue
            if (old.saved > 0) {
                val kept = old.forget()
                items[id] = kept
                edit.putString(entries + id, kept.encode())
            } else {
                summaries.remove(id)
                items.remove(id)
                edit.remove(entries + id)
            }
        }
        edit.apply()
    }

    fun bookmark(topic: Topic, folder: String?) {
        val old = items[topic.id] ?: Visit(topic.id, topic.title)
        if (folder != null && folder.isNotEmpty()) updateFolders(folders + folder)
        val summary = summaries.get(topic.id)
        save(old.copy(folder = folder.orEmpty(), saved = if (folder == null) 0L else System.currentTimeMillis(),
            forum = if (folder == null) "" else old.forum.ifBlank { summary?.forumName.orEmpty().removeSurrounding("「", "」") },
            postTime = if (folder == null) "" else old.postTime.ifBlank { summary?.publishTime.orEmpty() }))
    }

    private fun updateFolders(names: Set<String>) {
        folders = names
        prefs.edit().putStringSet(prefix + "folders", names).apply()
    }

    fun changeFolder(old: String, new: String) {
        val edit = prefs.edit()
        if (old.isNotBlank()) items.values.filter { it.folder == old }.forEach {
            val moved = it.copy(folder = new)
            items[it.id] = moved
            edit.putString(entries + it.id, moved.encode())
        }
        folders = (folders - old) + listOfNotNull(new.takeIf { it.isNotEmpty() })
        edit.putStringSet(prefix + "folders", folders).apply()
    }
}

internal data class DraftRow(val key: String, val type: String, val id: String, val pid: String,
    val title: String, val note: String, val pending: Boolean, val updated: Long)

internal fun draftTarget(key: String, owner: String): List<String>? {
    if (owner.isBlank() || !key.endsWith(":$owner")) return null
    val parts = key.removeSuffix(":$owner").split(':')
    val size = when (parts.first()) { "topic", "reply" -> 2; "edit" -> 3; else -> return null }
    return parts.takeIf { it.size == size && it.drop(1).all { id -> (id.toLongOrNull() ?: 0) > 0 } }
}

internal fun draftRows(context: Context, lib: ReaderLibrary): List<DraftRow> {
    val all = context.getSharedPreferences("post_drafts", 0).all
    return all.mapNotNull { (key, raw) ->
        val parts = draftTarget(key, lib.owner) ?: return@mapNotNull null
        val obj = runCatching { JSONObject(raw as String) }.getOrNull() ?: return@mapNotNull null
        val kind = when (parts.first()) { "topic" -> "发帖"; "edit" -> "编辑"; else -> "回复" }
        val id = parts[1]
        val title = obj.optString("subject").ifBlank {
            if (kind == "发帖") "板块 #$id" else lib.items[id]?.title ?: "帖子 #$id"
        }
        val preview = obj.optString("body").take(140).ifBlank {
            obj.optString("options").ifBlank { "附件或发帖设置" }
        }
        DraftRow(key, kind, id, parts.getOrNull(2).orEmpty(), title, preview,
            all.containsKey("pending:$key"), all["updated:$key"] as? Long ?: 0L)
    }.sortedByDescending { it.updated }
}
