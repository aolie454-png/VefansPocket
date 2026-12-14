package com.vefans.pocket.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.UserThreadRecord
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyRecordsScreen(
    isThreads: Boolean,
    repository: VefansRepository,
    onBack: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<UserThreadRecord>?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            errorMsg = null
            val res = if (isThreads) repository.loadMyThreads() else repository.loadMyReplies()
            when (res) {
                is ActionResult.Success -> items = res.data
                is ActionResult.Error -> errorMsg = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(isThreads) { load() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        VefansTopBar(
            title = if (isThreads) "我的主题" else "我的回复",
            onBack = onBack
        )

        when {
            isLoading -> LoadingStateView("正在拉取发帖记录...")
            errorMsg != null -> ErrorStateView(errorMsg!!, onRetry = ::load)
            items.isNullOrEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("暂无记录", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(items!!, key = { it.tid }) { rec ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(rec.tid, rec.title) }
                            .padding(
                                horizontal = dimens.screenHorizontalPadding,
                                vertical = dimens.rowVerticalPadding
                            )
                    ) {
                        Text(
                            text = rec.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (rec.forumName.isNotBlank()) {
                                VefansBadge(rec.forumName.removeSurrounding("「", "」"))
                            }
                            Spacer(Modifier.weight(1f))
                            if (rec.postTime.isNotBlank()) {
                                MonoStatText(rec.postTime)
                            }
                        }
                    }
                    VefansHairline()
                }
            }
        }
    }
}
