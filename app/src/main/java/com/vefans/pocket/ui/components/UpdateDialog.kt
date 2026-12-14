package com.vefans.pocket.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vefans.pocket.data.update.AppUpdateInfo
import com.vefans.pocket.data.update.AppUpdateManager
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppUpdateDialog(
    info: AppUpdateInfo,
    showIgnoreOption: Boolean,
    onIgnoreVersion: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(info.apkSizeBytes) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    fun openInBrowser(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "发现新版本 ${info.tagName}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary
                )
                val meta = listOfNotNull(
                    info.publishedAt.takeIf { it.isNotBlank() },
                    AppUpdateManager.formatBytes(info.apkSizeBytes).takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    MonoStatText(text = meta, color = colors.inkMuted)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    MarkdownChangelogContent(markdown = info.changelog)
                }

                downloadError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.danger
                    )
                }
            }
        },
        confirmButton = {
            if (isDownloading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (totalBytes > 0L) {
                        val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MonoStatText(
                                text = "正在下载 ${AppUpdateManager.formatBytes(downloadedBytes)} / ${AppUpdateManager.formatBytes(totalBytes)}",
                                color = colors.inkSecondary
                            )
                            MonoStatText(
                                text = "${(progress * 100).toInt()}%",
                                color = colors.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = colors.primary,
                            trackColor = colors.surfaceRaised
                        )
                    } else {
                        MonoStatText(
                            text = "正在下载 ${AppUpdateManager.formatBytes(downloadedBytes)}",
                            color = colors.inkSecondary
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = colors.primary,
                            trackColor = colors.surfaceRaised
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VefansSecondaryButton(
                        text = if (showIgnoreOption && onIgnoreVersion != null) "忽略此版本" else "暂不更新",
                        onClick = {
                            if (showIgnoreOption && onIgnoreVersion != null) {
                                onIgnoreVersion(info.versionName)
                            }
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    VefansPrimaryButton(
                        text = if (info.apkDownloadUrl != null) "立即更新" else "前往下载",
                        onClick = {
                            if (info.apkDownloadUrl == null) {
                                openInBrowser(info.releasePageUrl)
                                onDismiss()
                            } else {
                                scope.launch {
                                    isDownloading = true
                                    downloadError = null
                                    downloadedBytes = 0L
                                    val result = AppUpdateManager.downloadApk(context, info) { dl, total ->
                                        scope.launch(Dispatchers.Main) {
                                            downloadedBytes = dl
                                            if (total > 0L) totalBytes = total
                                        }
                                    }
                                    isDownloading = false
                                    result.onSuccess { file ->
                                        withContext(Dispatchers.Main) {
                                            AppUpdateManager.installApk(context, file)
                                                .onSuccess { onDismiss() }
                                                .onFailure {
                                                    downloadError = "拉起安装器失败，请稍后重试"
                                                }
                                        }
                                    }.onFailure { err ->
                                        downloadError = err.message ?: "下载失败，请稍后重试"
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    )
}

@Composable
private fun MarkdownChangelogContent(markdown: String) {
    val colors = VefansTheme.colors
    val lines = remember(markdown) { markdown.replace("\r\n", "\n").lines() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isBlank()) return@forEach

            when {
                line.startsWith("### ") -> {
                    Text(
                        text = renderInlineMarkdown(line.removePrefix("### ").trim(), colors.inkPrimary, colors.surfaceRaised, colors.primary),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                line.startsWith("## ") -> {
                    Text(
                        text = renderInlineMarkdown(line.removePrefix("## ").trim(), colors.inkPrimary, colors.surfaceRaised, colors.primary),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                line.startsWith("# ") -> {
                    Text(
                        text = renderInlineMarkdown(line.removePrefix("# ").trim(), colors.inkPrimary, colors.surfaceRaised, colors.primary),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary
                    )
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    val content = line.drop(2).trim()
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = renderInlineMarkdown(content, colors.inkPrimary, colors.surfaceRaised, colors.link),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Regex("""^\d+\.\s+""").containsMatchIn(line) -> {
                    val m = Regex("""^(\d+\.)\s+(.*)$""").find(line)!!
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = m.groupValues[1],
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = renderInlineMarkdown(m.groupValues[2].trim(), colors.inkPrimary, colors.surfaceRaised, colors.link),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                line.startsWith("> ") -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceRaised)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .background(colors.inkMuted)
                        )
                        Text(
                            text = renderInlineMarkdown(line.removePrefix("> ").trim(), colors.inkPrimary, colors.surface, colors.link),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                line == "---" || line == "***" -> {
                    VefansHairline(modifier = Modifier.padding(vertical = 2.dp))
                }
                else -> {
                    Text(
                        text = renderInlineMarkdown(line, colors.inkPrimary, colors.surfaceRaised, colors.link),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                }
            }
        }
    }
}

private val INLINE_MD_TOKEN_REGEX = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\(([^)]+)\)""")
private val INLINE_CODE_REGEX = Regex("""`([^`]+)`""")

private fun renderInlineMarkdown(
    text: String,
    strongColor: Color,
    codeBg: Color,
    linkColor: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_MD_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val boldText = match.groupValues[1]
        val codeText = match.groupValues[2]
        val linkText = match.groupValues[3]
        when {
            boldText.isNotEmpty() -> {
                var boldCursor = 0
                for (codeMatch in INLINE_CODE_REGEX.findAll(boldText)) {
                    if (codeMatch.range.first > boldCursor) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = strongColor)) {
                            append(boldText.substring(boldCursor, codeMatch.range.first))
                        }
                    }
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            background = codeBg,
                            color = strongColor
                        )
                    ) {
                        append(" ${codeMatch.groupValues[1]} ")
                    }
                    boldCursor = codeMatch.range.last + 1
                }
                if (boldCursor < boldText.length) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = strongColor)) {
                        append(boldText.substring(boldCursor))
                    }
                }
            }
            codeText.isNotEmpty() -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        background = codeBg,
                        color = strongColor
                    )
                ) {
                    append(" $codeText ")
                }
            }
            linkText.isNotEmpty() -> {
                withStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Medium)) {
                    append(linkText)
                }
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
