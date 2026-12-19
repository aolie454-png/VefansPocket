package com.vefans.pocket

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.*
import com.vefans.pocket.ui.screens.forum.BoardRules
import com.vefans.pocket.ui.theme.VefansTheme

@Preview(showBackground = true, widthDp = 390, heightDp = 820)
@Composable
fun ForumPreview() {
    val rules = listOf(
        BoardRuleBlock.Paragraph(listOf(RichSpan("巴士模拟 2 · 截图分享区", bold = true, fontScale = 1.12f)), TextAlignMode.CENTER),
        BoardRuleBlock.Paragraph(listOf(RichSpan("1. 本区仅供截图交流，"), RichSpan("请勿发布下载链接。", bold = true, colorHex = "#B91C36"))),
        BoardRuleBlock.Paragraph(listOf(RichSpan("2. 每人每日最多发布三篇主题，请勿重复回帖。"))),
        BoardRuleBlock.Paragraph(listOf(RichSpan("3. 上传图片前请阅读"), RichSpan("图片发布说明", underline = true, linkUrl = "https://bbs.vefans.com/")))
    )
    VefansTheme {
        Surface(Modifier.fillMaxSize(), color = VefansTheme.colors.surface) {
            Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState())) {
                Text("OMSI 2 日常区", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                BoardRules(rules) {}
            }
        }
    }
}
