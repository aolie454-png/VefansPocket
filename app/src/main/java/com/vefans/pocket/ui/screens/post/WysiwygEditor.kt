package com.vefans.pocket.ui.screens.post

import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatClear
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.TextAlignMode
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.theme.VefansTheme

private val wysiwygSwatches = listOf(
    "正红" to "#D93025",
    "深蓝" to "#1A73E8",
    "翠绿" to "#188038",
    "橙黄" to "#E37400",
    "紫色" to "#8430CE",
    "灰褐" to "#5F6368",
    "墨黑" to "#202124"
)

private enum class WysiwygDialog {
    NONE, COLOR_SIZE, LINK, IMAGE_URL, HIDE_FREE, MENTION, TABLE, BILIBILI, MORE
}

internal class WysiwygEditorState(initialBlocks: List<EditorBlock>) {
    val blocks = mutableStateListOf<EditorBlock>().apply {
        addAll(initialBlocks.ifEmpty { listOf(EditorBlock.Paragraph()) })
    }
    var focusedBlockId by mutableStateOf(
        blocks.firstOrNull { it is EditorBlock.Paragraph }?.id ?: blocks.first().id
    )
    val selections = mutableStateMapOf<String, TextRange>()
    var activeStyle by mutableStateOf(InlineStyle())
    private val undoStack = mutableStateListOf<List<EditorBlock>>()
    private val redoStack = mutableStateListOf<List<EditorBlock>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    private fun pushUndo() {
        undoStack.add(blocks.toList())
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(blocks.toList())
        val prev = undoStack.removeAt(undoStack.lastIndex)
        blocks.clear()
        blocks.addAll(prev)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(blocks.toList())
        val next = redoStack.removeAt(redoStack.lastIndex)
        blocks.clear()
        blocks.addAll(next)
    }

    fun resetFromBbcode(
        rawBbcode: String,
        pendingFiles: List<PendingUploadFile> = emptyList(),
        serverAttachments: Map<String, AttachmentItem> = emptyMap(),
        resolveAttachUrl: (String) -> String = { "" }
    ) {
        val parsed = WysiwygDocument.fromBbcode(rawBbcode, pendingFiles, serverAttachments, resolveAttachUrl)
        blocks.clear()
        blocks.addAll(parsed)
        selections.clear()
        undoStack.clear()
        redoStack.clear()
        focusedBlockId = blocks.firstOrNull { it is EditorBlock.Paragraph }?.id ?: blocks.first().id
        activeStyle = InlineStyle()
    }

    fun toBbcode(pendingFiles: List<PendingUploadFile> = emptyList()): String =
        WysiwygDocument.toBbcode(blocks.toList(), pendingFiles)

    fun updateParagraph(blockId: String, newValue: TextFieldValue) {
        val idx = blocks.indexOfFirst { it.id == blockId }
        val para = blocks.getOrNull(idx) as? EditorBlock.Paragraph ?: return
        selections[blockId] = newValue.selection
        focusedBlockId = blockId
        if (newValue.text != para.text) {
            pushUndo()
            val updatedSpans = WysiwygDocument.updateSpansForTextEdit(
                oldText = para.text,
                newText = newValue.text,
                oldSpans = para.spans,
                activeStyle = activeStyle
            )
            blocks[idx] = para.copy(text = newValue.text, spans = updatedSpans)
        } else if (newValue.selection.collapsed) {
            activeStyle = WysiwygDocument.styleAt(para.spans, newValue.selection.start)
        }
    }

    fun updateBlock(blockId: String, transform: (EditorBlock) -> EditorBlock) {
        val idx = blocks.indexOfFirst { it.id == blockId }
        if (idx >= 0) {
            blocks[idx] = transform(blocks[idx])
        }
    }

    fun removeBlock(blockId: String) {
        val idx = blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        pushUndo()
        blocks.removeAt(idx)
        if (blocks.isEmpty() || blocks.none { it is EditorBlock.Paragraph }) {
            blocks.add(EditorBlock.Paragraph())
        }
        if (focusedBlockId == blockId) {
            focusedBlockId = blocks.firstOrNull { it is EditorBlock.Paragraph }?.id ?: blocks.first().id
        }
    }

