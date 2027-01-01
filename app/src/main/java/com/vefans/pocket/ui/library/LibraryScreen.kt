package com.vefans.pocket.ui.library

import android.content.ClipData
import android.content.ClipboardManager
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.data.model.PortalHighlightItem
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.ui.components.*
import com.vefans.pocket.ui.screens.post.PostDraft
import com.vefans.pocket.ui.theme.VefansTheme
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.topicActions(topic: Topic, summary: PortalHighlightItem? = null, open: () -> Unit): Modifier {
    val lib = LocalLibrary.current
    return combinedClickable(
        onClick = { summary?.let(lib::rememberSummary); open() },
        onLongClickLabel = "帖子操作",
        onLongClick = { summary?.let(lib::rememberSummary); lib.menu = topic }
    )
}

@Composable
internal fun LibraryHost(library: ReaderLibrary, repository: VefansRepository, modifier: Modifier, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLibrary provides library) {
        Box(modifier) { content() }
        library.menu?.let { TopicMenu(it, { library.menu = null }) }
        library.share?.let { topic ->
            key(library, topic.id) {
                ThreadSharePosterDialog(topic.id, topic.title, repository) { library.share = null }
            }
        }
    }
}

@Composable
internal fun TopicMenu(topic: Topic, close: () -> Unit, bookmarkOnly: Boolean = false) {
    val lib = LocalLibrary.current
    val existing = lib.items[topic.id]
    val saved = existing != null && existing.saved > 0L
    val context = LocalContext.current
    val url = "https://bbs.vefans.com/viewthread.php?tid=" + topic.id
    var choosing by remember(topic.id) { mutableStateOf(bookmarkOnly) }
    var name by remember(topic.id) { mutableStateOf("") }
    fun done(text: String) { close(); Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    fun save(folder: String) { lib.bookmark(topic, folder); done("已保存到" + folder.ifEmpty { "默认收藏" }) }
    AlertDialog(onDismissRequest = close,
        title = { Text(if (choosing) "选择收藏夹" else topic.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (choosing) {
                    (listOf("") + lib.folders.sorted()).forEach { folder ->
                        MenuLine(folder.ifEmpty { "默认收藏" } + if (saved && existing?.folder == folder) "（当前）" else "") {
                            save(folder)
                        }
                    }
                    if (bookmarkOnly && saved) MenuLine("取消收藏") { lib.bookmark(topic, null); done("已取消收藏") }
                    OutlinedTextField(name, { name = it.take(30) }, shape = VefansTheme.dimens.buttonShape, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("新建收藏夹") })
                } else {
                    MenuLine(if (saved) "移动到其他收藏夹" else "收藏帖子") { choosing = true }
                    if (saved) MenuLine("取消收藏") { lib.bookmark(topic, null); done("已取消收藏") }
                    MenuLine("复制链接") {
                        com.vefans.pocket.ui.navigation.VefansClipboardGuard.markHandled(context, url)
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText(topic.title, url))
                        done("链接已复制")
                    }
                    MenuLine("分享") { close(); lib.share = topic }
                }
            }
        },
        confirmButton = {
            if (choosing) TextButton(enabled = name.isNotBlank() && name.trim() !in listOf("全部", "默认收藏"), onClick = { save(name.trim()) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = close) { Text("取消") } })
}

@Composable
internal fun MenuLine(text: String, action: () -> Unit) {
    Text(text, Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 14.dp),
        style = MaterialTheme.typography.bodyLarge)
}

internal val sections = listOf("浏览历史", "收藏夹", "草稿箱", "下载记录")

