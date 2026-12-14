package com.vefans.pocket.ui.screens.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.SearchPageData
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    repository: VefansRepository,
    recentSearches: List<String>,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SearchPageData?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun executeSearch(keyword: String, page: Int = 1, nextUrl: String? = null) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        query = clean
        scope.launch {
            isSearching = true
            errorMsg = null
            when (val res = repository.searchThreads(clean, page, nextUrl)) {
                is ActionResult.Success -> result = res.data
                is ActionResult.Error -> errorMsg = res.message
            }
            isSearching = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        VefansTopBar(
            title = "站内搜索",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenHorizontalPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索帖子") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = colors.inkMuted) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Clear, "清除", tint = colors.inkMuted)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                shape = dimens.buttonShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.hairline
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            VefansPrimaryButton(
                text = "搜索",
                onClick = { executeSearch(query) },
                enabled = query.isNotBlank() && !isSearching
            )
        }

        when {
            isSearching -> LoadingStateView("正在站内搜索「$query」...")
            errorMsg != null -> ErrorStateView(
                message = errorMsg ?: "搜索失败",
                onRetry = { executeSearch(query) }
            )
            result == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(dimens.screenHorizontalPadding)
                ) {
                    if (recentSearches.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("最近搜索", style = MaterialTheme.typography.titleSmall, color = colors.inkSecondary)
                            IconButton(onClick = onClearHistory) {
                                Icon(Icons.Outlined.DeleteOutline, "清空", tint = colors.inkMuted)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentSearches.forEach { term ->
                                Surface(
                                    shape = dimens.buttonShape,
                                    color = colors.surface,
                                    border = BorderStroke(dimens.borderWidth, colors.hairline),
                                    modifier = Modifier.clickable { executeSearch(term) }
                                ) {
                                    Text(
                                        text = term,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.inkPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }

                    Text("热门 Mod 关键词", style = MaterialTheme.typography.titleSmall, color = colors.inkSecondary)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("openOMSI", "宇通", "比亚迪", "北京", "广佛", "欧卡2", "涂装", "地图").forEach { tag ->
                            Surface(
                                shape = dimens.buttonShape,
                                color = colors.tagBg,
                                modifier = Modifier.clickable { executeSearch(tag) }
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.tagInk,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                val data = result!!
                if (data.results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = data.noticeMessage ?: "未找到与「${data.keyword}」相关的主题（部分搜索频率限制或需登录后搜索）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            Text(
                                text = "找到 ${data.results.size} 条结果 · 第 ${data.currentPage} 页",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkMuted,
                                modifier = Modifier.padding(
                                    horizontal = dimens.screenHorizontalPadding,
                                    vertical = 6.dp
                                )
                            )
                            VefansHairline()
                        }
                        items(data.results, key = { it.tid }) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenThread(item.tid, item.title) }
                                    .padding(
                                        horizontal = dimens.screenHorizontalPadding,
                                        vertical = dimens.rowVerticalPadding
                                    )
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.inkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (item.forumName.isNotBlank()) {
                                        VefansBadge(item.forumName.removeSurrounding("「", "」"))
                                    }
                                    if (item.author.isNotBlank()) {
                                        Text(item.author, style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (item.replies.isNotBlank()) {
                                        MonoStatText("${item.replies}/${item.views}")
                                    }
                                }
                            }
                            VefansHairline()
                        }
                        if (!data.nextPageUrl.isNullOrBlank()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    VefansPrimaryButton(
                                        text = "加载下一页",
                                        onClick = { executeSearch(data.keyword, data.currentPage + 1, data.nextPageUrl) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
