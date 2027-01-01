package com.vefans.pocket.ui.screens.profile

import com.vefans.pocket.ui.library.*
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.UserGroupBadge
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    repository: VefansRepository,
    session: AuthSession?,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onLibrary: (Int) -> Unit,
    onOpenMyThreads: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(session?.uid, session?.username) {
        if (session != null) {
            // Render persisted profile immediately (0ms), then silently refresh in background to replace with latest data
            val needsImmediate = session.avatarUrl.isNullOrBlank() ||
                session.creditsSummary.isEmpty() ||
                session.profileDetails.size <= 1
            repository.refreshProfile(force = needsImmediate)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        VefansTopBar(
            title = "我的",
            actions = {
                if (session != null) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                repository.refreshProfile()
                                Toast.makeText(context, "已刷新个人资料", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Outlined.Settings, "设置", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = dimens.screenHorizontalPadding,
                vertical = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. User Identity Card
            item {
                VefansCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (session == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VefansAvatar(avatarUrl = null, name = "未", size = 54.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("未登录", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        "登录后查看完整个人资料、积分、勋章与发帖记录",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkMuted
                                    )
                                }
                            }
                            VefansPrimaryButton(
                                text = "登录",
                                onClick = onOpenLogin,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VefansAvatar(avatarUrl = session.avatarUrl, name = session.username, size = 58.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = session.username,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = colors.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (session.userGroup.isNotBlank()) {
                                            UserGroupBadge(userGroup = session.userGroup)
                                        }
                                    }
                                    val subParts = buildList {
                                        if (session.customTitle.isNotBlank()) add(session.customTitle)
                                        if (session.onlineStatus.isNotBlank()) add(session.onlineStatus)
                                    }
                                    if (subParts.isNotEmpty()) {
                                        Text(
                                            text = subParts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.inkMuted
                                        )
                                    }
                                }
                            }

                            if (session.medals.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    session.medals.forEach { medal ->
                                        AsyncImage(
                                            model = medal.iconUrl,
                                            contentDescription = medal.title,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .height(22.dp)
                                                .clickable {
                                                    Toast.makeText(context, medal.title, Toast.LENGTH_SHORT).show()
                                                }
                                        )
                                    }
                                }
                            }

                            // Quick actions inside identity card: 我的主题 | 编辑资料
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ProfileQuickAction(
                                    icon = Icons.AutoMirrored.Outlined.Article,
                                    label = "我的主题",
                                    onClick = onOpenMyThreads,
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileQuickAction(
                                    icon = Icons.Outlined.Edit,
                                    label = "编辑资料",
                                    onClick = onOpenProfileEdit,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "library") {
                val icons = listOf(Icons.Outlined.History, Icons.Outlined.BookmarkBorder, Icons.Outlined.Description, Icons.Outlined.Download)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sections.forEachIndexed { index, title ->
                        ProfileQuickAction(
                            icon = icons[index], label = title, onClick = { onLibrary(index) },
                            modifier = Modifier.weight(1f), stacked = true
                        )
                    }
                }
            }

            if (session != null) {
                // 2. Desktop Credits & Forum Stats Card
                if (session.creditsSummary.isNotEmpty()) {
                    item {
                        VefansCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    "积分与统计",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.inkSecondary
                                )
                                session.creditsSummary.chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        rowItems.forEach { (label, value) ->
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                MonoStatText(text = value, color = colors.inkPrimary)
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

                // 3. Basic Profile Details Card
                if (session.profileDetails.isNotEmpty()) {
                    item {
                        VefansCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "基本资料",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.inkSecondary
                                )
                                session.profileDetails.forEach { (label, value) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Personal Signature Card
                if (session.signature.isNotBlank()) {
                    item {
                        VefansCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "个人签名",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.inkSecondary
                                )
                                Text(session.signature, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                            }
                        }
                    }
                }

                // 5. Recent Space Posts (matching Home/Forum thread card style with board tag, avatar & preview images)
                if (session.recentPosts.isNotEmpty()) {
                    item {
                        Text(
                            text = "空间文集 (${session.recentPosts.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.inkSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    items(session.recentPosts, key = { "my_space_${it.tid}" }) { record ->
                        SpacePostThreadCard(
                            record = record,
                            authorName = session.username,
                            authorAvatarUrl = session.avatarUrl,
                            repository = repository,
                            onClick = { onOpenThread(record.tid, record.title) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileQuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stacked: Boolean = false
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    if (stacked) {
        VefansCard(modifier) {
            Column(
                Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = dimens.rowVerticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, null, tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = colors.inkPrimary)
            }
        }
        return
    }
    Row(
        modifier = modifier
            .clip(dimens.buttonShape)
            .background(colors.surfaceRaised)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = colors.inkPrimary, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = colors.inkPrimary
        )
    }
}
