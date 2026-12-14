package com.vefans.pocket.ui.screens.forum

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.ThreadSummary
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.ThreadListSkeleton
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

private enum class ForumSortOrder(val apiValue: String, val label: String) {
    LAST_POST("lastpost", "按回帖"),
    DATELINE("dateline", "按发帖")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(
    fid: String,
    initialName: String,
    repository: VefansRepository,
    onBack: () -> Unit,
    onOpenBoard: (fid: String, name: String) -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit,
    onCreateThread: (fid: String, forumName: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val scope = rememberCoroutineScope()

    var sortOrder by remember(fid) { mutableStateOf(ForumSortOrder.LAST_POST) }
    var data by remember(fid) { mutableStateOf(repository.getCachedForum(fid, 1, null, false, ForumSortOrder.LAST_POST.apiValue)) }
    var isLoading by remember(fid) { mutableStateOf(data == null) }
    var isRefreshing by remember(fid) { mutableStateOf(false) }
    var errorMsg by remember(fid) { mutableStateOf<String?>(null) }

    var page by remember(fid) { mutableIntStateOf(1) }
    var selectedTypeId by remember(fid) { mutableStateOf<String?>(null) }
    var digestOnly by remember(fid) { mutableStateOf(false) }
    var stickyExpanded by remember(fid) { mutableStateOf(false) }

    fun load(
        targetPage: Int,
        typeId: String?,
        digest: Boolean,
        order: ForumSortOrder = sortOrder,
        refresh: Boolean = false
    ) {
        scope.launch {
            if (refresh) {
                isRefreshing = true
            } else {
                val cached = repository.getCachedForum(fid, targetPage, typeId, digest, order.apiValue)
                if (cached != null) data = cached else isLoading = true
            }
            errorMsg = null
            when (val res = repository.loadForum(fid, targetPage, typeId, digest, order.apiValue, forceRefresh = refresh)) {
                is ActionResult.Success -> {
                    data = res.data
                    page = targetPage
                }
                is ActionResult.Error -> errorMsg = res.message
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(fid) {
        load(1, null, false, ForumSortOrder.LAST_POST, refresh = false)
    }

    val title = data?.forumName?.takeIf { it.isNotBlank() } ?: initialName.ifBlank { "板块" }

    Scaffold(
        containerColor = colors.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            VefansTopBar(
                title = title.removeSurrounding("「", "」"),
                subtitle = data?.let { "第 ${it.currentPage}/${it.totalPages} 页" },
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { onCreateThread(fid, title) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Outlined.Create, "发帖", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { load(page, selectedTypeId, digestOnly, refresh = true) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && data == null -> ThreadListSkeleton(count = 7)
                errorMsg != null && data == null -> ErrorStateView(
                    message = errorMsg ?: "加载失败",
                    onRetry = { load(page, selectedTypeId, digestOnly, refresh = true) }
                )
                data?.accessDeniedMessage != null -> ErrorStateView(
                    message = data!!.accessDeniedMessage!!,
                    onRetry = { load(page, selectedTypeId, digestOnly, refresh = true) }
                )
                data != null -> {
                    val forum = data!!
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(page, selectedTypeId, digestOnly, refresh = true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            // Sub-forums row
                            if (forum.subForums.isNotEmpty()) {
                                item(key = "subforums_row") {
                                    LazyRow(
                                        contentPadding = PaddingValues(
                                            horizontal = dimens.screenHorizontalPadding,
                                            vertical = 10.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(forum.subForums, key = { it.fid }) { sub ->
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = colors.surface,
                                                border = BorderStroke(0.75.dp, colors.hairline),
                                                modifier = Modifier.clickable { onOpenBoard(sub.fid, sub.name) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = sub.name.removeSurrounding("「", "」"),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.inkPrimary
                                                    )
                                                    if (sub.todayPosts.isNotBlank() && sub.todayPosts != "0") {
                                                        MonoStatText("+${sub.todayPosts}")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    VefansHairline()
                                }
                            }

                            // Filter & Sort strip on crisp white surface
                            item(key = "filters") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.surface)
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LazyRow(
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(
                                            start = dimens.screenHorizontalPadding,
                                            end = 8.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        item {
                                            FilterTabText(
                                                label = "全部",
                                                selected = selectedTypeId == null && !digestOnly,
                                                onClick = {
                                                    selectedTypeId = null
                                                    digestOnly = false
                                                    load(1, null, false, sortOrder)
                                                }
                                            )
                                        }
                                        item {
                                            FilterTabText(
                                                label = "精华",
                                                selected = digestOnly,
                                                onClick = {
                                                    selectedTypeId = null
                                                    digestOnly = true
                                                    load(1, null, true, sortOrder)
                                                }
                                            )
                                        }
                                        items(forum.typeFilters, key = { it.typeId }) { tf ->
                                            FilterTabText(
                                                label = tf.name,
                                                selected = selectedTypeId == tf.typeId,
                                                onClick = {
                                                    selectedTypeId = tf.typeId
                                                    digestOnly = false
                                                    load(1, tf.typeId, false, sortOrder)
                                                }
                                            )
                                        }
                                    }

                                    // Thin vertical hairline separating filters from sort switcher
                                    Box(
                                        modifier = Modifier
                                            .width(0.75.dp)
                                            .height(18.dp)
                                            .background(colors.hairline)
                                    )

                                    Row(
                                        modifier = Modifier.padding(
                                            start = 8.dp,
                                            end = dimens.screenHorizontalPadding
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ForumSortOrder.entries.forEach { order ->
                                            val selected = sortOrder == order
                                            Text(
                                                text = order.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) colors.primary else colors.inkMuted,
                                                modifier = Modifier
                                                    .clickable {
                                                        if (sortOrder != order) {
                                                            sortOrder = order
                                                            load(1, selectedTypeId, digestOnly, order)
                                                        }
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                VefansHairline()
                            }

                            if (forum.threads.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (forum.subForums.isNotEmpty()) {
                                                "请进入上方子板块查看主题"
                                            } else {
                                                "暂无主题"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.inkMuted
                                        )
                                    }
                                }
                            } else {
                                val stickyThreads = forum.threads.filter { it.isSticky }
                                val normalThreads = forum.threads.filter { !it.isSticky }

                                // 1. Crisp Pinned Card (distinct from normal threads)
                                if (stickyThreads.isNotEmpty()) {
                                    val visibleSticky = if (stickyExpanded || stickyThreads.size <= 3) {
                                        stickyThreads
                                    } else {
                                        stickyThreads.take(3)
                                    }

                                    item(key = "sticky_card") {
                                        VefansCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    horizontal = dimens.screenHorizontalPadding,
                                                    vertical = 10.dp
                                                )
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable(enabled = stickyThreads.size > 3) {
                                                            stickyExpanded = !stickyExpanded
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.PushPin,
                                                        contentDescription = null,
                                                        tint = colors.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "置顶 (${stickyThreads.size})",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.inkPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (stickyThreads.size > 3) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Text(
                                                                text = if (stickyExpanded) "收起" else "展开全部",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = colors.inkMuted
                                                            )
                                                            Icon(
                                                                imageVector = if (stickyExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                                contentDescription = null,
                                                                tint = colors.inkMuted,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                VefansHairline()
                                                visibleSticky.forEachIndexed { idx, thread ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { onOpenThread(thread.tid, thread.title) }
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        VefansBadge(
                                                            text = thread.stickyLabel ?: "置顶",
                                                            backgroundColor = colors.stickyBg,
                                                            contentColor = colors.stickyInk
                                                        )
                                                        Text(
                                                            text = thread.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = colors.inkPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    if (idx < visibleSticky.lastIndex || (stickyThreads.size > 3 && !stickyExpanded)) {
                                                        VefansHairline(modifier = Modifier.padding(horizontal = 14.dp))
                                                    }
                                                }
                                                if (stickyThreads.size > 3 && !stickyExpanded) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { stickyExpanded = true }
                                                            .padding(vertical = 9.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "展开其余 ${stickyThreads.size - 3} 条置顶",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // 2. Normal Threads Section Label
                                if (stickyThreads.isNotEmpty() && normalThreads.isNotEmpty()) {
                                    item(key = "normal_header") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = dimens.screenHorizontalPadding + 2.dp,
                                                    end = dimens.screenHorizontalPadding + 2.dp,
                                                    top = 4.dp,
                                                    bottom = 8.dp
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "普通主题",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.inkSecondary
                                            )
                                            MonoStatText(text = "${normalThreads.size}")
                                        }
                                    }
                                } else if (normalThreads.isNotEmpty()) {
                                    item(key = "normal_top_spacer") {
                                        Spacer(Modifier.height(10.dp))
                                    }
                                }

                                items(normalThreads, key = { "normal_${it.tid}" }) { thread ->
                                    ThreadSummaryRow(
                                        thread = thread,
                                        showLastPostTime = sortOrder == ForumSortOrder.LAST_POST,
                                        onClick = { onOpenThread(thread.tid, thread.title) }
                                    )
                                }
                            }

                            if (forum.totalPages > 1) {
                                item(key = "pagination") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp)
                                            .navigationBarsPadding(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = dimens.buttonShape,
                                            color = colors.canvas,
                                            border = BorderStroke(0.75.dp, colors.hairline),
                                            modifier = Modifier.clickable(enabled = page > 1) {
                                                if (page > 1) load(page - 1, selectedTypeId, digestOnly)
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.AutoMirrored.Outlined.NavigateBefore, null, tint = colors.inkPrimary, modifier = Modifier.size(18.dp))
                                                Text("上一页", style = MaterialTheme.typography.labelMedium, color = colors.inkPrimary)
                                            }
                                        }
                                        Spacer(Modifier.width(16.dp))
                                        MonoStatText(text = "${forum.currentPage} / ${forum.totalPages}", color = colors.inkPrimary)
                                        Spacer(Modifier.width(16.dp))
                                        Surface(
                                            shape = dimens.buttonShape,
                                            color = colors.canvas,
                                            border = BorderStroke(0.75.dp, colors.hairline),
                                            modifier = Modifier.clickable(enabled = page < forum.totalPages) {
                                                if (page < forum.totalPages) load(page + 1, selectedTypeId, digestOnly)
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("下一页", style = MaterialTheme.typography.labelMedium, color = colors.inkPrimary)
                                                Icon(Icons.AutoMirrored.Outlined.NavigateNext, null, tint = colors.inkPrimary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterTabText(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.primary else colors.surfaceRaised,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.onPrimary else colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ThreadSummaryRow(
    thread: ThreadSummary,
    showLastPostTime: Boolean,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val highlightPublish = !showLastPostTime
    val highlightReply = showLastPostTime

    VefansCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimens.screenHorizontalPadding,
                vertical = 5.dp
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Row 1: Author + Badges + Replies/Views pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!thread.typeName.isNullOrBlank()) {
                    VefansBadge(
                        text = thread.typeName,
                        backgroundColor = colors.surfaceRaised,
                        contentColor = colors.inkSecondary
                    )
                }
                if (thread.isDigest) {
                    VefansBadge("精华", colors.digestBg, colors.digestInk)
                }
                if (!thread.price.isNullOrBlank()) {
                    VefansBadge("售价 ${thread.price}", colors.digestBg, colors.digestInk)
                }
                Text(
                    text = thread.author,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (thread.hasImage) {
                    Icon(Icons.Outlined.Image, null, tint = colors.inkMuted, modifier = Modifier.size(14.dp))
                }
                if (thread.hasAttachment) {
                    Icon(Icons.Outlined.AttachFile, null, tint = colors.inkMuted, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceRaised)
                        .padding(horizontal = 8.dp, vertical = 2.5.dp)
                ) {
                    MonoStatText(text = "${thread.replies}回 · ${thread.views}阅", color = colors.inkSecondary)
                }
            }

            Spacer(Modifier.height(7.dp))

            // Row 2: Thread Title
            Text(
                text = thread.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Row 3: Distinct Publish Date (left) vs Last Reply Date (right)
            if (thread.postDate.isNotBlank() || thread.lastPostTime.isNotBlank()) {
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (thread.postDate.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = "发布日期",
                                tint = if (highlightPublish) colors.primary else colors.inkMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "发布 ${thread.postDate}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (highlightPublish) FontWeight.Medium else FontWeight.Normal,
                                color = if (highlightPublish) colors.inkPrimary else colors.inkMuted
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (thread.lastPostTime.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = "最后回复日期",
                                tint = if (highlightReply) colors.primary else colors.inkMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "回复 ${thread.lastPostTime}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (highlightReply) FontWeight.Medium else FontWeight.Normal,
                                color = if (highlightReply) colors.inkPrimary else colors.inkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
