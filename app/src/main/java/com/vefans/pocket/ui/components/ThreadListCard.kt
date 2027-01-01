package com.vefans.pocket.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.PortalHighlightItem
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.library.LocalLibrary
import com.vefans.pocket.ui.library.topic
import com.vefans.pocket.ui.library.topicActions
import com.vefans.pocket.ui.theme.VefansTheme
import com.vefans.pocket.ui.theme.boardTagColors

@Composable
internal fun ThreadListCard(
    item: PortalHighlightItem,
    repository: VefansRepository,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cachedAvatarUrl: String? = null,
    keyword: String = "",
    poll: Boolean = false,
    showHeaderTime: Boolean = true,
    onToggle: (() -> Unit)? = null,
    badges: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null
) {
    val library = LocalLibrary.current
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    var preview by remember(library, item.tid) {
        mutableStateOf(repository.getCachedThreadPreview(item.tid))
    }
    LaunchedEffect(library, item.tid) {
        if (preview == null) preview = repository.loadThreadPreview(item.tid, item.author)
    }
    val saved = library.items[item.tid]?.saved
    LaunchedEffect(preview, saved) {
        preview?.let { if (saved != null && saved > 0) library.details(item.tid, it.forumName, it.postTime) }
    }
    val author = item.author.ifBlank { preview?.author.orEmpty() }
    val avatar = preview?.authorAvatarUrl?.takeIf { it.isNotBlank() }
        ?: item.authorAvatarUrl?.takeIf { it.isNotBlank() } ?: cachedAvatarUrl
    val forum = item.forumName.ifBlank { preview?.forumName.orEmpty() }.removeSurrounding("「", "」")
    val time = item.lastPostTime.ifBlank { item.publishTime }.ifBlank { preview?.postTime.orEmpty() }
    val photos = preview?.previewImages.orEmpty()
    val action = if (onToggle != null) Modifier.clickable(onClick = onToggle)
        else Modifier.topicActions(item.topic(), item, onClick)

    VefansCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().then(action)
                .padding(horizontal = dimens.screenHorizontalPadding, vertical = dimens.rowVerticalPadding)
        ) {
            if (badges != null || forum.isNotBlank() || author.isNotBlank() || (showHeaderTime && time.isNotBlank())) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (badges != null) badges()
                    else if (forum.isNotBlank()) {
                        val (bg, ink) = boardTagColors(forum, colors.isDark)
                        VefansBadge(forum, bg, ink, Modifier.widthIn(max = 112.dp))
                    }
                    if (author.isNotBlank()) VefansAvatar(avatarUrl = avatar, name = author, size = 20.dp)
                    Text(author, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (time.isNotBlank() && showHeaderTime) {
                        Text(time, Modifier.widthIn(max = 116.dp), style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            ThreadTitleWithModTag(
                rawTitle = if ((poll || preview?.isPoll == true) && !item.title.startsWith("[投票]")) "[投票] " + item.title else item.title,
                keyword = keyword,
                titleColorHex = item.titleColorHex,
                titleBold = item.titleBold,
                titleItalic = item.titleItalic,
                titleUnderline = item.titleUnderline,
                textStyle = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            if (photos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                ThreadPreviewImagesGrid(photos, preview?.totalImageCount ?: photos.size, item.title)
            }
            if (item.replies.isNotBlank() || item.views.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                ThreadStatPill(item.replies, item.views, Modifier.align(Alignment.End))
            }
            if (footer != null) {
                Spacer(Modifier.height(10.dp))
                footer()
            }
        }
    }
}
