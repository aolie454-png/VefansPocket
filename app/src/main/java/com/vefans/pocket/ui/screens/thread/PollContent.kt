package com.vefans.pocket.ui.screens.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.*
import com.vefans.pocket.ui.components.*
import com.vefans.pocket.ui.theme.VefansTheme

internal class PollSelection {
    var checked by mutableStateOf(emptySet<String>())
    var preview by mutableIntStateOf(-1)
    var confirm by mutableStateOf(false)
}

internal fun LazyListScope.pollContent(
    poll: ThreadPoll, state: PollSelection, loggedIn: Boolean, login: () -> Unit,
    openLink: (String) -> Unit, photos: List<String>, refreshing: Boolean, confirmed: Boolean, voteError: String?,
    authorHeader: @Composable (PostItem) -> Unit
) {
    val interactive = loggedIn && poll.canVote && !confirmed
    poll.opener?.let { opener ->
        item("poll_author") {
            VefansCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                authorHeader(opener)
            }
        }
    }
    // Intro and images stay lazy, including for long contests.
    itemsIndexed(poll.intro, key = { i, _ -> "poll_intro_$i" }) { _, block ->
        Spacer(Modifier.height(10.dp))
        val ink = VefansTheme.colors.inkPrimary
        when (block) {
            is PostContentBlock.RichParagraph -> RichSpansText(block.spans, block.alignment, ink, false, openLink)
            is PostContentBlock.Image -> FastThreadImage(block.url, block.originalUrl, block.caption, 6.dp) {
                state.preview = photos.indexOf(block.originalUrl ?: block.url)
            }
            else -> copyablePostText(listOf(block)).takeIf { it.isNotBlank() }?.let { Text(it, color = ink) }
        }
    }
    // Join adjacent lazy rows into one surface so long contests still load images on demand.
    item("poll_header") {
        Spacer(Modifier.height(10.dp))
        PollSummary(poll, loggedIn, login)
    }
    itemsIndexed(poll.options, key = { i, _ -> "poll_option_$i" }) { index, option ->
        val colors = VefansTheme.colors
        val id = option.value
        val selected = id != null && id in state.checked
        val single = poll.maxChoices == 1
        val enabled = !refreshing && (single || selected || state.checked.size < poll.maxChoices)
        VefansCard(Modifier.fillMaxWidth().background(colors.surfaceRaised)
            .padding(horizontal = 9.dp).padding(top = if (index == 0) 0.dp else 9.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                val action = if (interactive && id != null) Modifier.toggleable(
                    value = selected, enabled = enabled,
                    role = if (single) Role.RadioButton else Role.Checkbox
                ) {
                    state.checked = when {
                        single -> setOf(id)
                        selected -> state.checked - id
                        else -> state.checked + id
                    }
                } else Modifier
                Row(Modifier.fillMaxWidth().then(action).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (interactive && id != null) {
                        if (single) RadioButton(selected, null, enabled = enabled)
                        else Checkbox(selected, null, enabled = enabled)
                    }
                    Text(option.label.ifBlank { "选项 ${index + 1}" }, Modifier.weight(1f),
                        fontWeight = FontWeight.Medium, color = if (selected) colors.primary else colors.inkPrimary)
                    val result = listOfNotNull(option.votes?.let { "$it 票" },
                        option.percent?.let { "${it.toString().removeSuffix(".0")}%" })
                    if (result.isNotEmpty()) Text(result.joinToString(" · "), style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary)
                }
                option.images.forEach { url ->
                    FastThreadImage(url, null, null, 6.dp) { state.preview = photos.indexOf(url) }
                }
                option.percent?.let { percent ->
                    LinearProgressIndicator(progress = { percent / 100f },
                        modifier = Modifier.padding(top = 6.dp).fillMaxWidth(), color = colors.primary,
                        trackColor = colors.hairline)
                }
            }
        }
    }
    item("poll_submit") {
        val corner = VefansTheme.dimens.cardCornerRadius
        Column(Modifier.fillMaxWidth()
            .background(VefansTheme.colors.surfaceRaised, RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
            .padding(horizontal = 10.dp).padding(top = 10.dp, bottom = if (interactive) 10.dp else 0.dp)) {
            if (voteError != null) {
                Text(voteError, color = VefansTheme.colors.danger, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 10.dp))
            }
            if (interactive) VefansPrimaryButton(
                text = "提交投票（${state.checked.size}/${poll.maxChoices}）",
                onClick = { state.confirm = true }, modifier = Modifier.fillMaxWidth(),
                enabled = state.checked.isNotEmpty(), loading = refreshing
            )
        }
    }
}

@Composable
internal fun PollDialogs(poll: ThreadPoll, state: PollSelection, photos: List<String>, submit: () -> Unit) {
    if (state.preview in photos.indices) {
        ImageLightboxDialog(photos, state.preview) { state.preview = -1 }
    }
    if (!state.confirm) return
    val colors = VefansTheme.colors
    val labels = poll.options.mapIndexedNotNull { index, option ->
        if (option.value in state.checked) option.label.ifBlank { "选项 ${index + 1}" } else null
    }
    Dialog(onDismissRequest = { state.confirm = false }) {
        VefansCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("确认投票", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
                    MonoStatText(text = "已选 ${labels.size} / ${poll.maxChoices}", color = colors.inkSecondary)
                }
                Column(Modifier.weight(1f, fill = false).fillMaxWidth()
                    .background(colors.surfaceRaised, VefansTheme.dimens.buttonShape)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(labels.joinToString("、"), style = MaterialTheme.typography.bodyLarge, color = colors.inkPrimary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VefansSecondaryButton(text = "返回修改", onClick = { state.confirm = false },
                        modifier = Modifier.weight(1f))
                    VefansPrimaryButton(text = "确认提交", onClick = { state.confirm = false; submit() },
                        enabled = labels.isNotEmpty(), modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PollSummary(poll: ThreadPoll, loggedIn: Boolean, login: () -> Unit) {
    val colors = VefansTheme.colors
    val corner = VefansTheme.dimens.cardCornerRadius
    val deadline by produceState(poll.deadlineLabel(), poll) {
        while (true) {
            value = poll.deadlineLabel()
            kotlinx.coroutines.delay(60_000L)
        }
    }
    Column(Modifier.fillMaxWidth()
        .background(colors.surfaceRaised, RoundedCornerShape(topStart = corner, topEnd = corner))
        .padding(horizontal = 15.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = colors.inkSecondary, modifier = Modifier.size(18.dp))
            Text(deadline, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary, fontWeight = FontWeight.SemiBold)
        }
        val rule = if (poll.maxChoices == 1) "单选" else "多选 · 最多选 ${poll.maxChoices} 项"
        val details = listOfNotNull(rule, poll.participants?.let { "$it 人参与" })
        Text(details.joinToString(" · "), color = colors.inkSecondary, style = MaterialTheme.typography.bodyMedium)
        if (!loggedIn && poll.status != "投票已结束") {
            TextButton(onClick = login) { Text("登录后参与投票") }
        } else if (poll.status.isNotEmpty() && poll.status != "投票已结束") {
            Text(poll.status, color = colors.inkSecondary)
        }
        if (poll.options.none { it.votes != null || it.percent != null }) {
            Text("论坛暂未显示投票结果", style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
        }
    }
}
