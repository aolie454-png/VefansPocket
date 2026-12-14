package com.vefans.pocket.ui.screens.profile

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vefans.pocket.BuildConfig
import com.vefans.pocket.data.local.UserAppSettings
import com.vefans.pocket.data.model.ThemeMode
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.data.update.AppUpdateInfo
import com.vefans.pocket.data.update.AppUpdateManager
import com.vefans.pocket.data.update.UpdateCheckResult
import com.vefans.pocket.ui.components.AppUpdateDialog
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: VefansRepository,
    isLoggedIn: Boolean,
    settings: UserAppSettings,
    activeMirror: String,
    onBack: () -> Unit,
    onOpenMirrors: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onFontScaleChange: (Float) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

    Scaffold(
        containerColor = colors.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            VefansTopBar(
                title = "设置",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.canvas),
            contentPadding = PaddingValues(
                horizontal = dimens.screenHorizontalPadding,
                vertical = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Appearance & Reading Card
            item {
                VefansCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "显示与阅读",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.inkPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceRaised)
                                .padding(3.dp)
                        ) {
                            ThemeMode.entries.forEach { tm ->
                                val selected = settings.themeMode == tm
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) colors.surface else Color.Transparent)
                                        .clickable { onThemeModeChange(tm) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tm.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) colors.inkPrimary else colors.inkSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("字号大小", style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                            MonoStatText("${(settings.fontScale * 100).toInt()}%", color = colors.inkPrimary)
                        }
                        Slider(
                            value = settings.fontScale,
                            onValueChange = onFontScaleChange,
                            valueRange = 0.85f..1.3f,
                            steps = 8
                        )
                    }
                }
            }

            // 2. Mirror Routes Card
            item {
                VefansCard(
                    onClick = onOpenMirrors,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Dns, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("站点线路", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.inkPrimary)
                            MonoStatText(activeMirror.removePrefix("https://").removePrefix("http://"), color = colors.inkMuted)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // 3. App Update & Open-Source Repo Card
            item {
                VefansCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isCheckingUpdate) {
                                    scope.launch {
                                        isCheckingUpdate = true
                                        when (val res = AppUpdateManager.checkForUpdate()) {
                                            is UpdateCheckResult.UpdateAvailable -> {
                                                availableUpdate = res.info
                                            }
                                            is UpdateCheckResult.UpToDate -> {
                                                Toast.makeText(
                                                    context,
                                                    "当前已是最新版本 (v${res.currentVersion})",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            is UpdateCheckResult.Error -> {
                                                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                        isCheckingUpdate = false
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.SystemUpdate, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "检查更新",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary
                                )
                            } else {
                                MonoStatText("v${BuildConfig.VERSION_NAME}", color = colors.inkMuted)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Outlined.ChevronRight, null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                        VefansHairline(modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateManager.REPO_URL))
                                        )
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Code, null, tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "开源仓库",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.inkPrimary
                                )
                                MonoStatText(
                                    "${AppUpdateManager.GITHUB_OWNER}/${AppUpdateManager.GITHUB_REPO}",
                                    color = colors.inkMuted
                                )
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // 4. Logout Card (when logged in)
            if (isLoggedIn) {
                item {
                    VefansCard(
                        onClick = {
                            scope.launch {
                                when (val r = repository.logout()) {
                                    is ActionResult.Success -> {
                                        Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                                        onBack()
                                    }
                                    is ActionResult.Error -> {
                                        Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "退出登录",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.danger
                            )
                        }
                    }
                }
            }

            // 5. Minimal Version Footer
            item {
                Text(
                    text = "掌上Vefans ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                )
            }
        }
    }

    availableUpdate?.let { info ->
        AppUpdateDialog(
            info = info,
            showIgnoreOption = false,
            onDismiss = { availableUpdate = null }
        )
    }
}
