package com.vefans.pocket.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vefans.pocket.ui.components.PageFeedback
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.SearchPageData
import com.vefans.pocket.data.model.UserThreadRecord
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.ImageLightboxDialog
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.ThreadPreviewImagesGrid
import com.vefans.pocket.ui.components.ThreadTitleWithModTag
import com.vefans.pocket.ui.components.UserGroupBadge
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPaginationBar
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import com.vefans.pocket.ui.theme.boardTagColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserProfileScreen(
    uid: String?,
    initialUsername: String,
    repository: VefansRepository,
    onBack: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var profile by remember(uid, initialUsername) {
        mutableStateOf(repository.getCachedUserProfile(uid, initialUsername))
    }
    var isLoading by remember(uid, initialUsername) { mutableStateOf(profile == null) }
    var errorMsg by remember(uid, initialUsername) { mutableStateOf<String?>(null) }
    var showAvatarLightbox by remember { mutableStateOf(false) }
    var showPublishedThreads by rememberSaveable(uid, initialUsername) { mutableStateOf(false) }

    fun load(forceRefresh: Boolean = false) {
        scope.launch {
            if (profile == null || forceRefresh) isLoading = true
            errorMsg = null
            when (val res = repository.loadUserProfile(uid, initialUsername, forceRefresh = forceRefresh)) {
                is ActionResult.Success -> profile = res.data
                is ActionResult.Error -> errorMsg = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(uid, initialUsername) {
        load(forceRefresh = false)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
        ) {
        VefansTopBar(
            title = profile?.username?.ifBlank { initialUsername } ?: initialUsername.ifBlank { "用户资料" },
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { load(forceRefresh = true) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                }
            }
        )

        when {
            isLoading && profile == null -> LoadingStateView("正在加载用户资料...")
            errorMsg != null && profile == null -> ErrorStateView(
                message = errorMsg ?: "加载用户资料失败",
                onRetry = { load(forceRefresh = true) }
            )
            profile != null -> {
                val user = profile!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = dimens.screenHorizontalPadding,
                        vertical = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Identity Card
                    item {
                        VefansCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VefansAvatar(
                                        avatarUrl = user.avatarUrl,
                                        name = user.username,
                                        size = 56.dp,
                                        modifier = Modifier.clickable(enabled = !user.avatarUrl.isNullOrBlank()) {
                                            showAvatarLightbox = true
                                        }
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = user.username,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (user.userGroup.isNotBlank()) {
                                                UserGroupBadge(userGroup = user.userGroup)
                                            }
                                        }
                                        if (user.customTitle.isNotBlank()) {
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = user.customTitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.inkSecondary
                                            )
                                        }
                                        if (user.onlineStatus.isNotBlank()) {
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = user.onlineStatus,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkMuted
                                            )
                                        }
                                    }
                                }
                                VefansHairline()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showPublishedThreads = true }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Article,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "个人帖子搜索",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.inkPrimary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.inkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. Credits & Stats Card
                    if (user.creditsSummary.isNotEmpty()) {
                        item {
                            VefansCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "积分与统计",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkSecondary
                                    )
                                    user.creditsSummary.chunked(3).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { (label, value) ->
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = value,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.inkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.inkMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Medals Card
                    if (user.medals.isNotEmpty()) {
                        item {
                            VefansCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "社区勋章",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkSecondary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        user.medals.forEach { medal ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.surfaceRaised)
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(medal.iconUrl)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = medal.title,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                if (medal.title.isNotBlank()) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = medal.title,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.inkPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Basic Profile Details Card
                    if (user.profileDetails.isNotEmpty()) {
                        item {
                            VefansCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "基本资料",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkSecondary
                                    )
                                    user.profileDetails.forEachIndexed { idx, (label, value) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.inkMuted
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = value,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.inkPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (idx < user.profileDetails.lastIndex) {
                                            VefansHairline()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Signature Card
                    if (user.signature.isNotBlank()) {
                        item {
                            VefansCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "个人签名",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkSecondary
                                    )
                                    Text(
                                        text = user.signature,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkPrimary
                                    )
                                }
                            }
                        }
                    }

                    // 6. Recent Space Posts (matching Home/Forum thread card style with board tag, avatar & preview images)
                    if (user.recentPosts.isNotEmpty()) {
                        item {
                            Text(
                                text = "空间文集 (${user.recentPosts.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.inkSecondary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        items(user.recentPosts, key = { "user_space_${it.tid}" }) { post ->
                            SpacePostThreadCard(
                                record = post,
                                authorName = user.username,
                                authorAvatarUrl = user.avatarUrl,
                                repository = repository,
                                onClick = { onOpenThread(post.tid, post.title) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPublishedThreads) {
        val displayUser = profile?.username?.takeIf { it.isNotBlank() } ?: initialUsername
        val resolvedUid = profile?.uid?.takeIf { it.isNotBlank() } ?: uid
        UserPublishedThreadsOverlay(
            uid = resolvedUid,
            username = displayUser,
            avatarUrl = profile?.avatarUrl,
            repository = repository,
            onDismiss = { showPublishedThreads = false },
            onOpenThread = { tid, title ->
                onOpenThread(tid, title)
            }
        )
    }

    if (showAvatarLightbox && !profile?.avatarUrl.isNullOrBlank()) {
        ImageLightboxDialog(
            images = listOf(profile!!.avatarUrl!!),
            initialIndex = 0,
            onDismiss = { showAvatarLightbox = false }
        )
    }
    }
}

internal class PublishedPageState : ViewModel() {
    var loadedAt = 0L
    var page by mutableStateOf<SearchPageData?>(null)
    var url by mutableStateOf<String?>(null)
}

@Composable
internal fun UserPublishedThreadsOverlay(
    ownThreads: Boolean? = null,
    uid: String?,
    username: String,
    avatarUrl: String?,
    repository: VefansRepository,
    onDismiss: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val owner = repository.session.value?.username
    val retained: PublishedPageState = viewModel(key = "published:$owner:$ownThreads:$uid:$username")
    var pageData by retained::page
    var current by rememberSaveable(uid, username) { mutableStateOf(pageData?.currentPage ?: 1) }
    var savedUrl by rememberSaveable(uid, username) { mutableStateOf(retained.url) }
    var target by remember(uid, username) { mutableStateOf(current) }
    var targetUrl by remember(uid, username) { mutableStateOf(savedUrl) }
    var request by remember(uid, username) { mutableStateOf(0) }
    var isLoading by remember(uid, username) { mutableStateOf(true) }
    var errorMsg by remember(uid, username) { mutableStateOf<String?>(null) }

    fun loadPage(page: Int, url: String?) {
        if (isLoading) return
        target = page
        targetUrl = url
        request++
    }

    LaunchedEffect(uid, username, request) {
        if (request == 0 && pageData?.currentPage == current &&
            android.os.SystemClock.elapsedRealtime() - retained.loadedAt < 60_000L) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        errorMsg = null
        if (target == 1) targetUrl = null
        val previous = pageData
        // The forum's "my threads" page only lists a subset. Use author search for both profiles.
        val res = if (ownThreads == false) repository.loadMyRecords(ownThreads, target)
            else repository.loadUserPublishedThreads(uid, username, target, targetUrl)
        when (res) {
            is ActionResult.Success -> {
                val next = res.data
                val repeated = previous != null && target != current &&
                    previous.results.map { it.tid } == next.results.map { it.tid }
                if (previous != null && ((next.results.isEmpty() && (target != current || !next.noticeMessage.isNullOrBlank())) || repeated)) {
                    if (target > current && next.noticeMessage.isNullOrBlank()) {
                        pageData = previous.copy(nextPageUrl = null)
                    }
                    android.widget.Toast.makeText(context, next.noticeMessage ?: "未取得更多主题",
                        android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    val changedPage = current != target
                    current = target
                    retained.loadedAt = android.os.SystemClock.elapsedRealtime()
                    retained.url = targetUrl
                    savedUrl = targetUrl
                    pageData = next
                    if (changedPage) listState.requestScrollToItem(0)
                }
            }
            is ActionResult.Error -> errorMsg = "第 ${target} 页加载失败，${res.message}"
        }
        isLoading = false
    }

    BackHandler { onDismiss() }

    Surface(
        color = colors.canvas,
        modifier = Modifier
            .fillMaxSize()
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            val data = pageData
            VefansTopBar(
                title = when (ownThreads) { true -> "我的主题"; false -> "我的回复"; null -> "个人帖子搜索" },
                subtitle = if (!isLoading && data != null && data.results.isNotEmpty()) {
                    val total = if (data.nextPageUrl != null && data.currentPage == data.totalPages) "" else "/${data.totalPages}"
                    "${username.ifBlank { "用户" }} · 第 ${data.currentPage}$total 页"
                } else username.ifBlank { null },
                onBack = onDismiss,
                actions = {
                    IconButton(
                        onClick = { loadPage(current, savedUrl) },
                        enabled = !isLoading,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            )

            if (data != null) PageFeedback(isLoading, errorMsg) { loadPage(target, targetUrl) }
            when {
                isLoading && data == null -> LoadingStateView("正在加载记录…")
                errorMsg != null && data == null -> ErrorStateView(
                    message = errorMsg ?: "搜索主题失败",
                    onRetry = { loadPage(target, targetUrl) }
                )
                data == null || data.results.isEmpty() -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = data?.noticeMessage?.ifBlank { null } ?: if (ownThreads != null) "暂无记录" else "未找到该用户发布的主题",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = dimens.screenHorizontalPadding,
                            vertical = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(data.results, key = { "user_pub_${it.tid}" }) { item ->
                            SpacePostThreadCard(
                                record = UserThreadRecord(
                                    tid = item.tid,
                                    title = item.title,
                                    forumName = item.forumName,
                                    postTime = item.lastPostTime
                                ),
                                authorName = item.author.ifBlank { username },
                                authorAvatarUrl = avatarUrl,
                                repository = repository,
                                onClick = { onOpenThread(item.tid, item.title) }
                            )
                        }
                        if (data.nextPageUrl != null && data.currentPage == data.totalPages) {
                            item(key = "next_records") {
                                androidx.compose.material3.TextButton(
                                    onClick = { loadPage(data.currentPage + 1, data.nextPageUrl) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("下一页") }
                            }
                        }
                        if (data.totalPages > 1) {
                            item(key = "user_pub_pagination") {
                                VefansPaginationBar(
                                    currentPage = data.currentPage,
                                    totalPages = data.totalPages,
                                    onSelectPage = { target ->
                                        loadPage(target, data.urlForPage(target))
                                    },
                                    modifier = Modifier.padding(vertical = 8.dp)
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
internal fun SpacePostThreadCard(
    record: UserThreadRecord,
    authorName: String,
    authorAvatarUrl: String?,
    repository: VefansRepository,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val cleanForum = record.forumName.removeSurrounding("「", "」")
    val (tagBg, tagInk) = boardTagColors(cleanForum, colors.isDark)

    var preview by remember(record.tid) {
        mutableStateOf(repository.getCachedThreadPreview(record.tid))
    }
    LaunchedEffect(record.tid) {
        if (preview == null) {
            preview = repository.loadThreadPreview(record.tid, authorName)
        }
    }

    val resolvedAvatar = authorAvatarUrl?.takeIf { it.isNotBlank() } ?: preview?.authorAvatarUrl
    val previewImages = preview?.previewImages.orEmpty()
    val totalImageCount = preview?.totalImageCount ?: previewImages.size

    VefansCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (cleanForum.isNotBlank()) {
                    VefansBadge(text = cleanForum, backgroundColor = tagBg, contentColor = tagInk)
                    Spacer(Modifier.width(8.dp))
                }
                VefansAvatar(
                    avatarUrl = resolvedAvatar,
                    name = authorName,
                    size = 20.dp
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = authorName,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (record.postTime.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = record.postTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            ThreadTitleWithModTag(
                rawTitle = record.title,
                textStyle = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (previewImages.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                ThreadPreviewImagesGrid(
                    previewImages = previewImages,
                    totalImageCount = totalImageCount,
                    contentDescription = record.title
                )
            }
        }
    }
}