    fun reorderPhotos(old: List<PendingUploadFile>, next: List<PendingUploadFile>) {
        val replacements = old.map { it.id }.zip(next.map { it.id }).toMap()
        fun reorder(list: List<EditorBlock>) = list.map {
            if (it is EditorBlock.LocalAttachment) it.copy(fileId = replacements[it.fileId] ?: it.fileId) else it
        }
        val updated = reorder(blocks)
        blocks.clear()
        blocks.addAll(updated)
        for (i in undoStack.indices) undoStack[i] = reorder(undoStack[i])
        for (i in redoStack.indices) redoStack[i] = reorder(redoStack[i])
    }

    fun removeLocalAttachment(fileId: String) {
        val indices = blocks.mapIndexedNotNull { i, b ->
            if (b is EditorBlock.LocalAttachment && b.fileId == fileId) i else null
        }
        if (indices.isEmpty()) return
        pushUndo()
        indices.asReversed().forEach { blocks.removeAt(it) }
        if (blocks.isEmpty() || blocks.none { it is EditorBlock.Paragraph }) {
            blocks.add(EditorBlock.Paragraph())
        }
    }

    private fun currentParagraph(): Pair<Int, EditorBlock.Paragraph>? {
        val idx = blocks.indexOfFirst { it.id == focusedBlockId && it is EditorBlock.Paragraph }
            .takeIf { it >= 0 }
            ?: blocks.indexOfLast { it is EditorBlock.Paragraph }
        val para = blocks.getOrNull(idx) as? EditorBlock.Paragraph ?: return null
        return idx to para
    }

    fun currentSelectedText(): String {
        val (_, para) = currentParagraph() ?: return ""
        val sel = selections[para.id] ?: return ""
        val s = sel.min.coerceIn(0, para.text.length)
        val e = sel.max.coerceIn(s, para.text.length)
        return para.text.substring(s, e)
    }

    fun toggleInlineFlag(
        getter: (InlineStyle) -> Boolean,
        setter: (InlineStyle, Boolean) -> InlineStyle
    ) {
        val pair = currentParagraph()
        if (pair != null) {
            val (idx, para) = pair
            val sel = selections[para.id]
            if (sel != null && !sel.collapsed) {
                val s = sel.min.coerceIn(0, para.text.length)
                val e = sel.max.coerceIn(s, para.text.length)
                val allOn = WysiwygDocument.rangeHasStyle(para.spans, s, e, getter)
                pushUndo()
                val newSpans = WysiwygDocument.applyStyleToRange(para.text.length, para.spans, s, e) {
                    setter(it, !allOn)
                }
                blocks[idx] = para.copy(spans = newSpans)
                activeStyle = setter(activeStyle, !allOn)
                return
            }
        }
        activeStyle = setter(activeStyle, !getter(activeStyle))
    }

    fun applyInlineStyle(transform: (InlineStyle) -> InlineStyle) {
        val pair = currentParagraph()
        if (pair != null) {
            val (idx, para) = pair
            val sel = selections[para.id]
            if (sel != null && !sel.collapsed) {
                val s = sel.min.coerceIn(0, para.text.length)
                val e = sel.max.coerceIn(s, para.text.length)
                pushUndo()
                val newSpans = WysiwygDocument.applyStyleToRange(para.text.length, para.spans, s, e, transform)
                blocks[idx] = para.copy(spans = newSpans)
                activeStyle = transform(activeStyle)
                return
            }
        }
        activeStyle = transform(activeStyle)
    }

    fun setAlignment(mode: TextAlignMode) {
        val (idx, para) = currentParagraph() ?: return
        pushUndo()
        blocks[idx] = para.copy(alignment = mode)
    }

    fun clearFormatting() {
        val (idx, para) = currentParagraph() ?: return
        val sel = selections[para.id]
        pushUndo()
        if (sel != null && !sel.collapsed) {
            val s = sel.min.coerceIn(0, para.text.length)
            val e = sel.max.coerceIn(s, para.text.length)
            blocks[idx] = para.copy(
                spans = WysiwygDocument.applyStyleToRange(para.text.length, para.spans, s, e) { InlineStyle() }
            )
        } else {
            blocks[idx] = para.copy(spans = emptyList(), alignment = TextAlignMode.START)
        }
        activeStyle = InlineStyle()
    }

