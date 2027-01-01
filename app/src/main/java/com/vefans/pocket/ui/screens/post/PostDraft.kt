package com.vefans.pocket.ui.screens.post

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vefans.pocket.ui.theme.VefansTheme
import androidx.compose.foundation.layout.Row
import com.vefans.pocket.data.model.PostItem
import com.vefans.pocket.data.model.PostContentBlock
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import com.vefans.pocket.data.model.NewThreadPostOptions
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.PollDraft
import com.vefans.pocket.data.repository.VefansRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal data class ReplyTarget(
    val pid: String, val author: String, val floorNumber: Int, val postTime: String,
    val excerpt: String, val quote: Boolean
) {
    companion object {
        fun from(post: PostItem, quote: Boolean) = ReplyTarget(
            post.pid, post.author, post.floorNumber, post.postTime,
            if (quote) post.blocks.filterIsInstance<PostContentBlock.RichParagraph>()
                .firstOrNull()?.plainText.orEmpty().take(180) else "", quote
        )
    }
}

private val submissionLock = Mutex()

internal class PostDraft(context: Context, private val key: String) {
    private val prefs = context.getSharedPreferences("post_drafts", Context.MODE_PRIVATE)
    private val saved = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrDefault(JSONObject())
    var target by mutableStateOf(saved.optJSONObject("target")?.let {
        ReplyTarget(it.optString("pid"), it.optString("author"), it.optInt("floor"),
            it.optString("time"), it.optString("excerpt"), it.optBoolean("quote"))
    })
    var subject by mutableStateOf(saved.optString("subject"))
    var body by mutableStateOf(saved.optString("body"))
    var type by mutableStateOf<String?>(saved.optString("type").takeIf { it.isNotBlank() })
    var pollEnabled by mutableStateOf(saved.optBoolean("pollEnabled"))
    var poll by mutableStateOf(
        PollDraft(
            text = saved.optString("options"),
            choices = saved.optString("choices", "1"),
            days = saved.optString("days", "0"),
            visiblePoll = saved.optBoolean("visiblePoll", false)
        )
    )
    var postOptions by mutableStateOf(
        NewThreadPostOptions(
            usesig = saved.optBoolean("usesig", true),
            parseUrlOff = saved.optBoolean("parseUrlOff", false),
            smileyOff = saved.optBoolean("smileyOff", false),
            bbcodeOff = saved.optBoolean("bbcodeOff", false),
            emailNotify = saved.optBoolean("emailNotify", false),
            addToBlog = saved.optBoolean("addToBlog", false),
            isAnonymous = saved.optBoolean("isAnonymous", false),
            readPerm = saved.optString("readPerm"),
            price = saved.optString("price"),
            tags = saved.optString("tags")
        )
    )
    val files = mutableStateListOf<PendingUploadFile>()
    var loading by mutableStateOf(false)

