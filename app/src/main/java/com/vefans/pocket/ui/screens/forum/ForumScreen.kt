package com.vefans.pocket.ui.screens.forum

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.BoardItem
import com.vefans.pocket.data.model.ThreadSummary
import com.vefans.pocket.data.model.ThreadTypeFilter
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.ScrollToTopButton
import com.vefans.pocket.ui.components.ThreadListSkeleton
import com.vefans.pocket.ui.components.ThreadPreviewImagesGrid
import com.vefans.pocket.ui.components.ThreadStatPill
import com.vefans.pocket.ui.components.ThreadTitleWithModTag
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPaginationBar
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
    onOpenForumLink: (String) -> Boolean,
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val avatarCache by repository.avatarCache.collectAsState()

    // Saveable across back-stack navigation (e.g. opening a thread on page 3 and pressing Back restores page 3 & scroll position)
    var userSortOverrideName by rememberSaveable(fid) { mutableStateOf<String?>(null) }
    val userSortOverride = userSortOverrideName?.let { name -> ForumSortOrder.entries.firstOrNull { it.name == name } }
    // When a container board (e.g. OMSI 2 mod区) has 0 threads of its own, auto-open its first sub-forum in place
    var activeSubFid by rememberSaveable(fid) { mutableStateOf<String?>(null) }
    var parentSubForums by remember(fid) {
        mutableStateOf(
            if (activeSubFid != null) {
                repository.getCachedForum(fid, 1, null, false, "")?.subForums.orEmpty()
            } else {
                emptyList()
            }
        )
    }
    val effectiveFid = activeSubFid ?: fid

    var page by rememberSaveable(fid) { mutableIntStateOf(1) }
    var selectedTypeId by rememberSaveable(fid) { mutableStateOf<String?>(null) }
    var digestOnly by rememberSaveable(fid) { mutableStateOf(false) }
    var stickyExpanded by rememberSaveable(fid) { mutableStateOf(false) }

    var data by remember(fid) {
        mutableStateOf(
            repository.getCachedForum(
                effectiveFid,
                page,
                selectedTypeId,
                digestOnly,
                userSortOverride?.apiValue.orEmpty()
            )
        )
    }
    var isLoading by remember(fid) { mutableStateOf(data == null) }
    var isRefreshing by remember(fid) { mutableStateOf(false) }
    var errorMsg by remember(fid) { mutableStateOf<String?>(null) }

    // Keep full filter chip list per board so selecting a type (which Discuz! turns into non-link <strong>) never loses its chip
    var cachedTypeFilters by remember(effectiveFid) {
        mutableStateOf(
            repository.getCachedForum(effectiveFid, 1, null, false, "")?.typeFilters.orEmpty()
        )
    }
    LaunchedEffect(data?.fid, data?.typeFilters, selectedTypeId, digestOnly) {
        val incoming = data?.typeFilters.orEmpty()
        if (incoming.isNotEmpty() && (cachedTypeFilters.isEmpty() || (selectedTypeId == null && !digestOnly))) {
            cachedTypeFilters = incoming
        }
    }

    val effectiveSortOrder = userSortOverride ?: when (data?.activeOrderBy?.lowercase()) {
        "dateline" -> ForumSortOrder.DATELINE
        else -> ForumSortOrder.LAST_POST
    }

    var requestNumber by remember(fid) { mutableIntStateOf(0) }
    fun load(
        targetPage: Int,
        typeId: String?,
        digest: Boolean,
        order: ForumSortOrder? = userSortOverride,
        refresh: Boolean = false,
        targetFid: String = effectiveFid,
        scrollTop: Boolean = !refresh
    ) {
        requestNumber++
        val request = requestNumber
        val apiOrder = order?.apiValue.orEmpty()
        scope.launch {
            if (refresh) {
                isRefreshing = true
            } else {
                val cached = repository.getCachedForum(targetFid, targetPage, typeId, digest, apiOrder)
                if (cached != null) data = cached else isLoading = true
            }
            errorMsg = null
            val res = repository.loadForum(targetFid, targetPage, typeId, digest, apiOrder, forceRefresh = refresh)
            if (request != requestNumber) return@launch
            when (res) {
                is ActionResult.Success -> {
                    val loaded = res.data
                    // Auto-open first sub-forum in place when entering a container board with no threads of its own
                    if (targetFid == fid &&
                        activeSubFid == null &&
                        typeId == null &&
                        !digest &&
                        loaded.threads.isEmpty() &&
                        loaded.subForums.isNotEmpty()
                    ) {
                        val firstSub = loaded.subForums.first()
                        parentSubForums = loaded.subForums
                        activeSubFid = firstSub.fid
                        val cachedSub = repository.getCachedForum(firstSub.fid, 1, null, false, "")
                        if (cachedSub != null) data = cachedSub
                        val subRes = repository.loadForum(firstSub.fid, 1, null, false, "", forceRefresh = refresh)
                        if (request != requestNumber) return@launch
                        when (subRes) {
                            is ActionResult.Success -> {
                                data = subRes.data
                                page = 1
                                if (scrollTop) listState.scrollToItem(0)
                            }
                            is ActionResult.Error -> {
                                data = loaded
                                errorMsg = subRes.message
                            }
                        }
                    } else {
                        data = loaded
                        page = targetPage
                        if (scrollTop) listState.scrollToItem(0)
                    }
                }
                is ActionResult.Error -> errorMsg = res.message
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(fid) {
        // Restore exact saved page/filter/sub-forum when returning from a thread (do not reset to page 1 or scroll top)
        load(
            targetPage = page,
            typeId = selectedTypeId,
            digest = digestOnly,
            order = userSortOverride,
            refresh = false,
            targetFid = effectiveFid,
            scrollTop = false
        )
    }

    val title = if (activeSubFid != null && initialName.isNotBlank()) {
        initialName
    } else {
        data?.forumName?.takeIf { it.isNotBlank() } ?: initialName.ifBlank { "板块" }
    }

    fun handleRuleLinkClick(url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme !in listOf("http", "https")) return
        if (!onOpenForumLink(url)) runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }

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
                        onClick = {
                            val postBoardName = data?.forumName?.takeIf { it.isNotBlank() } ?: title
                            onCreateThread(effectiveFid, postBoardName)
                        },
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
                    val showBackToTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(page, selectedTypeId, digestOnly, refresh = true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            // 1. Sub-forums section:
                            // - Empty container boards (parentSubForums) keep quick horizontal sibling switcher tabs
                            // - Normal boards with child sub-forums (e.g. OMSI庭院区) render full web-style sub-forum cards at the top (Sub-forums -> Sticky -> Threads)
                            if (parentSubForums.isNotEmpty()) {
                                item(key = "subforums_switcher") {
                                    LazyRow(
                                        contentPadding = PaddingValues(
                                            horizontal = dimens.screenHorizontalPadding,
                                            vertical = 10.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items(parentSubForums, key = { it.fid }) { sub ->
                                            val isActiveSub = activeSubFid != null && sub.fid == activeSubFid
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isActiveSub) colors.primary else colors.surface,
                                                border = if (isActiveSub) null else BorderStroke(0.75.dp, colors.hairline),
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .clickable {
                                                        if (sub.fid != activeSubFid) {
                                                            activeSubFid = sub.fid
                                                            selectedTypeId = null
                                                            digestOnly = false
                                                            userSortOverrideName = null
                                                            stickyExpanded = false
                                                            load(1, null, false, null, refresh = false, targetFid = sub.fid)
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 11.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = sub.name.removeSurrounding("「", "」"),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isActiveSub) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (isActiveSub) colors.onPrimary else colors.inkPrimary,
                                                        maxLines = 1
                                                    )
                                                    if (sub.todayPosts.isNotBlank() && sub.todayPosts != "0") {
                                                        MonoStatText(
                                                            text = "+${sub.todayPosts}",
                                                            color = if (isActiveSub) colors.onPrimary.copy(alpha = 0.85f) else colors.inkMuted
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    VefansHairline()
                                }
                            } else if (forum.subForums.isNotEmpty()) {
                                item(key = "subforums_list") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = dimens.screenHorizontalPadding,
                                                end = dimens.screenHorizontalPadding,
                                                top = 10.dp,
                                                bottom = 6.dp
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "子板块 (${forum.subForums.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.inkMuted,
                                            modifier = Modifier.padding(start = 2.dp)
                                        )
                                        VefansCard(modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                forum.subForums.forEachIndexed { idx, sub ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { onOpenBoard(sub.fid, sub.name) }
                                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(74.dp)
                                                                .height(44.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(colors.surfaceRaised),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            if (!sub.iconUrl.isNullOrBlank()) {
                                                                AsyncImage(
                                                                    model = sub.iconUrl,
                                                                    contentDescription = sub.name,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            } else {
                                                                Icon(
                                                                    imageVector = Icons.Outlined.Folder,
                                                                    contentDescription = null,
                                                                    tint = colors.inkMuted,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                            }
                                                        }
                                                        Spacer(Modifier.width(12.dp))
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = sub.name.removeSurrounding("「", "」"),
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = colors.inkPrimary,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                )
                                                                if (sub.todayPosts.isNotBlank() && sub.todayPosts != "0") {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(4.dp))
                                                                            .background(colors.primary.copy(alpha = if (colors.isDark) 0.22f else 0.10f))
                                                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                                                    ) {
                                                                        MonoStatText(
                                                                            text = "今日 +${sub.todayPosts}",
                                                                            color = colors.primary
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            val subLine = sub.description.ifBlank { sub.lastPostTitle }
                                                            if (subLine.isNotBlank()) {
                                                                Text(
                                                                    text = subLine,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colors.inkMuted,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                        Spacer(Modifier.width(6.dp))
                                                        Icon(
                                                            imageVector = Icons.Outlined.ChevronRight,
                                                            contentDescription = null,
                                                            tint = colors.inkMuted,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    if (idx < forum.subForums.lastIndex) {
                                                        VefansHairline(modifier = Modifier.padding(horizontal = 12.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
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
                                                    load(1, null, false, userSortOverride)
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
                                                    load(1, null, true, userSortOverride)
                                                }
                                            )
                                        }
                                        val activeTypeFilters = if (cachedTypeFilters.isNotEmpty()) cachedTypeFilters else forum.typeFilters
                                        items(activeTypeFilters, key = { it.typeId }) { tf ->
                                            FilterTabText(
                                                label = tf.name,
                                                selected = selectedTypeId == tf.typeId,
                                                onClick = {
                                                    selectedTypeId = tf.typeId
                                                    digestOnly = false
                                                    load(1, tf.typeId, false, userSortOverride)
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
                                            val selected = effectiveSortOrder == order
                                            Text(
                                                text = order.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) colors.primary else colors.inkMuted,
                                                modifier = Modifier
                                                    .clickable {
                                                        if (effectiveSortOrder != order) {
                                                            userSortOverrideName = order.name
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

                            if (forum.currentPage == 1 && forum.rules.isNotEmpty()) {
                                item(key = "board_rules_${forum.fid}") {
                                    BoardRules(forum.rules, ::handleRuleLinkClick)
                                }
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
                                                    val pinTint = when (thread.stickyLabel) {
                                                        "全局置顶" -> colors.primary
                                                        "分类置顶" -> colors.warning
                                                        else -> colors.inkSecondary
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable { onOpenThread(thread.tid, thread.title) }
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.Top,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .padding(top = 2.dp)
                                                                .size(20.dp)
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(pinTint.copy(alpha = if (colors.isDark) 0.2f else 0.12f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.PushPin,
                                                                contentDescription = thread.stickyLabel ?: "置顶",
                                                                tint = pinTint,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                        ThreadTitleWithModTag(
                                                            rawTitle = if (thread.isPoll) "[投票] ${thread.title}" else thread.title,
                                                            titleColorHex = thread.titleColorHex,
                                                            titleBold = thread.titleBold,
                                                            titleItalic = thread.titleItalic,
                                                            titleUnderline = thread.titleUnderline,
                                                            textStyle = MaterialTheme.typography.bodyMedium,
                                                            maxLines = 2,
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
                                        repository = repository,
                                        cachedAvatarUrl = avatarCache[thread.author],
                                        showLastPostTime = effectiveSortOrder == ForumSortOrder.LAST_POST,
                                        onClick = { onOpenThread(thread.tid, thread.title) }
                                    )
                                }
                            }

                            if (forum.totalPages > 1) {
                                item(key = "pagination") {
                                    VefansPaginationBar(
                                        currentPage = forum.currentPage,
                                        totalPages = forum.totalPages,
                                        onSelectPage = { target -> load(target, selectedTypeId, digestOnly) },
                                        modifier = Modifier.navigationBarsPadding()
                                    )
                                }
                            }
                        }
                    }

                    ScrollToTopButton(
                        visible = showBackToTop,
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = 16.dp)
                    )
                }
            }
        }
    }
}

private fun forumTagPalette(label: String, isDark: Boolean): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    val clean = label.trim()
    if (clean == "精华" || clean == "精華") {
        // Digest is ALWAYS purple
        return if (isDark) {
            androidx.compose.ui.graphics.Color(0xFF2B1C42) to androidx.compose.ui.graphics.Color(0xFFC4B5FD)
        } else {
            androidx.compose.ui.graphics.Color(0xFFF3E8FF) to androidx.compose.ui.graphics.Color(0xFF7C3AED)
        }
    }
    val lightPalette = listOf(
        androidx.compose.ui.graphics.Color(0xFFEAF2FF) to androidx.compose.ui.graphics.Color(0xFF1D5FD1), // blue
        androidx.compose.ui.graphics.Color(0xFFE8F7EE) to androidx.compose.ui.graphics.Color(0xFF16794B), // emerald
        androidx.compose.ui.graphics.Color(0xFFFEF6E6) to androidx.compose.ui.graphics.Color(0xFFB4690E), // amber
        androidx.compose.ui.graphics.Color(0xFFE6F6F8) to androidx.compose.ui.graphics.Color(0xFF0E7490), // cyan
        androidx.compose.ui.graphics.Color(0xFFEEF2FF) to androidx.compose.ui.graphics.Color(0xFF4338CA), // indigo
        androidx.compose.ui.graphics.Color(0xFFFDF2F4) to androidx.compose.ui.graphics.Color(0xFFBE123C)  // rose
    )
    val darkPalette = listOf(
        androidx.compose.ui.graphics.Color(0xFF172538) to androidx.compose.ui.graphics.Color(0xFF60A5FA),
        androidx.compose.ui.graphics.Color(0xFF162920) to androidx.compose.ui.graphics.Color(0xFF4ADE80),
        androidx.compose.ui.graphics.Color(0xFF2C2415) to androidx.compose.ui.graphics.Color(0xFFFBBF24),
        androidx.compose.ui.graphics.Color(0xFF132A30) to androidx.compose.ui.graphics.Color(0xFF22D3EE),
        androidx.compose.ui.graphics.Color(0xFF1E2240) to androidx.compose.ui.graphics.Color(0xFF818CF8),
        androidx.compose.ui.graphics.Color(0xFF331822) to androidx.compose.ui.graphics.Color(0xFFFB7185)
    )
    val palette = if (isDark) darkPalette else lightPalette
    val idx = (clean.hashCode() and Int.MAX_VALUE) % palette.size
    return palette[idx]
}

private fun resolveThreadTitleColor(
    hex: String?,
    fallback: androidx.compose.ui.graphics.Color,
    isDark: Boolean
): androidx.compose.ui.graphics.Color {
    if (hex.isNullOrBlank()) return fallback
    val parsed = runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
        ?: return fallback
    val lum = 0.299f * parsed.red + 0.587f * parsed.green + 0.114f * parsed.blue
    return when {
        !isDark && lum > 0.84f -> fallback
        isDark && lum < 0.18f -> fallback
        else -> parsed
    }
}

@Composable
private fun FilterTabText(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val isAll = label == "全部"
    val isDigest = label == "精华" || label == "精華"
    val (softBg, accentInk) = if (isAll) {
        colors.surfaceRaised to colors.inkSecondary
    } else {
        forumTagPalette(label, colors.isDark)
    }
    val selectedBg = when {
        isDigest -> androidx.compose.ui.graphics.Color(0xFF7C3AED)
        isAll -> colors.primary
        else -> accentInk
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) selectedBg else softBg,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected || isDigest) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) androidx.compose.ui.graphics.Color.White else accentInk,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ThreadSummaryRow(
    thread: ThreadSummary,
    repository: VefansRepository,
    cachedAvatarUrl: String?,
    showLastPostTime: Boolean,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val highlightPublish = !showLastPostTime
    val highlightReply = showLastPostTime

    var preview by remember(thread.tid) {
        mutableStateOf(repository.getCachedThreadPreview(thread.tid))
    }
    LaunchedEffect(thread.tid) {
        if (preview == null) {
            preview = repository.loadThreadPreview(thread.tid, thread.author)
        }
    }

    val avatarUrl = preview?.authorAvatarUrl?.takeIf { it.isNotBlank() } ?: cachedAvatarUrl
    val previewImages = preview?.previewImages.orEmpty()
    val totalImageCount = preview?.totalImageCount ?: previewImages.size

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
            // Row 1: Badges + Avatar + Author (full remaining width, no truncation bug) + Replies/Views pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!thread.typeName.isNullOrBlank()) {
                    val (tBg, tInk) = forumTagPalette(thread.typeName, colors.isDark)
                    VefansBadge(
                        text = thread.typeName,
                        backgroundColor = tBg,
                        contentColor = tInk
                    )
                }
                if (thread.isDigest) {
                    val (dBg, dInk) = forumTagPalette("精华", colors.isDark)
                    VefansBadge("精华", dBg, dInk)
                }
                if (!thread.price.isNullOrBlank()) {
                    VefansBadge("售价 ${thread.price}", colors.digestBg, colors.digestInk)
                }
                VefansAvatar(
                    avatarUrl = avatarUrl,
                    name = thread.author,
                    size = 20.dp
                )
                Text(
                    text = thread.author,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ThreadStatPill(replies = thread.replies, views = thread.views)
            }

            Spacer(Modifier.height(7.dp))

            // Row 2: Thread Title (extracts [原]/[转]/[改] badge & preserves moderator highlight color/bold/italic/underline)
            ThreadTitleWithModTag(
                rawTitle = if (thread.isPoll) "[投票] ${thread.title}" else thread.title,
                titleColorHex = thread.titleColorHex,
                titleBold = thread.titleBold,
                titleItalic = thread.titleItalic,
                titleUnderline = thread.titleUnderline,
                textStyle = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            // Row 2.5: In-thread preview images (same 1/2/3-photo grid as Home feed)
            if (previewImages.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                ThreadPreviewImagesGrid(
                    previewImages = previewImages,
                    totalImageCount = totalImageCount,
                    contentDescription = thread.title
                )
            }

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
