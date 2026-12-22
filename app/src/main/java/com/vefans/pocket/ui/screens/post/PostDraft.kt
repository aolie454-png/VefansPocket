package com.vefans.pocket.ui.screens.post

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.repository.VefansRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import org.json.JSONArray
import org.json.JSONObject

internal class PostDraft(context: Context, private val key: String) {
    private val prefs = context.getSharedPreferences("post_drafts", Context.MODE_PRIVATE)
    private val saved = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrDefault(JSONObject())
    var subject by mutableStateOf(saved.optString("subject"))
    var body by mutableStateOf(saved.optString("body"))
    var type by mutableStateOf<String?>(saved.optString("type").takeIf { it.isNotBlank() })
    var pollEnabled by mutableStateOf(saved.optBoolean("pollEnabled"))
    var poll by mutableStateOf(com.vefans.pocket.data.model.PollDraft(
        saved.optString("options"), saved.optString("choices", "1"), saved.optString("days", "0")
    ))
    val files = mutableStateListOf<PendingUploadFile>()
    var loading by mutableStateOf(false)

    init {
        val list = saved.optJSONArray("files") ?: JSONArray()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val name = item.optString("local")
            if (!Regex("post[0-9]+[.]bin").matches(name)) continue
            val local = File(context.noBackupFilesDir, "uploads/$name")
            files.add(PendingUploadFile(fileName = item.optString("name"), mimeType = item.optString("mime"), localFile = local))
        }
    }

    fun persist() {
        val edit = prefs.edit()
        if (subject.isEmpty() && body.isEmpty() && files.isEmpty() && !pollEnabled) {
            edit.remove(key).apply()
            return
        }
        val attachments = JSONArray()
        files.forEach {
            attachments.put(JSONObject().put("name", it.fileName).put("mime", it.mimeType).put("local", it.localFile.name))
        }
        val json = JSONObject().put("subject", subject).put("body", body).put("type", type.orEmpty()).put("files", attachments)
        if (pollEnabled) json.put("pollEnabled", true).put("options", poll.text)
            .put("choices", poll.choices).put("days", poll.days)
        edit.putString(key, json.toString()).apply()
    }

    fun remove(file: PendingUploadFile) {
        files.remove(file)
        persist()
        file.localFile.delete()
    }

    fun clear() {
        subject = ""
        body = ""
        type = null
        pollEnabled = false
        poll = com.vefans.pocket.data.model.PollDraft()
        val old = files.toList()
        files.clear()
        persist()
        old.forEach { it.localFile.delete() }
    }
}

@Composable
internal fun rememberPostDraft(repository: VefansRepository, target: String): PostDraft {
    val context = androidx.compose.ui.platform.LocalContext.current
    val account by repository.session.collectAsState()
    val owner = account?.username.orEmpty()
    val draft = remember(owner, target) { PostDraft(context, "$target:$owner") }
    LaunchedEffect(draft) {
        if (owner.isNotEmpty()) {
            snapshotFlow { listOf(draft.subject, draft.body, draft.type, draft.pollEnabled, draft.poll) }.collect { draft.persist() }
        }
    }
    DisposableEffect(draft) {
        onDispose { if (owner.isNotEmpty()) draft.persist() }
    }
    return draft
}

@Composable
internal fun rememberQueueUploads(repository: VefansRepository, draft: PostDraft): (List<Uri>) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    return { uris ->
        if (uris.size + draft.files.size > 9) {
            Toast.makeText(context, "最多添加 9 个附件", Toast.LENGTH_SHORT).show()
        } else if (uris.isNotEmpty() && !draft.loading) {
            draft.loading = true
            scope.launch {
                try {
                    for (uri in uris) {
                        draft.files.add(repository.stageUpload(uri))
                        draft.persist()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "读取附件失败，请检查文件和剩余空间", Toast.LENGTH_LONG).show()
                } finally {
                    draft.loading = false
                }
            }
        }
    }
}