    fun insertStyledTextAtCursor(snippet: String, styleOverride: InlineStyle? = null) {
        val (idx, para) = currentParagraph() ?: return
        val sel = selections[para.id] ?: TextRange(para.text.length)
        val s = sel.min.coerceIn(0, para.text.length)
        val e = sel.max.coerceIn(s, para.text.length)
        val newText = para.text.substring(0, s) + snippet + para.text.substring(e)
        pushUndo()
        val updatedSpans = WysiwygDocument.updateSpansForTextEdit(
            oldText = para.text,
            newText = newText,
            oldSpans = para.spans,
            activeStyle = styleOverride ?: activeStyle
        )
        blocks[idx] = para.copy(text = newText, spans = updatedSpans)
        val newCursor = s + snippet.length
        selections[para.id] = TextRange(newCursor, newCursor)
    }

    fun insertBlockAfterFocused(newBlock: EditorBlock) {
        pushUndo()
        val idx = blocks.indexOfFirst { it.id == focusedBlockId }.takeIf { it >= 0 } ?: blocks.lastIndex
        val insertAt = idx + 1
        blocks.add(insertAt, newBlock)
        if (insertAt == blocks.lastIndex || blocks.getOrNull(insertAt + 1) !is EditorBlock.Paragraph) {
            val trailing = EditorBlock.Paragraph()
            blocks.add(insertAt + 1, trailing)
            focusedBlockId = trailing.id
        }
    }
}

@Composable
internal fun rememberWysiwygEditorState(
    key: Any?,
    initialBbcode: String,
    pendingFiles: List<PendingUploadFile> = emptyList()
): WysiwygEditorState {
    return remember(key) {
        WysiwygEditorState(WysiwygDocument.fromBbcode(initialBbcode, pendingFiles))
    }
}

