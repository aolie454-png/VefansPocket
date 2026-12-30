package com.vefans.pocket

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.vefans.pocket.data.model.PendingUploadFile
import com.vefans.pocket.data.model.PollDraft
import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.TextAlignMode
import com.vefans.pocket.data.parser.VefansHtmlParser
import com.vefans.pocket.ui.screens.post.BbcodeEditorHelper
import com.vefans.pocket.ui.screens.post.EditorBlock
import com.vefans.pocket.ui.screens.post.InlineStyle
import com.vefans.pocket.ui.screens.post.InlineStyleSpan
import com.vefans.pocket.ui.screens.post.WysiwygDocument
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PostEditorAndFormTest {
    private val parser = VefansHtmlParser { path ->
        if (path.startsWith("http")) path else "https://bbs.vefans.com/$path"
    }

    @Test
    fun parseNewThreadFormMetaExtractsRealSiteCapabilitiesAndLimits() {
        val html = """
            <html><body>
            <div id="nav"><a href="forumdisplay.php?fid=145">巴士mod</a></div>
            <form id="postform" action="post.php?action=newthread&amp;fid=145&amp;topicsubmit=yes">
              <input type="hidden" name="formhash" value="abc12345" />
              <select name="typeid">
                <option value="0">&nbsp;</option>
                <option value="47">巴士</option>
                <option value="48">小车</option>
              </select>
              <input type="checkbox" name="parseurloff" value="1" />
              <input type="checkbox" name="smileyoff" value="1" />
              <input type="checkbox" name="bbcodeoff" value="1" />
              <input type="checkbox" name="usesig" value="1" />
              <input type="checkbox" name="emailnotify" value="1" />
              <input type="checkbox" name="addtoblog" value="1" />
              <tbody id="attachbody">
                <input type="file" name="attach[]" />
                <input type="text" name="attachperm[]" value="0" />
                <input type="text" name="attachdesc[]" value="" />
              </tbody>
              <p>文件尺寸: 小於 16383.999023438 kb，可用擴展名: jpg, png, zip, rar, 7z</p>
              <tbody id="adv">
                <input type="radio" name="iconid" value="0" checked="checked" />無
                <input type="radio" name="iconid" value="1" /><img src="images/icons/icon1.gif" />
                <input type="radio" name="iconid" value="2" /><img src="images/icons/icon2.gif" />
              </tbody>
            </form>
            </body></html>
        """
        val meta = parser.parseNewThreadFormMeta(html, "145", poll = false)
        assertEquals("巴士mod", meta.forumName)
        assertEquals("abc12345", meta.formHash)
        assertEquals(2, meta.typeOptions.size)
        assertTrue(meta.canUploadAttach)
        assertTrue(meta.hasAttachPerm)
        assertFalse(meta.hasAttachPrice)
        assertFalse(meta.hasPrice)
        assertFalse(meta.hasReadPerm)
        assertFalse(meta.hasTags)
        assertTrue(meta.hasEmailNotify)
        assertTrue(meta.hasAddToBlog)
        assertFalse(meta.hasAnonymous)
        assertEquals(16384, meta.maxAttachSizeKb)
        assertEquals(listOf("jpg", "png", "zip", "rar", "7z"), meta.allowedAttachExts)
    }

    @Test
    fun parseNewThreadFormMetaDetectsHighPrivilegeFieldsAndPollVisibleOption() {
        val pollHtml = """
            <html><body>
            <form id="postform" action="post.php?action=newthread&amp;fid=10&amp;topicsubmit=yes">
              <input type="hidden" name="formhash" value="fh99" />
              <input type="text" name="expiration" value="0" />
              <input type="checkbox" name="visiblepoll" value="1" />提交投票後結果才可見
              <input type="checkbox" name="multiplepoll" value="1" />多選投票
              <input type="text" name="maxchoices" value="50" />
              <textarea name="polloptions"></textarea>
              <span>每行填寫 1 個選項最多可填寫 50 個選項</span>
              <div><input type="text" name="price" value="0" />最高 200</div>
              <input type="text" name="readperm" value="0" />
              <input type="text" name="tags" value="" />
              <input type="checkbox" name="isanonymous" value="1" />
            </form>
            </body></html>
        """
        val meta = parser.parseNewThreadFormMeta(pollHtml, "10", poll = true)
        assertFalse(meta.canUploadAttach)
        assertTrue(meta.hasPrice)
        assertEquals(200, meta.maxPrice)
        assertTrue(meta.hasReadPerm)
        assertTrue(meta.hasTags)
        assertTrue(meta.hasAnonymous)
        val pollFields = requireNotNull(meta.pollFields)
        assertEquals("multiplepoll", pollFields.multipleName)
        assertEquals("visiblepoll", pollFields.visiblePollName)
        assertEquals(50, pollFields.limit)

        val encoded = pollFields.encode(PollDraft("选项A\n选项B\n选项C", choices = "2", days = "7", visiblePoll = true))
        assertTrue(encoded.contains("multiplepoll" to "1"))
        assertTrue(encoded.contains("visiblepoll" to "1"))
        assertTrue(encoded.contains("maxchoices" to "2"))
        assertTrue(encoded.contains("expiration" to "7"))
    }

    @Test
    fun bbcodeEditorTransformsWrapInsertAndStripCorrectly() {
        val selected = TextFieldValue("hello world", TextRange(6, 11))
        val bolded = BbcodeEditorHelper.wrapSelection(selected, "[b]", "[/b]", "文字")
        assertEquals("hello [b]world[/b]", bolded.text)
        assertEquals(TextRange(18, 18), bolded.selection)

        val emptyCursor = TextFieldValue("hi ", TextRange(3, 3))
        val placeholder = BbcodeEditorHelper.wrapSelection(emptyCursor, "[i]", "[/i]", "斜体")
        assertEquals("hi [i]斜体[/i]", placeholder.text)
        assertEquals(TextRange(6, 8), placeholder.selection)

        val stripped = BbcodeEditorHelper.stripFormattingInSelection(
            TextFieldValue("[b]保留[/b] [color=#D93025]清除[/color]", TextRange(10, 36))
        )
        assertEquals("[b]保留[/b] 清除", stripped.text)
    }

    @Test
    fun bilibiliBuilderHandlesBvidUrlAndIframe() {
        assertEquals(
            "[Bilibili]//player.bilibili.com/player.html?bvid=BV1xx411c7mD&page=1[/Bilibili]",
            BbcodeEditorHelper.buildBilibiliBbcode("https://www.bilibili.com/video/BV1xx411c7mD/?spm_id_from=333")
        )
        assertEquals(
            "[Bilibili]//player.bilibili.com/player.html?bvid=BV1xx411c7mD&page=1[/Bilibili]",
            BbcodeEditorHelper.buildBilibiliBbcode("BV1xx411c7mD")
        )
        assertEquals(
            "[Bilibili]//player.bilibili.com/player.html?aid=123&bvid=BV1xx411c7mD[/Bilibili]",
            BbcodeEditorHelper.buildBilibiliBbcode("""<iframe src="//player.bilibili.com/player.html?aid=123&bvid=BV1xx411c7mD"></iframe>""")
        )
        assertNull(BbcodeEditorHelper.buildBilibiliBbcode("not a video"))
    }

    @Test
    fun previewBlocksRenderBbcodeAndPendingAttachments() {
        val imgFile = PendingUploadFile(fileName = "bus.jpg", mimeType = "image/jpeg", localFile = File("bus.jpg"), description = "前视图")
        val zipFile = PendingUploadFile(fileName = "mod.7z", mimeType = "application/x-7z-compressed", localFile = File("mod.7z"), price = "20")
        val bbcode = """
            [b]宇通涂装[/b]
            [quote]原作者说明[/quote]
            [local]1[/local]
            [hide=50]网盘链接[/hide]
            [hr]
            [table][tr][td]版本[/td][td]v1.0[/td][/tr][/table]
        """.trimIndent()
        val blocks = BbcodeEditorHelper.bbcodeToPreviewBlocks(bbcode, listOf(imgFile, zipFile))

        assertTrue(blocks.any { it is PostContentBlock.RichParagraph && it.spans.any { s -> s.bold && s.text == "宇通涂装" } })
        assertTrue(blocks.any { it is PostContentBlock.Quote && it.content == "原作者说明" })
        assertTrue(blocks.any { it is PostContentBlock.Image && it.caption == "前视图" })
        assertTrue(blocks.any { it is PostContentBlock.HiddenReplyRequired && it.message.contains("50") })
        assertTrue(blocks.any { it is PostContentBlock.Divider })
        assertTrue(blocks.any { it is PostContentBlock.Table && it.rows == listOf(listOf("版本", "v1.0")) })
        // zipFile was not explicitly inserted via [local]2[/local], so it should appear as trailing attachment
        assertTrue(blocks.any { it is PostContentBlock.Attachment && it.item.fileName == "mod.7z" && it.item.priceText == "20" })

        val plainBlocks = BbcodeEditorHelper.bbcodeToPreviewBlocks("[b]raw[/b]", emptyList(), bbcodeOff = true)
        assertEquals(1, plainBlocks.size)
        assertEquals("[b]raw[/b]", (plainBlocks[0] as PostContentBlock.RichParagraph).plainText)
    }

    @Test
    fun removeLocalAttachmentTagCleansTargetAndRenumbersFollowing() {
        val original = TextFieldValue("图一[local]1[/local] 图二[local]2[/local] 图三[localimg]3[/localimg]")
        val afterRemoveFirst = BbcodeEditorHelper.removeLocalAttachmentTag(original, 1)
        assertEquals("图一 图二[local]1[/local] 图三[localimg]2[/localimg]", afterRemoveFirst.text)
    }

    @Test
    fun wysiwygSpansTrackTypingSelectionAndRoundTripBbcode() {
        val typed = WysiwygDocument.updateSpansForTextEdit(
            oldText = "你好",
            newText = "你好世界",
            oldSpans = emptyList(),
            activeStyle = InlineStyle(bold = true, colorHex = "#D93025")
        )
        assertEquals(1, typed.size)
        assertEquals(2, typed[0].start)
        assertEquals(4, typed[0].end)
        assertTrue(typed[0].style.bold)
        assertEquals("#D93025", typed[0].style.colorHex)

        val file = PendingUploadFile(id = "f1", fileName = "shot.jpg", mimeType = "image/jpeg", localFile = File("shot.jpg"))
        val blocks = listOf(
            EditorBlock.Paragraph(text = "你好世界", spans = typed, alignment = TextAlignMode.CENTER),
            EditorBlock.Quote(text = "引用文字"),
            EditorBlock.Hidden(text = "提取码 1234", minCredits = "50"),
            EditorBlock.LocalAttachment(fileId = "f1"),
            EditorBlock.Divider()
        )
        val bbcode = WysiwygDocument.toBbcode(blocks, listOf(file))
        assertTrue(bbcode.contains("[align=center]你好[color=#D93025][b]世界[/b][/color][/align]"))
        assertTrue(bbcode.contains("[quote]引用文字[/quote]"))
        assertTrue(bbcode.contains("[hide=50]提取码 1234[/hide]"))
        assertTrue(bbcode.contains("[local]1[/local]"))
        assertTrue(bbcode.contains("[hr]"))

        val parsed = WysiwygDocument.fromBbcode(bbcode, listOf(file))
        val firstPara = parsed.first() as EditorBlock.Paragraph
        assertEquals("你好世界", firstPara.text)
        assertEquals(TextAlignMode.CENTER, firstPara.alignment)
        assertEquals(1, firstPara.spans.size)
        assertTrue(firstPara.spans[0].style.bold)
        assertEquals("#D93025", firstPara.spans[0].style.colorHex)
        assertTrue(parsed.any { it is EditorBlock.Quote && it.text == "引用文字" })
        assertTrue(parsed.any { it is EditorBlock.Hidden && it.minCredits == "50" && it.text == "提取码 1234" })
        assertTrue(parsed.any { it is EditorBlock.LocalAttachment && it.fileId == "f1" })
        assertTrue(parsed.any { it is EditorBlock.Divider })

        val attachBlocks = WysiwygDocument.fromBbcode(
            rawBbcode = "正文\n[attach]8899[/attach]",
            resolveAttachUrl = { aid -> "https://bbs.vefans.com/attachment.php?aid=$aid&noupdate=yes" }
        )
        assertTrue(attachBlocks.any { it is EditorBlock.ServerAttachment && it.aid == "8899" && it.previewUrl?.contains("aid=8899") == true })
        assertTrue(WysiwygDocument.toBbcode(attachBlocks).contains("[attach]8899[/attach]"))

        val attachPreview = BbcodeEditorHelper.bbcodeToPreviewBlocks(
            rawBbcode = "正文\n[attach]8899[/attach]",
            resolveAttachUrl = { aid -> "https://bbs.vefans.com/attachment.php?aid=$aid&noupdate=yes" }
        )
        assertTrue(attachPreview.any { it is PostContentBlock.Image && it.url.contains("aid=8899") })
    }

    @Test fun everyRemovalPreservesTheOrderOfAllRemainingLocalReferences() {
        for (count in 1..9) for (removed in 1..count) {
            val ids = (1..count).toList() + (count downTo 1)
            fun tag(id: Int, number: Int): String {
                val name = if (id % 2 == 0) "local" else "localimg"
                return "[$name]$number[/$name]"
            }
            val original = ids.joinToString("|") { tag(it, it) }
            val retained = (1..count).filter { it != removed }
            val expected = ids.joinToString("|") { if (it == removed) "" else tag(it, retained.indexOf(it) + 1) }
            assertEquals(expected, BbcodeEditorHelper.removeLocalAttachmentTag(TextFieldValue(original), removed).text)
        }
    }
}
