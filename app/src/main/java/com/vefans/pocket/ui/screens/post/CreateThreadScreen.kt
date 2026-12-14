package com.vefans.pocket.ui.screens.post

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.NewThreadFormMeta
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.ForumSmileyPicker
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.VefansBadge
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var selectedTypeId by remember { mutableStateOf<String?>(null) }
    var showSmileyPicker by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    val uploadedFiles = remember { mutableStateListOf<Pair<String, String>>() }

    LaunchedEffect(fid, isLoggedIn) {
        if (!isLoggedIn) {
            isLoading = false
            loadError = "发表新主题需要先登录模载账号"
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        when (val res = repository.fetchNewThreadForm(fid)) {
            is ActionResult.Success -> {
                formMeta = res.data
                selectedTypeId = res.data.typeOptions.firstOrNull()?.typeId
            }
            is ActionResult.Error -> loadError = res.message
        }
        isLoading = false
    }

    fun uploadUri(uri: Uri) {
        val meta = formMeta ?: return
        scope.launch {
            isUploading = true
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "attach_${System.currentTimeMillis()}"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                when (val res = repository.uploadAttachment(fid, name, mime, bytes, meta.uid, meta.hash)) {
                    is ActionResult.Success -> {
                        uploadedFiles.add(res.data to name)
                        body += "\n[attach]${res.data}[/attach]\n"
                        Toast.makeText(context, res.message ?: "上传成功", Toast.LENGTH_SHORT).show()
                    }
                    is ActionResult.Error -> Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                }
            }
            isUploading = false
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(::uploadUri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(::uploadUri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding()
    ) {
        VefansTopBar(
            title = "发表新主题",
            subtitle = (formMeta?.forumName ?: initialForumName).removeSurrounding("「", "」"),
            onBack = onBack,
            actions = {
                if (formMeta != null) {
                    VefansPrimaryButton(
                        text = "发布",
                        loading = isPublishing,
                        enabled = subject.isNotBlank() && body.isNotBlank() && !isPublishing,
                        onClick = {
                            val meta = formMeta ?: return@VefansPrimaryButton
                            scope.launch {
                                isPublishing = true
                                when (val res = repository.createNewThread(
                                    meta = meta,
                                    subject = subject,
                                    message = body,
                                    typeId = selectedTypeId,
                                    attachmentIds = uploadedFiles.map { it.first }
                                )) {
                                    is ActionResult.Success -> {
                                        Toast.makeText(context, res.message ?: "发布成功", Toast.LENGTH_SHORT).show()
                                        onThreadCreated(res.data)
                                    }
                                    is ActionResult.Error -> {
                                        Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                                isPublishing = false
                            }
                        },
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }
        )

        when {
            isLoading -> LoadingStateView("正在准备发帖表单...")
            loadError != null -> ErrorStateView(
                message = loadError!!,
                onRetry = {
                    if (!isLoggedIn) onOpenLogin() else {
                        scope.launch {
                            isLoading = true
                            loadError = null
                            when (val res = repository.fetchNewThreadForm(fid)) {
                                is ActionResult.Success -> formMeta = res.data
                                is ActionResult.Error -> loadError = res.message
                            }
                            isLoading = false
                        }
                    }
                },
                secondaryActionText = if (!isLoggedIn) "去登录" else null,
                onSecondaryAction = if (!isLoggedIn) onOpenLogin else null
            )
            formMeta != null -> {
                val meta = formMeta!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(dimens.screenHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Thread Type Selector
                    if (meta.typeOptions.isNotEmpty()) {
                        Text("主题分类", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(meta.typeOptions, key = { it.typeId }) { opt ->
                                val selected = selectedTypeId == opt.typeId
                                Surface(
                                    shape = dimens.buttonShape,
                                    color = if (selected) colors.primary else colors.surface,
                                    border = if (selected) null else BorderStroke(dimens.borderWidth, colors.hairline),
                                    modifier = Modifier.clickable { selectedTypeId = opt.typeId }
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
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("主题标题") },
                        placeholder = { Text("输入清晰标题，如：[原创] 宇通 ZK6120 涂装分享") },
                        singleLine = true,
                        shape = dimens.cardShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // BBCode formatting & upload toolbar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface, dimens.cardShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorToolButton(Icons.Outlined.FormatBold, "加粗") { body += "[b]加粗文字[/b]" }
                        EditorToolButton(Icons.Outlined.Link, "链接") { body += "[url=https://]链接文字[/url]" }
                        EditorToolButton(Icons.Outlined.FormatQuote, "引用") { body += "\n[quote]引用内容[/quote]\n" }
                        EditorToolButton(Icons.Outlined.Lock, "回复可见") { body += "\n[hide]回复可见内容[/hide]\n" }
                        EditorToolButton(Icons.Outlined.EmojiEmotions, "论坛表情") { showSmileyPicker = !showSmileyPicker }
                        Spacer(Modifier.weight(1f))
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            EditorToolButton(Icons.Outlined.Image, "插图") {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
                            EditorToolButton(Icons.Outlined.AttachFile, "上传附件") { filePicker.launch("*/*") }
                        }
                    }

                    if (showSmileyPicker) {
                        ForumSmileyPicker(
                            repository = repository,
                            onSelectSmiley = { code ->
                                body = if (body.isEmpty() || body.endsWith(" ") || body.endsWith("\n")) {
                                    "$body$code"
                                } else {
                                    "$body $code"
                                }
                            }
                        )
                    }

                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("正文内容（支持 BBCode 排版）") },
                        placeholder = { Text("分享你的 Mod 截图、安装说明、更新日志或交流问题...") },
                        minLines = 10,
                        shape = dimens.cardShape,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    )

                    if (uploadedFiles.isNotEmpty()) {
                        Text("已上传附件 (${uploadedFiles.size})", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            uploadedFiles.forEach { (_, fname) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.AttachFile, null, tint = colors.inkSecondary, modifier = Modifier.size(13.dp))
                                    Text(fname, style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(icon, contentDescription = label, tint = colors.inkPrimary, modifier = Modifier.size(20.dp))
    }
}
