package com.vefans.pocket.ui.screens.post

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.NewThreadPostOptions
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.PollDraft
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.TextAlignMode
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.theme.VefansTheme

@Composable
internal fun PostPreviewContent(
    subject: String,
    body: String,
    typeName: String? = null,
    pendingFiles: List<PendingUploadFile> = emptyList(),
    options: NewThreadPostOptions = NewThreadPostOptions(),
    pollDraft: PollDraft? = null,
    serverAttachments: Map<String, AttachmentItem> = emptyMap(),
    resolveAttachUrl: (String) -> String = { "" },
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val blocks = remember(body, pendingFiles.toList(), options.bbcodeOff, serverAttachments) {
        BbcodeEditorHelper.bbcodeToPreviewBlocks(
            rawBbcode = body,
            pendingFiles = pendingFiles,
            bbcodeOff = options.bbcodeOff,
            serverAttachments = serverAttachments,
            resolveAttachUrl = resolveAttachUrl
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface, dimens.cardShape)
            .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (subject.isNotBlank() || !typeName.isNullOrBlank()) {
            val titleDisplay = buildString {
                if (!typeName.isNullOrBlank()) append("[$typeName] ")
                append(subject.ifBlank { "（未填写标题）" })
            }
            Text(
                text = titleDisplay,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary
            )
        }

        val metaBadges = buildList {
            if (options.price.filter(Char::isDigit).let { it.isNotEmpty() && it != "0" }) add("售价 ${options.price} 模载通汇")
            if (options.readPerm.filter(Char::isDigit).let { it.isNotEmpty() && it != "0" }) add("阅读权限 ${options.readPerm}")
            if (options.tags.isNotBlank()) add("标签：${options.tags}")
            if (options.bbcodeOff) add("已禁用 BBCode")
            if (options.smileyOff) add("已禁用表情")
        }
        if (metaBadges.isNotEmpty()) {
            Text(
                text = metaBadges.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted
            )
        }

        if (pollDraft != null) {
            val pollItems = pollDraft.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            VefansHairline()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "投票预览（共 ${pollItems.size} 项，最多选 ${pollDraft.choices.ifBlank { "1" }} 项" +
                        (if (pollDraft.visiblePoll) "，投票后可见结果" else "") + "）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary
                )
                pollItems.forEachIndexed { i, item ->
                    Text(
                        text = "${i + 1}. $item",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary
                    )
                }
            }
        }

        VefansHairline()

        if (blocks.isEmpty()) {
            Text(
                text = "正文为空，暂无可预览内容",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted
            )
        } else {
            blocks.forEach { block ->
                PreviewBlockItem(block)
            }
        }
    }
}

@Composable
private fun PreviewBlockItem(block: PostContentBlock) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens

    when (block) {
        is PostContentBlock.RichParagraph -> {
            val annotated = buildAnnotatedString {
                block.spans.forEach { span ->
                    val parsedColor = span.colorHex?.let { hex ->
                        runCatching { Color(AndroidColor.parseColor(hex)) }.getOrNull()
                    }
                    val decoration = when {
                        span.underline && span.strikethrough -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                        span.underline -> TextDecoration.Underline
                        span.strikethrough -> TextDecoration.LineThrough
                        else -> null
                    }
                    val baseSize = MaterialTheme.typography.bodyMedium.fontSize
                    withStyle(
                        SpanStyle(
                            fontWeight = if (span.bold) FontWeight.Bold else null,
                            fontStyle = if (span.italic) FontStyle.Italic else null,
                            textDecoration = decoration,
                            color = when {
                                span.linkUrl != null -> colors.primary
                                parsedColor != null -> parsedColor
                                else -> colors.inkPrimary
                            },
                            fontSize = if (span.fontScale != 1.0f) (baseSize.value * span.fontScale).sp else baseSize
                        )
                    ) {
                        append(span.text)
                    }
                }
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = when (block.alignment) {
                    TextAlignMode.CENTER -> TextAlign.Center
                    TextAlignMode.END -> TextAlign.End
                    TextAlignMode.START -> TextAlign.Start
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        is PostContentBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(colors.canvas, dimens.cardShape)
                    .padding(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(colors.inkMuted)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = block.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary
                )
            }
        }

        is PostContentBlock.CodeBlock -> {
            Text(
                text = block.code,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.inkPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.canvas, dimens.cardShape)
                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
                    .padding(10.dp)
            )
        }

        is PostContentBlock.Table -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
            ) {
                block.rows.forEachIndexed { rIdx, row ->
                    if (rIdx > 0) VefansHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (rIdx == 0) colors.canvas else colors.surface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = colors.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        is PostContentBlock.Image -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AsyncImage(
                    model = block.url,
                    contentDescription = block.caption.orEmpty().ifBlank { "预览图片" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(colors.canvas, dimens.cardShape)
                        .clip(dimens.cardShape)
                )
                val cap = block.caption.orEmpty()
                if (cap.isNotBlank()) {
                    Text(
                        text = cap,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
            }
        }

        is PostContentBlock.HiddenReplyRequired -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.canvas, dimens.cardShape)
                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = block.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary
                )
            }
        }

        is PostContentBlock.UnlockedNotice -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.canvas, dimens.cardShape)
                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
                    .padding(10.dp)
            ) {
                Text(
                    text = block.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkPrimary
                )
            }
        }

        is PostContentBlock.Attachment -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.canvas, dimens.cardShape)
                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.AttachFile, null, tint = colors.inkSecondary, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(block.item.fileName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = colors.inkPrimary)
                    if (block.item.sizeText.isNotBlank()) {
                        Text(block.item.sizeText, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                    }
                }
            }
        }

        is PostContentBlock.Divider -> VefansHairline()

        is PostContentBlock.PaidContent -> {
            Text(
                text = block.message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary
            )
        }
    }
}
