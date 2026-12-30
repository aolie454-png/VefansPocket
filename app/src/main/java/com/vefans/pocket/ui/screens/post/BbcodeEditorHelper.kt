package com.vefans.pocket.ui.screens.post

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.RichSpan
import com.vefans.pocket.data.model.TextAlignMode

internal object BbcodeEditorHelper {

    fun wrapSelection(
        value: TextFieldValue,
        openTag: String,
        closeTag: String,
        placeholder: String = ""
    ): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        val inner = selected.ifEmpty { placeholder }
        val replacement = openTag + inner + closeTag
        val newText = text.substring(0, start) + replacement + text.substring(end)
        val newSelection = if (selected.isEmpty() && placeholder.isNotEmpty()) {
            TextRange(start + openTag.length, start + openTag.length + placeholder.length)
        } else {
            val cursor = start + replacement.length
            TextRange(cursor, cursor)
        }
        return TextFieldValue(text = newText, selection = newSelection)
    }

    fun insertAtCursor(value: TextFieldValue, snippet: String): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        val newText = text.substring(0, start) + snippet + text.substring(end)
        val cursor = start + snippet.length
        return TextFieldValue(text = newText, selection = TextRange(cursor, cursor))
    }

    private val localTagRegex = Regex("""(?i)\[(local|localimg)](\d+)\[/\1]""")

    fun removeLocalAttachmentTag(value: TextFieldValue, removedOneBasedIndex: Int): TextFieldValue {
        if (removedOneBasedIndex <= 0) return value
        val updated = localTagRegex.replace(value.text) { m ->
            val tag = m.groupValues[1]
            val idx = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            when {
                idx == removedOneBasedIndex -> ""
                idx > removedOneBasedIndex -> "[$tag]${idx - 1}[/$tag]"
                else -> m.value
            }
        }
        val cursor = value.selection.start.coerceIn(0, updated.length)
        return TextFieldValue(text = updated, selection = TextRange(cursor, cursor))
    }

    private val formatTagRegex = Regex(
        """(?i)\[/?(?:b|i|u|s|color|size|font|align|float|url|email)(?:=[^\]]+)?]"""
    )

    fun stripFormattingInSelection(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        if (start == end) {
            val cleaned = text.replace(formatTagRegex, "")
            val cursor = start.coerceAtMost(cleaned.length)
            return TextFieldValue(text = cleaned, selection = TextRange(cursor, cursor))
        }
        val selected = text.substring(start, end)
        val cleaned = selected.replace(formatTagRegex, "")
        val newText = text.substring(0, start) + cleaned + text.substring(end)
        return TextFieldValue(text = newText, selection = TextRange(start, start + cleaned.length))
    }

    private val bvidRegex = Regex("""BV[0-9A-Za-z]{10}""")
    private val iframeSrcRegex = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    fun buildBilibiliBbcode(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val extractedSrc = iframeSrcRegex.find(trimmed)?.groupValues?.get(1)?.trim()
        if (!extractedSrc.isNullOrBlank() && extractedSrc.contains("bilibili.com", ignoreCase = true)) {
            return "[Bilibili]$extractedSrc[/Bilibili]"
        }
        if (trimmed.contains("player.bilibili.com/player.html", ignoreCase = true)) {
            return "[Bilibili]$trimmed[/Bilibili]"
        }
        val bvid = bvidRegex.find(trimmed)?.value
        if (bvid != null) {
            return "[Bilibili]//player.bilibili.com/player.html?bvid=$bvid&page=1[/Bilibili]"
        }
        return null
    }

    fun buildTableBbcode(rows: Int, cols: Int): String {
        val safeRows = rows.coerceIn(1, 10)
        val safeCols = cols.coerceIn(1, 6)
        return buildString {
            append("\n[table=98%]\n")
            for (r in 1..safeRows) {
                append("[tr]")
                for (c in 1..safeCols) {
                    val cell = if (r == 1) "表头$c" else "内容"
                    append("[td]$cell[/td]")
                }
                append("[/tr]\n")
            }
            append("[/table]\n")
        }
    }

    fun buildListBbcode(ordered: Boolean, value: TextFieldValue): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        val open = if (ordered) "[list=1]\n" else "[list]\n"
        val items = if (selected.isNotBlank()) {
            selected.lines().filter { it.isNotBlank() }.joinToString("\n") { "[*]${it.trim()}" }
        } else {
            "[*]条目 1\n[*]条目 2"
        }
        return insertAtCursor(value, "\n$open$items\n[/list]\n")
    }

    // --- Preview parser: converts BBCode draft + pending local files to PostContentBlock ---

    private val blockTagRegex = Regex(
        """(?is)\[(quote|code|hide|free|table|img|local|localimg|attach|attachimg|bilibili)(?:=([^\]]*))?](.*?)\[/\1]|\[hr]"""
    )
    private val inlineTagRegex = Regex(
        """(?is)\[(b|i|u|s|color|size|url|email|align|list)(?:=([^\]]*))?](.*?)\[/\1]"""
    )

    fun bbcodeToPreviewBlocks(
        rawBbcode: String,
        pendingFiles: List<PendingUploadFile> = emptyList(),
        bbcodeOff: Boolean = false,
        serverAttachments: Map<String, AttachmentItem> = emptyMap(),
        resolveAttachUrl: (String) -> String = { "" }
    ): List<PostContentBlock> {
        val input = rawBbcode.replace("\r\n", "\n")
        if (input.isBlank() && pendingFiles.isEmpty()) return emptyList()
        if (bbcodeOff) {
            return input.split("\n\n").mapNotNull { para ->
                para.trim().takeIf { it.isNotEmpty() }?.let {
                    PostContentBlock.RichParagraph(listOf(RichSpan(it)))
                }
            }
        }

        val blocks = mutableListOf<PostContentBlock>()
        val referencedLocalIds = mutableSetOf<Int>()
        val referencedServerAids = mutableSetOf<String>()
        var cursor = 0

        for (match in blockTagRegex.findAll(input)) {
            if (match.range.first > cursor) {
                appendParagraphs(input.substring(cursor, match.range.first), blocks)
            }
            val full = match.value
            if (full.equals("[hr]", ignoreCase = true)) {
                blocks.add(PostContentBlock.Divider())
                cursor = match.range.last + 1
                continue
            }
            val tag = match.groupValues[1].lowercase()
            val arg = match.groupValues[2].trim()
            val inner = match.groupValues[3]

            when (tag) {
                "quote" -> {
                    val trimmed = inner.trim()
                    if (trimmed.isNotEmpty()) {
                        blocks.add(
                            PostContentBlock.Quote(
                                title = "引用",
                                content = trimmed,
                                spans = parseInlineSpans(trimmed)
                            )
                        )
                    }
                }
                "code" -> {
                    blocks.add(PostContentBlock.CodeBlock(code = inner.trim('\n')))
                }
                "hide" -> {
                    val hint = if (arg.isNotBlank()) "积分达到 $arg 可见内容（预览）" else "回复可见内容（预览）"
                    blocks.add(PostContentBlock.HiddenReplyRequired("$hint\n${inner.trim()}"))
                }
                "free" -> {
                    blocks.add(PostContentBlock.UnlockedNotice("免费试看区\n${inner.trim()}"))
                }
                "table" -> {
                    val rows = parseTableRows(inner)
                    if (rows.isNotEmpty()) blocks.add(PostContentBlock.Table(rows))
                }
                "img" -> {
                    val url = inner.trim()
                    if (url.isNotEmpty()) blocks.add(PostContentBlock.Image(url = url))
                }
                "bilibili" -> {
                    val src = inner.trim()
                    if (src.isNotEmpty()) {
                        blocks.add(
                            PostContentBlock.RichParagraph(
                                listOf(RichSpan("Bilibili 视频：$src", linkUrl = if (src.startsWith("//")) "https:$src" else src, bold = true))
                            )
                        )
                    }
                }
                "local", "localimg" -> {
                    val idx = inner.trim().toIntOrNull()
                    val file = idx?.let { pendingFiles.getOrNull(it - 1) }
                    if (idx != null && file != null) {
                        referencedLocalIds.add(idx)
                        if (file.isImage) {
                            blocks.add(
                                PostContentBlock.Image(
                                    url = file.previewUri,
                                    originalUrl = file.previewUri,
                                    caption = file.description
                                )
                            )
                        } else {
                            blocks.add(PostContentBlock.Attachment(file.toPreviewAttachment(idx)))
                        }
                    } else {
                        blocks.add(PostContentBlock.RichParagraph(listOf(RichSpan(full))))
                    }
                }
                "attach", "attachimg" -> {
                    val aid = inner.trim().filter(Char::isDigit)
                    if (aid.isNotEmpty()) {
                        referencedServerAids.add(aid)
                        val item = serverAttachments[aid]
                        val isImg = tag == "attachimg" || (item?.isImage ?: true)
                        val url = item?.previewImageUrl
                            ?: item?.downloadUrl?.takeIf { it.isNotBlank() }
                            ?: resolveAttachUrl(aid).takeIf { it.isNotBlank() }
                        if (isImg && !url.isNullOrBlank()) {
                            blocks.add(
                                PostContentBlock.Image(
                                    url = url,
                                    originalUrl = url,
                                    caption = item?.fileName
                                )
                            )
                        } else {
                            blocks.add(
                                PostContentBlock.Attachment(
                                    item ?: AttachmentItem(
                                        aid = aid,
                                        fileName = "附件 #$aid",
                                        downloadUrl = url.orEmpty(),
                                        isImage = isImg
                                    )
                                )
                            )
                        }
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            appendParagraphs(input.substring(cursor), blocks)
        }

        // Trailing pending attachments not explicitly placed with [local]N[/local]
        pendingFiles.forEachIndexed { i, file ->
            val localNum = i + 1
            if (localNum !in referencedLocalIds) {
                if (file.isImage) {
                    blocks.add(
                        PostContentBlock.Image(
                            url = file.previewUri,
                            originalUrl = file.previewUri,
                            caption = file.description
                        )
                    )
                } else {
                    blocks.add(PostContentBlock.Attachment(file.toPreviewAttachment(localNum)))
                }
            }
        }
        // Trailing existing server attachments not explicitly placed with [attach]aid[/attach]
        serverAttachments.forEach { (aid, item) ->
            if (aid !in referencedServerAids) {
                val url = item.previewImageUrl ?: item.downloadUrl.takeIf { it.isNotBlank() }
                if (item.isImage && !url.isNullOrBlank()) {
                    blocks.add(
                        PostContentBlock.Image(
                            url = url,
                            originalUrl = url,
                            caption = item.fileName
                        )
                    )
                } else {
                    blocks.add(PostContentBlock.Attachment(item))
                }
            }
        }
        return blocks
    }

    private fun PendingUploadFile.toPreviewAttachment(index: Int): AttachmentItem {
        val bytes = runCatching { localFile.length() }.getOrDefault(0L)
        val sizeText = when {
            bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> String.format("%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
        val extra = buildList {
            if (description.isNotBlank()) add(description)
            if (readPerm.filter(Char::isDigit).let { it.isNotEmpty() && it != "0" }) add("阅读权限 $readPerm")
            if (price.filter(Char::isDigit).let { it.isNotEmpty() && it != "0" }) add("售价 $price 模载通汇")
        }.joinToString(" · ")
        return AttachmentItem(
            aid = "local_$index",
            fileName = fileName,
            downloadUrl = "",
            sizeText = if (extra.isNotBlank()) "$sizeText · $extra" else sizeText,
            isImage = isImage,
            priceText = price.filter(Char::isDigit).takeIf { it.isNotEmpty() && it != "0" }
        )
    }

    private fun parseTableRows(inner: String): List<List<String>> {
        val trRegex = Regex("""(?is)\[tr](.*?)\[/tr]""")
        val tdRegex = Regex("""(?is)\[td(?:=[^\]]*)?](.*?)\[/td]""")
        return trRegex.findAll(inner).mapNotNull { tr ->
            val cells = tdRegex.findAll(tr.groupValues[1]).map { td ->
                td.groupValues[1].replace(formatTagRegex, "").trim()
            }.toList()
            cells.takeIf { it.isNotEmpty() }
        }.toList()
    }

    private fun appendParagraphs(segment: String, out: MutableList<PostContentBlock>) {
        val alignRegex = Regex("""(?is)\[align=(left|center|right)](.*?)\[/align]""")
        var pos = 0
        for (m in alignRegex.findAll(segment)) {
            if (m.range.first > pos) {
                appendPlainParagraphs(segment.substring(pos, m.range.first), TextAlignMode.START, out)
            }
            val mode = when (m.groupValues[1].lowercase()) {
                "center" -> TextAlignMode.CENTER
                "right" -> TextAlignMode.END
                else -> TextAlignMode.START
            }
            appendPlainParagraphs(m.groupValues[2], mode, out)
            pos = m.range.last + 1
        }
        if (pos < segment.length) {
            appendPlainParagraphs(segment.substring(pos), TextAlignMode.START, out)
        }
    }

    private fun appendPlainParagraphs(
        text: String,
        align: TextAlignMode,
        out: MutableList<PostContentBlock>
    ) {
        val expanded = text.replace(Regex("""(?is)\[list(?:=1)?]\s*(.*?)\s*\[/list]""")) { m ->
            val ordered = m.value.startsWith("[list=1]", ignoreCase = true)
            var idx = 0
            m.groupValues[1].split(Regex("""(?i)\[\*]"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n") { item ->
                    idx++
                    if (ordered) "$idx. $item" else "• $item"
                }
        }
        expanded.split(Regex("""\n{2,}""")).forEach { para ->
            val trimmed = para.trim()
            if (trimmed.isNotEmpty()) {
                val spans = parseInlineSpans(trimmed)
                if (spans.isNotEmpty()) {
                    out.add(PostContentBlock.RichParagraph(spans = spans, alignment = align))
                }
            }
        }
    }

    private fun parseInlineSpans(
        text: String,
        bold: Boolean = false,
        italic: Boolean = false,
        underline: Boolean = false,
        strikethrough: Boolean = false,
        colorHex: String? = null,
        fontScale: Float = 1.0f,
        linkUrl: String? = null
    ): List<RichSpan> {
        val result = mutableListOf<RichSpan>()
        var cursor = 0
        for (match in inlineTagRegex.findAll(text)) {
            if (match.range.first > cursor) {
                val plain = text.substring(cursor, match.range.first)
                if (plain.isNotEmpty()) {
                    result.add(
                        RichSpan(
                            text = plain,
                            bold = bold,
                            italic = italic,
                            underline = underline,
                            strikethrough = strikethrough,
                            colorHex = colorHex,
                            fontScale = fontScale,
                            linkUrl = linkUrl
                        )
                    )
                }
            }
            val tag = match.groupValues[1].lowercase()
            val arg = match.groupValues[2].trim().trim('"', '\'')
            val inner = match.groupValues[3]
            val childSpans = when (tag) {
                "b" -> parseInlineSpans(inner, true, italic, underline, strikethrough, colorHex, fontScale, linkUrl)
                "i" -> parseInlineSpans(inner, bold, true, underline, strikethrough, colorHex, fontScale, linkUrl)
                "u" -> parseInlineSpans(inner, bold, italic, true, strikethrough, colorHex, fontScale, linkUrl)
                "s" -> parseInlineSpans(inner, bold, italic, underline, true, colorHex, fontScale, linkUrl)
                "color" -> parseInlineSpans(inner, bold, italic, underline, strikethrough, normalizeColor(arg) ?: colorHex, fontScale, linkUrl)
                "size" -> parseInlineSpans(inner, bold, italic, underline, strikethrough, colorHex, mapDiscuzSizeScale(arg) ?: fontScale, linkUrl)
                "url" -> {
                    val target = arg.ifBlank { inner.trim() }
                    parseInlineSpans(inner.ifBlank { target }, bold, italic, true, strikethrough, colorHex, fontScale, target)
                }
                "email" -> {
                    val target = arg.ifBlank { inner.trim() }
                    parseInlineSpans(inner.ifBlank { target }, bold, italic, true, strikethrough, colorHex, fontScale, "mailto:$target")
                }
                else -> parseInlineSpans(inner, bold, italic, underline, strikethrough, colorHex, fontScale, linkUrl)
            }
            result.addAll(childSpans)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            val tail = text.substring(cursor)
            if (tail.isNotEmpty()) {
                result.add(
                    RichSpan(
                        text = tail,
                        bold = bold,
                        italic = italic,
                        underline = underline,
                        strikethrough = strikethrough,
                        colorHex = colorHex,
                        fontScale = fontScale,
                        linkUrl = linkUrl
                    )
                )
            }
        }
        return result
    }

    private fun normalizeColor(raw: String): String? {
        val c = raw.trim().lowercase()
        if (Regex("""^#[0-9a-f]{6}$""").matches(c)) return c
        return when (c) {
            "red" -> "#D93025"
            "blue" -> "#1A73E8"
            "green" -> "#188038"
            "orange" -> "#E37400"
            "purple" -> "#8430CE"
            "gray", "grey" -> "#5F6368"
            "black" -> "#202124"
            else -> null
        }
    }

    private fun mapDiscuzSizeScale(raw: String): Float? = when (raw.trim().lowercase().removeSuffix("px")) {
        "1" -> 0.8f
        "2" -> 0.9f
        "3" -> 1.0f
        "4" -> 1.15f
        "5" -> 1.35f
        "6" -> 1.6f
        "7" -> 1.85f
        else -> raw.toFloatOrNull()?.div(15f)?.coerceIn(0.8f, 1.9f)
    }
}
