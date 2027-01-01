package com.vefans.pocket.ui.screens.post

import com.vefans.pocket.data.model.AttachmentItem
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.TextAlignMode
import java.util.UUID

internal data class InlineStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val colorHex: String? = null,
    val sizeLevel: Int? = null,
    val linkUrl: String? = null
) {
    val isPlain: Boolean
        get() = !bold && !italic && !underline && !strikethrough &&
            colorHex == null && sizeLevel == null && linkUrl == null
}

internal data class InlineStyleSpan(
    val start: Int,
    val end: Int,
    val style: InlineStyle
)

internal sealed interface EditorBlock {
    val id: String

    data class Paragraph(
        override val id: String = newBlockId(),
        val text: String = "",
        val spans: List<InlineStyleSpan> = emptyList(),
        val alignment: TextAlignMode = TextAlignMode.START
    ) : EditorBlock

    data class Quote(
        override val id: String = newBlockId(),
        val text: String = ""
    ) : EditorBlock

    data class Code(
        override val id: String = newBlockId(),
        val code: String = ""
    ) : EditorBlock

    data class Hidden(
        override val id: String = newBlockId(),
        val text: String = "",
        val minCredits: String = ""
    ) : EditorBlock

    data class FreePreview(
        override val id: String = newBlockId(),
        val text: String = ""
    ) : EditorBlock

    data class Divider(
        override val id: String = newBlockId()
    ) : EditorBlock

    data class Table(
        override val id: String = newBlockId(),
        val rows: List<List<String>> = listOf(listOf("表头1", "表头2"), listOf("", ""))
    ) : EditorBlock

    data class BulletList(
        override val id: String = newBlockId(),
        val ordered: Boolean = false,
        val items: List<String> = listOf("", "")
    ) : EditorBlock

    data class RemoteImage(
        override val id: String = newBlockId(),
        val url: String
    ) : EditorBlock

    data class LocalAttachment(
        override val id: String = newBlockId(),
        val fileId: String
    ) : EditorBlock

    data class ServerAttachment(
        override val id: String = newBlockId(),
        val aid: String,
        val fileName: String = "",
        val previewUrl: String? = null,
        val isImage: Boolean = true
    ) : EditorBlock

    data class BilibiliVideo(
        override val id: String = newBlockId(),
        val srcUrl: String,
        val label: String = ""
    ) : EditorBlock
}

internal fun newBlockId(): String = UUID.randomUUID().toString()

internal object WysiwygDocument {

    /**
     * Updates character-range style spans when a paragraph's plain text changes from [oldText]
     * to [newText], applying [activeStyle] to any newly inserted characters.
     */
    fun updateSpansForTextEdit(
        oldText: String,
        newText: String,
        oldSpans: List<InlineStyleSpan>,
        activeStyle: InlineStyle
    ): List<InlineStyleSpan> {
        if (oldText == newText) return normalizeSpans(oldSpans, newText.length)
        val minLen = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
        var suffix = 0
        while (suffix < minLen - prefix &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix++
        }
        val oldEnd = oldText.length - suffix
        val newEnd = newText.length - suffix
        val delta = newText.length - oldText.length

        val adjusted = mutableListOf<InlineStyleSpan>()
        for (span in oldSpans) {
            if (span.style.isPlain || span.end <= span.start) continue
            when {
                // Strictly before edited region
                span.end <= prefix -> adjusted.add(span)
                // Strictly after edited region
                span.start >= oldEnd -> adjusted.add(span.copy(start = span.start + delta, end = span.end + delta))
                // Spans across the entire edited region
                span.start < prefix && span.end > oldEnd -> {
                    if (newEnd > prefix) {
                        adjusted.add(span.copy(end = prefix))
                        adjusted.add(span.copy(start = newEnd, end = span.end + delta))
                    } else {
                        adjusted.add(span.copy(end = span.end + delta))
                    }
                }
                // Overlaps start of edited region
                span.start < prefix -> {
                    adjusted.add(span.copy(end = prefix))
                }
                // Overlaps end of edited region
                span.end > oldEnd -> {
                    adjusted.add(span.copy(start = newEnd, end = span.end + delta))
                }
                // Completely inside deleted region -> drop
                else -> Unit
            }
        }
        if (newEnd > prefix && !activeStyle.isPlain) {
            adjusted.add(InlineStyleSpan(prefix, newEnd, activeStyle))
        }
        return normalizeSpans(adjusted, newText.length)
    }

