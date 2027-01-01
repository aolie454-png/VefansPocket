package com.vefans.pocket.ui.screens.thread

import com.vefans.pocket.data.model.PostContentBlock
import com.vefans.pocket.data.model.PostItem
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val hosts = setOf(
    "pan.baidu.com", "yun.baidu.com", "pan.quark.cn",
    "aliyundrive.com", "alipan.com", "pan.xunlei.com",
    "123pan.com", "123684.com", "123865.com",
    "cloud.189.cn", "pan.uc.cn", "115.com",
    "pan.wo.cn", "drive.google.com", "1drv.ms"
)
private val cloudLink = Regex("""https?://[^\s<>"'，。；、【】（）\[\]「」]+""", RegexOption.IGNORE_CASE)
private val passcode = Regex("""(?:提取[码碼]|密[码碼]|访问码|提取口令|取件码|访问密码|訪問碼)\s*[:：=]?\s*([a-zA-Z0-9]{3,8})(?![a-zA-Z0-9])""")
private val lanzou = Regex("""(?:^|\.)lanzou[a-z]?\.(?:com|cn)$""")
private fun isCloudHost(host: String) = hosts.any { host == it || host.endsWith(".$it") } ||
    lanzou.containsMatchIn(host)

internal fun cloudPasscode(post: PostItem, url: String): String? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    if (!isCloudHost(parsed.host)) return null
    val text = buildString {
        for (block in post.blocks) {
            when (block) {
                is PostContentBlock.RichParagraph -> block.spans.forEach { span ->
                    val link = span.linkUrl
                    if (!link.isNullOrBlank()) {
                        append(" ").append(link).append(" ")
                        if (!span.text.startsWith("http", true)) append(span.text)
                    } else append(span.text)
                }
                is PostContentBlock.CodeBlock -> append(block.code)
                is PostContentBlock.Table -> block.rows.forEach { appendLine(it.joinToString(" ")) }
                else -> append('\n')
            }
            append('\n')
        }
    }
    val matches = cloudLink.findAll(text).toList()
    return matches.mapIndexed { i, match ->
        val link = match.value.substringBefore("提取码").substringBefore("提取碼").trimEnd('.', ',', ';', ')')
        if (link != url) return@mapIndexed null
        val end = minOf(matches.getOrNull(i + 1)?.range?.first ?: text.length, match.range.last + 101)
        val nearby = text.substring(match.range.first + link.length, end).substringBefore("解压").substringBefore("解壓")
        val code = listOf("pwd", "password", "code").firstNotNullOfOrNull { key ->
            parsed.queryParameter(key)?.takeIf { it.matches(Regex("[a-zA-Z0-9]{3,8}")) }
        } ?: passcode.find(nearby)?.groupValues?.get(1)
        code.orEmpty()
    }.filterNotNull().distinct().singleOrNull()?.ifBlank { null }
}