@Composable
internal fun LibraryScreen(tab: Int, repository: VefansRepository, back: () -> Unit, open: (Visit) -> Unit, draft: (DraftRow) -> Unit) {
    val lib = LocalLibrary.current
    val context = LocalContext.current
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val focus = LocalFocusManager.current
    val date = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    var query by rememberSaveable { mutableStateOf("") }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var removing by remember { mutableStateOf(setOf<String>()) }
    var drop by remember { mutableStateOf<DraftRow?>(null) }
    var manage by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    val drafts = remember(lib, revision) { if (tab == 2) draftRows(context, lib) else emptyList() }
    val needle = query.trim()
    val filteredDrafts = drafts.filter { it.title.contains(needle, true) || it.note.contains(needle, true) }
    var order by rememberSaveable { mutableStateOf(SavedOrder.SAVED) }
    var sortMenu by remember { mutableStateOf(false) }
    var removeDownload by remember { mutableStateOf<DownloadRecord?>(null) }
    val downloads = lib.downloads.filter { it.name.contains(needle, true) || it.title.contains(needle, true) }
    LaunchedEffect(lib, tab, order, folder) {
        if (tab != 1 || order == SavedOrder.SAVED) return@LaunchedEffect
        val missing = lib.items.values.filter { it.saved > 0 && (folder == null || it.folder == folder) &&
            (if (order == SavedOrder.POSTED) it.postTime.isBlank() else it.forum.isBlank()) }
        for (item in missing) {
            val info = repository.loadThreadPreview(item.id)
            lib.details(item.id, info.forumName, info.postTime)
        }
    }
    val rows by remember(lib, tab, folder, needle, order) {
        derivedStateOf {
            if (tab > 1) emptyList() else lib.items.values.filter {
                val matches = if (tab == 0) it.seen > 0 else it.saved > 0 && (folder == null || folder == it.folder)
                matches && (it.title.contains(needle, true) || it.id.contains(needle))
            }.let { if (tab == 0) it.sortedByDescending { row -> row.seen } else it.orderedBy(order) }
        }
    }
    val state = key(folder, query, order) { rememberLazyListState() }
    fun leave() {
        if (selecting) { selecting = false; selected = emptySet() } else back()
    }
    BackHandler(enabled = selecting) { leave() }
    Column(Modifier.fillMaxSize().background(colors.canvas).navigationBarsPadding()) {
        VefansTopBar(title = sections[tab], onBack = ::leave, actions = {
            when (tab) {
                0 -> TextButton(onClick = { selecting = !selecting; selected = emptySet() }) {
                    Text(if (selecting) "完成" else "管理")
                }
                1 -> {
                    Box {
                        TextButton(onClick = { sortMenu = true }) { Text(order.label) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SavedOrder.entries.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = { order = option; sortMenu = false })
                            }
                        }
                    }
                    TextButton(onClick = { name = folder.orEmpty(); manage = true }) {
                        Text(if (folder.isNullOrEmpty()) "新建" else "管理")
                    }
                }
            }
        })
        VefansSearchField(
            query, { query = it; selected = emptySet() }, "搜索" + sections[tab],
            Modifier.fillMaxWidth().padding(horizontal = dimens.screenHorizontalPadding, vertical = 10.dp),
            onSearch = { focus.clearFocus() }
        )
        if (tab == 0) VefansCard(Modifier.fillMaxWidth().padding(horizontal = dimens.screenHorizontalPadding)) {
            Row(
                Modifier.fillMaxWidth().toggleable(lib.hidden, role = Role.Switch, onValueChange = lib::privacy)
                    .padding(horizontal = dimens.screenHorizontalPadding, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("无痕浏览", style = MaterialTheme.typography.titleSmall, color = colors.inkPrimary)
                    Text("开启后不记录浏览和搜索", style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
                }
                Switch(checked = lib.hidden, onCheckedChange = null)
            }
        }
        if (selecting) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { selected = if (rows.size == selected.size) emptySet() else rows.map { it.id }.toSet() }) {
                Text(if (selected.size == rows.size) "取消全选" else "全选")
            }
            TextButton(enabled = selected.isNotEmpty(), onClick = { removing = selected }) { Text("删除所选（" + selected.size + "）") }
        }
        if (tab == 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = dimens.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(null, "") + lib.folders.sorted()).forEach { f ->
                VefansFilterTab(f?.ifEmpty { "默认收藏" } ?: "全部", folder == f) { folder = f }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = state,
            contentPadding = PaddingValues(horizontal = dimens.screenHorizontalPadding, vertical = dimens.sectionSpacing),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tab == 3) {
                items(downloads, key = { it.key }) { row ->
                    VefansCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = dimens.screenHorizontalPadding, vertical = 8.dp)) {
                            Text(row.name, style = MaterialTheme.typography.titleSmall, color = colors.inkPrimary)
                            Text(date.format(Date(row.time)) + " · " + row.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = colors.inkSecondary, style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = {
                                    runCatching {
                                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                                            .setDataAndType(android.net.Uri.parse(row.uri), row.mime)
                                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                    }.onFailure { Toast.makeText(context, "文件已移动或没有可用的打开方式", Toast.LENGTH_SHORT).show() }
                                }) { Text("打开文件") }
                                TextButton(onClick = { open(Visit(row.tid, row.title)) }) { Text("原帖") }
                                TextButton(onClick = { removeDownload = row }) { Text("移除记录", color = colors.danger) }
                            }
                        }
                    }
                }
            } else if (tab == 2) {
                items(filteredDrafts, key = { it.key }) { row ->
                    DraftLine(row.type + " · " + row.title,
                        (if (row.pending) "提交待核实 · " else "") + row.note, Modifier.clickable { draft(row) }) {
                        if (!row.pending) TextButton(onClick = { drop = row }) { Text("删除", color = colors.danger) }
                    }
                }
            } else items(rows, key = { it.id }) { row ->
                val topic = Topic(row.id, row.title)
                val info = if (tab == 0) "浏览于 " + date.format(Date(row.seen))
                    else row.folder.ifEmpty { "默认收藏" }
                fun toggle() { selected = if (row.id in selected) selected - row.id else selected + row.id }
                ThreadListCard(
                    item = lib.summary(row),
                    repository = repository,
                    onClick = { open(row) },
                    onToggle = if (selecting) ::toggle else null,
                    footer = {
                        VefansHairline()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(info, Modifier.weight(1f), color = colors.inkSecondary,
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            when {
                                selecting -> Checkbox(row.id in selected, { toggle() })
                                tab == 0 -> TextButton(onClick = { removing = setOf(row.id) }) {
                                    Text("删除", color = colors.danger)
                                }
                                else -> TextButton(onClick = { lib.menu = topic }) { Text("管理") }
                            }
                        }
                    }
                )
            }
            if (when (tab) { 3 -> downloads.isEmpty(); 2 -> filteredDrafts.isEmpty(); else -> rows.isEmpty() }) item {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    val emptyMessage = when {
                        needle.isNotEmpty() -> "没有匹配的内容"
                        tab == 1 -> "还没有收藏。长按帖子即可收藏。"
                        tab == 3 -> "暂无下载记录"
                        tab == 2 -> "暂无未完成的帖子或回复"
                        else -> "暂无浏览记录"
                    }
                    Text(emptyMessage, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                }
            }
        }
    }
    removeDownload?.let { row ->
        AlertDialog(onDismissRequest = { removeDownload = null }, title = { Text("移除下载记录？") },
            text = { Text("手机上的文件会保留。") },
            confirmButton = { TextButton(onClick = { lib.saveDownloads(lib.downloads - row); removeDownload = null }) { Text("移除") } },
            dismissButton = { TextButton(onClick = { removeDownload = null }) { Text("取消") } })
    }
    if (manage) AlertDialog(onDismissRequest = { manage = false }, title = { Text("收藏夹名称") },
        text = { Column {
            OutlinedTextField(name, { name = it.take(30) }, shape = VefansTheme.dimens.buttonShape, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (!folder.isNullOrEmpty()) TextButton(onClick = {
                lib.changeFolder(folder.orEmpty(), ""); folder = ""; manage = false
            }) { Text("删除此夹，帖子移回默认收藏", color = colors.danger) }
        } },
        confirmButton = { TextButton(enabled = name.isNotBlank() && name.trim() !in listOf("全部", "默认收藏") && name.trim() !in lib.folders, onClick = {
            lib.changeFolder(folder.orEmpty(), name.trim()); folder = name.trim(); manage = false
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = { manage = false }) { Text("取消") } })
    if (removing.isNotEmpty() || drop != null) {
        fun cancel() { removing = emptySet(); drop = null }
        AlertDialog(onDismissRequest = ::cancel, title = { Text(if (drop != null) "删除草稿和本地附件？" else "删除选中的浏览记录？") },
            text = { Text(if (drop != null) "删除后无法恢复。" else "已收藏的帖子会保留。") },
            confirmButton = { TextButton(onClick = {
                drop?.let {
                    val saved = PostDraft(context, it.key)
                    if (!saved.pending) saved.clear()
                    revision++
                }
                lib.clearHistory(removing)
                selected = emptySet(); selecting = false; cancel()
            }) { Text("删除", color = colors.danger) } },
            dismissButton = { TextButton(onClick = ::cancel) { Text("取消") } })
    }
}

@Composable
private fun DraftLine(title: String, info: String, action: Modifier, trailing: @Composable () -> Unit) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    VefansCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().then(action).padding(start = dimens.screenHorizontalPadding, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(vertical = dimens.rowVerticalPadding)) {
                Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = colors.inkPrimary, style = MaterialTheme.typography.titleSmall)
                if (info.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(info, color = colors.inkSecondary, style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing()
        }
    }
}
