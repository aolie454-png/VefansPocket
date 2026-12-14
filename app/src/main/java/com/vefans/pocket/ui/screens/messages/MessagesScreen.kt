package com.vefans.pocket.ui.screens.messages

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
import androidx.compose.runtime.mutableStateMapOf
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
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

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = 私信, 1 = @我的
    var conversations by remember { mutableStateOf<List<PmConversation>?>(null) }
    var atMentions by remember { mutableStateOf<List<AtMentionItem>?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showComposeDialog by remember { mutableStateOf(false) }
    var recipient by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var activeConversation by remember { mutableStateOf<PmConversation?>(null) }

    fun load(refresh: Boolean = false) {
        if (!isLoggedIn) return
        scope.launch {
            if (refresh) isRefreshing = true else isLoading = true
            errorMsg = null
            when (val res = repository.loadPmConversations()) {
                is ActionResult.Success -> {
                    conversations = res.data
                    activeConversation?.let { open ->
                        res.data.firstOrNull { it.peerName == open.peerName }?.let { updated ->
                            activeConversation = updated
                        }
                    }
                }
                is ActionResult.Error -> errorMsg = res.message
            }
            when (val atRes = repository.loadAtMentions()) {
                is ActionResult.Success -> atMentions = atRes.data
                is ActionResult.Error -> if (atMentions == null) atMentions = emptyList()
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) load(false)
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
                    IconButton(onClick = { showComposeDialog = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Outlined.Create, "写私信", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { load(true) }, modifier = Modifier.size(38.dp)) {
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
            // Clean 2-tab segmented bar: 私信 / @我的 (with unread red dots)
            val unreadPmTotal = conversations.orEmpty().sumOf { it.unreadCount }
            val mentionCount = atMentions?.size ?: 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = dimens.screenHorizontalPadding, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(0, if (unreadPmTotal > 0) "私信 ($unreadPmTotal)" else "私信", unreadPmTotal > 0),
                    Triple(1, if (mentionCount > 0) "@我的 ($mentionCount)" else "@我的", mentionCount > 0)
                ).forEach { (tabIdx, label, hasUnread) ->
                    val active = selectedTab == tabIdx
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) colors.primary else colors.surfaceRaised,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = tabIdx }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) colors.onPrimary else colors.inkSecondary
                            )
                            if (hasUnread) {
                                Spacer(Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (active) colors.onPrimary else colors.danger)
                                )
                            }
                        }
                    }
                }
            }
            VefansHairline()

            when {
                isLoading && conversations == null && atMentions == null -> LoadingStateView("加载中...")
                errorMsg != null && conversations == null && selectedTab == 0 -> ErrorStateView(errorMsg!!, onRetry = { load(false) })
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
                                        onClick = { onOpenThread(mention.tid, "帖子 #${mention.tid}") },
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
                    val convList = conversations.orEmpty()
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (convList.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("暂无私信会话", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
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
                                items(convList, key = { it.peerName }) { conv ->
                                    val latest = conv.latestMessage
                                    val liveAvatar = conv.avatarUrl?.takeIf { it.isNotBlank() }
                                        ?: avatarMap[conv.peerName]?.takeIf { it.isNotBlank() }
                                    VefansCard(
                                        onClick = {
                                            if (conv.unreadCount > 0) {
                                                repeat(conv.unreadCount) { repository.markPmReadLocally() }
                                                conversations = conversations?.map { c ->
                                                    if (c.peerName == conv.peerName) {
                                                        c.copy(
                                                            unreadCount = 0,
                                                            messages = c.messages.map { it.copy(isUnread = false) }
                                                        )
                                                    } else c
                                                }
                                            }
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
                                                    val previewText = when {
                                                        latest == null -> ""
                                                        latest.isFromMe -> "我: ${latest.subject}"
                                                        else -> latest.subject
                                                    }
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
            peerAvatarUrl = peerAvatar,
            myName = currentSession?.username.orEmpty().ifBlank { "我" },
            myAvatarUrl = currentSession?.avatarUrl,
            repository = repository,
            onDismiss = { activeConversation = null },
            onMessageSent = { load(true) },
            onOpenThread = { tid, title ->
                activeConversation = null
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
            initialRecipient = recipient,
            initialSubject = subject,
            initialBody = body,
            recentContacts = recentContacts,
            avatarMap = avatarMap,
            repository = repository,
            onDismiss = { showComposeDialog = false },
            onSent = {
                recipient = ""
                subject = ""
                body = ""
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
    peerAvatarUrl: String?,
    peerUid: String? = null,
    myName: String,
    myAvatarUrl: String?,
    repository: VefansRepository,
    autoLoadHistory: Boolean = false,
    addNavigationBarPadding: Boolean = false,
    onDismiss: () -> Unit,
    onMessageSent: () -> Unit,
    onOpenThread: ((tid: String, title: String) -> Unit)? = null
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var localMessages by remember(conversation.peerName, conversation.messages) {
        mutableStateOf(conversation.messages)
    }
    var isLoadingHistory by remember(conversation.peerName, autoLoadHistory) {
        mutableStateOf(autoLoadHistory && conversation.messages.isEmpty())
    }
    val loadedBodies = remember(conversation.peerName) { mutableStateMapOf<String, String>() }
    var inputText by remember(conversation.peerName) { mutableStateOf("") }
    var showSmileyPicker by remember(conversation.peerName) { mutableStateOf(false) }
    var isSending by remember(conversation.peerName) { mutableStateOf(false) }

    // When opened directly from a thread floor PM button, fetch any prior two-way history with this peer
    LaunchedEffect(conversation.peerName, autoLoadHistory) {
        if (autoLoadHistory && localMessages.isEmpty()) {
            isLoadingHistory = true
            when (val res = repository.loadPmConversations()) {
                is ActionResult.Success -> {
                    val strippedPeer = Regex("""^(.+?)\s*[(\（][^)）]+[)\）]\s*$""")
                        .find(conversation.peerName)?.groupValues?.getOrNull(1)?.trim()
                    val matched = res.data.firstOrNull {
                        it.peerName.equals(conversation.peerName, ignoreCase = true) ||
                            (!strippedPeer.isNullOrBlank() && it.peerName.equals(strippedPeer, ignoreCase = true))
                    }
                    if (matched != null && matched.messages.isNotEmpty()) {
                        localMessages = matched.messages
                    }
                }
                is ActionResult.Error -> Unit
            }
            isLoadingHistory = false
        }
    }

    // Scroll straight to the newest message at bottom (like QQ/WeChat)
    LaunchedEffect(localMessages.size) {
        if (localMessages.isNotEmpty()) {
            listState.scrollToItem(localMessages.lastIndex)
        }
    }

    val canReply = conversation.peerName.isNotBlank() &&
        conversation.peerName != "系统通知" &&
        conversation.peerName != "系統消息"

    BackHandler(enabled = !isSending) {
        onDismiss()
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
                    IconButton(onClick = { if (!isSending) onDismiss() }, modifier = Modifier.size(38.dp)) {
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

                        // Lazily fetch full message body for this bubble
                        val detailUrl = pm.detailUrl
                        LaunchedEffect(pm.id, detailUrl) {
                            if (!detailUrl.isNullOrBlank() && !loadedBodies.containsKey(pm.id)) {
                                val full = repository.loadPmDetailBody(detailUrl)
                                if (!full.isNullOrBlank()) {
                                    loadedBodies[pm.id] = full
                                }
                            }
                        }

                        val fullBody = loadedBodies[pm.id]
                        val rawBubbleContent = when {
                            !fullBody.isNullOrBlank() -> fullBody
                            pm.preview.isNotBlank() && pm.preview != pm.subject -> pm.preview
                            else -> pm.subject
                        }
                        val bubbleContent = remember(rawBubbleContent) {
                            val cut1 = Regex("""\s*(?:原始短消息|原始短訊息)\s*[:：][\s\S]*$""")
                                .replace(rawBubbleContent, "")
                                .trim()
                            val cut2 = Regex("""\s*引用框\s*[:：][\s\S]*$""")
                                .replace(cut1, "")
                                .trim()
                            cut2.ifBlank { rawBubbleContent }
                        }
                        val showSeparateSubject = !fullBody.isNullOrBlank() &&
                            pm.subject.isNotBlank() &&
                            !pm.subject.startsWith("Re:", true) &&
                            pm.subject != "站内私信" &&
                            !fullBody.startsWith(pm.subject)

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
                                                        onOpenThread(linkedTid, pm.subject.ifBlank { "主题 #$linkedTid" })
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
                                onClick = { showSmileyPicker = !showSmileyPicker },
                                modifier = Modifier.size(34.dp)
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
                                        scope.launch {
                                            isSending = true
                                            when (val res = repository.sendPm(conversation.peerName, replySub, toSend, recipientUid = peerUid)) {
                                                is ActionResult.Success -> {
                                                    val optimistic = PmItem(
                                                        id = "local_${System.currentTimeMillis()}",
                                                        sender = conversation.peerName,
                                                        subject = toSend.take(36),
                                                        preview = toSend,
                                                        time = "刚刚",
                                                        isUnread = false,
                                                        pmid = (localMessages.maxOfOrNull { it.pmid } ?: 0L) + 1L,
                                                        isFromMe = true
                                                    )
                                                    localMessages = localMessages + optimistic
                                                    inputText = ""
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
    initialRecipient: String,
    initialSubject: String,
    initialBody: String,
    recentContacts: List<String>,
    avatarMap: Map<String, String>,
    repository: VefansRepository,
    onDismiss: () -> Unit,
    onSent: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var recipient by remember { mutableStateOf(initialRecipient) }
    var subject by remember { mutableStateOf(initialSubject) }
    var body by remember { mutableStateOf(initialBody) }
    var showSmileyPicker by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }

    BackHandler(enabled = !isSending) {
        onDismiss()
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
                        enabled = recipient.isNotBlank() && body.isNotBlank(),
                        onClick = {
                            scope.launch {
                                isSending = true
                                when (val res = repository.sendPm(recipient, subject, body)) {
                                    is ActionResult.Success -> {
                                        Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                                        onSent()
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
                            .verticalScroll(rememberScrollState())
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
                        onClick = { showSmileyPicker = !showSmileyPicker },
                        modifier = Modifier.size(36.dp)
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