    /**
     * Applies [transform] to the character range [rangeStart, rangeEnd) in [spans].
     */
    fun applyStyleToRange(
        textLength: Int,
        spans: List<InlineStyleSpan>,
        rangeStart: Int,
        rangeEnd: Int,
        transform: (InlineStyle) -> InlineStyle
    ): List<InlineStyleSpan> {
        val start = rangeStart.coerceIn(0, textLength)
        val end = rangeEnd.coerceIn(start, textLength)
        if (start >= end) return normalizeSpans(spans, textLength)

        val charStyles = Array(textLength) { plain }
        for (s in spans) {
            val a = s.start.coerceIn(0, textLength)
            val b = s.end.coerceIn(a, textLength)
            for (i in a until b) charStyles[i] = s.style
        }
        for (i in start until end) {
            charStyles[i] = transform(charStyles[i])
        }
        return spansFromCharStyles(charStyles)
    }

    fun styleAt(spans: List<InlineStyleSpan>, offset: Int): InlineStyle {
        val probe = (offset - 1).coerceAtLeast(0)
        return spans.firstOrNull { probe in it.start until it.end }?.style ?: InlineStyle()
    }

    fun rangeHasStyle(
        spans: List<InlineStyleSpan>,
        rangeStart: Int,
        rangeEnd: Int,
        predicate: (InlineStyle) -> Boolean
    ): Boolean {
        if (rangeStart >= rangeEnd) return false
        // Predicates are pure. Imported overlapping spans retain first-match precedence.
        var cursor = rangeStart
        var previous = Int.MIN_VALUE
        for (span in spans) {
            if (span.start < previous || span.start >= span.end) {
                return (rangeStart until rangeEnd).all { pos ->
                    predicate(spans.firstOrNull { pos in it.start until it.end }?.style ?: plain)
                }
            }
            previous = span.end
        }
        for (span in spans) {
            if (span.end <= cursor || span.start >= span.end) continue
            if (span.start >= rangeEnd) break
            if (cursor < span.start && !predicate(plain)) return false
            if (!predicate(span.style)) return false
            cursor = span.end
            if (cursor >= rangeEnd) return true
        }
        return predicate(plain)
    }

    private val plain = InlineStyle()

    private fun spansFromCharStyles(charStyles: Array<InlineStyle>): List<InlineStyleSpan> {
        val out = mutableListOf<InlineStyleSpan>()
        var i = 0
        while (i < charStyles.size) {
            val st = charStyles[i]
            var j = i + 1
            while (j < charStyles.size && charStyles[j] == st) j++
            if (!st.isPlain) out.add(InlineStyleSpan(i, j, st))
            i = j
        }
        return out
    }

    private fun normalizeSpans(spans: List<InlineStyleSpan>, textLength: Int): List<InlineStyleSpan> {
        if (textLength <= 0 || spans.isEmpty()) return emptyList()
        var end = 0
        var last = plain
        if (spans.all { span ->
                val valid = span.start >= end && span.start < span.end && span.end <= textLength &&
                    !span.style.isPlain && (span.start != end || span.style != last)
                end = span.end
                last = span.style
                valid
            }) return spans.toList()
        val charStyles = Array(textLength) { plain }
        for (s in spans) {
            if (s.style.isPlain) continue
            val a = s.start.coerceIn(0, textLength)
            val b = s.end.coerceIn(a, textLength)
            for (i in a until b) charStyles[i] = s.style
        }
        return spansFromCharStyles(charStyles)
    }

    // --- Serialization: EditorBlock list -> Discuz! 6.x BBCode ---

