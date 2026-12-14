package com.vefans.pocket.ui.screens.home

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.vefans.pocket.data.model.PortalData
import com.vefans.pocket.data.model.PortalHighlightItem
import com.vefans.pocket.data.model.PortalPushItem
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
import com.vefans.pocket.ui.theme.boardTagColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: VefansRepository,
    portalData: PortalData?,
    onPortalLoaded: (PortalData) -> Unit,
    activeMirror: String,
    onOpenSearch: () -> Unit,
    onOpenMirrors: () -> Unit,
    onOpenBoard: (fid: String, name: String) -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(portalData == null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedModTab by remember { mutableIntStateOf(0) } // 0 = OMSI最新发布mod, 1 = 欧卡2最新发布mod
    var modsExpanded by remember { mutableStateOf(false) }
    var selectedFeedTab by remember { mutableIntStateOf(0) }

    fun load(refresh: Boolean = false) {
        scope.launch {
            if (refresh) isRefreshing = true else isLoading = true
            errorMsg = null
            when (val res = repository.loadPortal(forceRefresh = refresh)) {
                is ActionResult.Success -> onPortalLoaded(res.data)
                is ActionResult.Error -> errorMsg = res.message
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (portalData == null) load(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        VefansTopBar(
            title = "掌上Vefans",
            subtitle = activeMirror.removePrefix("https://").removePrefix("http://"),
            actions = {
                IconButton(onClick = onOpenMirrors, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Dns, "切换线路", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                }
            }
        )

        when {
            isLoading && portalData == null -> ThreadListSkeleton(count = 7)
            errorMsg != null && portalData == null -> ErrorStateView(
                message = errorMsg ?: "加载失败",
                onRetry = { load(false) },
                secondaryActionText = "切换线路",
                onSecondaryAction = onOpenMirrors
            )
            portalData != null -> {
                val feedItems = when (selectedFeedTab) {
                    0 -> portalData.latestThreads
                    1 -> portalData.latestReplies
                    else -> portalData.hotThreads
                }
                val hasModFeeds = portalData.omsiLatestMods.isNotEmpty() || portalData.ets2LatestMods.isNotEmpty()

                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { load(true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 0. 版主即时推送 — 4-post auto-cycling desktop-image carousel at the very top
                        if (portalData.moderatorPushes.isNotEmpty()) {
                            item(key = "moderator_push_carousel") {
                                ModeratorPushCarousel(
                                    items = portalData.moderatorPushes,
                                    onOpenThread = onOpenThread
                                )
                            }
                        }

                        // 1. Clean Rounded Search Pill
                        item(key = "search_bar") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = colors.surface,
                                border = BorderStroke(dimens.borderWidth, colors.hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = dimens.screenHorizontalPadding)
                                    .clickable(onClick = onOpenSearch)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = "搜索",
                                        tint = colors.inkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "搜索 OMSI 2、欧卡2、涂装、地图...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 2. Official Latest Mod Showcase: OMSI最新发布mod & 欧卡2最新发布mod
                        if (hasModFeeds) {
                            item(key = "latest_mods_showcase") {
                                LatestModsShowcaseCard(
                                    omsiMods = portalData.omsiLatestMods,
                                    ets2Mods = portalData.ets2LatestMods,
                                    selectedTab = selectedModTab,
                                    expanded = modsExpanded,
                                    onSelectTab = {
                                        selectedModTab = it
                                        modsExpanded = false
                                    },
                                    onToggleExpand = { modsExpanded = !modsExpanded },
                                    onOpenBoard = onOpenBoard,
                                    onOpenThread = onOpenThread
                                )
                            }
                        }

                        // 3. Segmented Feed Switcher (最新文章 / 最新评论 / 热门主题)
                        item(key = "feed_tabs") {
                            val tabs = listOf("最新文章", "最新评论", "热门主题")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = dimens.screenHorizontalPadding)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceRaised)
                                    .padding(3.dp)
                            ) {
                                tabs.forEachIndexed { idx, label ->
                                    val selected = selectedFeedTab == idx
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected) colors.surface else Color.Transparent)
                                            .clickable { selectedFeedTab = idx }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) colors.inkPrimary else colors.inkSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Thread Cards
                        if (feedItems.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("暂无内容", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                                }
                            }
                        } else {
                            items(
                                items = feedItems,
                                key = { "${selectedFeedTab}_${it.tid}" }
                            ) { item ->
                                HomeThreadCard(
                                    item = item,
                                    onClick = { onOpenThread(item.tid, item.title) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeratorPushCarousel(
    items: List<PortalPushItem>,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    if (items.isEmpty()) return
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val count = items.size
    val virtualCount = if (count > 1) Int.MAX_VALUE else 1
    val startPage = if (count > 1) (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % count) else 0
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { virtualCount })

    // Auto-cycle smoothly every 4.5s (pauses while user manually drags)
    LaunchedEffect(count, pagerState.isScrollInProgress) {
        if (count <= 1 || pagerState.isScrollInProgress) return@LaunchedEffect
        while (true) {
            delay(4_500L)
            if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            }
        }
    }

    val activeIdx = pagerState.currentPage % count

    VefansCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenHorizontalPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = items[page % count]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceRaised)
                        .clickable {
                            if (!item.tid.isNullOrBlank()) {
                                onOpenThread(item.tid, item.title)
                            } else {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                }
                            }
                        }
                ) {
                    if (item.imageUrl.isNotBlank()) {
                        val req = remember(item.imageUrl) {
                            ImageRequest.Builder(context)
                                .data(item.imageUrl)
                                .size(1080, 640)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Bottom readability bar for title
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (count > 1) {
                            Spacer(Modifier.width(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(count) { i ->
                                    Box(
                                        modifier = Modifier
                                            .height(5.dp)
                                            .width(if (i == activeIdx) 14.dp else 5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (i == activeIdx) Color.White else Color.White.copy(alpha = 0.45f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compact top-left label identifying the desktop 版主即时推送 block
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "版主即时推送",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun LatestModsShowcaseCard(
    omsiMods: List<PortalHighlightItem>,
    ets2Mods: List<PortalHighlightItem>,
    selectedTab: Int,
    expanded: Boolean,
    onSelectTab: (Int) -> Unit,
    onToggleExpand: () -> Unit,
    onOpenBoard: (fid: String, name: String) -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val activeList = if (selectedTab == 0) omsiMods else ets2Mods
    val visibleList = if (expanded || activeList.size <= 5) activeList else activeList.take(5)

    val omsiTint = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF1D5FD1)
    val ets2Tint = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    VefansCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenHorizontalPadding)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Two-tab header: OMSI最新发布mod | 欧卡2最新发布mod
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 0) colors.surfaceRaised else Color.Transparent)
                        .clickable { onSelectTab(0) }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DirectionsBus,
                        contentDescription = null,
                        tint = if (selectedTab == 0) omsiTint else colors.inkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "OMSI最新发布mod",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selectedTab == 0) colors.inkPrimary else colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 1) colors.surfaceRaised else Color.Transparent)
                        .clickable { onSelectTab(1) }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = if (selectedTab == 1) ets2Tint else colors.inkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "欧卡2最新发布mod",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selectedTab == 1) colors.inkPrimary else colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            VefansHairline()

            if (visibleList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("暂无最新 mod", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                }
            } else {
                visibleList.forEachIndexed { idx, mod ->
                    val prefixMatch = Regex("""^(?:\[([^\]]{1,6})]|【([^】]{1,6})】)\s*(.+)$""").find(mod.title)
                    val tagText = prefixMatch?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }
                    val cleanTitle = prefixMatch?.groupValues?.getOrNull(3)?.trim()?.ifBlank { mod.title } ?: mod.title
                    val (badgeBg, badgeInk) = when (tagText) {
                        "原" -> if (colors.isDark) Color(0xFF162920) to Color(0xFF4ADE80) else Color(0xFFE8F7EE) to Color(0xFF16794B)
                        "转", "改" -> if (colors.isDark) Color(0xFF172538) to Color(0xFF60A5FA) else Color(0xFFEAF2FF) to Color(0xFF1D5FD1)
                        "地图", "车头", "小车", "涂装" -> if (colors.isDark) Color(0xFF2C2415) to Color(0xFFFBBF24) else Color(0xFFFEF6E6) to Color(0xFFB4690E)
                        else -> colors.surfaceRaised to colors.inkSecondary
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(mod.tid, mod.title) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!tagText.isNullOrBlank()) {
                            VefansBadge(text = tagText, backgroundColor = badgeBg, contentColor = badgeInk)
                        }
                        Text(
                            text = cleanTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (idx < visibleList.lastIndex) {
                        VefansHairline(modifier = Modifier.padding(horizontal = 14.dp))
                    }
                }
            }

            VefansHairline()

            // Footer row: expand/collapse + enter mod board
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (activeList.size > 5) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable(onClick = onToggleExpand)
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = if (expanded) "收起" else "展开全部 (${activeList.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable {
                            if (selectedTab == 0) {
                                onOpenBoard("166", "OMSI 2 mod区")
                            } else {
                                onOpenBoard("145", "欧卡2mod区")
                            }
                        }
                        .padding(vertical = 2.dp)
                ) {
                    Text(
                        text = if (selectedTab == 0) "进入 OMSI mod区" else "进入欧卡2 mod区",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeThreadCard(
    item: PortalHighlightItem,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val cleanForum = item.forumName.removeSurrounding("「", "」")
    val (tagBg, tagInk) = boardTagColors(cleanForum, colors.isDark)
    val displayTime = item.lastPostTime.ifBlank { item.publishTime }.removePrefix("2026-").removePrefix("2025-")

    VefansCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenHorizontalPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (cleanForum.isNotBlank()) {
                    VefansBadge(text = cleanForum, backgroundColor = tagBg, contentColor = tagInk)
                    Spacer(Modifier.width(8.dp))
                }
                if (item.author.isNotBlank()) {
                    Text(
                        text = item.author,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (displayTime.isNotBlank()) {
                    Text(
                        text = displayTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.replies.isNotBlank() || item.views.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    val stat = buildString {
                        if (item.replies.isNotBlank()) append("${item.replies}回")
                        if (item.replies.isNotBlank() && item.views.isNotBlank()) append(" · ")
                        if (item.views.isNotBlank()) append("${item.views}阅")
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceRaised)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        MonoStatText(text = stat, color = colors.inkSecondary)
                    }
                }
            }
        }
    }
}
