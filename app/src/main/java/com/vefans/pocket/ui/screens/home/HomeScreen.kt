package com.vefans.pocket.ui.screens.home

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import com.vefans.pocket.ui.components.ScrollToTopButton
import com.vefans.pocket.ui.components.recognizeThreadTidFromImageUri
import com.vefans.pocket.ui.components.ThreadListSkeleton
import com.vefans.pocket.ui.components.ThreadStatPill
import com.vefans.pocket.ui.components.ThreadTitleWithModTag
import com.vefans.pocket.ui.components.VefansAvatar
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val avatarCache by repository.avatarCache.collectAsState()

    var isLoading by remember { mutableStateOf(portalData == null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedModTab by rememberSaveable { mutableIntStateOf(-1) } // -1 = 折叠, 0 = OMSI最新发布mod, 1 = 欧卡2最新发布mod
    var modsShowAll by rememberSaveable { mutableStateOf(false) }
    var selectedFeedTab by rememberSaveable { mutableIntStateOf(0) }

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

    var isRecognizingImage by remember { mutableStateOf(false) }
    val scanImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isRecognizingImage = true
            val result = recognizeThreadTidFromImageUri(context, uri)
            isRecognizingImage = false
            if (result != null) {
                Toast.makeText(context, "已通过${result.source}识别到帖子 #${result.tid}", Toast.LENGTH_SHORT).show()
                onOpenThread(result.tid, "帖子 #${result.tid}")
            } else {
                Toast.makeText(context, "未在图片中识别到模载帖子二维码或链接", Toast.LENGTH_SHORT).show()
            }
        }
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
                IconButton(
                    onClick = {
                        if (!isRecognizingImage) {
                            scanImagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    if (isRecognizingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                    } else {
                        Icon(
                            Icons.Outlined.QrCodeScanner,
                            "识图找帖",
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onOpenMirrors, modifier = Modifier.size(48.dp)) {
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
                val listState = rememberLazyListState()
                val showBackToTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }

                Box(modifier = Modifier.fillMaxSize()) {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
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

                        if (errorMsg != null || portalData.failedFeeds.isNotEmpty()) {
                            item(key = "feed_retry") {
                                val message = errorMsg ?: (portalData.failedFeeds.joinToString("、") + " 部分内容加载失败")
                                Text(
                                    text = if (isRefreshing) "正在刷新…" else "$message，点击重试",
                                    color = colors.inkSecondary,
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = !isRefreshing) { load(true) }
                                        .padding(vertical = 12.dp)
                                )
                            }
                        }

                        // 2. Official Latest Mod Showcase: OMSI最新发布mod & 欧卡2最新发布mod
                        if (hasModFeeds) {
                            item(key = "latest_mods_showcase") {
                                LatestModsShowcaseCard(
                                    omsiMods = portalData.omsiLatestMods,
                                    ets2Mods = portalData.ets2LatestMods,
                                    selectedTab = selectedModTab,
                                    showAll = modsShowAll,
                                    onSelectTab = { tab ->
                                        if (selectedModTab == tab) {
                                            selectedModTab = -1
                                            modsShowAll = false
                                        } else {
                                            selectedModTab = tab
                                            modsShowAll = false
                                        }
                                    },
                                    onToggleShowAll = { modsShowAll = !modsShowAll },
                                    onCollapse = {
                                        selectedModTab = -1
                                        modsShowAll = false
                                    },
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
                                    repository = repository,
                                    cachedAvatarUrl = avatarCache[item.author],
                                    onClick = { onOpenThread(item.tid, item.title) }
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
                            .padding(end = 16.dp, bottom = 16.dp)
                    )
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

    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    // Auto-cycle smoothly every 4s (pauses only while user manually drags)
    LaunchedEffect(count, isDragged) {
        if (count <= 1 || isDragged) return@LaunchedEffect
        while (true) {
            delay(4_000L)
            val nextPage = (pagerState.currentPage + 1).coerceAtMost(virtualCount - 1)
            runCatching { pagerState.animateScrollToPage(nextPage) }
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
        }
    }
}

@Composable
private fun LatestModsShowcaseCard(
    omsiMods: List<PortalHighlightItem>,
    ets2Mods: List<PortalHighlightItem>,
    selectedTab: Int,
    showAll: Boolean,
    onSelectTab: (Int) -> Unit,
    onToggleShowAll: () -> Unit,
    onCollapse: () -> Unit,
    onOpenBoard: (fid: String, name: String) -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val isPanelOpen = selectedTab == 0 || selectedTab == 1
    val activeList = when (selectedTab) {
        0 -> omsiMods
        1 -> ets2Mods
        else -> emptyList()
    }
    val visibleList = if (showAll || activeList.size <= 5) activeList else activeList.take(5)

    val omsiTint = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF1D5FD1)
    val ets2Tint = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)

    VefansCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenHorizontalPadding)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Two-tab header: OMSI最新发布mod | 欧卡2最新发布mod (collapsed by default; tap to expand/collapse)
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
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DirectionsBus,
                        contentDescription = null,
                        tint = if (selectedTab == 0) omsiTint else colors.inkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "OMSI最新发布mod",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selectedTab == 0) colors.inkPrimary else colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = if (selectedTab == 0) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 1) colors.surfaceRaised else Color.Transparent)
                        .clickable { onSelectTab(1) }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = if (selectedTab == 1) ets2Tint else colors.inkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "欧卡2最新发布mod",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selectedTab == 1) colors.inkPrimary else colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = if (selectedTab == 1) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (isPanelOpen) {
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

                // Footer row: show all / collapse + enter mod board
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (activeList.size > 5) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clickable(onClick = onToggleShowAll)
                                    .padding(vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (showAll) "精简显示" else "展开全部 (${activeList.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkSecondary
                                )
                                Icon(
                                    imageVector = if (showAll) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(onClick = onCollapse)
                                .padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = "收起",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkMuted
                            )
                        }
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
}