    fun toBbcode(
        blocks: List<EditorBlock>,
        pendingFiles: List<PendingUploadFile> = emptyList()
    ): String {
        val parts = mutableListOf<String>()
        for (block in blocks) {
            when (block) {
                is EditorBlock.Paragraph -> {
                    val encoded = encodeInlineSpans(block.text, block.spans)
                    if (encoded.isNotBlank()) {
                        val aligned = when (block.alignment) {
                            TextAlignMode.CENTER -> "[align=center]$encoded[/align]"
                            TextAlignMode.END -> "[align=right]$encoded[/align]"
                            TextAlignMode.START -> encoded
                        }
                        parts.add(aligned)
                    }
                }
                is EditorBlock.Quote -> {
                    if (block.text.isNotBlank()) parts.add("[quote]${block.text.trim()}[/quote]")
                }
                is EditorBlock.Code -> {
                    if (block.code.isNotBlank()) parts.add("[code]${block.code}[/code]")
                }
                is EditorBlock.Hidden -> {
                    if (block.text.isNotBlank()) {
                        val credits = block.minCredits.filter(Char::isDigit)
                        val open = if (credits.isNotEmpty() && credits != "0") "[hide=$credits]" else "[hide]"
                        parts.add("$open${block.text.trim()}[/hide]")
                    }
                }
                is EditorBlock.FreePreview -> {
                    if (block.text.isNotBlank()) parts.add("[free]${block.text.trim()}[/free]")
                }
                is EditorBlock.Divider -> parts.add("[hr]")
                is EditorBlock.Table -> {
                    val nonEmptyRows = block.rows.filter { row -> row.any { it.isNotBlank() } }
                    if (nonEmptyRows.isNotEmpty()) {
                        val tableBb = buildString {
                            append("[table=98%]\n")
                            nonEmptyRows.forEach { row ->
                                append("[tr]")
                                row.forEach { cell -> append("[td]${cell.trim()}[/td]") }
                                append("[/tr]\n")
                            }
                            append("[/table]")
                        }
                        parts.add(tableBb)
                    }
                }
                is EditorBlock.BulletList -> {
                    val items = block.items.map { it.trim() }.filter { it.isNotEmpty() }
                    if (items.isNotEmpty()) {
                        val open = if (block.ordered) "[list=1]" else "[list]"
                        parts.add(open + "\n" + items.joinToString("\n") { "[*]$it" } + "\n[/list]")
                    }
                }
                is EditorBlock.RemoteImage -> {
                    if (block.url.isNotBlank()) parts.add("[img]${block.url.trim()}[/img]")
                }
                is EditorBlock.LocalAttachment -> {
                    val idx = pendingFiles.indexOfFirst { it.id == block.fileId }
                    if (idx >= 0) parts.add("[local]${idx + 1}[/local]")
                }
                is EditorBlock.ServerAttachment -> {
                    if (block.aid.isNotBlank()) parts.add("[attach]${block.aid}[/attach]")
                }
                is EditorBlock.BilibiliVideo -> {
                    if (block.srcUrl.isNotBlank()) parts.add("[Bilibili]${block.srcUrl.trim()}[/Bilibili]")
                }
            }
        }
        return parts.joinToString("\n\n")
    }

    private fun encodeInlineSpans(text: String, spans: List<InlineStyleSpan>): String {
        if (text.isEmpty()) return ""
        val normalized = normalizeSpans(spans, text.length)
        if (normalized.isEmpty()) return text
        val sb = StringBuilder()
        var cursor = 0
        for (span in normalized) {
            if (span.start > cursor) sb.append(text, cursor, span.start)
            val chunk = text.substring(span.start, span.end)
            sb.append(wrapStyleTags(chunk, span.style))
            cursor = span.end
        }
        if (cursor < text.length) sb.append(text, cursor, text.length)
        return sb.toString()
    }

    private fun wrapStyleTags(chunk: String, style: InlineStyle): String {
        var out = chunk
        if (style.bold) out = "[b]$out[/b]"
        if (style.italic) out = "[i]$out[/i]"
        if (style.underline) out = "[u]$out[/u]"
        if (style.strikethrough) out = "[s]$out[/s]"
        style.colorHex?.let { out = "[color=$it]$out[/color]" }
        style.sizeLevel?.let { out = "[size=$it]$out[/size]" }
        style.linkUrl?.let { out = "[url=$it]$out[/url]" }
        return out
    }

