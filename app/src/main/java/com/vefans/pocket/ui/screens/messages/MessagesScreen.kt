package com.vefans.pocket.ui.screens.messages

import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.AtMentionItem
import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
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

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = 私信, 1 = @我的
    var items by remember { mutableStateOf<List<PmItem>?>(null) }
    var atMentions by remember { mutableStateOf<List<AtMentionItem>?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showComposeDialog by remember { mutableStateOf(false) }
    var recipient by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var viewingPm by remember { mutableStateOf<PmItem?>(null) }

    fun load(refresh: Boolean = false) {
        if (!isLoggedIn) return
        scope.launch {
            if (refresh) isRefreshing = true else isLoading = true
            errorMsg = null
            when (val res = repository.loadPmInbox()) {
                is ActionResult.Success -> items = res.data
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
            // Clean 2-tab segmented bar: 私信 / @我的
            val mentionCount = atMentions?.size ?: 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = dimens.screenHorizontalPadding, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to "私信",
                    1 to if (mentionCount > 0) "@我的 ($mentionCount)" else "@我的"
                ).forEach { (tabIdx, label) ->
                    val active = selectedTab == tabIdx
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) colors.primary else colors.surfaceRaised,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = tabIdx }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) colors.onPrimary else colors.inkSecondary
                            )
                        }
                    }
                }
            }
            VefansHairline()

            when {
                isLoading && items == null && atMentions == null -> LoadingStateView("加载中...")
                errorMsg != null && items == null && selectedTab == 0 -> ErrorStateView(errorMsg!!, onRetry = { load(false) })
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
                    val list = items.orEmpty()
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { load(true) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (list.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("暂无私信", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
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
                                items(list, key = { it.id }) { pm ->
                                    val liveAvatar = pm.avatarUrl?.takeIf { it.isNotBlank() }
                                        ?: avatarMap[pm.sender]?.takeIf { it.isNotBlank() }
                                    VefansCard(
                                        onClick = { viewingPm = pm },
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
                                                fallbackUrls = pm.fallbackAvatarUrls,
                                                name = pm.sender,
                                                size = 42.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (pm.isUnread) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.danger)
                                                    )
                                                }
                                                Text(
                                                    text = pm.sender,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.inkPrimary
                                                )
                                                Spacer(Modifier.weight(1f))
                                                if (pm.time.isNotBlank()) {
                                                    MonoStatText(pm.time)
                                                }
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = pm.subject,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.inkSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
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

    viewingPm?.let { pm ->
        AlertDialog(
            onDismissRequest = { viewingPm = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VefansAvatar(
                        avatarUrl = pm.avatarUrl,
                        fallbackUrls = pm.fallbackAvatarUrls,
                        name = pm.sender,
                        size = 32.dp
                    )
                    Text(pm.subject, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${pm.sender}  ${pm.time}", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                    Text(pm.preview, style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    recipient = pm.sender
                    subject = "Re: ${pm.subject}"
                    viewingPm = null
                    showComposeDialog = true
                }) { Text("回复") }
            },
            dismissButton = {
                TextButton(onClick = { viewingPm = null }) { Text("关闭") }
            }
        )
    }

    if (showComposeDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSending) showComposeDialog = false },
            title = { Text("发送私信") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = recipient,
                        onValueChange = { recipient = it },
                        label = { Text("收件人") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("标题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("内容") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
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
                                    recipient = ""
                                    subject = ""
                                    body = ""
                                    showComposeDialog = false
                                    load(true)
                                }
                                is ActionResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                }
                            }
                            isSending = false
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(enabled = !isSending, onClick = { showComposeDialog = false }) { Text("取消") }
            }
        )
    }
}
