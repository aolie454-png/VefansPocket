package com.vefans.pocket.ui.screens.messages

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import com.vefans.pocket.ui.components.PageFeedback
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import com.vefans.pocket.data.model.displayBody
import com.vefans.pocket.data.model.meaningfulSubject
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vefans.pocket.data.model.AtMentionItem
import com.vefans.pocket.data.model.PmConversation
import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.ForumSmileyPicker
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

internal class MailboxState : ViewModel() {
    var history by mutableStateOf<VefansRepository.PmHistory?>(null)
    var conversations by mutableStateOf<List<PmConversation>?>(null)
    var active by mutableStateOf<PmConversation?>(null)
    var activeHistory by mutableStateOf<VefansRepository.PmHistory?>(null)
    var mentions by mutableStateOf<List<AtMentionItem>?>(null)
}

private val noticeSenders = setOf("系统通知", "系统消息", "系統消息", "系統通知", "论坛通知", "論壇通知")
private val replyPhrases = listOf("您有新回复", "您有新的回复", "回复了你的", "回复了您的", "回复了你", "回复了您", "回覆了您", "回覆了你",
        "主题回复通知", "帖子回复通知", "回帖通知")
private val replyWords = listOf("回复", "回覆", "回帖", "回贴")

internal fun PmItem.messageTab(): Int {
    if (isFromMe) return 0
    val text = subject + " " + preview
    val notice = sender in noticeSenders ||
        senderUid == "0" || subject.contains("NOTIF_B64:") || subject.contains("[TID:", ignoreCase = true)
    val reply = replyPhrases.any { text.contains(it) }
    if ((reply && (notice || subject.contains("通知") || subject.startsWith("您有") || text.contains("tid=", true))) || notice && replyWords.any { text.contains(it) }) return 3
    return if (notice) 2 else 0
}

internal fun List<PmConversation>.messageCategories(): Map<Int, List<PmConversation>> {
    val categories = mutableMapOf<Int, MutableList<PmConversation>>()
    for (conv in this) {
        for ((tab, rows) in conv.messages.groupBy { it.messageTab() }) {
            categories.getOrPut(tab) { mutableListOf() }.add(
                conv.copy(messages = rows, unreadCount = rows.count { it.isUnread && !it.isFromMe })
            )
        }
    }
    val order = compareByDescending<PmConversation> { it.unreadCount > 0 }
        .thenByDescending { it.latestMessage?.pmid ?: 0L }
    categories.values.forEach { it.sortWith(order) }
    return categories
}