private class RichSpanVisualTransformation(
    private val spans: List<InlineStyleSpan>,
    private val linkColor: Color,
    private val baseFontSizeSp: Float
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (spans.isEmpty() || text.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val raw = text.text
        val styled = buildAnnotatedString {
            var cursor = 0
            for (span in spans) {
                val s = span.start.coerceIn(0, raw.length)
                val e = span.end.coerceIn(s, raw.length)
                if (s > cursor) append(raw, cursor, s)
                if (e > s) {
                    val st = span.style
                    val parsedColor = st.colorHex?.let { hex ->
                        runCatching { Color(AndroidColor.parseColor(hex)) }.getOrNull()
                    }
                    val decoration = when {
                        st.underline && st.strikethrough -> TextDecoration.combine(
                            listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                        )
                        st.underline || st.linkUrl != null -> TextDecoration.Underline
                        st.strikethrough -> TextDecoration.LineThrough
                        else -> null
                    }
                    val scale = when (st.sizeLevel) {
                        1 -> 0.8f
                        2 -> 0.9f
                        3 -> 1.0f
                        4 -> 1.15f
                        5 -> 1.35f
                        6 -> 1.6f
                        7 -> 1.85f
                        else -> 1.0f
                    }
                    withStyle(
                        SpanStyle(
                            fontWeight = if (st.bold) FontWeight.Bold else null,
                            fontStyle = if (st.italic) FontStyle.Italic else null,
                            textDecoration = decoration,
                            color = when {
                                st.linkUrl != null -> linkColor
                                parsedColor != null -> parsedColor
                                else -> Color.Unspecified
                            },
                            fontSize = if (scale != 1.0f) (baseFontSizeSp * scale).sp else androidx.compose.ui.unit.TextUnit.Unspecified
                        )
                    ) {
                        append(raw, s, e)
                    }
                }
                cursor = e
            }
            if (cursor < raw.length) append(raw, cursor, raw.length)
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WysiwygToolbar(
    state: WysiwygEditorState,
    enabled: Boolean = true,
    showSmileyPicker: Boolean = false,
    onToggleSmileyPicker: (() -> Unit)? = null,
    isUploading: Boolean = false,
    canUpload: Boolean = false,
    onPickLocalImages: (() -> Unit)? = null,
    onPickLocalFile: (() -> Unit)? = null
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    var dialog by remember { mutableStateOf(WysiwygDialog.NONE) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, dimens.cardShape)
            .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WysiwygBarButton(
            icon = Icons.Outlined.FormatBold,
            label = "加粗",
            enabled = enabled,
            highlighted = state.activeStyle.bold
        ) {
            state.toggleInlineFlag({ it.bold }) { st, v -> st.copy(bold = v) }
        }
        WysiwygBarButton(
            icon = Icons.Outlined.FormatItalic,
            label = "斜体",
            enabled = enabled,
            highlighted = state.activeStyle.italic
        ) {
            state.toggleInlineFlag({ it.italic }) { st, v -> st.copy(italic = v) }
        }
        WysiwygBarButton(
            icon = Icons.Outlined.FormatColorText,
            label = "颜色与字号",
            enabled = enabled,
            highlighted = state.activeStyle.colorHex != null || state.activeStyle.sizeLevel != null
        ) {
            dialog = WysiwygDialog.COLOR_SIZE
        }
        WysiwygBarButton(Icons.Outlined.Link, "超链接", enabled) {
            dialog = WysiwygDialog.LINK
        }
        WysiwygBarButton(Icons.Outlined.Lock, "隐藏与付费", enabled) {
            dialog = WysiwygDialog.HIDE_FREE
        }
        WysiwygBarButton(Icons.Outlined.AlternateEmail, "@用户", enabled) {
            dialog = WysiwygDialog.MENTION
        }
        if (onToggleSmileyPicker != null) {
            WysiwygBarButton(
                icon = Icons.Outlined.EmojiEmotions,
                label = "论坛表情",
                enabled = enabled,
                highlighted = showSmileyPicker,
                onClick = onToggleSmileyPicker
            )
        }
        if (canUpload) {
            if (isUploading) {
                Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            } else {
                if (onPickLocalImages != null) {
                    WysiwygBarButton(Icons.Outlined.Image, "本地插图", enabled, onClick = onPickLocalImages)
                }
                if (onPickLocalFile != null) {
                    WysiwygBarButton(Icons.Outlined.AttachFile, "上传附件", enabled, onClick = onPickLocalFile)
                }
            }
        } else {
            WysiwygBarButton(Icons.Outlined.Image, "外链图片", enabled) {
                dialog = WysiwygDialog.IMAGE_URL
            }
        }
        WysiwygBarButton(Icons.Outlined.MoreHoriz, "更多排版", enabled) {
            dialog = WysiwygDialog.MORE
        }
    }

    when (dialog) {
        WysiwygDialog.COLOR_SIZE -> {
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("文字颜色与字号", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("文字颜色", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = colors.canvas,
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable {
                                        state.applyInlineStyle { it.copy(colorHex = null) }
                                        dialog = WysiwygDialog.NONE
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("默认", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = colors.inkSecondary)
                                }
                            }
                            wysiwygSwatches.forEach { (_, hex) ->
                                val parsed = remember(hex) { Color(AndroidColor.parseColor(hex)) }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(parsed)
                                        .border(1.dp, colors.hairline, CircleShape)
                                        .clickable {
                                            state.applyInlineStyle { it.copy(colorHex = hex) }
                                            dialog = WysiwygDialog.NONE
                                        }
                                )
                            }
                        }
                        VefansHairline()
                        Text("字号（1-7 档）", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..7).forEach { sz ->
                                val active = state.activeStyle.sizeLevel == sz
                                Surface(
                                    shape = dimens.buttonShape,
                                    color = if (active) colors.primary else colors.canvas,
                                    border = if (active) null else BorderStroke(dimens.borderWidth, colors.hairline),
                                    modifier = Modifier.clickable {
                                        state.applyInlineStyle { it.copy(sizeLevel = if (sz == 3) null else sz) }
                                        dialog = WysiwygDialog.NONE
                                    }
                                ) {
                                    Text(
                                        text = if (sz == 3) "默认" else "字号 $sz",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) colors.onPrimary else colors.inkPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("关闭") }
                }
            )
        }

        WysiwygDialog.LINK -> {
            var url by remember { mutableStateOf("https://") }
            var label by remember { mutableStateOf(state.currentSelectedText()) }
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("插入超链接", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            label = { Text("链接地址") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("显示文字（留空显示网址）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    VefansPrimaryButton(
                        text = "插入",
                        enabled = url.trim().length > 8,
                        onClick = {
                            val cleanUrl = url.trim()
                            val textToInsert = label.trim().ifBlank { cleanUrl }
                            state.insertStyledTextAtCursor(
                                snippet = textToInsert,
                                styleOverride = state.activeStyle.copy(underline = true, linkUrl = cleanUrl)
                            )
                            dialog = WysiwygDialog.NONE
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("取消") }
                }
            )
        }

        WysiwygDialog.IMAGE_URL -> {
            var imgUrl by remember { mutableStateOf("https://") }
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("插入外链图片", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = imgUrl,
                        onValueChange = { imgUrl = it },
                        label = { Text("图片直链 URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    VefansPrimaryButton(
                        text = "插入",
                        enabled = imgUrl.trim().length > 8,
                        onClick = {
                            state.insertBlockAfterFocused(EditorBlock.RemoteImage(url = imgUrl.trim()))
                            dialog = WysiwygDialog.NONE
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("取消") }
                }
            )
        }

        WysiwygDialog.HIDE_FREE -> {
            var credits by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("插入隐藏与付费区域", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = dimens.buttonShape,
                            color = colors.canvas,
                            border = BorderStroke(dimens.borderWidth, colors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    state.insertBlockAfterFocused(EditorBlock.Hidden(text = "", minCredits = ""))
                                    dialog = WysiwygDialog.NONE
                                }
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("回复可见区域", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
                                Text("添加独立编辑块，浏览者回复后才可见", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            }
                        }
                        Surface(
                            shape = dimens.buttonShape,
                            color = colors.canvas,
                            border = BorderStroke(dimens.borderWidth, colors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    state.insertBlockAfterFocused(EditorBlock.FreePreview(text = ""))
                                    dialog = WysiwygDialog.NONE
                                }
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("免费试看区", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
                                Text("配合主题售价使用，购买前可直接查看", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            }
                        }
                        VefansHairline()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = credits,
                                onValueChange = { credits = it.filter(Char::isDigit) },
                                label = { Text("积分门槛") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            VefansPrimaryButton(
                                text = "添加",
                                enabled = credits.isNotEmpty(),
                                onClick = {
                                    state.insertBlockAfterFocused(EditorBlock.Hidden(text = "", minCredits = credits))
                                    dialog = WysiwygDialog.NONE
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("关闭") }
                }
            )
        }

        WysiwygDialog.MENTION -> {
            var username by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("@提醒用户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("论坛用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    VefansPrimaryButton(
                        text = "插入",
                        enabled = username.trim().isNotEmpty(),
                        onClick = {
                            state.insertStyledTextAtCursor("@${username.trim()} ")
                            dialog = WysiwygDialog.NONE
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("取消") }
                }
            )
        }

        WysiwygDialog.TABLE -> {
            var rowsText by remember { mutableStateOf("3") }
            var colsText by remember { mutableStateOf("2") }
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("插入可视化表格", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = rowsText,
                            onValueChange = { rowsText = it.filter(Char::isDigit).take(2) },
                            label = { Text("行数 (1-8)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = colsText,
                            onValueChange = { colsText = it.filter(Char::isDigit).take(1) },
                            label = { Text("列数 (1-5)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                },
                confirmButton = {
                    VefansPrimaryButton(
                        text = "插入",
                        onClick = {
                            val r = (rowsText.toIntOrNull() ?: 3).coerceIn(1, 8)
                            val c = (colsText.toIntOrNull() ?: 2).coerceIn(1, 5)
                            val grid = List(r) { rowIdx ->
                                List(c) { colIdx -> if (rowIdx == 0) "表头${colIdx + 1}" else "" }
                            }
                            state.insertBlockAfterFocused(EditorBlock.Table(rows = grid))
                            dialog = WysiwygDialog.NONE
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("取消") }
                }
            )
        }

        WysiwygDialog.BILIBILI -> {
            var input by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("插入 Bilibili 视频", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("BV 号 / 视频链接 / 嵌入代码") },
                        placeholder = { Text("如 BV1xx411c7mD 或完整 bilibili 链接") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    VefansPrimaryButton(
                        text = "插入",
                        enabled = input.trim().isNotEmpty(),
                        onClick = {
                            val bb = BbcodeEditorHelper.buildBilibiliBbcode(input)
                            if (bb != null) {
                                val src = bb.removePrefix("[Bilibili]").removeSuffix("[/Bilibili]")
                                val bvid = Regex("""BV[0-9A-Za-z]{10}""").find(src)?.value ?: src
                                state.insertBlockAfterFocused(EditorBlock.BilibiliVideo(srcUrl = src, label = bvid))
                                dialog = WysiwygDialog.NONE
                            } else {
                                Toast.makeText(context, "未识别到有效的 BV 号或 B站播放器链接", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("取消") }
                }
            )
        }

        WysiwygDialog.MORE -> {
            AlertDialog(
                onDismissRequest = { dialog = WysiwygDialog.NONE },
                containerColor = colors.surface,
                title = { Text("更多排版工具", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                text = {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WysiwygMoreChip(Icons.Outlined.FormatUnderlined, "下划线", highlighted = state.activeStyle.underline) {
                            state.toggleInlineFlag({ it.underline }) { st, v -> st.copy(underline = v) }
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.FormatStrikethrough, "删除线", highlighted = state.activeStyle.strikethrough) {
                            state.toggleInlineFlag({ it.strikethrough }) { st, v -> st.copy(strikethrough = v) }
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.AutoMirrored.Outlined.FormatAlignLeft, "居左") {
                            state.setAlignment(TextAlignMode.START)
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.FormatAlignCenter, "居中") {
                            state.setAlignment(TextAlignMode.CENTER)
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.AutoMirrored.Outlined.FormatAlignRight, "居右") {
                            state.setAlignment(TextAlignMode.END)
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.FormatQuote, "引用块") {
                            state.insertBlockAfterFocused(EditorBlock.Quote())
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.Code, "代码块") {
                            state.insertBlockAfterFocused(EditorBlock.Code())
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.AutoMirrored.Outlined.FormatListBulleted, "无序列表") {
                            state.insertBlockAfterFocused(EditorBlock.BulletList(ordered = false))
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.FormatListNumbered, "有序列表") {
                            state.insertBlockAfterFocused(EditorBlock.BulletList(ordered = true))
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.HorizontalRule, "分割线") {
                            state.insertBlockAfterFocused(EditorBlock.Divider())
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.Outlined.TableChart, "表格") {
                            dialog = WysiwygDialog.TABLE
                        }
                        WysiwygMoreChip(Icons.Outlined.Image, "外链图片") {
                            dialog = WysiwygDialog.IMAGE_URL
                        }
                        WysiwygMoreChip(Icons.Outlined.PlayCircleOutline, "B站视频") {
                            dialog = WysiwygDialog.BILIBILI
                        }
                        WysiwygMoreChip(Icons.Outlined.FormatClear, "清除格式") {
                            state.clearFormatting()
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.AutoMirrored.Outlined.Undo, "撤销", enabled = state.canUndo) {
                            state.undo()
                            dialog = WysiwygDialog.NONE
                        }
                        WysiwygMoreChip(Icons.AutoMirrored.Outlined.Redo, "重做", enabled = state.canRedo) {
                            state.redo()
                            dialog = WysiwygDialog.NONE
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog = WysiwygDialog.NONE }) { Text("关闭") }
                }
            )
        }

        WysiwygDialog.NONE -> Unit
    }
}

@Composable
internal fun WysiwygEditorCanvas(
    state: WysiwygEditorState,
    pendingFiles: List<PendingUploadFile>,
    enabled: Boolean = true,
    placeholder: String = "分享你的 Mod 截图、安装说明、更新日志或交流问题...",
    minHeightDp: Int = 220,
    onContentChanged: () -> Unit = {}
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val baseFontSize = MaterialTheme.typography.bodyMedium.fontSize.value

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeightDp.dp)
            .background(colors.surface, dimens.cardShape)
            .border(dimens.borderWidth, colors.hairline, dimens.cardShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        state.blocks.forEachIndexed { index, block ->
            when (block) {
                is EditorBlock.Paragraph -> {
                    val sel = state.selections[block.id] ?: TextRange(block.text.length)
                    val clampedSel = TextRange(
                        sel.start.coerceIn(0, block.text.length),
                        sel.end.coerceIn(0, block.text.length)
                    )
                    val tfv = TextFieldValue(block.text, clampedSel)
                    val transformation = remember(block.spans, colors.primary, baseFontSize) {
                        RichSpanVisualTransformation(block.spans, colors.primary, baseFontSize)
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (block.text.isEmpty() && index == 0 && state.blocks.size == 1) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted
                            )
                        }
                        BasicTextField(
                            value = tfv,
                            onValueChange = { next ->
                                state.updateParagraph(block.id, next)
                                onContentChanged()
                            },
                            enabled = enabled,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.inkPrimary,
                                textAlign = when (block.alignment) {
                                    TextAlignMode.CENTER -> TextAlign.Center
                                    TextAlignMode.END -> TextAlign.End
                                    TextAlignMode.START -> TextAlign.Start
                                }
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            visualTransformation = transformation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = if (state.blocks.size == 1) (minHeightDp - 24).dp else 28.dp)
                                .onFocusChanged { if (it.isFocused) state.focusedBlockId = block.id }
                        )
                    }
                }

                is EditorBlock.Quote -> {
                    BlockWrapper(label = "引用", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(colors.inkMuted)
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicTextField(
                                value = block.text,
                                onValueChange = { txt ->
                                    state.updateBlock(block.id) { block.copy(text = txt) }
                                    onContentChanged()
                                },
                                enabled = enabled,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.inkSecondary),
                                cursorBrush = SolidColor(colors.primary),
                                decorationBox = { inner ->
                                    if (block.text.isEmpty()) Text("输入引用内容...", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                    inner()
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp)
                            )
                        }
                    }
                }

                is EditorBlock.Code -> {
                    BlockWrapper(label = "代码块", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        BasicTextField(
                            value = block.code,
                            onValueChange = { txt ->
                                state.updateBlock(block.id) { block.copy(code = txt) }
                                onContentChanged()
                            },
                            enabled = enabled,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = colors.inkPrimary
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            decorationBox = { inner ->
                                if (block.code.isEmpty()) Text("输入代码...", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                inner()
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp)
                        )
                    }
                }

                is EditorBlock.Hidden -> {
                    val label = if (block.minCredits.isNotBlank()) "积分 ≥ ${block.minCredits} 可见" else "回复可见"
                    BlockWrapper(label = label, enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        BasicTextField(
                            value = block.text,
                            onValueChange = { txt ->
                                state.updateBlock(block.id) { block.copy(text = txt) }
                                onContentChanged()
                            },
                            enabled = enabled,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.inkPrimary),
                            cursorBrush = SolidColor(colors.primary),
                            decorationBox = { inner ->
                                if (block.text.isEmpty()) Text("输入隐藏区域内容（如网盘链接或提取码）...", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                inner()
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp)
                        )
                    }
                }

                is EditorBlock.FreePreview -> {
                    BlockWrapper(label = "免费试看区", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        BasicTextField(
                            value = block.text,
                            onValueChange = { txt ->
                                state.updateBlock(block.id) { block.copy(text = txt) }
                                onContentChanged()
                            },
                            enabled = enabled,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.inkPrimary),
                            cursorBrush = SolidColor(colors.primary),
                            decorationBox = { inner ->
                                if (block.text.isEmpty()) Text("输入付费主题的免费试看说明...", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                inner()
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp)
                        )
                    }
                }

                is EditorBlock.Divider -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) { VefansHairline() }
                        if (enabled) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "移除分割线",
                                tint = colors.inkMuted,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        state.removeBlock(block.id)
                                        onContentChanged()
                                    }
                            )
                        }
                    }
                }

                is EditorBlock.Table -> {
                    BlockWrapper(label = "表格", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            block.rows.forEachIndexed { rIdx, row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    row.forEachIndexed { cIdx, cell ->
                                        BasicTextField(
                                            value = cell,
                                            onValueChange = { txt ->
                                                val updated = block.rows.mapIndexed { ri, r ->
                                                    if (ri == rIdx) r.mapIndexed { ci, c -> if (ci == cIdx) txt else c } else r
                                                }
                                                state.updateBlock(block.id) { block.copy(rows = updated) }
                                                onContentChanged()
                                            },
                                            enabled = enabled,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                                color = colors.inkPrimary
                                            ),
                                            cursorBrush = SolidColor(colors.primary),
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(colors.surface, dimens.buttonShape)
                                                .border(dimens.borderWidth, colors.hairline, dimens.buttonShape)
                                                .padding(horizontal = 6.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            if (enabled && block.rows.size < 10) {
                                Text(
                                    text = "+ 添加一行",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary,
                                    modifier = Modifier.clickable {
                                        val cols = block.rows.firstOrNull()?.size ?: 2
                                        state.updateBlock(block.id) { block.copy(rows = block.rows + listOf(List(cols) { "" })) }
                                        onContentChanged()
                                    }
                                )
                            }
                        }
                    }
                }

                is EditorBlock.BulletList -> {
                    BlockWrapper(label = if (block.ordered) "有序列表" else "无序列表", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            block.items.forEachIndexed { i, item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (block.ordered) "${i + 1}." else "•",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkSecondary
                                    )
                                    BasicTextField(
                                        value = item,
                                        onValueChange = { txt ->
                                            val updated = block.items.mapIndexed { idx, s -> if (idx == i) txt else s }
                                            state.updateBlock(block.id) { block.copy(items = updated) }
                                            onContentChanged()
                                        },
                                        enabled = enabled,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.inkPrimary),
                                        cursorBrush = SolidColor(colors.primary),
                                        decorationBox = { inner ->
                                            if (item.isEmpty()) Text("列表条目", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                            inner()
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (enabled) {
                                Text(
                                    text = "+ 添加条目",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary,
                                    modifier = Modifier.clickable {
                                        state.updateBlock(block.id) { block.copy(items = block.items + "") }
                                        onContentChanged()
                                    }
                                )
                            }
                        }
                    }
                }

                is EditorBlock.RemoteImage -> {
                    BlockWrapper(label = "外链图片", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        AsyncImage(
                            model = block.url,
                            contentDescription = "外链图片",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(dimens.buttonShape)
                                .background(colors.surface)
                        )
                    }
                }

                is EditorBlock.LocalAttachment -> {
                    val file = pendingFiles.firstOrNull { it.id == block.fileId }
                    if (file != null) {
                        BlockWrapper(
                            label = if (file.isImage) "本地图片 · ${file.fileName}" else "本地附件 · ${file.fileName}",
                            enabled = enabled,
                            onRemove = {
                                state.removeBlock(block.id)
                                onContentChanged()
                            }
                        ) {
                            if (file.isImage) {
                                AsyncImage(
                                    model = file.previewUri,
                                    contentDescription = file.fileName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(dimens.buttonShape)
                                        .background(colors.surface)
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.AttachFile, null, tint = colors.inkSecondary, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = file.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                is EditorBlock.ServerAttachment -> {
                    BlockWrapper(
                        label = if (block.isImage) "已上传图片 · ${block.fileName}" else "已上传附件 · ${block.fileName}",
                        enabled = enabled,
                        onRemove = {
                            state.removeBlock(block.id)
                            onContentChanged()
                        }
                    ) {
                        if (block.isImage && !block.previewUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = block.previewUrl,
                                contentDescription = block.fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(dimens.buttonShape)
                                    .background(colors.surface)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.AttachFile, null, tint = colors.inkSecondary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = block.fileName.ifBlank { "附件 #${block.aid}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                is EditorBlock.BilibiliVideo -> {
                    BlockWrapper(label = "Bilibili 视频", enabled = enabled, onRemove = {
                        state.removeBlock(block.id)
                        onContentChanged()
                    }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.PlayCircleOutline, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = block.label.ifBlank { block.srcUrl },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockWrapper(
    label: String,
    enabled: Boolean,
    onRemove: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.canvas, dimens.buttonShape)
            .border(dimens.borderWidth, colors.hairline, dimens.buttonShape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (enabled) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "移除模块",
                    tint = colors.inkMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onRemove)
                )
            }
        }
        content()
    }
}

@Composable
private fun WysiwygBarButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> colors.inkMuted.copy(alpha = 0.4f)
                highlighted -> colors.primary
                else -> colors.inkPrimary
            },
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun WysiwygMoreChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    Surface(
        shape = dimens.buttonShape,
        color = if (highlighted) colors.primary.copy(alpha = 0.12f) else colors.canvas,
        border = BorderStroke(dimens.borderWidth, if (highlighted) colors.primary else colors.hairline),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    !enabled -> colors.inkMuted.copy(alpha = 0.4f)
                    highlighted -> colors.primary
                    else -> colors.inkPrimary
                },
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    !enabled -> colors.inkMuted.copy(alpha = 0.4f)
                    highlighted -> colors.primary
                    else -> colors.inkPrimary
                }
            )
        }
    }
}