    // --- Deserialization: Discuz! 6.x BBCode -> EditorBlock list ---

    private val blockTagRegex = Regex(
        """(?is)\[(quote|code|hide|free|table|list|img|local|localimg|attach|attachimg|bilibili)(?:=([^\]]*))?](.*?)\[/\1]|\[hr]"""
    )
    private val alignBlockRegex = Regex("""(?is)\[align=(left|center|right)](.*?)\[/align]""")
    private val inlineTagRegex = Regex(
        """(?is)\[(b|i|u|s|color|size|url|email)(?:=([^\]]*))?](.*?)\[/\1]"""
    )

    fun fromBbcode(
        rawBbcode: String,
        pendingFiles: List<PendingUploadFile> = emptyList(),
        serverAttachments: Map<String, AttachmentItem> = emptyMap(),
        resolveAttachUrl: (String) -> String = { "" }
    ): List<EditorBlock> {
        val input = rawBbcode.replace("\r\n", "\n")
        if (input.isBlank()) return listOf(EditorBlock.Paragraph())

        val blocks = mutableListOf<EditorBlock>()
        var cursor = 0
        for (match in blockTagRegex.findAll(input)) {
            if (match.range.first > cursor) {
                parseParagraphBlocks(input.substring(cursor, match.range.first), blocks)
            }
            val full = match.value
            if (full.equals("[hr]", ignoreCase = true)) {
                blocks.add(EditorBlock.Divider())
                cursor = match.range.last + 1
                continue
            }
            val tag = match.groupValues[1].lowercase()
            val arg = match.groupValues[2].trim()
            val inner = match.groupValues[3]
            when (tag) {
                "quote" -> blocks.add(EditorBlock.Quote(text = inner.trim()))
                "code" -> blocks.add(EditorBlock.Code(code = inner.trim('\n')))
                "hide" -> blocks.add(EditorBlock.Hidden(text = inner.trim(), minCredits = arg.filter(Char::isDigit)))
                "free" -> blocks.add(EditorBlock.FreePreview(text = inner.trim()))
                "table" -> {
                    val trRegex = Regex("""(?is)\[tr](.*?)\[/tr]""")
                    val tdRegex = Regex("""(?is)\[td(?:=[^\]]*)?](.*?)\[/td]""")
                    val rows = trRegex.findAll(inner).mapNotNull { tr ->
                        tdRegex.findAll(tr.groupValues[1]).map { it.groupValues[1].trim() }.toList()
                            .takeIf { it.isNotEmpty() }
                    }.toList()
                    if (rows.isNotEmpty()) blocks.add(EditorBlock.Table(rows = rows))
                }
                "list" -> {
                    val items = inner.split(Regex("""(?i)\[\*]"""))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    blocks.add(
                        EditorBlock.BulletList(
                            ordered = arg == "1",
                            items = items.ifEmpty { listOf("") }
                        )
                    )
                }
                "img" -> {
                    val url = inner.trim()
                    if (url.isNotEmpty()) blocks.add(EditorBlock.RemoteImage(url = url))
                }
                "bilibili" -> {
                    val src = inner.trim()
                    if (src.isNotEmpty()) {
                        val bvid = Regex("""BV[0-9A-Za-z]{10}""").find(src)?.value.orEmpty()
                        blocks.add(EditorBlock.BilibiliVideo(srcUrl = src, label = bvid.ifBlank { src }))
                    }
                }
                "local", "localimg" -> {
                    val idx = inner.trim().toIntOrNull()
                    val file = idx?.let { pendingFiles.getOrNull(it - 1) }
                    if (file != null) {
                        blocks.add(EditorBlock.LocalAttachment(fileId = file.id))
                    }
                }
                "attach", "attachimg" -> {
                    val aid = inner.trim().filter(Char::isDigit)
                    if (aid.isNotEmpty()) {
                        val item = serverAttachments[aid]
                        val isImg = tag == "attachimg" || (item?.isImage ?: true)
                        val url = item?.previewImageUrl
                            ?: item?.downloadUrl?.takeIf { it.isNotBlank() }
                            ?: resolveAttachUrl(aid).takeIf { it.isNotBlank() }
                        blocks.add(
                            EditorBlock.ServerAttachment(
                                aid = aid,
                                fileName = item?.fileName.orEmpty().ifBlank { "附件 #$aid" },
                                previewUrl = url,
                                isImage = isImg
                            )
                        )
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            parseParagraphBlocks(input.substring(cursor), blocks)
        }
        if (blocks.isEmpty()) blocks.add(EditorBlock.Paragraph())
        if (blocks.last() !is EditorBlock.Paragraph) blocks.add(EditorBlock.Paragraph())
        return blocks
    }

    private fun parseParagraphBlocks(segment: String, out: MutableList<EditorBlock>) {
        var pos = 0
        for (m in alignBlockRegex.findAll(segment)) {
            if (m.range.first > pos) {
                addSplitParagraphs(segment.substring(pos, m.range.first), TextAlignMode.START, out)
            }
            val align = when (m.groupValues[1].lowercase()) {
                "center" -> TextAlignMode.CENTER
                "right" -> TextAlignMode.END
                else -> TextAlignMode.START
            }
            addSplitParagraphs(m.groupValues[2], align, out)
            pos = m.range.last + 1
        }
        if (pos < segment.length) {
            addSplitParagraphs(segment.substring(pos), TextAlignMode.START, out)
        }
    }

    private fun addSplitParagraphs(text: String, align: TextAlignMode, out: MutableList<EditorBlock>) {
        text.split(Regex("""\n{2,}""")).forEach { chunk ->
            val trimmed = chunk.trim('\n')
            if (trimmed.isNotEmpty()) {
                val (plain, spans) = parseInlineToPlainAndSpans(trimmed)
                out.add(EditorBlock.Paragraph(text = plain, spans = spans, alignment = align))
            }
        }
    }

    private fun parseInlineToPlainAndSpans(raw: String): Pair<String, List<InlineStyleSpan>> {
        val sb = StringBuilder()
        val spans = mutableListOf<InlineStyleSpan>()

        fun walk(text: String, style: InlineStyle) {
            var cursor = 0
            for (match in inlineTagRegex.findAll(text)) {
                if (match.range.first > cursor) {
                    val start = sb.length
                    sb.append(text, cursor, match.range.first)
                    if (!style.isPlain && sb.length > start) {
                        spans.add(InlineStyleSpan(start, sb.length, style))
                    }
                }
                val tag = match.groupValues[1].lowercase()
                val arg = match.groupValues[2].trim().trim('"', '\'')
                val inner = match.groupValues[3]
                val nextStyle = when (tag) {
                    "b" -> style.copy(bold = true)
                    "i" -> style.copy(italic = true)
                    "u" -> style.copy(underline = true)
                    "s" -> style.copy(strikethrough = true)
                    "color" -> style.copy(colorHex = normalizeColor(arg) ?: style.colorHex)
                    "size" -> style.copy(sizeLevel = arg.toIntOrNull()?.coerceIn(1, 7) ?: style.sizeLevel)
                    "url" -> style.copy(underline = true, linkUrl = arg.ifBlank { inner.trim() })
                    "email" -> style.copy(underline = true, linkUrl = "mailto:${arg.ifBlank { inner.trim() }}")
                    else -> style
                }
                walk(inner.ifEmpty { arg }, nextStyle)
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                val start = sb.length
                sb.append(text, cursor, text.length)
                if (!style.isPlain && sb.length > start) {
                    spans.add(InlineStyleSpan(start, sb.length, style))
                }
            }
        }

        walk(raw, InlineStyle())
        val plain = sb.toString()
        return plain to normalizeSpans(spans, plain.length)
    }

    private fun normalizeColor(raw: String): String? {
        val c = raw.trim().lowercase()
        if (Regex("""^#[0-9a-f]{6}$""").matches(c)) return c.uppercase()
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
}