    init {
        val list = saved.optJSONArray("files") ?: JSONArray()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val name = item.optString("local")
            if (!Regex("post[0-9]+[.]bin").matches(name)) continue
            val local = File(context.noBackupFilesDir, "uploads/$name")
            files.add(
                PendingUploadFile(
                    fileName = item.optString("name"),
                    mimeType = item.optString("mime"),
                    localFile = local,
                    description = item.optString("desc"),
                    readPerm = item.optString("perm", "0"),
                    price = item.optString("price", "0")
                )
            )
        }
    }

    private val lockKey = "pending:$key"
    private var record by mutableStateOf(prefs.getString(lockKey, null)?.let { JSONObject(it) })
    val pending get() = record != null

    fun prepare(): suspend (VefansRepository.PendingPost?) -> Unit {
        persist()
        val snapshot = prefs.getString(key, "")
        return { post ->
            if (post == null) unlock()
            else {
                val json = JSONObject().put("snapshot", snapshot)
                    .put("tid", post.tid).put("fid", post.fid).put("boundary", post.boundary)
                    .put("page", post.page).put("text", post.text).put("images", post.imageCount)
                    .put("owner", post.owner).put("started", post.started)
                submissionLock.withLock {
                    if (prefs.contains(lockKey)) {
                        record = prefs.getString(lockKey, null)?.let { JSONObject(it) }
                        error("上次提交仍待核实")
                    }
                    // Persist the guard before allowing the network to receive the form.
                    val saved = withContext(Dispatchers.IO) {
                        prefs.edit().putString(lockKey, json.toString()).commit()
                    }
                    record = json
                    if (!saved) {
                        unlock()
                        error("无法保存提交记录，请检查存储空间")
                    }
                }
            }
        }
    }

    fun submission() = record?.let {
        VefansRepository.PendingPost(it.getString("tid"), it.getString("fid"), it.getLong("boundary"),
            it.getInt("page"), it.getString("text"), it.getInt("images"), it.getString("owner"), it.getLong("started"))
    }

    fun unlock() {
        if (prefs.getString(lockKey, null) == record?.toString()) prefs.edit().remove(lockKey).apply()
        record = null
    }

    fun finishSubmission(): Boolean {
        if (record == null || record.toString() != prefs.getString(lockKey, null)) return false
        val snapshot = record?.optString("snapshot")
        val current = prefs.getString(key, "")
        if (snapshot != current) {
            unlock()
            return false
        }
        persist()
        val unchanged = snapshot == prefs.getString(key, "")
        if (unchanged) clear()
        unlock()
        return unchanged
    }

    fun persist() {
        val edit = prefs.edit()
        val hasDefaultOptions = postOptions == NewThreadPostOptions()
        if (type != "edited" && target == null && subject.isEmpty() && body.isEmpty() && files.isEmpty() && !pollEnabled && hasDefaultOptions) {
            edit.remove(key).remove("updated:$key").apply()
            return
        }
        val attachments = JSONArray()
        files.forEach {
            attachments.put(
                JSONObject()
                    .put("name", it.fileName)
                    .put("mime", it.mimeType)
                    .put("local", it.localFile.name)
                    .put("desc", it.description)
                    .put("perm", it.readPerm)
                    .put("price", it.price)
            )
        }
        val json = JSONObject()
            .put("subject", subject)
            .put("body", body)
            .put("type", type.orEmpty())
            .put("files", attachments)
            .put("usesig", postOptions.usesig)
            .put("parseUrlOff", postOptions.parseUrlOff)
            .put("smileyOff", postOptions.smileyOff)
            .put("bbcodeOff", postOptions.bbcodeOff)
            .put("emailNotify", postOptions.emailNotify)
            .put("addToBlog", postOptions.addToBlog)
            .put("isAnonymous", postOptions.isAnonymous)
            .put("readPerm", postOptions.readPerm)
            .put("price", postOptions.price)
            .put("tags", postOptions.tags)
        target?.let {
            json.put("target", JSONObject().put("pid", it.pid).put("author", it.author)
                .put("floor", it.floorNumber).put("time", it.postTime)
                .put("excerpt", it.excerpt).put("quote", it.quote))
        }
        if (pollEnabled) {
            json.put("pollEnabled", true)
                .put("options", poll.text)
                .put("choices", poll.choices)
                .put("days", poll.days)
                .put("visiblePoll", poll.visiblePoll)
        }
        val encoded = json.toString()
        if (prefs.getString(key, null) != encoded)
            edit.putString(key, encoded).putLong("updated:$key", System.currentTimeMillis()).apply()
    }

    fun updateFile(fileId: String, transform: (PendingUploadFile) -> PendingUploadFile) {
        val idx = files.indexOfFirst { it.id == fileId }
        if (idx >= 0) {
            files[idx] = transform(files[idx])
            persist()
        }
    }

    fun remove(file: PendingUploadFile) {
        files.remove(file)
        persist()
        file.localFile.delete()
    }

    fun clear() {
        target = null
        subject = ""
        body = ""
        type = null
        pollEnabled = false
        poll = PollDraft()
        postOptions = NewThreadPostOptions()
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
            snapshotFlow {
                listOf(draft.target, draft.subject, draft.body, draft.type, draft.pollEnabled, draft.poll, draft.postOptions)
            }.collect { draft.persist() }
        }
    }
    DisposableEffect(draft) {
        onDispose { if (owner.isNotEmpty()) draft.persist() }
    }
    return draft
}

@Composable
internal fun rememberQueueUploads(
    repository: VefansRepository,
    draft: PostDraft,
    onAdded: (PendingUploadFile) -> Unit = {}
): (List<Uri>) -> Unit {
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
                        val staged = repository.stageUpload(uri)
                        draft.files.add(staged)
                        onAdded(staged)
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

@Composable
internal fun PendingPostNotice(draft: PostDraft, repository: VefansRepository, busy: Boolean, confirmed: (String) -> Unit) {
    if (!draft.pending || busy) return
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var checking by remember(draft) { mutableStateOf(false) }
    var warning by remember(draft) { mutableStateOf(false) }
    val colors = VefansTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = VefansTheme.dimens.screenHorizontalPadding, vertical = 6.dp)) {
        val last = draft.submission() ?: return@Column
        val canCheck = last.boundary > 0 && System.currentTimeMillis() - last.started in 0L..1_800_000L
        Text(if (canCheck) "上次提交待核实，草稿已保留" else "无法自动核实，请到论坛查看上次提交",
            style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (canCheck) TextButton(enabled = !checking, onClick = {
                val post = last
                checking = true
                scope.launch {
                    try {
                        val id = try { repository.recheckPost(post) }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { null }
                        if (id == null) {
                            Toast.makeText(context, "仍无法确认，请到论坛查看，避免重复发送", Toast.LENGTH_LONG).show()
                        } else if (draft.finishSubmission()) confirmed(id)
                        else Toast.makeText(context, "已确认提交，保留了后续修改", Toast.LENGTH_LONG).show()
                    } finally { checking = false }
                }
            }) { Text(if (checking) "正在核实…" else "重新核实") }
            TextButton(enabled = !checking, onClick = { warning = true }) { Text("手动处理") }
        }
    }
    if (warning) AlertDialog(onDismissRequest = { warning = false },
        title = { Text("已在论坛核对过吗？") },
        text = { Text("帖子可能已发出或正在审核。解除锁定会保留草稿，再次发送可能重复。") },
        confirmButton = { TextButton(onClick = { draft.unlock() }) { Text("已核对，解除锁定") } },
        dismissButton = { TextButton(onClick = { warning = false }) { Text("取消") } })
}
