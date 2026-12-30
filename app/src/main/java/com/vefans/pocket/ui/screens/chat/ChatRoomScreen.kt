package com.vefans.pocket.ui.screens.chat

import androidx.lifecycle.viewmodel.compose.viewModel
import com.vefans.pocket.ui.screens.messages.followsNewMessages
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.vefans.pocket.ui.components.PageFeedback
import androidx.compose.material3.TextButton
import com.vefans.pocket.ui.screens.messages.rememberMessageDraft
import androidx.compose.runtime.saveable.rememberSaveable
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.ChatMessage
import com.vefans.pocket.data.model.ChatRoomState
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ImageLightboxDialog
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val VEFANS_CHAT_SMILIES = listOf(
    "nap.gif", "mobai.gif", "performance.gif", "reading.gif", "scramble.gif",
    "bust.gif", "dance.gif", "baozi.gif", "dabing.gif", "eat.gif",
    "wofu.gif", "wth.gif", "min.gif", "mo.gif", "xdd.gif"
)

internal class ChatSnapshot : androidx.lifecycle.ViewModel() {
    var page by mutableStateOf<ChatRoomState?>(null)
}

// Preserve the surviving suffix when the oldest of several identical rows expires.
internal fun alignChatRows(old: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> {
    if (old.isEmpty() || incoming.isEmpty()) return incoming
    val overlap = (minOf(old.size, incoming.size) downTo 1).firstOrNull { size ->
        (0 until size).all { i ->
            val a = old[old.size - size + i]
            val b = incoming[i]
            if (a.id.startsWith("server_") || b.id.startsWith("server_")) a.id == b.id
            else a.copy(id = b.id) == b
        }
    } ?: 0
    val reserved = old.mapTo(hashSetOf()) { it.id }
    return incoming.mapIndexed { i, row ->
        when {
            i < overlap -> row.copy(id = old[old.size - overlap + i].id)
            row.id.startsWith("server_") || row.id !in reserved -> row
            else -> row.copy(id = java.util.UUID.randomUUID().toString())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatRoomScreen(
    repository: VefansRepository,
    isLoggedIn: Boolean,
    activeMirror: String,
    onOpenLogin: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val avatarMap by repository.avatarCache.collectAsState()

    val account by repository.session.collectAsState()
    val retained: ChatSnapshot = viewModel(key = "chat:" + account?.username)
    var chatState by retained::page
    var isLoading by remember { mutableStateOf(false) }
    var autoRefresh by rememberSaveable { mutableStateOf(true) }
    var inputText by rememberMessageDraft(repository, "chat")
    var isSending by remember { mutableStateOf(false) }
    var isUploadingImage by remember { mutableStateOf(false) }
    var showEmojiPanel by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = showEmojiPanel) { showEmojiPanel = false }
    var lightboxImage by remember { mutableStateOf<String?>(null) }

    var pendingNew by rememberSaveable { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var requestNumber by remember { mutableStateOf(0) }
    suspend fun fetchMessages(silent: Boolean = false) {
        val request = ++requestNumber
        if (!silent) isLoading = true
        val res = repository.loadChatRoom()
        if (request != requestNumber) return
        when (res) {
            is ActionResult.Success -> {
                val prevLastId = chatState?.messages?.lastOrNull()?.id
                val rows = alignChatRows(chatState?.messages.orEmpty(), res.data.messages)
                val newLastId = rows.lastOrNull()?.id
                val follow = followsNewMessages(listState.canScrollBackward, listState.isScrollInProgress)
                refreshError = null
                chatState = res.data.copy(messages = rows)
                if (prevLastId != null && newLastId != null && newLastId != prevLastId) {
                    pendingNew = !follow
                    if (follow) listState.requestScrollToItem(0)
                }
            }
            is ActionResult.Error -> {
                if (chatState != null) refreshError = res.message
                else if (!silent) {
                    chatState = ChatRoomState(statusNote = res.message, requiresLoginToSend = !isLoggedIn)
                }
            }
        }
        isLoading = false
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isUploadingImage = true
            try {
                when (val res = repository.uploadAndSendChatImage(uri)) {
                    is ActionResult.Success -> {
                        Toast.makeText(context, "图片已发送", Toast.LENGTH_SHORT).show()
                        fetchMessages(silent = true)
                    }
                    is ActionResult.Error -> {
                        Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                isUploadingImage = false
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollBackward }.collect { if (!it) pendingNew = false }
    }
    LaunchedEffect(autoRefresh, isLoggedIn, activeMirror) {
        if (autoRefresh) fetchMessages(silent = false)
        else {
            isLoading = false
            if (chatState == null) chatState = ChatRoomState(statusNote = "已暂停，点击刷新查看消息")
        }
        while (isActive && autoRefresh) {
            delay(4_000L)
            if (chatState?.requiresLogin != true) {
                fetchMessages(silent = true)
            }
        }
    }

    // Only surface subtitle when there is an actual non-default state (paused or login required)
    val subtitle = when {
        chatState?.requiresLogin == true -> "需登录后查看与发言"
        !autoRefresh -> "已暂停自动刷新"
        chatState?.onlineCount != null -> "在线 ${chatState?.onlineCount} 人"
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding()
    ) {
        VefansTopBar(
            title = "聊天室",
            subtitle = subtitle,
            actions = {
                IconButton(onClick = { autoRefresh = !autoRefresh }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (autoRefresh) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (autoRefresh) "暂停刷新" else "恢复刷新",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { scope.launch { fetchMessages(silent = false) } }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                }
            }
        )

        if (chatState != null) PageFeedback(isLoading, refreshError) {
            scope.launch { fetchMessages() }
        }
        Box(modifier = Modifier.weight(1f)) {
            when {
                isLoading && chatState == null -> LoadingStateView("加载中...")
                chatState != null && chatState!!.messages.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = chatState!!.statusNote ?: "暂无消息",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (chatState!!.requiresLogin || !isLoggedIn) {
                                VefansPrimaryButton(text = "登录", onClick = onOpenLogin)
                            }
                            Surface(
                                shape = dimens.buttonShape,
                                color = colors.canvas,
                                border = BorderStroke(0.75.dp, colors.hairline),
                                modifier = Modifier.clickable { scope.launch { fetchMessages(silent = false) } }
                            ) {
                                Text(
                                    text = "刷新",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
                chatState != null -> {
                    val reversedMessages = remember(chatState!!.messages) {
                        chatState!!.messages.asReversed()
                    }
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = dimens.screenHorizontalPadding,
                            vertical = 14.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(reversedMessages, key = { it.id }) { msg ->
                            val liveAvatar = msg.avatarUrl?.takeIf { it.isNotBlank() }
                                ?: avatarMap[msg.author]?.takeIf { it.isNotBlank() }
                            ChatMessageRow(
                                message = if (liveAvatar != msg.avatarUrl) msg.copy(avatarUrl = liveAvatar) else msg,
                                onMentionAuthor = { author ->
                                    inputText = "@$author $inputText"
                                },
                                onQuoteMessage = { m ->
                                    val clean = m.content.ifBlank { "[图片]" }.take(80)
                                    inputText = "[quote]${m.author}: $clean[/quote] $inputText"
                                },
                                onImageClick = { url -> lightboxImage = url }
                            )
                        }
                    }
                }
            }
        }

        if (pendingNew && listState.canScrollBackward) {
            TextButton(onClick = {
                pendingNew = false
                listState.requestScrollToItem(0)
            }, modifier = Modifier.fillMaxWidth()) { Text("查看新消息") }
        }
        VefansHairline()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
        ) {
            if (showEmojiPanel) {
                FlowRow(
                    modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VEFANS_CHAT_SMILIES.forEach { fileName ->
                        val code = "[${fileName.substringBefore(".")}]"
                        val url = repository.mirrorManager.buildUrl("images/smilies/general/$fileName")
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceRaised)
                                .clickable {
                                    inputText += code
                                    showEmojiPanel = false
                                }
                                .padding(4.dp)
                        ) {
                            AsyncImage(
                                model = url,
                                contentDescription = code,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                VefansHairline()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { if (!showEmojiPanel) keyboard?.hide(); showEmojiPanel = !showEmojiPanel },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Outlined.EmojiEmotions,
                        contentDescription = "表情",
                        tint = if (showEmojiPanel) colors.inkPrimary else colors.inkSecondary
                    )
                }
                IconButton(
                    enabled = !isUploadingImage,
                    onClick = {
                        if (!isLoggedIn && chatState?.requiresLogin == true) {
                            onOpenLogin()
                        } else {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    if (isUploadingImage) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Image, contentDescription = "发图", tint = colors.inkSecondary)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceRaised)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = if (chatState?.requiresLogin == true) "登录后发言" else "发消息...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                        cursorBrush = SolidColor(colors.primary),
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(
                    enabled = inputText.isNotBlank() && !isSending,
                    onClick = {
                        if (chatState?.requiresLogin == true && !isLoggedIn) {
                            onOpenLogin()
                            return@IconButton
                        }
                        scope.launch {
                            isSending = true
                            val sentText = inputText
                            when (val res = repository.sendChatMessage(sentText, chatState?.sendEndpoint)) {
                                is ActionResult.Success -> {
                                    if (inputText == sentText) inputText = ""
                                    showEmojiPanel = false
                                    fetchMessages(silent = true)
                                }
                                is ActionResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                }
                            }
                            isSending = false
                        }
                    }
                ) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "发送",
                            tint = if (inputText.isNotBlank()) colors.primary else colors.inkMuted
                        )
                    }
                }
            }
        }
    }

    lightboxImage?.let { url ->
        ImageLightboxDialog(
            images = listOf(url),
            initialIndex = 0,
            onDismiss = { lightboxImage = null }
        )
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    onMentionAuthor: (String) -> Unit,
    onQuoteMessage: (ChatMessage) -> Unit,
    onImageClick: (String) -> Unit
) {
    val colors = VefansTheme.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isSelf) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!message.isSelf) {
            VefansAvatar(
                avatarUrl = message.avatarUrl,
                fallbackUrls = message.fallbackAvatarUrls,
                name = message.author,
                size = 34.dp,
                modifier = Modifier.clickable { onMentionAuthor(message.author) }
            )
            Spacer(Modifier.width(9.dp))
        }

        Column(
            horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message.author,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    modifier = Modifier.clickable { onMentionAuthor(message.author) }
                )
                if (message.timestamp.isNotBlank()) {
                    Text(
                        text = message.timestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.FormatQuote,
                    contentDescription = "引用",
                    tint = colors.inkMuted,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onQuoteMessage(message) }
                )
            }
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .widthIn(max = 272.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (message.isSelf) colors.primary else colors.surface)
                    .then(
                        if (!message.isSelf) Modifier.border(0.75.dp, colors.hairline, RoundedCornerShape(12.dp))
                        else Modifier
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                ChatMessageBody(
                    message = message,
                    isSelfBubble = message.isSelf,
                    onImageClick = onImageClick
                )
            }
        }

        if (message.isSelf) {
            Spacer(Modifier.width(9.dp))
            VefansAvatar(
                avatarUrl = message.avatarUrl,
                fallbackUrls = message.fallbackAvatarUrls,
                name = message.author,
                size = 34.dp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageBody(
    message: ChatMessage,
    isSelfBubble: Boolean,
    onImageClick: (String) -> Unit
) {
    val colors = VefansTheme.colors
    val textColor = if (isSelfBubble) colors.onPrimary else colors.inkPrimary

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        message.quoteText?.takeIf { it.isNotBlank() }?.let { q ->
            val quoteBg = if (isSelfBubble) colors.onPrimary.copy(alpha = 0.14f) else colors.surfaceRaised
            val quoteBarColor = if (isSelfBubble) colors.onPrimary.copy(alpha = 0.65f) else colors.primary
            val quoteAuthorColor = if (isSelfBubble) colors.onPrimary.copy(alpha = 0.92f) else colors.inkPrimary
            val quoteBodyColor = if (isSelfBubble) colors.onPrimary.copy(alpha = 0.80f) else colors.inkSecondary

            val splitIdx = q.indexOfFirst { it == ':' || it == '：' }
            val hasAuthorPrefix = splitIdx in 1..28
            val quoteAuthor = if (hasAuthorPrefix) q.substring(0, splitIdx).trim() else null
            val quoteBodyRaw = if (hasAuthorPrefix) q.substring(splitIdx + 1).trim() else q
            val quoteBodyForDisplay = if (!message.quoteImageUrl.isNullOrBlank()) {
                quoteBodyRaw.replace("[图片]", "").replace("[圖片]", "").trim()
            } else {
                quoteBodyRaw
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(8.dp))
                    .background(quoteBg)
                    .then(
                        if (!isSelfBubble) Modifier.border(0.75.dp, colors.hairline, RoundedCornerShape(8.dp))
                        else Modifier
                    )
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(quoteBarColor)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (!quoteAuthor.isNullOrBlank()) {
                        Text(
                            text = quoteAuthor,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = quoteAuthorColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (quoteBodyForDisplay.isNotBlank()) {
                        Text(
                            text = quoteBodyForDisplay,
                            style = MaterialTheme.typography.labelMedium,
                            color = quoteBodyColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    message.quoteImageUrl?.takeIf { it.isNotBlank() }?.let { qImgUrl ->
                        AsyncImage(
                            model = qImgUrl,
                            contentDescription = "引用图片",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 72.dp, max = 156.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onImageClick(qImgUrl) }
                        )
                    }
                }
            }
        }

        if (message.content.isNotBlank()) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor
            )
        }

        if (message.smileyUrls.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                message.smileyUrls.forEach { sm ->
                    AsyncImage(
                        model = sm,
                        contentDescription = "表情",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        message.imageUrls.forEach { imgUrl ->
            AsyncImage(
                model = imgUrl,
                contentDescription = "聊天图片",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 220.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onImageClick(imgUrl) }
            )
        }
    }
}
