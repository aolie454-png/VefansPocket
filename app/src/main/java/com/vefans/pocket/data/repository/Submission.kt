package com.vefans.pocket.data.repository

import org.jsoup.Jsoup

internal enum class Submission(val label: String, pattern: String) {
    TOPIC("主题", "感[谢謝]您的[发發]帖|(?:主[题題]|帖子)(?:已[經经]?)?(?:成功(?:[发發][布佈表])?|[发發][布佈表]成功)|(?:主[题題]|帖子)已[經经]?(?:[发發][布佈表]|提交)|^[发發][表佈布]成功"),
    REPLY("回复", "(?:回[覆复復]|回帖)(?:已[經经]?)?成功[发發][表佈布]|感[谢謝]您(?:的)?回帖|感[谢謝]您的(?:回[覆复復]|[发發]帖)|(?:回[覆复復]|回帖|帖子)(?:已[經经]?)?(?:成功|[发發][布佈表]成功)|(?:回[覆复復]|回帖|帖子)已[經经]?[发發][布佈表]|^[发發][表佈布]成功"),
    PURCHASE("购买", "(?:[购購][买買]|支付|付[费費款])(?:已[經经]?)?成功|已[經经]?(?:成功)?[购購][买買]"),
    RATE("评分", "感[谢謝]您的[参參][与與]|[评評]分(?:已[經经]?)?成功|成功[为為].{0,20}[评評]分"),
    PM("私信", "(?:短消息|短訊息|私信|消息).{0,15}(?:已[經经]?(?:成功)?[发發送寄]|成功[发發送寄]|送出成功)|[发發]送成功"),
    PROFILE("资料", "(?:[资資]料|[设設]置|密[码碼]|用[户戶]信息).{0,12}(?:成功|已[經经]?(?:更新|保存|修改))|(?:保存|修改|更新|[设設]置)成功"),
    CHAT("聊天消息", "^(?:ok|success|1|[发發]送成功[！!]?)$");

    private val confirmation = Regex(pattern, RegexOption.IGNORE_CASE)

    val unknown = "未能确认" + label + "提交结果，请先查看记录，避免重复提交"

    private fun receipt(page: org.jsoup.nodes.Document): String {
        val selector = "div.box.message p, div.alert_info, #messagetext p, .alert_right"
        if (this == REPLY || this == TOPIC) {
            return page.select("#messagetext, div.box.message, div.alert_info, .alert_right, .alert_success")
                .distinctBy { it.text() }
                .joinToString(" ") { it.text().trim() }.trim()
        }
        return page.selectFirst(selector)?.text()?.trim().orEmpty()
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
        if ((this == REPLY || this == TOPIC) &&
            (page.selectFirst("table[id^=pid] td.postcontent") != null ||
                (this == TOPIC && page.selectFirst(".pollthread") != null))
        ) return unknown
        page.selectFirst(".alert_error")?.let {
            val reason = it.text().take(150)
            if ((this == TOPIC || this == REPLY) && uncertain.containsMatchIn(reason)) return unknown
            return reason.ifBlank { unknown }
        }
        val msg = receipt(page)
        if (msg.isBlank()) return unknown
        val checked = if (this == TOPIC || this == REPLY) msg.filterNot(Char::isWhitespace) else msg
        if ((this == TOPIC || this == REPLY) && uncertain.containsMatchIn(checked)) return unknown
        if (rejected.containsMatchIn(checked)) return msg.take(150)
        if ((this == TOPIC || this == REPLY) && moderated(msg)) return null
        return if (confirmation.containsMatchIn(checked)) null else "$unknown。$msg".take(180)
    }

    companion object {
        private val uncertain = Regex("是否|未能[确確][认認]|不[确確]定|[网網][络絡]|超[时時]|服[务務]器(?:繁忙|[错錯][误誤])|[系係][统統][错錯][误誤]|[账帳帐][号號].{0,10}[审審]核")
        private val rejected = Regex("失[败敗]|[错錯][误誤]|[对對]不起|抱歉|不足|不[能允得可]|未能|[无無][法權权效]|[请請]先|登[录錄入]|禁[止言]|[间間]隔|超[过過出]|[没沒](?:有|能)?(?:成功|[发發][布佈表送]|提交|通[过過]|权限)|[未不](?:被|能|获|獲)?(?:成功)?[发發][布佈表送]|[未不]成功|未曾(?:成功)?[发發][布佈表]|尚未|未[购購][买買]|未完成|拒[绝絕]|不存在|[验驗][证證][码碼串]|未通[过過]")
        fun moderated(msg: String) = Regex("(?:等待|需要|正在|已提交|[须須]经).{0,12}[审審]核|[审審]核[后後](?:才|方|可)").containsMatchIn(msg)
    }
}
