package com.vefans.pocket.ui.screens.boards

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.vefans.pocket.data.local.UserAppSettings
import com.vefans.pocket.data.model.AuthSession
import com.vefans.pocket.data.model.BoardItem
import com.vefans.pocket.data.model.PortalData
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

private fun isNewbieCheckInBoard(board: BoardItem): Boolean {
    return board.fid == "43" || board.name.contains("新人报到") || board.name.contains("新人報到")
}

private fun isCompletedNewbieMember(session: AuthSession?, newbieCheckedIn: Boolean): Boolean {
    if (newbieCheckedIn) return true
    if (session == null) return false
    val g = session.userGroup
    val isPendingNewbie = g.contains("新手") || g.contains("待验证") || g.contains("待驗證") ||
        g.contains("未激活") || g.contains("游客") || g.contains("遊客")
    return g.isNotBlank() && !isPendingNewbie
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardsScreen(
    repository: VefansRepository,
    portalData: PortalData?,
    session: AuthSession?,
    settings: UserAppSettings,
    onPortalLoaded: (PortalData) -> Unit,
    onTogglePinBoard: (fid: String) -> Unit,
    onMovePinnedBoard: (fid: String, delta: Int) -> Unit,
    onToggleHideBoard: (fid: String) -> Unit,
    onSetAutoHideNewbie: (Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBoard: (fid: String, name: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(portalData == null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isEditMode by remember { mutableStateOf(false) }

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

    val shouldAutoHideNewbie = settings.autoHideNewbieBoard && isCompletedNewbieMember(session, session?.username.orEmpty() in settings.checkedInAccounts)
    val allBoardsByFid = remember(portalData) {
        portalData?.categories?.flatMap { it.boards }?.associateBy { it.fid }.orEmpty()
    }
    val pinnedBoards = remember(settings.pinnedBoardFids, allBoardsByFid) {
        settings.pinnedBoardFids.mapNotNull { allBoardsByFid[it] }
    }
    val pinnedSet = remember(settings.pinnedBoardFids) { settings.pinnedBoardFids.toSet() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        VefansTopBar(
            title = if (isEditMode) "管理板块" else "板块",
            actions = {
                if (isEditMode) {
                    Text(
                        text = "完成",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        modifier = Modifier
                            .clickable { isEditMode = false }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                } else {
                    IconButton(onClick = { isEditMode = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Outlined.Tune, "管理板块", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onOpenSearch, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Outlined.Search, "搜索", tint = colors.inkPrimary, modifier = Modifier.size(21.dp))
                    }
                }
            }
        )

        when {
            isLoading && portalData == null -> ThreadListSkeleton(count = 7)
            errorMsg != null && portalData == null -> ErrorStateView(
                message = errorMsg ?: "加载失败",
                onRetry = { load(false) }
            )
            portalData != null -> {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { load(true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = dimens.screenHorizontalPadding,
                            vertical = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Edit-mode auto-hide toggle
                        if (isEditMode) {
                            item(key = "edit_auto_hide_newbie") {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "自动隐藏「新人报到帖！」",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.inkPrimary
                                            )
                                            Text(
                                                text = "已报到或已登录正式会员自动隐藏",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkMuted
                                            )
                                        }
                                        Switch(
                                            checked = settings.autoHideNewbieBoard,
                                            onCheckedChange = onSetAutoHideNewbie
                                        )
                                    }
                                }
                            }
                        }

                        // 1. Pinned / Favorited Boards Card
                        if (pinnedBoards.isNotEmpty()) {
                            item(key = "cat_pinned_card") {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PushPin,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "置顶收藏",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.inkPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            MonoStatText(text = "${pinnedBoards.size}")
                                        }
                                        VefansHairline()
                                        pinnedBoards.forEachIndexed { idx, board ->
                                            BoardRow(
                                                board = board,
                                                isPinned = true,
                                                isHidden = false,
                                                isEditMode = isEditMode,
                                                canMoveUp = idx > 0,
                                                canMoveDown = idx < pinnedBoards.lastIndex,
                                                onMoveUp = { onMovePinnedBoard(board.fid, -1) },
                                                onMoveDown = { onMovePinnedBoard(board.fid, +1) },
                                                onTogglePin = {
                                                    onTogglePinBoard(board.fid)
                                                    Toast.makeText(context, "已取消置顶", Toast.LENGTH_SHORT).show()
                                                },
                                                onToggleHide = null,
                                                onClick = { onOpenBoard(board.fid, board.name) }
                                            )
                                            if (idx < pinnedBoards.lastIndex) {
                                                VefansHairline(modifier = Modifier.padding(horizontal = 14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Regular Forum Categories (each inside a crisp white VefansCard)
                        portalData.categories.forEach { category ->
                            val visibleBoards = if (isEditMode) {
                                category.boards
                            } else {
                                category.boards.filter { b ->
                                    val manualHidden = b.fid in settings.hiddenBoardFids
                                    val autoHidden = shouldAutoHideNewbie && isNewbieCheckInBoard(b)
                                    !manualHidden && !autoHidden
                                }
                            }
                            if (visibleBoards.isEmpty()) return@forEach

                            item(key = "cat_card_${category.gid}") {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = category.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.inkPrimary
                                            )
                                            if (category.moderators.isNotEmpty()) {
                                                Text(
                                                    text = "版主 ${category.moderators.take(2).joinToString(" ")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.inkMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        VefansHairline()
                                        visibleBoards.forEachIndexed { idx, board ->
                                            val isPinned = board.fid in pinnedSet
                                            val isHidden = board.fid in settings.hiddenBoardFids ||
                                                (shouldAutoHideNewbie && isNewbieCheckInBoard(board))
                                            BoardRow(
                                                board = board,
                                                isPinned = isPinned,
                                                isHidden = isHidden,
                                                isEditMode = isEditMode,
                                                canMoveUp = false,
                                                canMoveDown = false,
                                                onMoveUp = {},
                                                onMoveDown = {},
                                                onTogglePin = {
                                                    onTogglePinBoard(board.fid)
                                                    Toast.makeText(
                                                        context,
                                                        if (isPinned) "已取消置顶" else "已收藏并置顶",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onToggleHide = {
                                                    if (shouldAutoHideNewbie && isNewbieCheckInBoard(board) && board.fid !in settings.hiddenBoardFids) {
                                                        onSetAutoHideNewbie(false)
                                                    } else {
                                                        onToggleHideBoard(board.fid)
                                                    }
                                                },
                                                onClick = { onOpenBoard(board.fid, board.name) }
                                            )
                                            if (idx < visibleBoards.lastIndex) {
                                                VefansHairline(modifier = Modifier.padding(horizontal = 14.dp))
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
private fun BoardRow(
    board: BoardItem,
    isPinned: Boolean,
    isHidden: Boolean,
    isEditMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleHide: (() -> Unit)?,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val cleanName = board.name.removeSurrounding("「", "」")
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isHidden && isEditMode) 0.5f else 1f)
            .clickable(enabled = !isEditMode, onClick = onClick)
            .padding(horizontal = dimens.screenHorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceRaised),
            contentAlignment = Alignment.Center
        ) {
            if (!board.iconUrl.isNullOrBlank()) {
                val req = remember(board.iconUrl) {
                    ImageRequest.Builder(context)
                        .data(board.iconUrl)
                        .size(96, 96)
                        .precision(Precision.INEXACT)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = cleanName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Outlined.Forum, null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = cleanName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isHidden && isEditMode) {
                    VefansBadge("已隐藏")
                } else if (board.todayPosts.isNotBlank() && board.todayPosts != "0") {
                    MonoStatText("+${board.todayPosts}", color = colors.primary)
                }
            }
            if (board.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = board.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isEditMode) {
            if (canMoveUp || canMoveDown) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Outlined.KeyboardArrowUp,
                        "上移",
                        tint = if (canMoveUp) colors.inkPrimary else colors.hairline,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Outlined.KeyboardArrowDown,
                        "下移",
                        tint = if (canMoveDown) colors.inkPrimary else colors.hairline,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (onToggleHide != null) {
                IconButton(onClick = onToggleHide, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (isHidden) "显示板块" else "隐藏板块",
                        tint = if (isHidden) colors.inkMuted else colors.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isPinned) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isPinned) "取消置顶" else "收藏置顶",
                    tint = if (isPinned) colors.primary else colors.inkMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        } else {
            IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isPinned) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isPinned) "取消置顶" else "收藏置顶",
                    tint = if (isPinned) colors.primary else colors.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
        }
    }
}