internal fun List<PmConversation>.forMessageTab(tab: Int) = messageCategories()[tab].orEmpty()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    onOverlayChange: (Boolean) -> Unit,
    onOpenForumLink: (String) -> Boolean,
    repository: VefansRepository,
    isLoggedIn: Boolean,
    onOpenLogin: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val avatarMap by repository.avatarCache.collectAsState()
    val currentSession by repository.session.collectAsState()
    val previewBodies by repository.pmBodies.collectAsState()

    val mailbox: MailboxState = viewModel(key = "mailbox:${currentSession?.username}")
    var selectedTab by rememberSaveable(currentSession?.username) { mutableIntStateOf(0) }
    var history by mailbox::history
    var loadingOlder by remember { mutableStateOf(false) }
    var conversations by mailbox::conversations
    var atMentions by mailbox::mentions
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showComposeDialog by rememberSaveable { mutableStateOf(false) }
    var activeConversation by mailbox::active
    val categories = remember(conversations) {
        conversations.orEmpty().messageCategories()
    }
    val visibleConversations = categories[selectedTab].orEmpty()
    val systemList = rememberLazyListState()
    val replyList = rememberLazyListState()
    val privateList = rememberLazyListState()

    if (activeConversation != null || showComposeDialog) {
        androidx.compose.runtime.DisposableEffect(Unit) {
            onOverlayChange(true)
            onDispose { onOverlayChange(false) }
        }
    }

    fun load(refresh: Boolean = false) {
        if (!isLoggedIn || loadingOlder || isLoading || isRefreshing) return
        scope.launch {
            if (refresh) isRefreshing = true else isLoading = true
            errorMsg = null
            when (val res = repository.loadPmConversations()) {
                is ActionResult.Success -> {
                    val fresh = res.data.conversations
                    val rows = if (res.data.partial && conversations != null) {
                        repository.groupConversations((fresh + conversations.orEmpty()).flatMap { it.messages }.distinctBy { it.id })
                    } else fresh
                    history = res.data.copy(conversations = rows)
                    conversations = rows
                    activeConversation?.let { open ->
                        rows.forMessageTab(selectedTab).firstOrNull { it.peerName == open.peerName }?.let { updated ->
                            activeConversation = updated.copy(messages = mergeMessages(open.messages, updated.messages))
                        }
                    }
                }
                is ActionResult.Error -> errorMsg = res.message
            }
            when (val atRes = repository.loadAtMentions()) {
                is ActionResult.Success -> atMentions = atRes.data
                is ActionResult.Error -> errorMsg = atRes.message
            }
            isLoading = false
            isRefreshing = false
        }
    }

    fun loadOlder() {
        val current = history ?: return
        if (!current.hasMore || loadingOlder || isLoading || isRefreshing) return
        loadingOlder = true
        scope.launch {
            val previous = current.copy(conversations = conversations.orEmpty())
            when (val res = repository.loadPmConversations(previous)) {
                is ActionResult.Success -> {
                    history = res.data
                    conversations = res.data.conversations
                }
                is ActionResult.Error -> Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
            }
            loadingOlder = false
        }
    }

    LaunchedEffect(repository, isLoggedIn) {
        if (!isLoggedIn) return@LaunchedEffect
        repository.inboxUpdates.collect { incoming ->
            val existing = conversations ?: return@collect
            if (isRefreshing || loadingOlder || isLoading) return@collect
            val merged = (incoming + existing.flatMap { it.messages }).distinctBy { it.id }
            val updated = repository.groupConversations(merged)
            conversations = updated
            activeConversation?.let { current ->
                updated.forMessageTab(selectedTab).firstOrNull { it.peerName == current.peerName }?.let {
                    activeConversation = it.copy(messages = mergeMessages(current.messages, it.messages))
                }
            }
        }
    }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) load(conversations != null)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
        ) {
        VefansTopBar(
            title = "消息",
            actions = {
                if (isLoggedIn) {
                    if (selectedTab != 1 && conversations.orEmpty().any { it.unreadCount > 0 }) {
                        var readMenu by remember { mutableStateOf(false) }
                        Box {
                            TextButton(enabled = !isRefreshing && !isLoading && !loadingOlder, onClick = { readMenu = true }) {
                                Text("标为已读")
                            }
                            androidx.compose.material3.DropdownMenu(readMenu, { readMenu = false }) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("本分类已加载消息") },
                                    enabled = visibleConversations.any { it.unreadCount > 0 },
                                    onClick = {
                                        readMenu = false
                                        repository.markPmReadLocally(visibleConversations.flatMap { it.messages })
                                        conversations = repository.groupConversations(conversations.orEmpty().flatMap { it.messages })
                                    }
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("全部私信和通知") },
                                    onClick = {
                                        readMenu = false
                                        val rows = conversations.orEmpty().flatMap { it.messages }
                                        repository.markAllPmReadLocally(rows)
                                        conversations = repository.groupConversations(rows)
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showComposeDialog = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Create, "写私信", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { load(true) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        )

        if (!isLoggedIn) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Outlined.MailOutline, null, tint = colors.inkMuted, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    "登录后查看私信与提醒",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary
                )
                Spacer(Modifier.height(16.dp))
                VefansPrimaryButton(text = "登录", onClick = onOpenLogin)
            }
        } else {
            val mentionCount by repository.unreadAtCount.collectAsState()
            Row(
                modifier = Modifier.fillMaxWidth().background(colors.surface)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(0 to "私信", 2 to "系统", 3 to "回复", 1 to "@我的").forEach { (tabIdx, label) ->
                    val count = if (tabIdx == 1) mentionCount else categories[tabIdx].orEmpty().sumOf { it.unreadCount }
                    val active = selectedTab == tabIdx
                    Surface(
                        shape = dimens.buttonShape,
                        color = if (active) colors.stickyBg else colors.surfaceRaised,
                        modifier = Modifier.weight(1f).clickable {
                            selectedTab = tabIdx
                            if (tabIdx == 1 && mentionCount != atMentions?.size) load(true)
                        }
                    ) {
                        Row(Modifier.padding(vertical = 9.dp), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                                color = if (active) colors.stickyInk else colors.inkSecondary)
                            if (count > 0) {
                                Spacer(Modifier.width(3.dp))
                                Text(if (count > 99) "99+" else count.toString(), style = MaterialTheme.typography.labelSmall,
                                    color = colors.danger)
                            }
                        }
                    }
                }
            }
            VefansHairline()

            if (conversations != null || selectedTab == 1) {
                PageFeedback(false, errorMsg) { load(true) }
            }
            when {
                isLoading && conversations == null && atMentions == null -> LoadingStateView("加载中...")
                errorMsg != null && conversations == null && selectedTab != 1 -> ErrorStateView(errorMsg!!, onRetry = { load(false) })
                selectedTab == 1 -> {
                    val mentions = atMentions.orEmpty()
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (mentions.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AlternateEmail,
                                        contentDescription = null,
                                        tint = colors.inkMuted,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = "暂无 @我的 新提醒",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkMuted
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    horizontal = dimens.screenHorizontalPadding,
                                    vertical = 12.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item(key = "at_clear_all_bar") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "共 ${mentions.size} 条未读 @ 提醒",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.inkMuted
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    val snapshot = mentions.toList()
                                                    atMentions = emptyList()
                                                    scope.launch {
                                                        repository.clearAllAtMentions(snapshot)
                                                    }
                                                    Toast.makeText(context, "已清空全部 @ 提醒", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteSweep,
                                                contentDescription = "一键清空",
                                                tint = colors.inkSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "一键清空",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.inkSecondary
                                            )
                                        }
                                    }
                                }
                                items(mentions, key = { it.noticeId }) { mention ->
                                    val liveAvatar = avatarMap[mention.sender]?.takeIf { it.isNotBlank() }
                                    VefansCard(
                                        onClick = { if (!onOpenForumLink(mention.targetUrl)) onOpenThread(mention.tid, "帖子 #${mention.tid}") },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            VefansAvatar(
                                                avatarUrl = liveAvatar,
                                                name = mention.sender,
                                                size = 40.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.danger)
                                                    )
                                                    Text(
                                                        text = mention.sender,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.inkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    MonoStatText(text = "#${mention.tid}", color = colors.inkMuted)
                                                }
                                                Text(
                                                    text = "${mention.message} · 点击直达原帖",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.inkSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            IconButton(
                                                onClick = {
                                                    atMentions = atMentions?.filterNot { it.noticeId == mention.noticeId }
                                                    scope.launch {
                                                        repository.dismissAtMention(mention)
                                                    }
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "标记已读",
                                                    tint = colors.inkMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val convList = visibleConversations
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (convList.isEmpty() && history?.hasMore != true) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(when (selectedTab) { 2 -> "暂无系统通知"; 3 -> "暂无回复通知"; else -> "暂无私信会话" }, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                            }
                        } else {
                            LazyColumn(
                                state = when (selectedTab) {
                                    2 -> systemList
                                    3 -> replyList
                                    else -> privateList
                                },
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = dimens.screenHorizontalPadding, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(convList, key = { it.peerName }) { conv ->
                                    val latest = conv.latestMessage
                                    var previewLoading by remember(latest?.id) { mutableStateOf(true) }
                                    LaunchedEffect(latest?.id, latest?.isUnread, isRefreshing) {
                                        if (isRefreshing) return@LaunchedEffect
                                        if (latest != null) repository.loadPmDetailBody(latest, previewOnly = true)
                                        previewLoading = false
                                    }
                                    val liveAvatar = conv.avatarUrl?.takeIf { it.isNotBlank() }
                                        ?: avatarMap[conv.peerName]?.takeIf { it.isNotBlank() }
                                    VefansCard(
                                        onClick = {
                                            mailbox.activeHistory = history
                                            activeConversation = conv
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            VefansAvatar(
                                                avatarUrl = liveAvatar,
                                                fallbackUrls = conv.fallbackAvatarUrls,
                                                name = conv.peerName,
                                                size = 44.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = conv.peerName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.inkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (conv.messages.size > 1) {
                                                        MonoStatText(
                                                            text = "${conv.messages.size}条",
                                                            color = colors.inkMuted
                                                        )
                                                    }
                                                    Spacer(Modifier.weight(1f))
                                                    val latestTime = latest?.time.orEmpty()
                                                    if (latestTime.isNotBlank()) {
                                                        MonoStatText(latestTime)
                                                    }
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    val previewText = latest?.displayBody(
                                                        previewBodies[latest.id], previewLoading, inList = true
                                                    ).orEmpty()
                                                    Text(
                                                        text = previewText,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colors.inkSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (conv.unreadCount > 0) {
                                                        Box(
                                                            modifier = Modifier
                                                                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                                                .clip(CircleShape)
                                                                .background(colors.danger)
                                                                .padding(horizontal = 5.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = if (conv.unreadCount > 99) "99+" else conv.unreadCount.toString(),
                                                                fontSize = 10.sp,
                                                                lineHeight = 12.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = colors.onPrimary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (history?.hasMore == true) {
                                    item(key = "pm_more") {
                                        TextButton(onClick = { loadOlder() }, enabled = !loadingOlder && !isRefreshing,
                                            modifier = Modifier.fillMaxWidth()) {
                                            Text(when {
                                                loadingOlder -> "正在加载…"
                                                history?.partial == true -> "部分私信加载失败，点击重试"
                                                else -> "加载更早的私信"
                                            })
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

    activeConversation?.let { conv ->
        val peerAvatar = conv.avatarUrl?.takeIf { it.isNotBlank() }
            ?: avatarMap[conv.peerName]?.takeIf { it.isNotBlank() }
        PmConversationChatSheet(
            conversation = conv,
            category = selectedTab,
            addNavigationBarPadding = true,
            initialHistory = mailbox.activeHistory ?: history,
            onHistoryLoaded = { previous, rows ->
                mailbox.activeHistory = previous
                activeConversation?.takeIf { it.peerName == conv.peerName }?.let {
                    activeConversation = it.copy(messages = mergeMessages(it.messages, rows))
                }
            },
            onOpenForumLink = { url ->
                onOpenForumLink(url)
            },
            peerAvatarUrl = peerAvatar,
            myName = currentSession?.username.orEmpty().ifBlank { "我" },
            myAvatarUrl = currentSession?.avatarUrl,
            repository = repository,
            onDismiss = {
                conversations = repository.groupConversations(conversations.orEmpty().flatMap { it.messages })
                activeConversation = null
                mailbox.activeHistory = null
            },
            onMessageSent = { load(true) },
            onOpenThread = { tid, title ->
                onOpenThread(tid, title)
            }
        )
    }

    if (showComposeDialog) {
        val recentContacts = remember(conversations) {
            conversations.orEmpty()
                .map { it.peerName.trim() }
                .filter { it.isNotBlank() && it != "系统通知" && it != "系統消息" }
                .distinct()
                .take(8)
        }
        ComposePmSheet(
            recentContacts = recentContacts,
            avatarMap = avatarMap,
            repository = repository,
            onDismiss = { showComposeDialog = false },
            onSent = {
                showComposeDialog = false
                load(true)
            }
        )
    }
    }
}

@Composable
fun PmConversationChatSheet(
    conversation: PmConversation,
    category: Int? = null,
    peerAvatarUrl: String?,
    peerUid: String? = null,
    myName: String,
    myAvatarUrl: String?,
    repository: VefansRepository,
    autoLoadHistory: Boolean = false,
    initialHistory: VefansRepository.PmHistory? = null,
    onHistoryLoaded: ((VefansRepository.PmHistory, List<PmItem>) -> Unit)? = null,
    onOpenForumLink: ((String) -> Boolean)? = null,
    addNavigationBarPadding: Boolean = false,
    onDismiss: () -> Unit,
    onMessageSent: () -> Unit,
    onOpenThread: ((tid: String, title: String) -> Unit)? = null
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (conversation.messages.lastIndex +
            if (initialHistory?.hasMore != false) 1 else 0).coerceAtLeast(0)
    )

    var localMessages by remember(conversation.peerName) {
        mutableStateOf(conversation.messages)
    }
    var isLoadingHistory by remember(conversation.peerName, autoLoadHistory) {
        mutableStateOf(autoLoadHistory && conversation.messages.isEmpty())
    }
    val loadedBodies by repository.pmBodies.collectAsState()
    var inputText by rememberMessageDraft(repository, "pm:" + conversation.peerName)
    var showSmileyPicker by remember(conversation.peerName) { mutableStateOf(false) }
    var isSending by remember(conversation.peerName) { mutableStateOf(false) }

    var history by remember(conversation.peerName) { mutableStateOf(initialHistory) }
    var pendingNew by rememberSaveable(conversation.peerName) { mutableStateOf(false) }
    fun fetchHistory() {
        isLoadingHistory = true
        scope.launch {
            when (val res = repository.loadPmConversations(history)) {
                is ActionResult.Success -> {
                    history = res.data
                    val stripped = Regex("""^(.+?)\s*[(（][^)）]+[)）]\s*$""")
                        .find(conversation.peerName)?.groupValues?.getOrNull(1)?.trim()
                    val peer = res.data.conversations.firstOrNull {
                        (!peerUid.isNullOrBlank() && it.peerUid == peerUid) ||
                            it.peerName.equals(conversation.peerName, true) ||
                            (!stripped.isNullOrBlank() && it.peerName.equals(stripped, true))
                    }
                    if (peer != null) {
                        val firstLoad = localMessages.isEmpty()
                        val known = localMessages.mapTo(mutableSetOf()) { it.id }
                        val older = peer.messages.filter { it.id !in known && (category == null || it.messageTab() == category) }
                        localMessages = (older + localMessages).sortedBy { if (it.pmid > 0) it.pmid else Long.MAX_VALUE }
                        onHistoryLoaded?.invoke(res.data, localMessages)
                        if (firstLoad && localMessages.isNotEmpty()) {
                            listState.requestScrollToItem(localMessages.lastIndex + if (res.data.hasMore) 1 else 0)
                        }
                    }
                }
                is ActionResult.Error -> Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
            }
            isLoadingHistory = false
        }
    }

    LaunchedEffect(conversation.peerName, autoLoadHistory) {
        if (autoLoadHistory && localMessages.isEmpty()) fetchHistory()
    }

    fun showLatest() {
        if (localMessages.isEmpty()) return
        pendingNew = false
        val offset = if (history?.hasMore != false) 1 else 0
        listState.requestScrollToItem(localMessages.lastIndex + offset)
    }
    LaunchedEffect(conversation.messages) {
        val old = localMessages
        val incoming = conversation.messages
        if (incoming.isEmpty() || incoming == old) return@LaunchedEffect
        val follow = followsNewMessages(listState.canScrollForward, listState.isScrollInProgress)
        val latest = incoming.last()
        val newTail = old.none { it.id == latest.id } &&
            (old.isEmpty() || latest.pmid >= old.last().pmid)
        localMessages = mergeMessages(old, incoming)
        if (newTail) {
            if (follow) showLatest() else pendingNew = true
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward }.collect { if (!it) pendingNew = false }
    }

    val canReply = (category == null || category == 0) && conversation.peerName.isNotBlank() &&
        conversation.peerName != "系统通知" &&
        conversation.peerName != "系統消息"

    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler {
        if (showSmileyPicker) showSmileyPicker = false else if (!isSending) onDismiss()
    }

    Surface(
        color = colors.canvas,
        modifier = Modifier
            .fillMaxSize()
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (addNavigationBarPadding) Modifier.navigationBarsPadding() else Modifier)
                .imePadding()
        ) {
                // QQ-style Chat Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (!isSending) onDismiss() }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回",
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    VefansAvatar(
                        avatarUrl = peerAvatarUrl,
                        fallbackUrls = conversation.fallbackAvatarUrls,
                        name = conversation.peerName,
                        size = 34.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = conversation.peerName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        MonoStatText(
                            text = when {
                                isLoadingHistory -> "正在加载历史对话..."
                                localMessages.isEmpty() -> "站内私信"
                                else -> "共 ${localMessages.size} 条私信对话"
                            },
                            color = colors.inkMuted
                        )
                    }
                }
                VefansHairline()

                // Two-way chat bubble stream (peer on left, me on right)
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (history?.hasMore != false) {
                        item(key = "pm_history") {
                            TextButton(onClick = { fetchHistory() }, enabled = !isLoadingHistory && !isSending,
                                modifier = Modifier.fillMaxWidth()) {
                                Text(when {
                                    isLoadingHistory -> "正在加载…"
                                    history?.partial == true -> "部分私信加载失败，点击重试"
                                    else -> "加载更早的对话"
                                })
                            }
                        }
                    }
                    if (localMessages.isEmpty()) {
                        item(key = "pm_chat_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isLoadingHistory) {
                                        "正在同步与 ${conversation.peerName} 的私信记录..."
                                    } else {
                                        "与 ${conversation.peerName} 还没有历史私信，发条消息开始对话吧"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkMuted
                                )
                            }
                        }
                    }
                    items(localMessages.size, key = { idx -> localMessages[idx].id }) { idx ->
                        val pm = localMessages[idx]
                        val prevTime = localMessages.getOrNull(idx - 1)?.time.orEmpty()
                        val showTimeDivider = pm.time.isNotBlank() && pm.time != prevTime

                        var attempt by remember(pm.id) { mutableIntStateOf(0) }
                        var loadingBody by remember(pm.id) { mutableStateOf(true) }
                        val visible by remember(pm.id, listState) {
                            derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == pm.id } }
                        }
                        LaunchedEffect(pm.id, attempt, visible) {
                            if (!visible) return@LaunchedEffect
                            loadingBody = true
                            val body = repository.loadPmDetailBody(pm, previewOnly = false)
                            if (body != null && visible && pm.isUnread) repository.markPmReadLocally(listOf(pm))
                            loadingBody = false
                        }
                        val fullBody = loadedBodies[pm.id]
                        val bubbleContent = pm.displayBody(fullBody, loadingBody, inList = false)
                        val showSeparateSubject = !fullBody.isNullOrBlank() &&
                            pm.meaningfulSubject() != null && !fullBody.startsWith(pm.subject)
                        val retryBody = fullBody == null && !loadingBody && !pm.id.startsWith("local_")
                        val bodyModifier = if (retryBody) Modifier.clickable { attempt++ } else Modifier

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (showTimeDivider) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.surfaceRaised)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        MonoStatText(text = pm.time, color = colors.inkMuted)
                                    }
                                }
                            }

                            if (pm.isFromMe) {
                                // My message bubble on the RIGHT
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 16.dp,
                                            topEnd = 4.dp,
                                            bottomStart = 16.dp,
                                            bottomEnd = 16.dp
                                        ),
                                        color = colors.primary,
                                        modifier = Modifier.widthIn(max = 268.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (showSeparateSubject) {
                                                Text(
                                                    text = pm.subject,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.onPrimary.copy(alpha = 0.9f)
                                                )
                                            }
                                            Text(
                                                text = bubbleContent,
                                                modifier = bodyModifier,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onPrimary
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    VefansAvatar(
                                        avatarUrl = myAvatarUrl,
                                        name = myName,
                                        size = 34.dp
                                    )
                                }
                            } else {
                                // Peer message bubble on the LEFT
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Start,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    VefansAvatar(
                                        avatarUrl = peerAvatarUrl,
                                        fallbackUrls = conversation.fallbackAvatarUrls,
                                        name = conversation.peerName,
                                        size = 34.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 4.dp,
                                            topEnd = 16.dp,
                                            bottomStart = 16.dp,
                                            bottomEnd = 16.dp
                                        ),
                                        color = colors.surface,
                                        border = BorderStroke(0.75.dp, colors.hairline),
                                        modifier = Modifier.widthIn(max = 268.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (showSeparateSubject) {
                                                Text(
                                                    text = pm.subject,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.inkPrimary
                                                )
                                            }
                                            Text(
                                                text = bubbleContent,
                                                modifier = bodyModifier,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.inkPrimary
                                            )
                                            val linkedTid = remember(pm.subject, bubbleContent) {
                                                Regex("""\[TID:(\d+)]|tid=(\d+)""", RegexOption.IGNORE_CASE)
                                                    .find("${pm.subject} $bubbleContent")
                                                    ?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
                                            }
                                            if (!linkedTid.isNullOrBlank() && onOpenThread != null) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = "查看原帖 ›",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.primary,
                                                    modifier = Modifier.clickable {
                                                        val link = Regex("""(?:https?://[^\s/]+/)?(?:redirect|viewthread)\.(?:php|html)\?[^\s<>\]]+""", RegexOption.IGNORE_CASE)
                                                            .find(pm.subject + " " + bubbleContent)?.value
                                                        if (link == null || onOpenForumLink?.invoke(link) != true) {
                                                            onOpenThread(linkedTid, pm.subject.ifBlank { "主题 #$linkedTid" })
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (pendingNew) {
                    TextButton(onClick = ::showLatest, modifier = Modifier.fillMaxWidth()) { Text("查看新消息") }
                }
                // Bottom QQ-style chat input dock
                if (canReply) {
                    VefansHairline()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showSmileyPicker) {
                            ForumSmileyPicker(
                                repository = repository,
                                onSelectSmiley = { code -> inputText += code }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { if (!showSmileyPicker) keyboard?.hide(); showSmileyPicker = !showSmileyPicker },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EmojiEmotions,
                                    contentDescription = "表情",
                                    tint = if (showSmileyPicker) colors.primary else colors.inkSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(colors.surfaceRaised)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                if (inputText.isEmpty()) {
                                    Text(
                                        text = "发消息给 ${conversation.peerName}...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkMuted
                                    )
                                }
                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                                    cursorBrush = SolidColor(colors.primary),
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (inputText.isNotBlank() && !isSending) colors.primary else colors.surfaceRaised,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable(enabled = inputText.isNotBlank() && !isSending) {
                                        val toSend = inputText.trim()
                                        val lastSub = localMessages.lastOrNull()?.subject.orEmpty()
                                        val replySub = when {
                                            lastSub.isBlank() -> "站内私信"
                                            lastSub.startsWith("Re:", true) -> lastSub
                                            else -> "Re: $lastSub"
                                        }
                                        if (isSending) return@clickable
                                        isSending = true
                                        scope.launch {
                                            when (val res = repository.sendPm(conversation.peerName, replySub, toSend, recipientUid = peerUid)) {
                                                is ActionResult.Success -> {
                                                    val optimistic = PmItem(
                                                        id = "local_${System.currentTimeMillis()}",
                                                        sender = conversation.peerName,
                                                        subject = replySub,
                                                        preview = toSend,
                                                        time = "刚刚",
                                                        isUnread = false,
                                                        pmid = (localMessages.maxOfOrNull { it.pmid } ?: 0L) + 1L,
                                                        isFromMe = true
                                                    )
                                                    localMessages = localMessages + optimistic
                                                    showLatest()
                                                    if (inputText.trim() == toSend) inputText = ""
                                                    showSmileyPicker = false
                                                    onMessageSent()
                                                }
                                                is ActionResult.Error -> {
                                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                            isSending = false
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isSending) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.onPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Send,
                                            contentDescription = "发送",
                                            tint = if (inputText.isNotBlank()) colors.onPrimary else colors.inkMuted,
                                            modifier = Modifier.size(18.dp)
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
fun ComposePmSheet(
    recentContacts: List<String>,
    avatarMap: Map<String, String>,
    repository: VefansRepository,
    onDismiss: () -> Unit,
    onSent: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var recipient by rememberMessageDraft(repository, "compose:recipient")
    var subject by rememberMessageDraft(repository, "compose:subject")
    var body by rememberMessageDraft(repository, "compose:body")
    var showSmileyPicker by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }

    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler {
        if (showSmileyPicker) showSmileyPicker = false else if (!isSending) onDismiss()
    }

    Surface(
        color = colors.surface,
        modifier = Modifier
            .fillMaxSize()
            .clickable(enabled = false) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
                // Clean compose top bar: 取消 | 写私信 | 发送
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(enabled = !isSending, onClick = onDismiss) {
                        Text("取消", color = colors.inkSecondary)
                    }
                    Text(
                        text = "写私信",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    VefansPrimaryButton(
                        text = "发送",
                        loading = isSending,
                        enabled = recipient.isNotBlank() && body.isNotBlank() && !isSending,
                        onClick = {
                            if (isSending) return@VefansPrimaryButton
                            val to = recipient
                            val title = subject
                            val text = body
                            isSending = true
                            scope.launch {
                                when (val res = repository.sendPm(to, title, text)) {
                                    is ActionResult.Success -> {
                                        Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                                        if (recipient == to && subject == title && body == text) {
                                            recipient = ""
                                            subject = ""
                                            body = ""
                                            onSent()
                                        }
                                    }
                                    is ActionResult.Error -> {
                                        Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                                isSending = false
                            }
                        }
                    )
                }
                VefansHairline()

                // Recipient row (hairline mail-composer layout, no nested bordered boxes)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "收件人",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.width(62.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (recipient.isEmpty()) {
                            Text(
                                text = "输入对方用户名",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted
                            )
                        }
                        BasicTextField(
                            value = recipient,
                            onValueChange = { recipient = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.inkPrimary,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Quick-pick recent contacts strip
                if (recentContacts.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recentContacts, key = { it }) { contact ->
                            val selected = recipient.trim() == contact
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) colors.primary.copy(alpha = 0.12f) else colors.surfaceRaised,
                                border = if (selected) BorderStroke(0.8.dp, colors.primary) else null,
                                modifier = Modifier.clickable { recipient = contact }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    VefansAvatar(
                                        avatarUrl = avatarMap[contact],
                                        name = contact,
                                        size = 20.dp
                                    )
                                    Text(
                                        text = contact,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) colors.primary else colors.inkSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
                VefansHairline(modifier = Modifier.padding(horizontal = 16.dp))

                // Subject row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "主题",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.width(62.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (subject.isEmpty()) {
                            Text(
                                text = "选填，默认「站内私信」",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted
                            )
                        }
                        BasicTextField(
                            value = subject,
                            onValueChange = { subject = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                            cursorBrush = SolidColor(colors.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                VefansHairline(modifier = Modifier.padding(horizontal = 16.dp))

                // Spacious body composer
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (body.isEmpty()) {
                        Text(
                            text = "输入私信内容...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.inkMuted
                        )
                    }
                    BasicTextField(
                        value = body,
                        onValueChange = { body = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
                        cursorBrush = SolidColor(colors.primary),
                        modifier = Modifier
                            .fillMaxSize()
                    )
                }

                // Bottom toolbar: smiley toggle + character count
                VefansHairline()
                if (showSmileyPicker) {
                    Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        ForumSmileyPicker(
                            repository = repository,
                            onSelectSmiley = { code -> body += code }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { if (!showSmileyPicker) keyboard?.hide(); showSmileyPicker = !showSmileyPicker },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EmojiEmotions,
                            contentDescription = "插入表情",
                            tint = if (showSmileyPicker) colors.primary else colors.inkSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    MonoStatText(text = "${body.length} 字", color = colors.inkMuted)
                }
            }
        }
    }

@Composable
internal fun rememberMessageDraft(repository: VefansRepository, key: String): androidx.compose.runtime.MutableState<String> {
    val account by repository.session.collectAsState()
    val owner = account?.username.orEmpty()
    val prefs = LocalContext.current.getSharedPreferences("post_drafts", 0)
    val id = "message:" + owner.length + ":" + owner + ":" + key
    val state = remember(id) { mutableStateOf(prefs.getString(id, "").orEmpty()) }
    fun save(value: String) {
        if (owner.isEmpty()) return
        if (value.isEmpty()) prefs.edit().remove(id).apply()
        else prefs.edit().putString(id, value).apply()
    }
    LaunchedEffect(id) { snapshotFlow { state.value }.collect { save(it) } }
    androidx.compose.runtime.DisposableEffect(id) { onDispose { save(state.value) } }
    return state
}

internal fun mergeMessages(old: List<PmItem>, incoming: List<PmItem>): List<PmItem> {
    // A refresh returns only the newest page. Keep previously loaded history.
    val known = old.mapTo(hashSetOf()) { it.id }
    val receipts = incoming.distinctBy { it.id }.filter {
        it.isFromMe && it.id !in known && !it.id.startsWith("local_")
    }.sortedBy { it.pmid }.toMutableList()
    var latestReceipt = 0L
    val retained = old.mapNotNull { local ->
        if (!local.id.startsWith("local_")) return@mapNotNull local
        val match = receipts.indexOfFirst {
            it.pmid >= local.pmid && it.subject == local.subject &&
                (it.preview.isBlank() || it.preview.trim() == local.preview.trim())
        }
        if (match >= 0) {
            latestReceipt = maxOf(latestReceipt, receipts.removeAt(match).pmid)
            null
        } else {
            latestReceipt = maxOf(latestReceipt + 1, local.pmid)
            local.copy(pmid = latestReceipt)
        }
    }
    return (incoming + retained).distinctBy { it.id }.sortedBy { if (it.pmid > 0) it.pmid else Long.MAX_VALUE }
}


internal fun followsNewMessages(awayFromEnd: Boolean, scrolling: Boolean) = !awayFromEnd && !scrolling
