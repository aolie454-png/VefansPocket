package com.vefans.pocket.ui.screens.search

import androidx.compose.foundation.layout.navigationBarsPadding
import com.vefans.pocket.ui.components.PageFeedback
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vefans.pocket.data.model.SearchPageData
import com.vefans.pocket.data.model.SearchResultItem
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.ThreadPreviewImagesGrid
import com.vefans.pocket.ui.components.ThreadStatPill
import com.vefans.pocket.ui.components.ThreadTitleWithModTag
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPaginationBar
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import com.vefans.pocket.ui.theme.boardTagColors
import kotlinx.coroutines.launch

// Owned by the search back-stack entry. Popping that entry discards its results.
internal data class SearchRequest(val keyword: String, val page: Int, val url: String?)

internal class SearchState : ViewModel() {
    var request by mutableStateOf<SearchRequest?>(null)
    var query by mutableStateOf("")
    var resultVersion by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var result by mutableStateOf<SearchPageData?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun runSearch(load: suspend () -> ActionResult<SearchPageData>) {
        if (busy) return
        busy = true
        error = null
        try {
            when (val response = load()) {
                is ActionResult.Success -> {
                    result = response.data
                    resultVersion++
                }
                is ActionResult.Error -> error = response.message
            }
        } finally {
            busy = false
        }
    }
}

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
    val keyboardController = LocalSoftwareKeyboardController.current
    val avatarCache by repository.avatarCache.collectAsState()

    val session by repository.session.collectAsState()
    val owner = session?.username
    val search: SearchState = viewModel(key = "search:$owner")
    var query by search::query
    // A new search/page starts at the top. Back restores the saved index and pixel offset.
    val listState = key(owner, search.resultVersion) { rememberLazyListState() }
    val isSearching = search.busy
    val result = search.result
    val errorMsg = search.error?.let { "「" + search.request?.keyword.orEmpty() + "」搜索失败，" + it }

    fun executeSearch(keyword: String, page: Int = 1, nextUrl: String? = null, updateInput: Boolean = true) {
        val clean = keyword.trim()
        if (clean.isEmpty() || search.busy) return
        search.request = SearchRequest(clean, page, nextUrl)
        if (updateInput) query = clean
        keyboardController?.hide()
        scope.launch {
            search.runSearch { repository.searchThreads(clean, page, nextUrl) }
        }
    }

    fun retrySearch() {
        search.request?.let { executeSearch(it.keyword, it.page, it.url, updateInput = false) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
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

        if (result != null && query.trim() != result.keyword) {
            Text("当前显示「" + result.keyword + "」的结果", Modifier.padding(horizontal = dimens.screenHorizontalPadding))
        }
        if (result != null) PageFeedback(isSearching, errorMsg, ::retrySearch)
        when {
            isSearching && result == null -> LoadingStateView("正在站内搜索「$query」...")
            errorMsg != null && result == null -> ErrorStateView(
                message = errorMsg,
                onRetry = ::retrySearch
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
                val data = result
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
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = "找到 ${data.results.size} 条结果 · 第 ${data.currentPage}/${data.totalPages} 页",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkMuted,
                                modifier = Modifier.padding(
                                    horizontal = dimens.screenHorizontalPadding,
                                    vertical = 2.dp
                                )
                            )
                        }
                        items(data.results, key = { it.tid }) { item ->
                            SearchResultThreadCard(
                                item = item,
                                repository = repository,
                                cachedAvatarUrl = avatarCache[item.author],
                                onClick = { onOpenThread(item.tid, item.title) }
                            )
                        }
                        if (data.totalPages > 1) {
                            item(key = "search_pagination") {
                                VefansPaginationBar(
                                    currentPage = data.currentPage,
                                    totalPages = data.totalPages,
                                    onSelectPage = { target ->
                                        val targetUrl = data.urlForPage(target)
                                        executeSearch(data.keyword, target, targetUrl, updateInput = false)
                                    },
                                    modifier = Modifier.padding(
                                        horizontal = dimens.screenHorizontalPadding,
                                        vertical = 8.dp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultThreadCard(
    item: SearchResultItem,
    repository: VefansRepository,
    cachedAvatarUrl: String?,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val cleanForum = item.forumName.removeSurrounding("「", "」")
    val (tagBg, tagInk) = boardTagColors(cleanForum, colors.isDark)
    val displayTime = item.lastPostTime.removePrefix("2026-").removePrefix("2025-")

    var preview by remember(item.tid) {
        mutableStateOf(repository.getCachedThreadPreview(item.tid))
    }
    LaunchedEffect(item.tid) {
        if (preview == null) {
            preview = repository.loadThreadPreview(item.tid, item.author)
        }
    }

    val avatarUrl = preview?.authorAvatarUrl?.takeIf { it.isNotBlank() } ?: cachedAvatarUrl
    val previewImages = preview?.previewImages.orEmpty()
    val totalImageCount = preview?.totalImageCount ?: previewImages.size

    VefansCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenHorizontalPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (cleanForum.isNotBlank()) {
                    VefansBadge(text = cleanForum, backgroundColor = tagBg, contentColor = tagInk)
                    Spacer(Modifier.width(8.dp))
                }
                if (item.author.isNotBlank()) {
                    VefansAvatar(
                        avatarUrl = avatarUrl,
                        name = item.author,
                        size = 20.dp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.author,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (displayTime.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = displayTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            ThreadTitleWithModTag(
                rawTitle = item.title,
                textStyle = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (previewImages.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                ThreadPreviewImagesGrid(
                    previewImages = previewImages,
                    totalImageCount = totalImageCount,
                    contentDescription = item.title
                )
            }

            if (item.replies.isNotBlank() || item.views.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ThreadStatPill(replies = item.replies, views = item.views)
                }
            }
        }
    }
}
