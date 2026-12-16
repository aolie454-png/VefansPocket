package com.vefans.pocket.data.repository

import org.jsoup.Jsoup

internal enum class Submission(val label: String, pattern: String) {
    TOPIC("主题", "感[谢謝]您的[发發]帖|(?:主[题題]|帖子).{0,16}(?:成功|已[經经]?[发發][布佈表]|已[經经]?提交)|[发發][表佈布]成功"),
    REPLY("回复", "(?:回[覆复復]|回帖)(?:已[經经]?)?成功[发發][表佈布]|感[谢謝]您(?:的)?回帖|感[谢謝]您的(?:回[覆复復]|[发發]帖)|(?:回[覆复復]|帖子).{0,14}(?:成功|已[經经]?[发發][布佈表])|[发發][表佈布]成功"),
    PURCHASE("购买", "(?:[购購][买買]|支付|付[费費款])(?:已[經经]?)?成功|已[經经]?(?:成功)?[购購][买買]"),
    RATE("评分", "感[谢謝]您的[参參][与與]|[评評]分(?:已[經经]?)?成功|成功[为為].{0,20}[评評]分"),
    PM("私信", "(?:短消息|短訊息|私信|消息).{0,15}(?:已[經经]?(?:成功)?[发發送寄]|成功[发發送寄]|送出成功)|[发發]送成功"),
    PROFILE("资料", "(?:[资資]料|[设設]置|密[码碼]|用[户戶]信息).{0,12}(?:成功|已[經经]?(?:更新|保存|修改))|(?:保存|修改|更新|[设設]置)成功"),
    CHAT("聊天消息", "^(?:ok|success|1|[发發]送成功[！!]?)$");

    private val confirmation = Regex(pattern, RegexOption.IGNORE_CASE)

    val unknown = "未能确认" + label + "提交结果，请先查看记录，避免重复提交"

    private fun receipt(page: org.jsoup.nodes.Document): String {
        val selector = "div.box.message p, div.alert_info, #messagetext p, .alert_right"
        val text = page.selectFirst(selector)?.text()?.trim().orEmpty()
        if (this != REPLY || text.isNotBlank()) return text
        return page.selectFirst("#messagetext, div.box.message, .alert_success")?.text()?.trim().orEmpty()
    }

    fun receiptText(html: String) =
        receipt(Jsoup.parse(html.substringAfter("<![CDATA[").substringBefore("]]>")))

    fun error(html: String): String? {
        if (this == CHAT) {
            val response = html.trim()
            if (confirmation.matches(response)) return null
            return response.takeIf { it.length in 1..100 && '<' !in it && rejected.containsMatchIn(it) } ?: unknown
        }
        val page = Jsoup.parse(html.substringAfter("<![CDATA[").substringBefore("]]>"))
        if (this == REPLY && page.selectFirst("table[id^=pid] td.postcontent") != null) return unknown
        page.selectFirst(".alert_error")?.let { return it.text().take(150).ifBlank { unknown } }
        val msg = receipt(page)
        if (msg.isBlank()) return unknown
        if (rejected.containsMatchIn(msg)) return msg.take(150)
        if ((this == TOPIC || this == REPLY) && moderated(msg)) return null
        return if (confirmation.containsMatchIn(msg)) null else "$unknown。$msg".take(180)
    }

    companion object {
        private val rejected = Regex("失[败敗]|[错錯][误誤]|[对對]不起|抱歉|不足|不[能允得可]|未能|[无無][法權权效]|[请請]先|登[录錄入]|禁[止言]|[间間]隔|超[过過出]|未成功|尚未|未[购購][买買]|未完成|不成功|未[发發]送|拒[绝絕]|不存在|[验驗][证證][码碼串]|未通[过過]")
        fun moderated(msg: String) = Regex("(?:等待|需要|正在|已提交|[须須]经).{0,12}[审審]核|[审審]核[后後](?:才|方|可)").containsMatchIn(msg)
    }
}