@Composable
private fun HomeThreadCard(
    item: PortalHighlightItem,
    repository: VefansRepository,
    cachedAvatarUrl: String?,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val cleanForum = item.forumName.removeSurrounding("「", "」")
    val (tagBg, tagInk) = boardTagColors(cleanForum, colors.isDark)
    val displayTime = item.lastPostTime.ifBlank { item.publishTime }.removePrefix("2026-").removePrefix("2025-")

    var preview by remember(item.tid) {
        mutableStateOf(repository.getCachedThreadPreview(item.tid))
    }
    LaunchedEffect(item.tid) {
        if (preview == null) {
            preview = repository.loadThreadPreview(item.tid, item.author)
        }
    }

    val avatarUrl = preview?.authorAvatarUrl?.takeIf { it.isNotBlank() }
        ?: item.authorAvatarUrl?.takeIf { it.isNotBlank() }
        ?: cachedAvatarUrl
    val previewImages = preview?.previewImages.orEmpty()
    val totalImageCount = preview?.totalImageCount ?: previewImages.size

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
                    VefansAvatar(
                        avatarUrl = avatarUrl,
                        name = item.author,
                        size = 20.dp
                    )
                    Spacer(Modifier.width(6.dp))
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
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = displayTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            ThreadTitleWithModTag(
                rawTitle = item.title,
                titleColorHex = item.titleColorHex,
                titleBold = item.titleBold,
                titleItalic = item.titleItalic,
                titleUnderline = item.titleUnderline,
                textStyle = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (previewImages.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                when (previewImages.size) {
                    1 -> {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(previewImages[0])
                                .size(640, 400)
                                .precision(Precision.INEXACT)
                                .allowRgb565(true)
                                .crossfade(true)
                                .build(),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceRaised)
                        )
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            previewImages.forEach { imgUrl ->
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(imgUrl)
                                        .size(480, 360)
                                        .precision(Precision.INEXACT)
                                        .allowRgb565(true)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceRaised)
                                )
                            }
                        }
                    }
                    else -> {
                        val extraCount = (totalImageCount - 3).coerceAtLeast(0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            previewImages.take(3).forEachIndexed { idx, imgUrl ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(104.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surfaceRaised)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(imgUrl)
                                            .size(360, 360)
                                            .precision(Precision.INEXACT)
                                            .allowRgb565(true)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (idx == 2 && extraCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.45f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "+$extraCount",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (item.replies.isNotBlank() || item.views.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ThreadStatPill(replies = item.replies, views = item.views)
                }
            }
        }
    }
}
