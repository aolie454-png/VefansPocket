package com.vefans.pocket.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = info.changelog,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary
                )

                if (isDownloading) {
                    Spacer(Modifier.height(2.dp))
                    if (totalBytes > 0L) {
                        val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.primary,
                            trackColor = colors.surfaceRaised
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MonoStatText(
                                text = "${AppUpdateManager.formatBytes(downloadedBytes)} / ${AppUpdateManager.formatBytes(totalBytes)}",
                                color = colors.inkSecondary
                            )
                            MonoStatText(text = "${(progress * 100).toInt()}%", color = colors.primary)
                        }
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.primary,
                            trackColor = colors.surfaceRaised
                        )
                        MonoStatText(
                            text = "已下载 ${AppUpdateManager.formatBytes(downloadedBytes)}",
                            color = colors.inkSecondary
                        )
                    }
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
            VefansPrimaryButton(
                text = if (info.apkDownloadUrl != null) "立即更新" else "前往下载",
                loading = isDownloading,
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
                                            downloadError = "拉起安装器失败，请尝试浏览器下载"
                                        }
                                }
                            }.onFailure { err ->
                                downloadError = err.message ?: "下载失败，可点击浏览器下载"
                            }
                        }
                    }
                }
            )
        },
        dismissButton = {
            Row {
                if (!isDownloading) {
                    TextButton(onClick = { openInBrowser(info.releasePageUrl) }) {
                        Text("浏览器打开", color = colors.inkSecondary)
                    }
                    if (showIgnoreOption && onIgnoreVersion != null) {
                        TextButton(onClick = {
                            onIgnoreVersion(info.versionName)
                            onDismiss()
                        }) {
                            Text("忽略此版本", color = colors.inkMuted)
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text("暂不更新", color = colors.inkMuted)
                        }
                    }
                }
            }
        }
    )
}
