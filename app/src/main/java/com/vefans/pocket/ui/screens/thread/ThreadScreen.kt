package com.vefans.pocket.ui.screens.thread

import com.vefans.pocket.ui.screens.post.PendingPostNotice
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import com.vefans.pocket.ui.components.PageFeedback
import com.vefans.pocket.ui.components.DiscardChangesDialog
import com.vefans.pocket.ui.screens.post.ReplyTarget
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.vefans.pocket.ui.screens.post.rememberPostDraft
import com.vefans.pocket.ui.screens.post.rememberQueueUploads
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import coil.size.Precision
import com.vefans.pocket.data.model.RichSpan
import com.vefans.pocket.data.model.TextAlignMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.EditPostFormState
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.PostRatingItem
import com.vefans.pocket.data.model.PostItem
import com.vefans.pocket.data.model.RateFormState
import com.vefans.pocket.data.model.ThreadDetailData
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.data.update.AppUpdateManager
import com.vefans.pocket.ui.components.BilibiliPlayerDialog
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.ForumSmileyPicker
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.ImageLightboxDialog
import com.vefans.pocket.ui.components.InlineBilibiliPlayerCard
import com.vefans.pocket.ui.components.extractBilibiliDisplayId
import com.vefans.pocket.ui.components.isBilibiliVideoUrl
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.PostDetailSkeleton
import com.vefans.pocket.ui.components.ScrollToTopButton
import com.vefans.pocket.ui.components.ThreadSharePosterData
import com.vefans.pocket.ui.components.ThreadSharePosterDialog
import com.vefans.pocket.ui.components.UserGroupBadge
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansJumpPageDialog
import com.vefans.pocket.ui.components.VefansPaginationBar
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansSecondaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.data.model.PmConversation
import com.vefans.pocket.ui.components.VerifiedModBadgeCard
import com.vefans.pocket.ui.screens.messages.PmConversationChatSheet
import com.vefans.pocket.ui.screens.post.PostPreviewContent
import com.vefans.pocket.ui.screens.post.WysiwygEditorCanvas
import com.vefans.pocket.ui.screens.post.WysiwygToolbar
import com.vefans.pocket.ui.screens.post.rememberWysiwygEditorState
import com.vefans.pocket.ui.theme.VefansTheme
import com.vefans.pocket.ui.theme.boardTagColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThreadScreen(
    tid: String,
    initialTitle: String,
    initialPage: Int,
    initialPid: String,
    initialLast: Boolean,
    onOpenForumLink: (String) -> Boolean,
    repository: VefansRepository,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit,
    onOpenBoard: (fid: String, name: String) -> Unit,
    onOpenUserProfile: (uid: String?, username: String) -> Unit = { _, _ -> }
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var currentPage by rememberSaveable(tid) { mutableIntStateOf(initialPage.coerceAtLeast(1)) }
    var authorOnly by rememberSaveable(tid) { mutableStateOf(false) }
    var opened by rememberSaveable(tid) { mutableStateOf(false) }
    var originalAuthor by rememberSaveable(tid) { mutableStateOf(repository.getCachedThread(tid, 1, null)?.authorUid) }
    var data by remember(tid) {
        mutableStateOf(repository.getCachedThread(tid, currentPage, originalAuthor.takeIf { authorOnly }))
    }
    var isLoading by remember(tid) { mutableStateOf(data == null) }
    var errorMsg by remember(tid) { mutableStateOf<String?>(null) }

    // Reply composer states
    val draft = rememberPostDraft(repository, "reply:$tid")
    var replyText by draft::body
    val quotingPost = draft.target?.takeIf { it.quote }
    val replyingPost = draft.target?.takeUnless { it.quote }
    val replyFocusRequester = remember { FocusRequester() }
    var isSendingReply by remember { mutableStateOf(false) }
    var showSmileyBar by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = showSmileyBar) { showSmileyBar = false }
    val isUploadingAttach = draft.loading
    val pendingReplyFiles = draft.files

    // Dialog states
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpInput by remember { mutableStateOf("") }
    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var pendingPurchase by remember { mutableStateOf<Pair<String, String>?>(null) } // buyUrl to priceText
    var isPurchasing by remember { mutableStateOf(false) }
    var ratingPost by remember(tid) { mutableStateOf<PostItem?>(null) }
    var editingPost by remember(tid) { mutableStateOf<PostItem?>(null) }
    var downloadingAttachment by remember(tid) { mutableStateOf<AttachmentItem?>(null) }
    var pmTargetAuthor by rememberSaveable(tid) { mutableStateOf<String?>(null) }
    var activeBilibiliUrl by remember(tid) { mutableStateOf<String?>(null) }
    var showSharePoster by remember(tid) { mutableStateOf(false) }

    var requestNumber by remember(tid) { mutableIntStateOf(0) }
    var voteConfirmed by remember(tid, isLoggedIn) { mutableStateOf(false) }
    var votePending by remember(tid, isLoggedIn) { mutableStateOf(false) }
    var voteError by remember(tid) { mutableStateOf<String?>(null) }
    var highlighted by remember(tid) { mutableStateOf<String?>(null) }
    var myReply by rememberSaveable(tid) { mutableStateOf<String?>(null) }
    val reader = repository.session.value?.username.orEmpty()
    val readingKey = "$tid:$reader"
    var resume by remember(tid) {
        mutableStateOf(repository.readingPositions.get(readingKey)?.takeIf {
            !opened && initialPage == 1 && initialPid.isBlank() && !initialLast
        })
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(2200)
            highlighted = null
        }
    }
    LaunchedEffect(listState, readingKey) {
        snapshotFlow {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            val pid = first?.key as? String
            val page = data
            if (opened && !authorOnly && page != null && pid != null &&
                page.posts.any { it.pid == pid } && (currentPage > 1 || first.index > 1 || first.offset < -300)
            ) VefansRepository.ReadingPosition(currentPage, pid, (-first.offset).coerceAtLeast(0)) else null
        }.collect { position ->
            if (position != null && repository.session.value?.username.orEmpty() == reader) {
                repository.readingPositions.put(readingKey, position)
                resume = null
            }
        }
    }

    var retryPage by remember(tid) { mutableStateOf<(() -> Unit)?>(null) }
    fun load(
        targetPage: Int, onlyAuthor: Boolean, scrollTop: Boolean = true, forceRefresh: Boolean = false,
        locate: Boolean = false, voteResult: ActionResult<Unit>? = null,
        destination: String = "", offset: Int = 0
    ) {
        val authorUid = if (onlyAuthor) (originalAuthor ?: return) else null
        val request = ++requestNumber
        retryPage = { load(targetPage, onlyAuthor, scrollTop, true, locate, voteResult, destination, offset) }
        isLoading = true
        errorMsg = null
        scope.launch {
            val res = repository.loadThread(tid, targetPage, authorUid, forceRefresh = forceRefresh)
            if (request != requestNumber) return@launch
            val refreshedPoll = (res as? ActionResult.Success)?.data?.poll
            voteError = when {
                voteResult == null -> null
                voteResult is ActionResult.Success && refreshedPoll == null -> "票数加载失败，请刷新页面"
                voteResult is ActionResult.Error && refreshedPoll?.status != "已参与投票" &&
                    !(refreshedPoll?.canVote == false && refreshedPoll.options.any { it.votes != null }) -> voteResult.message
                else -> null
            }
            when (res) {
                is ActionResult.Success -> {
                    if (targetPage == 1 && !onlyAuthor) originalAuthor = res.data.authorUid
                    val owner = originalAuthor
                    data = if (owner == null) res.data else res.data.copy(
                        authorUid = owner,
                        posts = res.data.posts.map { it.copy(isAuthor = it.authorUid == owner) }
                    )
                    opened = true
                    authorOnly = onlyAuthor
                    currentPage = targetPage
                    if ((locate && (initialLast || initialPid.isNotEmpty())) || destination.isNotEmpty()) {
                        val index = if (locate && initialLast) res.data.posts.lastIndex
                            else res.data.posts.indexOfFirst { it.pid == destination.ifEmpty { initialPid } }
                        if (index >= 0) {
                            val pollRows = res.data.poll?.let {
                                it.options.size + it.intro.size + 2 + (if (it.opener != null) 1 else 0)
                            } ?: 0
                            listState.requestScrollToItem(index + 1 + pollRows, offset)
                            highlighted = res.data.posts[index].pid
                            resume = null
                            if (highlighted == myReply) myReply = null
                        } else {
                            Toast.makeText(context, "未找到指定楼层，已打开帖子", Toast.LENGTH_SHORT).show()
                        }
                    } else if (scrollTop) listState.requestScrollToItem(0)
                }
                is ActionResult.Error -> errorMsg = "第 ${targetPage} 页加载失败，${res.message}"
            }
            isLoading = false
        }
    }

    var initialRetry by remember { mutableIntStateOf(0) }
    LaunchedEffect(tid, initialPage, initialPid, initialLast, initialRetry) {
        retryPage = { initialRetry++ }
        isLoading = true
        errorMsg = null
        if (opened) {
            load(currentPage, authorOnly, scrollTop = false)
        } else if (initialPage <= 1 && initialPid.isEmpty() && !initialLast) {
            load(1, false, scrollTop = false)
        } else {
            val first = repository.loadThread(tid, 1, forceRefresh = initialLast)
            if (requestNumber != 0) return@LaunchedEffect
            if (first is ActionResult.Success) originalAuthor = first.data.authorUid
            val page = when {
                initialLast && first is ActionResult.Success -> first.data.totalPages
                initialLast && first is ActionResult.Error -> {
                    errorMsg = first.message
                    isLoading = false
                    return@LaunchedEffect
                }
                initialPid.isNotEmpty() -> repository.findPostLocation(tid, initialPid)?.second ?: initialPage
                else -> initialPage
            }
            if (requestNumber == 0) load(page.coerceAtLeast(1), false, forceRefresh = true, locate = true)
        }
    }

    // Multi-photo picker for reply (queued locally and sent via Discuz 6.x multipart attach[] + [local]N[/local])
    val queueUris = rememberQueueUploads(repository, draft)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)) { uris ->
        queueUris(uris)
    }

    val allThreadImagePairs = remember(data) {
        data?.posts?.flatMap { post ->
            val inlineImgs = post.blocks.filterIsInstance<PostContentBlock.Image>()
                .map { it.url to (it.originalUrl ?: it.url) }
            val attachImgs = post.attachments.filter { it.isImage && !it.needsPurchase }
                .map { (it.previewImageUrl ?: it.downloadUrl) to it.downloadUrl }
            inlineImgs + attachImgs
        }.orEmpty().distinctBy { it.first }
    }
    val allThreadImages = remember(allThreadImagePairs) { allThreadImagePairs.map { it.first } }
    val allThreadOriginalImages = remember(allThreadImagePairs) { allThreadImagePairs.map { it.second } }

    // Proactively prefetch first 6 images in thread with downsampled size for snappy scrolling
    LaunchedEffect(allThreadImages) {
        val loader = Coil.imageLoader(context)
        allThreadImages.take(6).forEach { url ->
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(960, 960)
                    .precision(Precision.INEXACT)
                    .build()
            )
        }
    }

    fun sendPm(post: PostItem) {
        if (!isLoggedIn) {
            Toast.makeText(context, "请先登录后再发送私信", Toast.LENGTH_SHORT).show()
            onOpenLogin()
        } else {
            pmTargetAuthor = post.author
        }
    }

    fun copyPostLink(post: PostItem) {
        val linkUrl = if (post.floorNumber == 1) {
            repository.mirrorManager.buildUrl("viewthread.php?tid=$tid")
        } else {
            repository.mirrorManager.buildUrl("redirect.php?goto=findpost&ptid=$tid&pid=${post.pid}")
        }
        clipboardManager.setText(AnnotatedString(linkUrl))
        com.vefans.pocket.ui.navigation.VefansClipboardGuard.markHandled(context, linkUrl)
        Toast.makeText(
            context,
            if (post.floorNumber == 1) "已复制帖子链接" else "已复制 #${post.floorNumber} 回复链接",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun handleLinkClick(url: String) {
        if (onOpenForumLink(url)) return
        val targetTid = repository.parser.extractTid(url)
        val targetFid = repository.parser.extractFid(url)
        when {
            targetTid != null && url.contains("viewthread", ignoreCase = true) -> {
                onOpenThread(targetTid, "主题 #$targetTid")
            }
            targetFid != null && url.contains("forumdisplay", ignoreCase = true) -> {
                onOpenBoard(targetFid, "板块 #$targetFid")
            }
            isBilibiliVideoUrl(url) -> {
                activeBilibiliUrl = url
            }
            else -> {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }
        }
    }

    Scaffold(
        containerColor = colors.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                VefansTopBar(
                    title = data?.title?.takeIf { it.isNotBlank() } ?: initialTitle.ifBlank { "主题 #$tid" },
                    subtitle = buildString {
                        data?.forumName?.takeIf { it.isNotBlank() }?.let {
                            append(it.removeSurrounding("「", "」"))
                            append(" · ")
                        }
                        data?.let { append("P${it.currentPage}/${it.totalPages}") }
                    }.takeIf { it.isNotBlank() },
                    onBack = onBack,
                    actions = {
                        Surface(
                            shape = dimens.badgeShape,
                            color = if (authorOnly) colors.primary else colors.surface,
                            border = BorderStroke(dimens.borderWidth, colors.hairline),
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .clickable(enabled = originalAuthor != null) {
                                    load(1, !authorOnly)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = "只看楼主",
                                    tint = if (authorOnly) colors.onPrimary else colors.inkSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "只看楼主",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (authorOnly) colors.onPrimary else colors.inkSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = { showSharePoster = true },
                            enabled = data != null,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Share, "分享为图片", tint = colors.inkPrimary, modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = {
                                jumpInput = currentPage.toString()
                                showJumpDialog = true
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.SwapVert, "跳页", tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                )
                if (data != null) PageFeedback(isLoading, errorMsg) { retryPage?.invoke() }
                PendingPostNotice(draft, repository, isSendingReply) {
                    myReply = it
                    load(currentPage, authorOnly, scrollTop = false, forceRefresh = true)
                }
                val replyId = myReply
                val position = resume
                if (replyId != null || position != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(enabled = !isLoading, onClick = {
                            if (replyId != null) {
                                isLoading = true
                                val request = ++requestNumber
                                scope.launch {
                                    val target = repository.findPostLocation(tid, replyId)
                                    if (request != requestNumber) return@launch
                                    if (target?.first == tid) {
                                        load(target.second, false, forceRefresh = true, destination = replyId)
                                    } else {
                                        isLoading = false
                                        Toast.makeText(context, "暂时找不到回复，请稍后再试", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else if (position != null) {
                                isLoading = true
                                val request = ++requestNumber
                                scope.launch {
                                    val location = repository.findPostLocation(tid, position.pid)
                                    if (request != requestNumber) return@launch
                                    val page = location?.takeIf { it.first == tid }?.second ?: position.page
                                    load(page, false, forceRefresh = true, destination = position.pid, offset = position.offset)
                                }
                            }
                        }) { Text(if (replyId != null) "查看我的回复" else "继续上次阅读 · 第 ${position?.page} 页") }
                        TextButton(onClick = { myReply = null; resume = null }) { Text("关闭") }
                    }
                }
            }
        },
        bottomBar = {
            val detail = data
            if (detail != null && detail.accessDeniedMessage == null &&
                (detail.poll == null || detail.posts.isNotEmpty() || detail.quickReplyAction != null)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .imePadding()
                        .navigationBarsPadding()
                ) {
                    VefansHairline()
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        val activeTargetPost = quotingPost ?: replyingPost
                        val isQuoteMode = quotingPost != null
                        activeTargetPost?.let { tp ->
                            val excerpt = tp.excerpt.replace('\n', ' ').trim().take(60)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceRaised),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .fillMaxHeight()
                                        .background(if (isQuoteMode) colors.primary else colors.inkSecondary)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isQuoteMode) Icons.Outlined.FormatQuote else Icons.AutoMirrored.Outlined.Reply,
                                        contentDescription = null,
                                        tint = if (isQuoteMode) colors.primary else colors.inkSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isQuoteMode) "引用 #${tp.floorNumber} ${tp.author}" else "回复 #${tp.floorNumber} ${tp.author}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isQuoteMode && excerpt.isNotBlank()) {
                                            Text(
                                                text = excerpt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "取消",
                                        tint = colors.inkMuted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable {
                                                if (!isSendingReply) draft.target = null
                                            }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }

                        if (pendingReplyFiles.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                pendingReplyFiles.forEachIndexed { idx, file ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surfaceRaised)
                                            .border(0.75.dp, colors.hairline, RoundedCornerShape(8.dp))
                                            .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (file.isImage && !file.previewUri.isNullOrBlank()) {
                                            AsyncImage(
                                                model = file.previewUri,
                                                contentDescription = file.fileName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                            )
                                        } else {
                                            Icon(Icons.Outlined.AttachFile, null, tint = colors.inkSecondary, modifier = Modifier.size(14.dp))
                                        }
                                        Text(
                                            text = "图${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.inkPrimary
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "移除",
                                            tint = colors.inkMuted,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable(enabled = !isSendingReply) { draft.remove(file) }
                                        )
                                    }
                                }
                            }
                        }

                        // Real Forum Smiley Picker (本地表情 / QQ表情 / 皮揣子猫 / 悠嘻猴)
                        if (showSmileyBar && !isSendingReply) {
                            ForumSmileyPicker(
                                repository = repository,
                                onSelectSmiley = { code ->
                                    replyText = if (replyText.isEmpty() || replyText.endsWith(" ")) {
                                        "$replyText$code"
                                    } else {
                                        "$replyText $code"
                                    }
                                },
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                enabled = !isSendingReply,
                                onClick = { if (!showSmileyBar) keyboard?.hide(); showSmileyBar = !showSmileyBar },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Outlined.EmojiEmotions, "表情", tint = colors.inkSecondary)
                            }
                            IconButton(
                                enabled = !isUploadingAttach && !isSendingReply,
                                onClick = {
                                    if (!isLoggedIn) {
                                        Toast.makeText(context, "请先登录后再上传图片或附件", Toast.LENGTH_SHORT).show()
                                        onOpenLogin()
                                    } else {
                                        filePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                if (isUploadingAttach) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.Image, "插图或附件", tint = colors.inkSecondary)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(colors.surfaceRaised)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (replyText.isEmpty()) {
                                    Text(
                                        text = when {
                                            !isLoggedIn -> "登录后回复"
                                            quotingPost != null -> "引用 ${quotingPost!!.author} 的内容并回复..."
                                            replyingPost != null -> "回复 ${replyingPost!!.author}..."
                                            else -> "写回复..."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    enabled = !isSendingReply,
                                    value = replyText,
                                    onValueChange = { replyText = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                                    cursorBrush = SolidColor(colors.primary),
                                    maxLines = 3,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(replyFocusRequester)
                                )
                            }
                            IconButton(
                                enabled = !draft.pending && (replyText.isNotBlank() || pendingReplyFiles.isNotEmpty()) && !isSendingReply && !isUploadingAttach,
                                onClick = {
                                    if (!isLoggedIn) {
                                        onOpenLogin()
                                        return@IconButton
                                    }
                                    if (isSendingReply || draft.pending) return@IconButton
                                    val fid = data?.fid.orEmpty()
                                    val sentText = replyText
                                    val sentFiles = pendingReplyFiles.toList()
                                    val quote = draft.target?.takeIf { it.quote }
                                    val reply = draft.target?.takeUnless { it.quote }
                                    val track = draft.prepare()
                                    isSendingReply = true
                                    scope.launch {
                                        try {
                                            when (val res = repository.postReply(
                                                fid = fid,
                                                tid = tid,
                                                message = sentText,
                                                quotePid = quote?.pid,
                                                quoteAuthor = quote?.author,
                                                quoteTime = quote?.postTime,
                                                quoteExcerpt = quote?.excerpt,
                                                replyTargetFloor = reply?.floorNumber,
                                                replyTargetAuthor = reply?.author,
                                                pendingFiles = sentFiles, onSubmission = track
                                            )) {
                                                is ActionResult.Success -> {
                                                    showSmileyBar = false
                                                    draft.finishSubmission()
                                                    myReply = res.data.pid
                                                    Toast.makeText(context, res.data.notice.ifBlank { "回复已发送" }, Toast.LENGTH_LONG).show()
                                                    // Auto-refresh current page (unlocks 回复可见 on page 1!)
                                                    load(currentPage, authorOnly, scrollTop = false, forceRefresh = true)
                                                }
                                                is ActionResult.Error -> {
                                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        } finally {
                                            isSendingReply = false
                                        }
                                    }
                                }
                            ) {
                                if (isSendingReply) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = "发送",
                                        tint = if (replyText.isNotBlank()) colors.primary else colors.inkMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && data == null -> PostDetailSkeleton()
                errorMsg != null && data == null -> ErrorStateView(
                    message = errorMsg ?: "加载失败",
                    onRetry = { retryPage?.invoke() }
                )
                data?.accessDeniedMessage != null -> ErrorStateView(
                    message = data!!.accessDeniedMessage!!,
                    onRetry = { retryPage?.invoke() },
                    secondaryActionText = if (!isLoggedIn) "去登录" else null,
                    onSecondaryAction = if (!isLoggedIn) onOpenLogin else null
                )
                data != null -> {
                    val thread = data!!
                    val poll = thread.poll
                    val selection = remember(tid, poll, isLoggedIn) { PollSelection() }
                    val photos = remember(poll) {
                        poll?.intro?.filterIsInstance<PostContentBlock.Image>()?.map { it.originalUrl ?: it.url }.orEmpty() +
                            poll?.options?.flatMap { it.images }.orEmpty()
                    }
                    if (poll != null) PollDialogs(poll, selection, photos) {
                        if (votePending || voteConfirmed || !isLoggedIn || isLoading) return@PollDialogs
                        val answers = selection.checked
                        votePending = true
                        voteError = null
                        scope.launch {
                            try {
                                val result = repository.vote(thread, answers)
                                if (result is ActionResult.Success) {
                                    voteConfirmed = true
                                    selection.checked = emptySet()
                                }
                                if (data?.poll != null) {
                                    load(currentPage, authorOnly, scrollTop = false, forceRefresh = true, voteResult = result)
                                }
                            } finally {
                                votePending = false
                            }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = dimens.screenHorizontalPadding,
                            end = dimens.screenHorizontalPadding,
                            top = 10.dp,
                            bottom = 72.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (poll == null) 10.dp else 0.dp)
                    ) {
                        item(key = "thread_header") {
                            val cleanForum = thread.forumName.removeSurrounding("「", "」")
                            val (tagBg, tagInk) = boardTagColors(cleanForum, colors.isDark)
                            VefansCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(15.dp)
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = thread.title,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = colors.inkPrimary
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (cleanForum.isNotBlank()) {
                                            VefansBadge(
                                                text = cleanForum,
                                                backgroundColor = tagBg,
                                                contentColor = tagInk
                                            )
                                        }
                                        MonoStatText(text = "共 ${thread.totalPages} 页")
                                    }
                                }
                            }
                        }

                        if (poll != null) {
                            pollContent(poll, selection, isLoggedIn, onOpenLogin, ::handleLinkClick, photos,
                                isLoading || votePending, voteConfirmed, voteError) { opener ->
                                PostAuthorHeader(opener, onOpenUserProfile, { sendPm(opener) }, { copyPostLink(opener) })
                            }
                        }
                        items(thread.posts, key = { it.pid }) { post ->
                            if (poll != null) Spacer(Modifier.height(10.dp))
                            PostFloorCard(
                                highlighted = highlighted == post.pid,
                                loadRatings = { repository.loadRatingRecords(tid, post.pid) },
                                post = post,
                                onQuote = {
                                    if (!isSendingReply) draft.target = ReplyTarget.from(post, true)
                                    runCatching { replyFocusRequester.requestFocus() }
                                },
                                onReplyFloor = {
                                    if (!isSendingReply) draft.target = ReplyTarget.from(post, false)
                                    runCatching { replyFocusRequester.requestFocus() }
                                },
                                onMentionAuthor = {
                                    val mention = "@${post.author} "
                                    if (!isSendingReply && !replyText.contains(mention)) {
                                        replyText = if (replyText.isBlank() || replyText.endsWith(" ")) {
                                            replyText + mention
                                        } else {
                                            "$replyText $mention"
                                        }
                                    }
                                    runCatching { replyFocusRequester.requestFocus() }
                                },
                                onImageClick = { imgUrl ->
                                    val found = allThreadImages.indexOf(imgUrl)
                                        .takeIf { it >= 0 }
                                        ?: allThreadOriginalImages.indexOf(imgUrl).coerceAtLeast(0)
                                    val imgs = if (allThreadImages.isNotEmpty()) allThreadImages else listOf(imgUrl)
                                    lightboxState = imgs to found
                                },
                                onLinkClick = ::handleLinkClick,
                                onFocusReply = { requiresLogin ->
                                    if (!isLoggedIn || requiresLogin) {
                                        Toast.makeText(context, "请先登录后查看隐藏内容", Toast.LENGTH_SHORT).show()
                                        onOpenLogin()
                                    } else {
                                        runCatching { replyFocusRequester.requestFocus() }
                                    }
                                },
                                onQuickFillThanks = {
                                    if (!isLoggedIn) {
                                        Toast.makeText(context, "请先登录后回复", Toast.LENGTH_SHORT).show()
                                        onOpenLogin()
                                    } else {
                                        if (!isSendingReply && replyText.isBlank()) replyText = "感谢楼主分享"
                                        runCatching { replyFocusRequester.requestFocus() }
                                        Toast.makeText(context, "请确认回复内容后发送", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onBuyPaid = { buyUrl, priceText ->
                                    if (!isLoggedIn) {
                                        Toast.makeText(context, "请先登录后再购买付费内容", Toast.LENGTH_SHORT).show()
                                        onOpenLogin()
                                    } else {
                                        pendingPurchase = buyUrl to priceText
                                    }
                                },
                                onDownloadAttachment = { attach ->
                                    downloadingAttachment = attach
                                },
                                onRate = {
                                    if (!isLoggedIn) {
                                        Toast.makeText(context, "请先登录后再评分", Toast.LENGTH_SHORT).show()
                                        onOpenLogin()
                                    } else {
                                        ratingPost = post
                                    }
                                },
                                onOpenUserProfile = onOpenUserProfile,
                                onEdit = post.editUrl?.let { { editingPost = post } },
                                onSendPm = { sendPm(post) },
                                onCopyLink = { copyPostLink(post) }
                            )
                        }

                        // Pagination Bar (< 1 2 3 ··· N >)
                        if (thread.totalPages > 1) {
                            item(key = "thread_pagination") {
                                if (poll != null) Spacer(Modifier.height(10.dp))
                                VefansPaginationBar(
                                    currentPage = thread.currentPage,
                                    totalPages = thread.totalPages,
                                    onSelectPage = { target -> load(target, authorOnly) }
                                )
                            }
                        }
                    }

                    val showBackToTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }
                    ScrollToTopButton(
                        visible = showBackToTop,
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 16.dp)
                    )
                }
            }
        }
    }

    // Lightbox dialog
    lightboxState?.let { (imgs, idx) ->
        ImageLightboxDialog(
            images = imgs,
            initialIndex = idx,
            originalUrls = if (imgs === allThreadImages) allThreadOriginalImages else null,
            onDismiss = { lightboxState = null }
        )
    }

    // Jump Page dialog (unified app style)
    if (showJumpDialog) {
        val totalPages = data?.totalPages ?: 1
        VefansJumpPageDialog(
            currentPage = currentPage,
            totalPages = totalPages,
            onDismiss = { showJumpDialog = false },
            onJump = { target ->
                showJumpDialog = false
                load(target, authorOnly)
            }
        )
    }

    // Purchase confirmation dialog
    pendingPurchase?.let { (buyUrl, priceText) ->
        AlertDialog(
            onDismissRequest = { if (!isPurchasing) pendingPurchase = null },
            title = { Text("购买付费内容 / 附件") },
            text = {
                Text("确认使用账户积分/模载币购买该资源（$priceText）吗？购买完成后将自动刷新当前页面解锁内容。")
            },
            confirmButton = {
                VefansPrimaryButton(
                    text = "确认购买",
                    loading = isPurchasing,
                    onClick = {
                        scope.launch {
                            isPurchasing = true
                            when (val res = repository.purchasePaidContent(buyUrl, tid)) {
                                is ActionResult.Success -> {
                                    Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                                    pendingPurchase = null
                                    load(currentPage, authorOnly, scrollTop = false, forceRefresh = true)
                                }
                                is ActionResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                }
                            }
                            isPurchasing = false
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(enabled = !isPurchasing, onClick = { pendingPurchase = null }) {
                    Text("取消")
                }
            }
        )
    }

    // Share thread as PNG poster with embedded QR code
    if (showSharePoster) {
        val currentData = data
        val firstPost = currentData?.poll?.opener ?: currentData?.posts?.firstOrNull()
        val firstImgUrl = firstPost?.blocks?.filterIsInstance<PostContentBlock.Image>()
            ?.firstOrNull()?.let { it.originalUrl ?: it.url }
        val shareUrl = repository.mirrorManager.buildUrl("viewthread.php?tid=$tid")
        ThreadSharePosterDialog(
            data = ThreadSharePosterData(
                tid = tid,
                title = currentData?.title?.ifBlank { initialTitle } ?: initialTitle,
                forumName = currentData?.forumName.orEmpty(),
                author = firstPost?.author.orEmpty(),
                postTime = firstPost?.postTime.orEmpty(),
                coverImageUrl = firstImgUrl,
                shareUrl = shareUrl
            ),
            onDismiss = { showSharePoster = false }
        )
    }

    // Open QQ-style two-way PM chat directly with post author
    pmTargetAuthor?.let { targetAuthor ->
        val avatarCache by repository.avatarCache.collectAsState()
        val currentSession by repository.session.collectAsState()
        val peerPost = data?.poll?.opener?.takeIf { it.author.equals(targetAuthor, ignoreCase = true) }
            ?: data?.posts?.firstOrNull { it.author.equals(targetAuthor, ignoreCase = true) }
        val peerAvatar = peerPost?.avatarUrl?.takeIf { it.isNotBlank() }
            ?: avatarCache[targetAuthor]?.takeIf { it.isNotBlank() }
        PmConversationChatSheet(
            conversation = PmConversation(
                peerName = targetAuthor,
                avatarUrl = peerAvatar,
                fallbackAvatarUrls = emptyList(),
                messages = emptyList()
            ),
            peerAvatarUrl = peerAvatar,
            peerUid = peerPost?.authorUid,
            myName = currentSession?.username.orEmpty().ifBlank { "我" },
            myAvatarUrl = currentSession?.avatarUrl,
            repository = repository,
            autoLoadHistory = true,
            onOpenThread = onOpenThread,
            onOpenForumLink = onOpenForumLink,
            addNavigationBarPadding = true,
            onDismiss = { pmTargetAuthor = null },
            onMessageSent = {}
        )
    }

    // In-app attachment download dialog (uses session cookies & shows live progress)
    downloadingAttachment?.let { targetAttach ->
        AttachmentDownloadDialog(
            attachment = targetAttach,
            repository = repository,
            onDismiss = { downloadingAttachment = null }
        )
    }

    // Edit post / reply dialog (mirrors web Discuz! post.php?action=edit)
    editingPost?.let { targetPost ->
        val editUrl = targetPost.editUrl
        if (!editUrl.isNullOrBlank()) {
            EditPostDialog(
                tid = tid,
                post = targetPost,
                editUrl = editUrl,
                repository = repository,
                onDismiss = { editingPost = null },
                onSaved = {
                    editingPost = null
                    load(currentPage, authorOnly, scrollTop = false, forceRefresh = true)
                }
            )
        }
    }

    // In-app Bilibili mini player dialog
    activeBilibiliUrl?.let { biliUrl ->
        BilibiliPlayerDialog(
            rawUrl = biliUrl,
            onDismiss = { activeBilibiliUrl = null }
        )
    }

    // Post rating dialog (mirrors web Discuz! misc.php?action=rate)
    ratingPost?.let { targetPost ->
        RatePostDialog(
            tid = tid,
            post = targetPost,
            repository = repository,
            onDismiss = { ratingPost = null },
            onRated = {
                ratingPost = null
                load(currentPage, authorOnly, scrollTop = false, forceRefresh = true)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RatePostDialog(
    tid: String,
    post: PostItem,
    repository: VefansRepository,
    onDismiss: () -> Unit,
    onRated: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var loadingForm by remember(post.pid) { mutableStateOf(true) }
    var formState by remember(post.pid) { mutableStateOf<RateFormState?>(null) }
    var loadError by remember(post.pid) { mutableStateOf<String?>(null) }
    val selectedScores = remember(post.pid) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    var reason by remember(post.pid) { mutableStateOf("") }
    var notifyAuthor by remember(post.pid) { mutableStateOf(false) }
    var submitting by remember(post.pid) { mutableStateOf(false) }

    LaunchedEffect(post.pid) {
        loadingForm = true
        loadError = null
        when (val res = repository.fetchRateForm(tid, post.pid)) {
            is ActionResult.Success -> {
                formState = res.data
                notifyAuthor = res.data.notifyDefault
                res.data.creditFields.forEachIndexed { idx, field ->
                    val defaultScore = if (idx == 0) {
                        field.options.firstOrNull { (it.removePrefix("+").toIntOrNull() ?: 0) > 0 }
                            ?: if (field.maxVal >= 1) "+1" else "0"
                    } else "0"
                    selectedScores[field.fieldName] = defaultScore
                }
            }
            is ActionResult.Error -> loadError = res.message
        }
        loadingForm = false
    }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "评分",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary
                )
                Text(
                    text = "#${post.floorNumber} ${post.author}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted
                )
            }
        },
        text = {
            val form = formState
            when {
                loadingForm -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("正在获取评分权限与额度...", style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                    }
                }
                loadError != null -> {
                    Text(
                        text = loadError ?: "获取评分信息失败",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.danger
                    )
                }
                form?.errorMessage != null -> {
                    Text(
                        text = form.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                }
                form != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        form.creditFields.forEach { field ->
                            val curRaw = selectedScores[field.fieldName] ?: "0"
                            val curInt = curRaw.removePrefix("+").toIntOrNull() ?: 0
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceRaised)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = field.creditName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkPrimary
                                    )
                                    val quotaMeta = buildString {
                                        if (field.rangeText.isNotBlank()) append("区间 ${field.rangeText}")
                                        if (field.rangeText.isNotBlank() && field.remainingText.isNotBlank()) append(" · ")
                                        if (field.remainingText.isNotBlank()) append("今日还能评分 ${field.remainingText} 分")
                                    }
                                    if (quotaMeta.isNotBlank()) {
                                        Text(
                                            text = quotaMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.inkMuted
                                        )
                                    }
                                }

                                // Stepper + editable score value
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colors.surface,
                                        border = BorderStroke(0.75.dp, colors.hairline),
                                        modifier = Modifier.clickable(enabled = curInt > field.minVal) {
                                            val next = (curInt - 1).coerceAtLeast(field.minVal)
                                            selectedScores[field.fieldName] = if (next > 0) "+$next" else "$next"
                                        }
                                    ) {
                                        Text(
                                            text = "−",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (curInt > field.minVal) colors.inkPrimary else colors.inkMuted,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }

                                    OutlinedTextField(
                                        value = curRaw,
                                        onValueChange = { raw ->
                                            val cleaned = raw.filterIndexed { i, c ->
                                                c.isDigit() || (i == 0 && (c == '+' || c == '-'))
                                            }.take(5)
                                            selectedScores[field.fieldName] = cleaned
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        textStyle = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            color = when {
                                                curInt > 0 -> colors.warning
                                                curInt < 0 -> colors.danger
                                                else -> colors.inkPrimary
                                            }
                                        ),
                                        modifier = Modifier.width(84.dp)
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colors.surface,
                                        border = BorderStroke(0.75.dp, colors.hairline),
                                        modifier = Modifier.clickable(enabled = curInt < field.maxVal) {
                                            val next = (curInt + 1).coerceAtMost(field.maxVal)
                                            selectedScores[field.fieldName] = if (next > 0) "+$next" else "$next"
                                        }
                                    ) {
                                        Text(
                                            text = "+",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (curInt < field.maxVal) colors.inkPrimary else colors.inkMuted,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                // Quick score chips from server options (or generated from range)
                                val quickOpts = field.options.takeIf { it.isNotEmpty() } ?: buildList {
                                    listOf(1, 5, 10, 20, 50).filter { it in field.minVal..field.maxVal }.forEach { add("+$it") }
                                    if (field.minVal < 0) add("-1")
                                }
                                if (quickOpts.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        quickOpts.take(8).forEach { opt ->
                                            val optInt = opt.removePrefix("+").toIntOrNull()
                                            val active = optInt != null && optInt == curInt
                                            Surface(
                                                shape = RoundedCornerShape(7.dp),
                                                color = if (active) colors.primary else colors.surface,
                                                border = if (active) null else BorderStroke(0.75.dp, colors.hairline),
                                                modifier = Modifier.clickable {
                                                    selectedScores[field.fieldName] = opt
                                                }
                                            ) {
                                                Text(
                                                    text = opt,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = if (active) colors.onPrimary else colors.inkSecondary,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Quick reason chips + custom reason input
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "评分理由",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.inkSecondary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                form.quickReasons.take(8).forEach { preset ->
                                    val selected = reason == preset
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (selected) colors.surfaceRaised else colors.canvas,
                                        border = BorderStroke(
                                            0.75.dp,
                                            if (selected) colors.primary else colors.hairline
                                        ),
                                        modifier = Modifier.clickable { reason = preset }
                                    ) {
                                        Text(
                                            text = preset,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) colors.primary else colors.inkSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = reason,
                                onValueChange = { reason = it },
                                placeholder = { Text("必须输入操作原因（可直接点上方快捷理由）", style = MaterialTheme.typography.bodySmall) },
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { notifyAuthor = !notifyAuthor }
                        ) {
                            Checkbox(
                                checked = notifyAuthor,
                                onCheckedChange = { notifyAuthor = it },
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "发短消息通知作者",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val form = formState
            if (!loadingForm && loadError == null && form != null && form.errorMessage == null) {
                val hasNonZero = selectedScores.values.any { (it.removePrefix("+").toIntOrNull() ?: 0) != 0 }
                VefansPrimaryButton(
                    text = "提交评分",
                    enabled = hasNonZero && reason.isNotBlank() && !submitting,
                    loading = submitting,
                    onClick = {
                        scope.launch {
                            submitting = true
                            when (val res = repository.submitRate(form, selectedScores.toMap(), reason, notifyAuthor)) {
                                is ActionResult.Success -> {
                                    Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                                    onRated()
                                }
                                is ActionResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                }
                            }
                            submitting = false
                        }
                    }
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) {
                Text(if (formState?.errorMessage != null || loadError != null) "知道了" else "取消")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostAuthorHeader(
    post: PostItem,
    onOpenUserProfile: (uid: String?, username: String) -> Unit,
    onSendPm: () -> Unit,
    onCopyLink: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VefansAvatar(
            avatarUrl = post.avatarUrl,
            name = post.author,
            size = 38.dp,
            modifier = Modifier.clickable { onOpenUserProfile(post.authorUid, post.author) }
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = post.author,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clickable { onOpenUserProfile(post.authorUid, post.author) }
                )
                if (post.isAuthor) {
                    VefansBadge(
                        text = "楼主",
                        backgroundColor = colors.stickyBg,
                        contentColor = colors.stickyInk
                    )
                }
                if (post.userGroup.isNotBlank()) {
                    UserGroupBadge(userGroup = post.userGroup)
                }
            }
            Spacer(Modifier.height(2.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val metaStyle = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp)
                Text(
                    text = "#${post.floorNumber}",
                    style = metaStyle.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.primary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                if (post.postTime.isNotBlank()) {
                    Text(
                        text = post.postTime,
                        style = metaStyle,
                        color = colors.inkMuted,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                post.locationTag?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = "· $it",
                        style = metaStyle,
                        color = colors.inkMuted,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
        }
        IconButton(
            onClick = onSendPm,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.MailOutline,
                contentDescription = "发私信",
                tint = colors.inkMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        val copyText = remember(post.blocks) { copyablePostText(post.blocks) }
        if (copyText.isNotBlank()) {
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(copyText))
                    com.vefans.pocket.ui.navigation.VefansClipboardGuard.lastSelfCopiedUrl = copyText
                    if (android.os.Build.VERSION.SDK_INT < 33) {
                        Toast.makeText(context, "已复制本楼正文", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Outlined.ContentCopy, "复制本楼正文", tint = colors.inkMuted, modifier = Modifier.size(18.dp))
            }
        }
        IconButton(
            onClick = onCopyLink,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AttachFile,
                contentDescription = "复制链接",
                tint = colors.inkMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostFloorCard(
    highlighted: Boolean,
    loadRatings: suspend () -> ActionResult<List<PostRatingItem>>,
    post: PostItem,
    onQuote: () -> Unit,
    onReplyFloor: () -> Unit,
    onMentionAuthor: () -> Unit,
    onImageClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onFocusReply: (requiresLogin: Boolean) -> Unit,
    onQuickFillThanks: () -> Unit,
    onBuyPaid: (buyUrl: String, priceText: String) -> Unit,
    onDownloadAttachment: (AttachmentItem) -> Unit,
    onRate: () -> Unit,
    onOpenUserProfile: (uid: String?, username: String) -> Unit,
    onEdit: (() -> Unit)? = null,
    onSendPm: () -> Unit,
    onCopyLink: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val outline = if (highlighted) Modifier.border(2.dp, colors.primary, dimens.cardShape) else Modifier
    VefansCard(modifier = Modifier.fillMaxWidth().then(outline)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PostAuthorHeader(post, onOpenUserProfile, onSendPm, onCopyLink)

            // Desktop Credits, Medals & Verified Mod Info (calm tonal inset strip, no border/shadow)
            val hasDesktopMeta = post.authorStats.isNotEmpty() || post.medals.isNotEmpty() || post.verifiedBadges.isNotEmpty()
            if (hasDesktopMeta) {
                val ctx = LocalContext.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceRaised)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                if (post.authorStats.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        post.authorStats.forEach { (label, value) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(text = label, fontSize = 11.sp, color = colors.inkMuted)
                                MonoStatText(text = value, color = colors.inkSecondary)
                            }
                        }
                    }
                }

                if (post.medals.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(post.medals, key = { it.iconUrl }) { medal ->
                            val req = remember(medal.iconUrl) {
                                ImageRequest.Builder(ctx)
                                    .data(medal.iconUrl)
                                    .size(72, 72)
                                    .precision(Precision.INEXACT)
                                    .build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = medal.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(20.dp)
                                    .clickable {
                                        Toast.makeText(ctx, medal.title, Toast.LENGTH_SHORT).show()
                                    }
                            )
                        }
                    }
                }

                if (post.verifiedBadges.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        post.verifiedBadges.forEach { vb ->
                            VerifiedModBadgeCard(
                                title = vb.title,
                                hasLink = !vb.url.isNullOrBlank(),
                                onClick = {
                                    vb.url?.let(onLinkClick)
                                        ?: Toast.makeText(ctx, vb.title, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Post Body Blocks (preserving full original rich formatting!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenHorizontalPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            post.blocks.forEach { block ->
                when (block) {
                    is PostContentBlock.RichParagraph -> {
                        if (block.isBannerCard && !block.backgroundImageUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
                            ) {
                                val ctx = LocalContext.current
                                val bgReq = remember(block.backgroundImageUrl) {
                                    ImageRequest.Builder(ctx)
                                        .data(block.backgroundImageUrl)
                                        .size(800, 600)
                                        .precision(Precision.INEXACT)
                                        .build()
                                }
                                AsyncImage(
                                    model = bgReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(Color.Black.copy(alpha = 0.52f))
                                )
                                Box(modifier = Modifier.padding(14.dp)) {
                                    RichSpansText(
                                        spans = block.spans,
                                        alignment = block.alignment,
                                        defaultColor = Color.White,
                                        preserveLightColorsOnDarkBg = true,
                                        onLinkClick = onLinkClick
                                    )
                                }
                            }
                        } else {
                            // Split paragraph at any Bilibili video link so the 16:9 inline player appears at the exact original link position
                            val segments = remember(block.spans) {
                                val result = mutableListOf<Any>() // List<RichSpan> or Pair<String, String> (url to label)
                                val buf = mutableListOf<RichSpan>()
                                val seenUrls = mutableSetOf<String>()
                                var i = 0
                                while (i < block.spans.size) {
                                    val sp = block.spans[i]
                                    val biliUrl = sp.linkUrl?.takeIf { isBilibiliVideoUrl(it) }
                                    if (biliUrl != null) {
                                        // Consume consecutive spans belonging to the same Bilibili link
                                        val labelSb = StringBuilder(sp.text)
                                        var j = i + 1
                                        while (j < block.spans.size && block.spans[j].linkUrl == biliUrl) {
                                            labelSb.append(block.spans[j].text)
                                            j++
                                        }
                                        if (buf.isNotEmpty()) {
                                            result.add(buf.toList())
                                            buf.clear()
                                        }
                                        if (seenUrls.add(biliUrl)) {
                                            result.add(biliUrl to labelSb.toString().trim())
                                        }
                                        i = j
                                    } else {
                                        buf.add(sp)
                                        i++
                                    }
                                }
                                if (buf.isNotEmpty()) {
                                    result.add(buf.toList())
                                }
                                result
                            }

                            segments.forEach { seg ->
                                when (seg) {
                                    is List<*> -> {
                                        @Suppress("UNCHECKED_CAST")
                                        val spanList = seg as List<RichSpan>
                                        if (spanList.any { it.text.isNotBlank() || it.smileyUrl != null }) {
                                            RichSpansText(
                                                spans = spanList,
                                                alignment = block.alignment,
                                                defaultColor = colors.inkPrimary,
                                                preserveLightColorsOnDarkBg = false,
                                                onLinkClick = onLinkClick
                                            )
                                        }
                                    }
                                    is Pair<*, *> -> {
                                        val biliUrl = seg.first as String
                                        val biliLabel = seg.second as String
                                        InlineBilibiliPlayerCard(
                                            rawUrl = biliUrl,
                                            linkLabel = biliLabel
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is PostContentBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceRaised)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .background(colors.quoteBar)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FormatQuote,
                                        contentDescription = null,
                                        tint = colors.inkMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = block.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (block.preserveFormatting || block.content.contains('\n')) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clickable {
                                                    clipboard.setText(AnnotatedString(block.content))
                                                    Toast.makeText(context, "已复制引用内容", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = "复制",
                                                tint = colors.inkMuted,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text("复制", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                if (block.preserveFormatting) {
                                    var wrapLines by remember(block.content) {
                                        mutableStateOf(block.content.lines().any { it.trim().length > 65 })
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (wrapLines) {
                                            Text(
                                                text = block.content.lines().joinToString("\n") { it.trim() },
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 12.5.sp,
                                                    lineHeight = 19.sp
                                                ),
                                                color = colors.inkPrimary,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState())
                                            ) {
                                                Text(
                                                    text = block.content,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.5.sp,
                                                        lineHeight = 19.sp
                                                    ),
                                                    color = colors.inkPrimary
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (wrapLines) "切换为原排版横向滚动" else "切换为自动换行",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.inkMuted,
                                            modifier = Modifier
                                                .clickable { wrapLines = !wrapLines }
                                                .padding(vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    RichSpansText(
                                        spans = block.spans,
                                        alignment = TextAlignMode.START,
                                        defaultColor = colors.inkSecondary,
                                        preserveLightColorsOnDarkBg = false,
                                        onLinkClick = onLinkClick
                                    )
                                }
                            }
                        }
                    }

                    is PostContentBlock.CodeBlock -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceRaised)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Code,
                                    contentDescription = null,
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = block.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.inkSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clickable {
                                            clipboard.setText(AnnotatedString(block.code))
                                            Toast.makeText(context, "已复制代码", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "复制代码",
                                        tint = colors.inkSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text("复制", style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
                                }
                            }
                            VefansHairline()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = block.code,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.5.sp,
                                            lineHeight = 19.sp
                                        ),
                                        color = colors.inkPrimary
                                    )
                                }
                            }
                        }
                    }

                    is PostContentBlock.Table -> {
                        val colCount = block.rows.maxOfOrNull { it.size } ?: 0
                        if (colCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(0.75.dp, colors.hairline, RoundedCornerShape(6.dp))
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                SelectionContainer {
                                    Column {
                                        block.rows.forEachIndexed { rowIdx, row ->
                                            Row(
                                                modifier = Modifier
                                                    .background(if (rowIdx == 0) colors.surface else colors.canvas)
                                            ) {
                                                for (c in 0 until colCount) {
                                                    Text(
                                                        text = row.getOrNull(c).orEmpty(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (rowIdx == 0) colors.inkPrimary else colors.inkSecondary,
                                                        modifier = Modifier
                                                            .width(120.dp)
                                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                                    )
                                                }
                                            }
                                            if (rowIdx < block.rows.lastIndex) {
                                                VefansHairline()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is PostContentBlock.Image -> {
                        FastThreadImage(
                            url = block.url,
                            originalUrl = block.originalUrl,
                            caption = block.caption,
                            cornerRadius = 10.dp,
                            onClick = { onImageClick(block.url) }
                        )
                    }

                    is PostContentBlock.HiddenReplyRequired -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceRaised)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .background(colors.primary)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (block.requiresLogin) "登录后查看" else "回复可见",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkPrimary
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = block.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkSecondary
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VefansPrimaryButton(
                                        text = if (block.requiresLogin) "去登录" else "回复查看",
                                        onClick = { onFocusReply(block.requiresLogin) }
                                    )
                                    if (!block.requiresLogin) {
                                        VefansSecondaryButton(
                                            text = "填入感谢语",
                                            onClick = onQuickFillThanks
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is PostContentBlock.UnlockedNotice -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceRaised)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .background(colors.success)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.LockOpen,
                                        contentDescription = null,
                                        tint = colors.success,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "已解锁隐藏内容",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkPrimary
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = block.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkSecondary
                                )
                            }
                        }
                    }

                    is PostContentBlock.PaidContent -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(0.75.dp, colors.warning.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.ShoppingCart, null, tint = colors.warning, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("付费内容 · ${block.priceText}", style = MaterialTheme.typography.titleSmall, color = colors.warning)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(block.message, style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)
                            if (!block.buyUrl.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                VefansPrimaryButton(
                                    text = "购买内容",
                                    onClick = { onBuyPaid(block.buyUrl, block.priceText) }
                                )
                            }
                        }
                    }

                    is PostContentBlock.Attachment -> {
                        AttachmentDownloadCard(
                            attach = block.item,
                            onBuyPaid = onBuyPaid,
                            onImageClick = onImageClick,
                            onDownloadAttachment = onDownloadAttachment
                        )
                    }

                    is PostContentBlock.Divider -> {
                        if (block.label != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
                                VefansBadge(block.label, colors.surface, colors.success)
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
                            }
                        } else {
                            VefansHairline()
                        }
                    }
                }
            }

            // Last edit stamp (clean structured metadata line)
            post.lastEditInfo?.takeIf { it.isNotBlank() }?.let { editText ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = editText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                }
            }

            // Ratings / Score Awards Section (flat surface + hairline)
            if (post.ratings.isNotEmpty() || post.hasRatingLink) {
                var ratingsExpanded by remember(post) { mutableStateOf(false) }
                var full by remember(post) { mutableStateOf<List<PostRatingItem>?>(null) }
                var loading by remember(post) { mutableStateOf(false) }
                val ratings = full ?: post.ratings
                LaunchedEffect(post, loading) {
                    if (!loading) return@LaunchedEffect
                    when (val result = loadRatings()) {
                        is ActionResult.Success -> {
                            full = result.data
                            ratingsExpanded = true
                        }
                        is ActionResult.Error -> Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                    }
                    loading = false
                }
                val visibleRatings = if (ratingsExpanded || ratings.size <= 5) {
                    ratings
                } else {
                    ratings.take(5)
                }
                val scoreSummary = remember(ratings) {
                    ratings
                        .groupBy { it.creditName }
                        .entries
                        .mapNotNull { (name, list) ->
                            val sum = list.sumOf { it.scoreDelta.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO }.stripTrailingZeros().toPlainString()
                            if (sum == "0") null else "$name ${if (!sum.startsWith("-")) "+$sum" else "$sum"}"
                        }
                        .joinToString(" · ")
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceRaised)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !loading, onClickLabel = "查看完整评分记录") {
                                if (full != null && ratings.size > 5) {
                                    ratingsExpanded = !ratingsExpanded
                                } else {
                                    loading = true
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ThumbUp,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                loading -> "正在加载评分…"
                                ratings.isEmpty() -> "查看评分记录"
                                else -> "评分 (${ratings.size})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        if (scoreSummary.isNotBlank()) {
                            MonoStatText(text = scoreSummary, color = colors.warning)
                        }
                    }
                    VefansHairline()
                    visibleRatings.forEachIndexed { idx, rating ->
                        val isNegative = rating.scoreDelta.startsWith("-")
                        val profile = Modifier.clickable(enabled = !rating.raterUid.isNullOrBlank()) {
                            onOpenUserProfile(rating.raterUid, rating.rater)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            VefansAvatar(
                                avatarUrl = rating.avatarUrl,
                                name = rating.rater,
                                modifier = profile,
                                size = 22.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = rating.rater,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = profile.weight(1f, fill = false)
                                    )
                                    MonoStatText(
                                        text = "${rating.creditName} ${rating.scoreDelta}",
                                        color = if (isNegative) colors.danger else colors.warning
                                    )
                                }
                                if (rating.reason.isNotBlank() || rating.time.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = rating.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (rating.time.isNotBlank()) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = rating.time,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.inkMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (idx < visibleRatings.lastIndex) {
                            VefansHairline(modifier = Modifier.padding(horizontal = 12.dp))
                        }
                    }
                    if (ratings.size > 5) {
                        VefansHairline()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { ratingsExpanded = !ratingsExpanded }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (ratingsExpanded) "收起评分" else "展开其余 ${ratings.size - 5} 条评分",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted
                            )
                        }
                    }
                }
            }

            // Distinct File Attachments Section (white bordered cards to contrast clearly against gray Ratings box)
            if (post.attachments.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "附件 (${post.attachments.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.inkMuted
                        )
                    }
                    post.attachments.forEach { attach ->
                        AttachmentDownloadCard(
                            attach = attach,
                            onBuyPaid = onBuyPaid,
                            onImageClick = onImageClick,
                            onDownloadAttachment = onDownloadAttachment
                        )
                    }
                }
            }

            post.deviceTag?.takeIf { it.isNotBlank() }?.let { dev ->
                Text(
                    text = dev,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted
                )
            }

            // Clear per-floor action bar: 编辑(if permitted) / 评分 / @TA / 引用 / 回复
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(if (onEdit != null) 6.dp else 10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onEdit != null) {
                    FloorActionButton(
                        icon = Icons.Outlined.Edit,
                        label = "编辑",
                        onClick = onEdit
                    )
                }
                FloorActionButton(
                    icon = Icons.Outlined.ThumbUp,
                    label = "评分",
                    onClick = onRate
                )
                FloorActionButton(
                    icon = Icons.Outlined.AlternateEmail,
                    label = "@TA",
                    onClick = onMentionAuthor
                )
                FloorActionButton(
                    icon = Icons.Outlined.FormatQuote,
                    label = "引用",
                    onClick = onQuote
                )
                FloorActionButton(
                    icon = Icons.AutoMirrored.Outlined.Reply,
                    label = "回复",
                    onClick = onReplyFloor
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun FloorActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colors.inkSecondary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun RichSpansText(
    spans: List<RichSpan>,
    alignment: TextAlignMode,
    defaultColor: Color,
    preserveLightColorsOnDarkBg: Boolean,
    onLinkClick: (String) -> Unit
) {
    val colors = VefansTheme.colors
    val baseStyle = MaterialTheme.typography.bodyLarge
    val baseFontSizeSp = baseStyle.fontSize.value
    val context = LocalContext.current

    val inlineContentMap = remember(spans) {
        val map = mutableMapOf<String, InlineTextContent>()
        spans.forEachIndexed { idx, s ->
            if (!s.smileyUrl.isNullOrBlank()) {
                val id = "smiley_$idx"
                map[id] = InlineTextContent(
                    placeholder = Placeholder(
                        width = 22.sp,
                        height = 22.sp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                    )
                ) {
                    val req = remember(s.smileyUrl) {
                        ImageRequest.Builder(context)
                            .data(s.smileyUrl)
                            .size(64, 64)
                            .precision(Precision.INEXACT)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = "表情",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        map
    }

    val annotated: AnnotatedString = remember(spans, defaultColor, colors.isDark, baseFontSizeSp, preserveLightColorsOnDarkBg) {
        buildAnnotatedString {
            spans.forEachIndexed { idx, span ->
                if (!span.smileyUrl.isNullOrBlank()) {
                    appendInlineContent("smiley_$idx", "[表情]")
                } else if (span.text.isNotEmpty()) {
                    val resolvedColor = resolveReadableColor(
                        hex = span.colorHex,
                        fallback = if (span.linkUrl != null) colors.link else defaultColor,
                        isDarkSurface = colors.isDark || preserveLightColorsOnDarkBg
                    )
                    val decorations = buildList {
                        if (span.underline || span.linkUrl != null) add(TextDecoration.Underline)
                        if (span.strikethrough) add(TextDecoration.LineThrough)
                    }
                    val decoration = when (decorations.size) {
                        0 -> null
                        1 -> decorations[0]
                        else -> TextDecoration.combine(decorations)
                    }
                    val spanStyle = SpanStyle(
                        color = resolvedColor,
                        fontWeight = if (span.bold) FontWeight.Bold else null,
                        fontStyle = if (span.italic) FontStyle.Italic else null,
                        textDecoration = decoration,
                        fontSize = if (span.fontScale != 1.0f) (baseFontSizeSp * span.fontScale).sp else baseStyle.fontSize
                    )
                    val url = span.linkUrl
                    if (url != null) {
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = url,
                                styles = TextLinkStyles(style = spanStyle),
                                linkInteractionListener = { onLinkClick(url) }
                            )
                        ) {
                            append(span.text)
                        }
                    } else {
                        withStyle(spanStyle) {
                            append(span.text)
                        }
                    }
                }
            }
        }
    }

    val textAlign = when (alignment) {
        TextAlignMode.START -> TextAlign.Start
        TextAlignMode.CENTER -> TextAlign.Center
        TextAlignMode.END -> TextAlign.End
    }

    SelectionContainer {
        Text(
            text = annotated,
            inlineContent = inlineContentMap,
            style = baseStyle.copy(textAlign = textAlign),
            color = defaultColor,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun resolveReadableColor(hex: String?, fallback: Color, isDarkSurface: Boolean): Color {
    if (hex.isNullOrBlank()) return fallback
    val parsed = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() ?: return fallback
    val lum = 0.299f * parsed.red + 0.587f * parsed.green + 0.114f * parsed.blue
    return when {
        !isDarkSurface && lum > 0.84f -> fallback
        isDarkSurface && lum < 0.18f -> fallback
        else -> parsed
    }
}

@Composable
internal fun FastThreadImage(
    url: String,
    originalUrl: String? = null,
    caption: String?,
    cornerRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    var retryKey by remember(url, originalUrl) { mutableIntStateOf(0) }
    val targetOriginal = remember(url, originalUrl) {
        originalUrl?.takeIf { it.isNotBlank() } ?: url
    }
    // Stage 1: fast compressed preview (server thumb when available, 640px RGB_565)
    // Stage 2: seamless background upgrade to crisp original keeping stage-1 bitmap as placeholder
    var thumbLoadedKey by remember(url, originalUrl, retryKey) {
        mutableStateOf<coil.memory.MemoryCache.Key?>(null)
    }
    var upgradeToOriginal by remember(url, originalUrl, retryKey) { mutableStateOf(false) }

    val request = remember(url, targetOriginal, retryKey, upgradeToOriginal, thumbLoadedKey) {
        if (!upgradeToOriginal) {
            ImageRequest.Builder(context)
                .data(url)
                .size(640, 640)
                .precision(Precision.INEXACT)
                .allowRgb565(true)
                .crossfade(120)
                .build()
        } else {
            ImageRequest.Builder(context)
                .data(targetOriginal)
                .size(1600, 1600)
                .precision(Precision.INEXACT)
                .apply {
                    thumbLoadedKey?.let { placeholderMemoryCacheKey(it) }
                }
                .build()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = caption ?: "帖子图片",
            contentScale = ContentScale.FillWidth,
            onSuccess = { state ->
                if (!upgradeToOriginal) {
                    thumbLoadedKey = state.result.memoryCacheKey
                    upgradeToOriginal = true
                }
            },
            onError = {
                // If original upgrade fails, stay cleanly on the already-loaded compressed preview
                if (upgradeToOriginal && thumbLoadedKey != null) {
                    upgradeToOriginal = false
                }
            },
            loading = {
                if (thumbLoadedKey != null) {
                    SubcomposeAsyncImageContent()
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(cornerRadius))
                            .background(colors.surfaceRaised),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.inkMuted
                            )
                            Text("图片加载中...", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                        }
                    }
                }
            },
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(cornerRadius))
                        .background(colors.surfaceRaised)
                        .clickable { retryKey += 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.BrokenImage, null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        Text("图片加载失败，点击重试", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = 460.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .background(colors.surface)
                .clickable(onClick = onClick)
        )
        if (!caption.isNullOrBlank()) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AttachmentDownloadCard(
    attach: AttachmentItem,
    onBuyPaid: (buyUrl: String, priceText: String) -> Unit,
    onImageClick: (String) -> Unit,
    onDownloadAttachment: (AttachmentItem) -> Unit
) {
    val colors = VefansTheme.colors
    val accentColor = if (attach.needsPurchase) colors.warning else colors.primary
    val ext = remember(attach.fileName) {
        attach.fileName.substringAfterLast('.', "")
            .trim()
            .uppercase()
            .takeIf { it.length in 2..4 && it.all { ch -> ch.isLetterOrDigit() } }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (attach.needsPurchase && !attach.buyUrl.isNullOrBlank()) {
                    onBuyPaid(attach.buyUrl, attach.priceText ?: "付费附件")
                } else if (attach.isImage) {
                    onImageClick(attach.downloadUrl)
                } else {
                    onDownloadAttachment(attach)
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = if (colors.isDark) 0.22f else 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (ext != null) {
                        Text(
                            text = ext,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            maxLines = 1
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = attach.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = listOfNotNull(
                        attach.sizeText.takeIf { it.isNotBlank() },
                        attach.downloadsText.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        MonoStatText(text = metaLine, color = colors.inkMuted)
                    }
                    attach.priceText?.takeIf { it.isNotBlank() }?.let { price ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.warning.copy(alpha = if (colors.isDark) 0.2f else 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "售价 $price",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.warning
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (attach.needsPurchase) Icons.Outlined.ShoppingCart else Icons.Outlined.Download,
                            contentDescription = if (attach.needsPurchase) "购买" else "下载",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (attach.needsPurchase) "购买" else "下载",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPostDialog(
    tid: String,
    post: PostItem,
    editUrl: String,
    repository: VefansRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loadingForm by remember(post.pid) { mutableStateOf(true) }
    var loadError by remember(post.pid) { mutableStateOf<String?>(null) }
    var formState by remember(post.pid) { mutableStateOf<EditPostFormState?>(null) }
    var subjectText by remember(post.pid) { mutableStateOf("") }
    val editorState = rememberWysiwygEditorState(post.pid, "")
    var showSmileyPicker by remember(post.pid) { mutableStateOf(false) }
    var isPreviewMode by remember(post.pid) { mutableStateOf(false) }
    var submitting by remember(post.pid) { mutableStateOf(false) }

    val serverAttachments = remember(post, formState) {
        buildMap {
            post.attachments.forEach { put(it.aid, it) }
            post.blocks.filterIsInstance<PostContentBlock.Attachment>().forEach { put(it.item.aid, it.item) }
            post.blocks.filterIsInstance<PostContentBlock.Image>().forEach { img ->
                val url = img.originalUrl ?: img.url
                val aid = Regex("""[?&]aid=(\d+)""").find(url)?.groupValues?.get(1)
                if (aid != null && !containsKey(aid)) {
                    put(
                        aid,
                        AttachmentItem(
                            aid = aid,
                            fileName = img.caption.orEmpty().ifBlank { "图片 #$aid" },
                            downloadUrl = url,
                            previewImageUrl = img.url,
                            isImage = true
                        )
                    )
                }
            }
            formState?.existingAttachments?.forEach { existing ->
                val prev = get(existing.aid)
                if (prev == null) {
                    put(existing.aid, existing)
                } else if (prev.previewImageUrl.isNullOrBlank() && !existing.previewImageUrl.isNullOrBlank()) {
                    put(existing.aid, prev.copy(previewImageUrl = existing.previewImageUrl))
                }
            }
        }
    }
    val resolveAttachUrl: (String) -> String = remember(repository) {
        { aid -> repository.mirrorManager.buildUrl("attachment.php?aid=$aid&noupdate=yes") }
    }

    val editDraft = rememberPostDraft(repository, "edit:$tid:" + post.pid)
    var initialBody by remember(post.pid) { mutableStateOf("") }
    var discard by remember { mutableStateOf(false) }
    var retryForm by remember { mutableIntStateOf(0) }
    LaunchedEffect(post.pid, editUrl, retryForm) {
        loadingForm = true
        loadError = null
        when (val res = repository.loadEditPostForm(editUrl, tid, post.pid, post.floorNumber == 1)) {
            is ActionResult.Success -> {
                formState = res.data
                subjectText = res.data.subject
                val merged = buildMap {
                    post.attachments.forEach { put(it.aid, it) }
                    post.blocks.filterIsInstance<PostContentBlock.Attachment>().forEach { put(it.item.aid, it.item) }
                    post.blocks.filterIsInstance<PostContentBlock.Image>().forEach { img ->
                        val url = img.originalUrl ?: img.url
                        val aid = Regex("""[?&]aid=(\d+)""").find(url)?.groupValues?.get(1)
                        if (aid != null && !containsKey(aid)) {
                            put(
                                aid,
                                AttachmentItem(
                                    aid = aid,
                                    fileName = img.caption.orEmpty().ifBlank { "图片 #$aid" },
                                    downloadUrl = url,
                                    previewImageUrl = img.url,
                                    isImage = true
                                )
                            )
                        }
                    }
                    res.data.existingAttachments.forEach { existing ->
                        if (!containsKey(existing.aid)) put(existing.aid, existing)
                    }
                }
                editorState.resetFromBbcode(
                    rawBbcode = res.data.message,
                    serverAttachments = merged,
                    resolveAttachUrl = resolveAttachUrl
                )
                initialBody = editorState.toBbcode()
                if (editDraft.type == "edited") {
                    subjectText = editDraft.subject
                    editorState.resetFromBbcode(rawBbcode = editDraft.body, serverAttachments = merged,
                        resolveAttachUrl = resolveAttachUrl)
                    Toast.makeText(context, "已恢复本地修改，请核对后保存", Toast.LENGTH_LONG).show()
                }
            }
            is ActionResult.Error -> {
                loadError = res.message
            }
        }
        loadingForm = false
    }

    val dimens = VefansTheme.dimens
    val form = formState
    val canSave = !loadingForm && loadError == null && form != null && form.errorMessage == null
    val currentBbcode = editorState.toBbcode()
    fun closeEditor() {
        when {
            submitting -> return
            isPreviewMode -> isPreviewMode = false
            canSave && (currentBbcode != initialBody || subjectText != form?.subject) -> discard = true
            else -> onDismiss()
        }
    }
    if (canSave) {
        androidx.compose.runtime.SideEffect {
            val changed = currentBbcode != initialBody || subjectText != form?.subject
            editDraft.type = if (changed) "edited" else null
            editDraft.body = if (changed) currentBbcode else ""
            editDraft.subject = if (changed) subjectText else ""
        }
    }
    if (discard) DiscardChangesDialog({ discard = false }) {
        editDraft.clear()
        onDismiss()
    }
    Dialog(
        onDismissRequest = ::closeEditor,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .imePadding()
                .navigationBarsPadding()
        ) {
            VefansTopBar(
                title = when {
                    isPreviewMode -> "编辑预览"
                    post.floorNumber == 1 -> "编辑主帖"
                    else -> "编辑 #${post.floorNumber} 回复"
                },
                subtitle = "保留原帖格式与附件标记",
                onBack = ::closeEditor,
                actions = {
                    if (canSave) {
                        IconButton(
                            onClick = { isPreviewMode = !isPreviewMode },
                            enabled = !submitting
                        ) {
                            Icon(
                                imageVector = if (isPreviewMode) Icons.Outlined.Edit else Icons.Outlined.Visibility,
                                contentDescription = if (isPreviewMode) "返回编辑" else "预览帖子",
                                tint = if (isPreviewMode) colors.primary else colors.inkPrimary
                            )
                        }
                        VefansPrimaryButton(
                            text = "保存",
                            loading = submitting,
                            enabled = currentBbcode.isNotBlank() && (!form.isFirstPost || subjectText.isNotBlank()),
                            onClick = {
                                scope.launch {
                                    submitting = true
                                    when (val res = repository.submitEditPost(form, subjectText, editorState.toBbcode())) {
                                        is ActionResult.Success -> {
                                            Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                                            editDraft.clear()
                                            onSaved()
                                        }
                                        is ActionResult.Error -> {
                                            Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    submitting = false
                                }
                            },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
            )

            when {
                loadingForm -> LoadingStateView("正在加载原文...")
                loadError != null -> ErrorStateView(
                    message = loadError ?: "加载编辑内容失败",
                    onRetry = { retryForm++ }
                )
                form?.errorMessage != null -> ErrorStateView(
                    message = form.errorMessage,
                    onRetry = { retryForm++ }
                )
                form != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(dimens.screenHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isPreviewMode) {
                            PostPreviewContent(
                                subject = if (form.isFirstPost) subjectText else "",
                                body = currentBbcode,
                                serverAttachments = serverAttachments,
                                resolveAttachUrl = resolveAttachUrl
                            )
                            TextButton(
                                onClick = { isPreviewMode = false },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("返回继续编辑", color = colors.primary)
                            }
                        } else {
                            if (form.isFirstPost) {
                                OutlinedTextField(
                                    value = subjectText,
                                    onValueChange = { subjectText = it },
                                    label = { Text("主题标题") },
                                    singleLine = true,
                                    enabled = !submitting,
                                    shape = dimens.cardShape,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = colors.surface,
                                        unfocusedContainerColor = colors.surface,
                                        focusedBorderColor = colors.primary,
                                        unfocusedBorderColor = colors.hairline,
                                        focusedTextColor = colors.inkPrimary,
                                        unfocusedTextColor = colors.inkPrimary
                                    )
                                )
                            }
                            WysiwygToolbar(
                                state = editorState,
                                enabled = !submitting,
                                showSmileyPicker = showSmileyPicker,
                                onToggleSmileyPicker = { showSmileyPicker = !showSmileyPicker },
                                canUpload = false
                            )
                            if (showSmileyPicker) {
                                ForumSmileyPicker(
                                    repository = repository,
                                    onSelectSmiley = { code ->
                                        editorState.insertStyledTextAtCursor(" $code ")
                                    }
                                )
                            }
                            WysiwygEditorCanvas(
                                state = editorState,
                                pendingFiles = emptyList(),
                                enabled = !submitting,
                                placeholder = "输入正文内容...",
                                minHeightDp = 300
                            )
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentDownloadDialog(
    attachment: AttachmentItem,
    repository: VefansRepository,
    onDismiss: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current

    var retryKey by remember(attachment.aid) { mutableIntStateOf(0) }
    var isDownloading by remember(attachment.aid) { mutableStateOf(true) }
    var downloadedBytes by remember(attachment.aid) { mutableLongStateOf(0L) }
    var totalBytes by remember(attachment.aid) { mutableLongStateOf(-1L) }
    var completed by remember(attachment.aid) { mutableStateOf<VefansRepository.DownloadedAttachmentResult?>(null) }
    var errorMsg by remember(attachment.aid) { mutableStateOf<String?>(null) }

    LaunchedEffect(attachment.aid, retryKey) {
        isDownloading = true
        errorMsg = null
        completed = null
        downloadedBytes = 0L
        totalBytes = -1L
        when (
            val res = repository.downloadAttachmentInApp(attachment) { dl, total ->
                downloadedBytes = dl
                if (total > 0L) totalBytes = total
            }
        ) {
            is ActionResult.Success -> completed = res.data
            is ActionResult.Error -> errorMsg = res.message
        }
        isDownloading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = when {
                        completed != null -> "下载完成"
                        errorMsg != null -> "下载失败"
                        else -> "正在下载附件"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary
                )
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isDownloading -> {
                        if (totalBytes > 0L) {
                            val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MonoStatText(
                                    text = "${AppUpdateManager.formatBytes(downloadedBytes)} / ${AppUpdateManager.formatBytes(totalBytes)}",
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
                                text = "已下载 ${AppUpdateManager.formatBytes(downloadedBytes)}",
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
                    completed != null -> {
                        val done = completed!!
                        Text(
                            text = "已保存至 ${done.displayPath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary
                        )
                        if (done.sizeBytes > 0L) {
                            MonoStatText(
                                text = "文件大小 ${AppUpdateManager.formatBytes(done.sizeBytes)}",
                                color = colors.inkMuted
                            )
                        }
                    }
                    errorMsg != null -> {
                        Text(
                            text = errorMsg ?: "下载失败",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.danger
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                isDownloading -> {
                    VefansSecondaryButton(
                        text = "取消下载",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                completed != null -> {
                    val done = completed!!
                    val isApk = done.fileName.endsWith(".apk", ignoreCase = true)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VefansSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )
                        VefansPrimaryButton(
                            text = if (isApk) "立即安装" else "打开文件",
                            onClick = {
                                runCatching {
                                    val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(done.openUri, done.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(openIntent)
                                    onDismiss()
                                }.onFailure {
                                    Toast.makeText(context, "未找到可打开此文件的应用，已保存在下载目录", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VefansSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )
                        VefansPrimaryButton(
                            text = "重试",
                            onClick = { retryKey++ },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    )
}

internal fun copyablePostText(blocks: List<PostContentBlock>): String =
    blocks.mapNotNull { block ->
        when (block) {
            is PostContentBlock.RichParagraph -> block.plainText
            is PostContentBlock.Quote -> listOf(block.title, block.content).filter { it.isNotBlank() }.joinToString("\n")
            is PostContentBlock.CodeBlock -> block.code
            is PostContentBlock.Table -> block.rows.joinToString("\n") { it.joinToString("\t") }
            is PostContentBlock.Image -> block.caption
            else -> null
        }?.takeIf { it.isNotBlank() }
    }.joinToString("\n\n")
