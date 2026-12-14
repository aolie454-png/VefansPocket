package com.vefans.pocket.ui.screens.mirrors

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.model.MirrorNode
import com.vefans.pocket.data.model.MirrorStatus
import com.vefans.pocket.data.network.MirrorManager
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@Composable
fun MirrorsScreen(
    mirrorManager: MirrorManager,
    preferences: AppPreferences,
    onBack: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val mirrors by mirrorManager.mirrors.collectAsState()
    val activeMirror by mirrorManager.activeMirror.collectAsState()
    val autoFailover by mirrorManager.autoFailover.collectAsState()

    var isProbing by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var customUrlInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        VefansTopBar(
            title = "站点线路",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Add, "添加域名", tint = colors.inkPrimary, modifier = Modifier.size(21.dp))
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimens.screenHorizontalPadding, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("断连自动切换", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "当前线路无法访问时，自动切换至其他可用域名。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = autoFailover,
                            onCheckedChange = { enabled ->
                                scope.launch { preferences.setAutoFailover(enabled) }
                            }
                        )
                    }

                    VefansPrimaryButton(
                        text = "测试线路速度",
                        loading = isProbing,
                        onClick = {
                            scope.launch {
                                isProbing = true
                                mirrorManager.probeAllMirrors(autoSelectFastest = true)
                                isProbing = false
                                Toast.makeText(context, "已切换至最快线路", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                VefansHairline()
            }

            item {
                Text(
                    text = "可用域名 (${mirrors.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(
                        start = dimens.screenHorizontalPadding,
                        end = dimens.screenHorizontalPadding,
                        top = 14.dp,
                        bottom = 6.dp
                    )
                )
            }

            items(mirrors, key = { it.url }) { node ->
                MirrorNodeRow(
                    node = node,
                    isActive = node.url == activeMirror,
                    onSelect = {
                        mirrorManager.selectMirror(node.url, notifyUser = false)
                        Toast.makeText(context, "已切换至 ${node.host}", Toast.LENGTH_SHORT).show()
                    },
                    onDelete = if (!node.isBuiltIn) {
                        { scope.launch { preferences.removeCustomMirror(node.url) } }
                    } else null
                )
                VefansHairline(modifier = Modifier.padding(horizontal = dimens.screenHorizontalPadding))
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("添加备用域名") },
            text = {
                Column {
                    Text(
                        "输入备用域名，例如 https://bbs.example.com：",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customUrlInput,
                        onValueChange = { customUrlInput = it },
                        placeholder = { Text("https://bbs.example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val normalized = AppPreferences.normalizeMirrorUrl(customUrlInput)
                    if (normalized == null) {
                        Toast.makeText(context, "域名格式无效", Toast.LENGTH_SHORT).show()
                    } else {
                        scope.launch { preferences.addCustomMirror(normalized) }
                        customUrlInput = ""
                        showAddDialog = false
                        Toast.makeText(context, "已添加 $normalized", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("添加") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun MirrorNodeRow(
    node: MirrorNode,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = dimens.screenHorizontalPadding, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.host,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = colors.inkPrimary
            )
            Text(
                text = node.label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted
            )
        }

        // Status indicator reserved strictly for checking / error / latency number (no static green dots!)
        when (node.status) {
            MirrorStatus.CHECKING -> CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = colors.inkMuted
            )
            MirrorStatus.FAILED -> MonoStatText("无法连接", color = colors.danger)
            MirrorStatus.ONLINE -> MonoStatText("${node.latencyMs ?: 0}ms", color = colors.inkSecondary)
            MirrorStatus.UNKNOWN -> Unit
        }

        if (isActive) {
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Outlined.Check, "当前线路", tint = colors.inkPrimary, modifier = Modifier.size(19.dp))
        }
        if (onDelete != null) {
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.DeleteOutline, "删除", tint = colors.danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}
