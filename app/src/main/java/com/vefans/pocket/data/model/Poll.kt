package com.vefans.pocket.data.model

data class PollOption(
    val label: String,
    val value: String?,
    val votes: Int?,
    val percent: Float?,
    val images: List<String> = emptyList()
)

data class ThreadPoll(
    val options: List<PollOption>,
    val maxChoices: Int,
    val participants: Int?,
    val timing: String,
    val opener: PostItem?,
    val status: String,
    val intro: List<PostContentBlock>,
    val answerField: String,
    val formHash: String,
    val submitValue: String,
    val canVote: Boolean
) {
    // The forum gives a relative duration, generally rounded to minutes.
    private val loadedAt = System.currentTimeMillis()
    private val remainingMinutes = Regex("""(\d{1,7})\s*(天|日|小時|小时|分鐘|分钟|分)""")
        .findAll(timing).map { match ->
            val count = match.groupValues[1].toLong()
            when (match.groupValues[2]) {
                "天", "日" -> count * 1440
                "小時", "小时" -> count * 60
                else -> count
            }
        }.toList().takeIf { it.isNotEmpty() && (timing.contains("距") || timing.contains("剩") || timing.contains("還有") || timing.contains("还有")) }
        ?.sum()

    fun deadlineLabel(elapsedMinutes: Long = (System.currentTimeMillis() - loadedAt) / 60_000): String {
        if (status == "投票已结束") return status
        if (timing.isBlank()) return "未提供投票截止时间"
        val remaining = (remainingMinutes ?: return timing) - elapsedMinutes.coerceAtLeast(0)
        if (remaining <= 0) return "投票即将结束或已结束，请刷新确认"
        val duration = buildList {
            if (remaining >= 1440) add("${remaining / 1440} 天")
            if (remaining >= 60) add("${remaining / 60 % 24} 小时")
            add("${remaining % 60} 分钟")
        }
        return "距投票结束 " + duration.joinToString(" ")
    }

    fun answers(selected: Set<String>): List<Pair<String, String>> {
        require(canVote && selected.size in 1..maxChoices) { "请按投票要求选择选项" }
        require(selected.all { id -> options.count { it.value == id } == 1 }) { "投票选项已变更，请刷新" }
        return selected.map { answerField to it }
    }
}

data class PollDraft(
    val text: String = "",
    val choices: String = "1",
    val days: String = "0",
    val visiblePoll: Boolean = false
)

data class PollFields(
    val optionName: String,
    val multipleName: String?,
    val multipleValue: String,
    val hasMaxChoices: Boolean,
    val hasExpiration: Boolean,
    val limit: Int?,
    val visiblePollName: String? = null
) {
    fun encode(draft: PollDraft): List<Pair<String, String>> = buildList {
        val options = draft.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        require(options.size >= 2) { "至少填写两个投票选项" }
        require(limit == null || options.size <= limit) { "最多填写 $limit 个选项" }
        require(options.distinct().size == options.size) { "投票选项不能重复" }
        val max = if (hasMaxChoices) draft.choices.toIntOrNull() else 1
        require(max != null && max in 1..options.size) { "可选数量应为 1 至 ${options.size}" }
        add("special" to "1")
        if (optionName.endsWith("[]")) options.forEach { add(optionName to it) }
        else add(optionName to options.joinToString("\r\n"))
        if (max > 1 && multipleName != null) add(multipleName to multipleValue)
        if (hasMaxChoices) add("maxchoices" to max.toString())
        if (hasExpiration) {
            val days = draft.days.toIntOrNull()
            require(days != null && days >= 0) { "请填写有效的投票天数" }
            add("expiration" to days.toString())
        }
        if (draft.visiblePoll && visiblePollName != null) add(visiblePollName to "1")
    }
}
