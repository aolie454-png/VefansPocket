package com.vefans.pocket.ui.screens.post

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.NewThreadFormMeta
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.ForumSmileyPicker
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateThreadScreen(
    fid: String,
    initialForumName: String,
    repository: VefansRepository,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onThreadCreated: (tid: String?) -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var formMeta by remember { mutableStateOf<NewThreadFormMeta?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    val draft = rememberPostDraft(repository, "topic:$fid")
    var subject by draft::subject
    var selectedTypeId by draft::type
    val pendingFiles = draft.files
    val editorState = rememberWysiwygEditorState(draft, draft.body, pendingFiles.toList())

    fun syncDraftBody() {
        draft.body = editorState.toBbcode(pendingFiles.toList())
    }

    LaunchedEffect(editorState.blocks.toList(), pendingFiles.toList()) {
        syncDraftBody()
    }

    var showSmileyPicker by remember { mutableStateOf(false) }
    var isPreviewMode by remember { mutableStateOf(false) }
    var showAdvancedOptions by remember { mutableStateOf(false) }
    var editingAttachment by remember { mutableStateOf<PendingUploadFile?>(null) }
    val isUploading = draft.loading
    var isPublishing by remember { mutableStateOf(false) }

    fun closeEditor() {
        if (isPublishing || isUploading) return
        if (isPreviewMode) isPreviewMode = false else {
            syncDraftBody()
            onBack()
        }
    }
    BackHandler { closeEditor() }

    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(fid, isLoggedIn, draft, draft.pollEnabled, retry) {
        formMeta = null
        if (!isLoggedIn) {
            isLoading = false
            loadError = "发表新主题需要先登录模载账号"
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        when (val res = repository.fetchNewThreadForm(fid, draft.pollEnabled)) {
            is ActionResult.Success -> {
                formMeta = res.data
                if (res.data.typeOptions.none { it.typeId == selectedTypeId }) {
                    selectedTypeId = res.data.typeOptions.firstOrNull()?.typeId
                }
            }
            is ActionResult.Error -> loadError = res.message
        }
        isLoading = false
    }

    val queueUris = rememberQueueUploads(repository, draft) { staged ->
        if (staged.isImage && !draft.pollEnabled) {
            editorState.insertBlockAfterFocused(EditorBlock.LocalAttachment(fileId = staged.id))
            syncDraftBody()
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)) { uris ->
        queueUris(uris)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { queueUris(listOf(it)) }
    }

    val currentBbcode = editorState.toBbcode(if (draft.pollEnabled) emptyList() else pendingFiles.toList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding()
            .navigationBarsPadding()
    ) {
        VefansTopBar(
            title = if (isPreviewMode) "发帖预览" else "发表新主题",
            subtitle = (formMeta?.forumName ?: initialForumName).removeSurrounding("「", "」"),
            onBack = {
                closeEditor()
            },
            actions = {
                if (formMeta != null && !isLoading && (formMeta?.pollFields != null) == draft.pollEnabled) {
                    if (isPreviewMode) TextButton(enabled = !isPublishing, onClick = { isPreviewMode = false }) {
                        Text("编辑")
                    }
                    else VefansPrimaryButton(
                        text = "预览",
                        enabled = !isPublishing && !isUploading,
                        onClick = { syncDraftBody(); isPreviewMode = true },
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }
        )

        PendingPostNotice(draft, repository, isPublishing) {
            editorState.resetFromBbcode("")
            onThreadCreated(it)
        }
        when {
            isLoading -> LoadingStateView("正在准备发帖表单...")
            loadError != null -> ErrorStateView(
                message = loadError!!,
                onRetry = { if (!isLoggedIn) onOpenLogin() else retry++ },
                secondaryActionText = when {
                    !isLoggedIn -> "去登录"
                    draft.pollEnabled -> "返回普通主题"
                    else -> null
                },
                onSecondaryAction = if (!isLoggedIn) onOpenLogin else if (draft.pollEnabled) {
                    { draft.pollEnabled = false }
                } else null
            )
            formMeta != null -> {
                val meta = formMeta!!
                if (isPreviewMode) {
                    val selectedTypeName = meta.typeOptions.firstOrNull { it.typeId == selectedTypeId }?.name
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(dimens.screenHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PostPreviewContent(
                            subject = subject,
                            body = currentBbcode,
                            typeName = selectedTypeName,
                            pendingFiles = if (draft.pollEnabled) emptyList() else pendingFiles.toList(),
                            options = draft.postOptions,
                            pollDraft = draft.poll.takeIf { draft.pollEnabled }
                        )
                        if (subject.isBlank() || currentBbcode.isBlank()) {
                            Text("请返回编辑，补全标题和正文。", color = colors.inkSecondary)
                        }
                        VefansPrimaryButton(
                            text = "确认发布",
                            loading = isPublishing,
                            enabled = !isPublishing && !isUploading && !draft.pending && subject.isNotBlank() && currentBbcode.isNotBlank(),
                            onClick = {
                                val meta = formMeta ?: return@VefansPrimaryButton
                                val poll = draft.poll.takeIf { draft.pollEnabled }
                                if ((meta.pollFields != null) != (poll != null) || isPublishing || draft.pending) return@VefansPrimaryButton
                                val submitFiles = if (draft.pollEnabled) emptyList() else pendingFiles.toList()
                                val submitMessage = editorState.toBbcode(submitFiles)
                                syncDraftBody()
                                val track = draft.prepare()
                                isPublishing = true
                                scope.launch {
                                    try {
                                        when (val res = repository.createNewThread(
                                            meta = meta,
                                            poll = poll,
                                            subject = subject,
                                            message = submitMessage,
                                            typeId = selectedTypeId,
                                            pendingFiles = submitFiles,
                                            options = draft.postOptions,
                                            onSubmission = track
                                        )) {
                                            is ActionResult.Success -> {
                                                Toast.makeText(context, res.message ?: "发布成功", Toast.LENGTH_LONG).show()
                                                syncDraftBody()
                                                if (draft.finishSubmission()) {
                                                    editorState.resetFromBbcode("")
                                                    onThreadCreated(res.data)
                                                }
                                            }
                                            is ActionResult.Error -> {
                                                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    } finally { isPublishing = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            enabled = !isPublishing,
                            onClick = { isPreviewMode = false },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("返回继续编辑", color = colors.primary)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(dimens.screenHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("发起投票", Modifier.weight(1f), color = colors.inkPrimary)
                            Switch(
                                checked = draft.pollEnabled,
                                enabled = !isPublishing,
                                onCheckedChange = { draft.pollEnabled = it }
                            )
                        }
                        meta.pollFields?.let { fields ->
                            val poll = draft.poll
                            OutlinedTextField(
                                value = poll.text,
                                onValueChange = { draft.poll = draft.poll.copy(text = it) },
                                label = { Text("投票选项，每行一项") },
                                supportingText = {
                                    val count = poll.text.lineSequence().count { it.isNotBlank() }
                                    Text("已填写 $count 项，至少 2 项" + (fields.limit?.let { "，最多 $it 项" } ?: ""))
                                },
                                minLines = 3,
                                enabled = !isPublishing,
                                modifier = Modifier.fillMaxWidth()
                            )
                            val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)
                            if (fields.hasMaxChoices) {
                                OutlinedTextField(
                                    value = poll.choices,
                                    onValueChange = { draft.poll = draft.poll.copy(choices = it.filter(Char::isDigit)) },
                                    label = { Text("每人最多可选（1 为单选）") },
                                    keyboardOptions = numbers,
                                    singleLine = true,
                                    enabled = !isPublishing,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (fields.hasExpiration) {
                                OutlinedTextField(
                                    value = poll.days,
                                    onValueChange = { draft.poll = draft.poll.copy(days = it.filter(Char::isDigit)) },
                                    label = { Text("投票天数（0 为不限期）") },
                                    keyboardOptions = numbers,
                                    singleLine = true,
                                    enabled = !isPublishing,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (fields.visiblePollName != null) {
                                OptionCheckboxRow(
                                    label = "提交投票后结果才可见",
                                    checked = poll.visiblePoll,
                                    enabled = !isPublishing,
                                    onCheckedChange = { draft.poll = draft.poll.copy(visiblePoll = it) }
                                )
                            }
                        }

                        if (meta.typeOptions.isNotEmpty()) {
                            Text("主题分类", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(meta.typeOptions, key = { it.typeId }) { opt ->
                                    val selected = selectedTypeId == opt.typeId
                                    Surface(
                                        shape = dimens.buttonShape,
                                        color = if (selected) colors.primary else colors.surface,
                                        border = if (selected) null else BorderStroke(dimens.borderWidth, colors.hairline),
                                        modifier = Modifier.clickable(enabled = !isPublishing) { selectedTypeId = opt.typeId }
                                    ) {
                                        Text(
                                            text = opt.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) colors.onPrimary else colors.inkPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.hairline
                        )

                        OutlinedTextField(
                            enabled = !isPublishing,
                            value = subject,
                            onValueChange = { subject = it },
                            label = { Text("主题标题") },
                            placeholder = { Text("输入清晰标题，如：[原创] 宇通 ZK6120 涂装分享") },
                            singleLine = true,
                            shape = dimens.cardShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        WysiwygToolbar(
                            state = editorState,
                            enabled = !isPublishing,
                            showSmileyPicker = showSmileyPicker,
                            onToggleSmileyPicker = { showSmileyPicker = !showSmileyPicker },
                            isUploading = isUploading,
                            canUpload = meta.canUploadAttach && !draft.pollEnabled,
                            onPickLocalImages = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onPickLocalFile = { filePicker.launch("*/*") }
                        )

                        if (showSmileyPicker) {
                            ForumSmileyPicker(
                                repository = repository,
                                onSelectSmiley = { code ->
                                    editorState.insertStyledTextAtCursor(" $code ")
                                    syncDraftBody()
                                }
                            )
                        }

                        WysiwygEditorCanvas(
                            state = editorState,
                            pendingFiles = pendingFiles.toList(),
                            enabled = !isPublishing,
                            onContentChanged = { syncDraftBody() }
                        )

                        if (meta.canUploadAttach && !draft.pollEnabled) {
                            val limitText = buildList {
                                meta.maxAttachSizeKb?.let { kb ->
                                    val mb = kb / 1024.0
                                    add(if (mb >= 1.0) "单文件上限 ${String.format("%.0f", mb)} MB" else "单文件上限 $kb KB")
                                }
                                if (meta.allowedAttachExts.isNotEmpty()) {
                                    add("支持 ${meta.allowedAttachExts.take(8).joinToString("/")}" +
                                        if (meta.allowedAttachExts.size > 8) " 等" else "")
                                }
                            }.joinToString(" · ")
                            if (limitText.isNotBlank()) {
                                Text(
                                    text = limitText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkMuted
                                )
                            }
                        }

                        if (pendingFiles.isNotEmpty() && !draft.pollEnabled) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surface, dimens.cardShape)
                                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "待上传附件 (${pendingFiles.size}/9)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.inkSecondary
                                )
                                ImageOrder(draft, !isPublishing && !isUploading && !draft.pending, editorState)
                                pendingFiles.forEachIndexed { idx, file ->
                                    if (idx > 0) VefansHairline()
                                    PendingAttachmentRow(
                                        index = idx + 1,
                                        file = file,
                                        enabled = !isPublishing,
                                        onInsert = {
                                            editorState.insertBlockAfterFocused(EditorBlock.LocalAttachment(fileId = file.id))
                                            syncDraftBody()
                                        },
                                        onConfigure = { editingAttachment = file },
                                        onRemove = {
                                            editorState.removeLocalAttachment(file.id)
                                            draft.remove(file)
                                            syncDraftBody()
                                        }
                                    )
                                }
                            }
                        }

                        // Collapsible Advanced Post Options
                        VefansHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvancedOptions = !showAdvancedOptions }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "更多发帖选项",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showAdvancedOptions) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (showAdvancedOptions) "收起选项" else "展开选项",
                                tint = colors.inkSecondary
                            )
                        }

                        if (showAdvancedOptions) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surface, dimens.cardShape)
                                    .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val opts = draft.postOptions
                                val numKeyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
                                if (meta.hasPrice) {
                                    OutlinedTextField(
                                        value = opts.price,
                                        onValueChange = { draft.postOptions = opts.copy(price = it.filter(Char::isDigit)) },
                                        label = {
                                            Text(
                                                "主题售价（${meta.priceUnit}" +
                                                    (meta.maxPrice?.let { "，最高 $it" } ?: "") + "）"
                                            )
                                        },
                                        keyboardOptions = numKeyboard,
                                        singleLine = true,
                                        enabled = !isPublishing,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (meta.hasReadPerm) {
                                    OutlinedTextField(
                                        value = opts.readPerm,
                                        onValueChange = { draft.postOptions = opts.copy(readPerm = it.filter(Char::isDigit)) },
                                        label = { Text("阅读权限（0 或留空为不限制）") },
                                        keyboardOptions = numKeyboard,
                                        singleLine = true,
                                        enabled = !isPublishing,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (meta.hasTags) {
                                    OutlinedTextField(
                                        value = opts.tags,
                                        onValueChange = { draft.postOptions = opts.copy(tags = it) },
                                        label = { Text("主题标签（多个用空格分隔）") },
                                        singleLine = true,
                                        enabled = !isPublishing,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                OptionCheckboxRow("使用个人签名", opts.usesig, !isPublishing) {
                                    draft.postOptions = opts.copy(usesig = it)
                                }
                                OptionCheckboxRow("禁用 URL 自动识别", opts.parseUrlOff, !isPublishing) {
                                    draft.postOptions = opts.copy(parseUrlOff = it)
                                }
                                OptionCheckboxRow("禁用表情解析", opts.smileyOff, !isPublishing) {
                                    draft.postOptions = opts.copy(smileyOff = it)
                                }
                                OptionCheckboxRow("禁用 Discuz! 代码 (BBCode)", opts.bbcodeOff, !isPublishing) {
                                    draft.postOptions = opts.copy(bbcodeOff = it)
                                }
                                if (meta.hasEmailNotify) {
                                    OptionCheckboxRow("有回帖时发送邮件通知", opts.emailNotify, !isPublishing) {
                                        draft.postOptions = opts.copy(emailNotify = it)
                                    }
                                }
                                if (meta.hasAddToBlog) {
                                    OptionCheckboxRow("加入个人文集", opts.addToBlog, !isPublishing) {
                                        draft.postOptions = opts.copy(addToBlog = it)
                                    }
                                }
                                if (meta.hasAnonymous) {
                                    OptionCheckboxRow("匿名发表", opts.isAnonymous, !isPublishing) {
                                        draft.postOptions = opts.copy(isAnonymous = it)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    val targetAttachment = editingAttachment
    val currentMeta = formMeta
    if (targetAttachment != null && currentMeta != null) {
        AttachmentSettingsDialog(
            file = targetAttachment,
            showReadPerm = currentMeta.hasAttachPerm,
            showPrice = currentMeta.hasAttachPrice,
            priceUnit = currentMeta.priceUnit,
            onDismiss = { editingAttachment = null },
            onSave = { desc, perm, price ->
                draft.updateFile(targetAttachment.id) {
                    it.copy(description = desc, readPerm = perm, price = price)
                }
                editingAttachment = null
            }
        )
    }
}

@Composable
private fun PendingAttachmentRow(
    index: Int,
    file: PendingUploadFile,
    enabled: Boolean,
    onInsert: () -> Unit,
    onConfigure: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val bytes = remember(file.localFile) { runCatching { file.localFile.length() }.getOrDefault(0L) }
    val sizeText = remember(bytes) {
        when {
            bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> String.format("%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
    val attrSummary = buildList {
        add(sizeText)
        if (file.description.isNotBlank()) add(file.description)
        if (file.readPerm.filter(Char::isDigit).let { it.isNotEmpty() && it != "0" }) add("权限 ${file.readPerm}")
        if (file.price.filter(Char::isDigit).let { it.isNotEmpty() && it != "0" }) add("售价 ${file.price}")
    }.joinToString(" · ")

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (file.isImage) {
            AsyncImage(
                model = file.previewUri,
                contentDescription = file.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(dimens.buttonShape)
                    .background(colors.canvas)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(dimens.buttonShape)
                    .background(colors.canvas),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.AttachFile, null, tint = colors.inkSecondary, modifier = Modifier.size(18.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "[$index] ${file.fileName}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = attrSummary,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onInsert, enabled = enabled, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = "插入正文", tint = colors.primary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onConfigure, enabled = enabled, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Tune, contentDescription = "附件设置", tint = colors.inkSecondary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "移除", tint = colors.inkMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AttachmentSettingsDialog(
    file: PendingUploadFile,
    showReadPerm: Boolean,
    showPrice: Boolean,
    priceUnit: String,
    onDismiss: () -> Unit,
    onSave: (description: String, readPerm: String, price: String) -> Unit
) {
    val colors = VefansTheme.colors
    var desc by remember(file.id) { mutableStateOf(file.description) }
    var perm by remember(file.id) { mutableStateOf(file.readPerm.takeUnless { it == "0" }.orEmpty()) }
    var price by remember(file.id) { mutableStateOf(file.price.takeUnless { it == "0" }.orEmpty()) }
    val numKeyboard = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "附件设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = file.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("附件描述（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showReadPerm) {
                    OutlinedTextField(
                        value = perm,
                        onValueChange = { perm = it.filter(Char::isDigit) },
                        label = { Text("阅读权限（0 或留空为不限制）") },
                        keyboardOptions = numKeyboard,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (showPrice) {
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter(Char::isDigit) },
                        label = { Text("附件售价（$priceUnit，0 为免费）") },
                        keyboardOptions = numKeyboard,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            VefansPrimaryButton(
                text = "保存",
                onClick = { onSave(desc.trim(), perm.ifBlank { "0" }, price.ifBlank { "0" }) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun OptionCheckboxRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = VefansTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) colors.inkPrimary else colors.inkMuted
        )
    }
}
