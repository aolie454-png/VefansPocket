package com.vefans.pocket.data.model

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色模式"),
    DARK("深色模式"),
    OLED("纯黑模式")
}

data class MirrorNode(
    val url: String,
    val label: String,
    val isBuiltIn: Boolean = true,
    val latencyMs: Long? = null,
    val status: MirrorStatus = MirrorStatus.UNKNOWN
) {
    val host: String
        get() = url.removePrefix("https://").removePrefix("http://").substringBefore("/")
}

enum class MirrorStatus {
    UNKNOWN, CHECKING, ONLINE, FAILED
}

data class PortalPushItem(
    val tid: String?,
    val url: String,
    val title: String,
    val imageUrl: String
)

data class PortalData(
    val failedFeeds: List<String> = emptyList(),
    val moderatorPushes: List<PortalPushItem> = emptyList(),
    val latestThreads: List<PortalHighlightItem> = emptyList(),
    val latestReplies: List<PortalHighlightItem> = emptyList(),
    val hotThreads: List<PortalHighlightItem> = emptyList(),
    val omsiLatestMods: List<PortalHighlightItem> = emptyList(),
    val ets2LatestMods: List<PortalHighlightItem> = emptyList(),
    val categories: List<BoardCategory> = emptyList(),
    val currentUser: AuthSession? = null,
    val formHash: String? = null
)

data class PortalHighlightItem(
    val tid: String,
    val title: String,
    val author: String,
    val authorAvatarUrl: String? = null,
    val forumName: String = "",
    val publishTime: String = "",
    val views: String = "",
    val replies: String = "",
    val lastPostTime: String = "",
    val titleColorHex: String? = null,
    val titleBold: Boolean = false,
    val titleItalic: Boolean = false,
    val titleUnderline: Boolean = false
)

data class ThreadPreviewMeta(
    val authorAvatarUrl: String? = null,
    val previewImages: List<String> = emptyList(),
    val totalImageCount: Int = 0,
    val forumName: String = "",
    val author: String = "",
    val postTime: String = "",
    val isPoll: Boolean = false
)

data class BoardCategory(
    val gid: String,
    val name: String,
    val moderators: List<String> = emptyList(),
    val boards: List<BoardItem> = emptyList()
)

data class BoardItem(
    val fid: String,
    val name: String,
    val description: String = "",
    val todayPosts: String = "",
    val iconUrl: String? = null,
    val lastPostTitle: String = "",
    val lastPostTid: String? = null,
    val lastPostAuthor: String = ""
)

data class ThreadTypeFilter(
    val typeId: String,
    val name: String
)

sealed interface BoardRuleBlock {
    data class Paragraph(val spans: List<RichSpan>, val align: TextAlignMode = TextAlignMode.START) : BoardRuleBlock {
        val plainText: String
            get() = spans.joinToString("") { it.text }
    }

    data class Image(
        val url: String,
        val originalUrl: String? = null
    ) : BoardRuleBlock
}

data class ForumPageData(
    val fid: String,
    val forumName: String,
    val subForums: List<BoardItem> = emptyList(),
    val typeFilters: List<ThreadTypeFilter> = emptyList(),
    val threads: List<ThreadSummary> = emptyList(),
    val rules: List<BoardRuleBlock> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val formHash: String? = null,
    val activeOrderBy: String = "",
    val canPost: Boolean = true,
    val accessDeniedMessage: String? = null
)

data class ThreadSummary(
    val tid: String,
    val title: String,
    val typeName: String? = null,
    val author: String,
    val authorUid: String? = null,
    val postDate: String = "",
    val replies: String = "0",
    val views: String = "0",
    val lastPoster: String = "",
    val lastPostTime: String = "",
    val isSticky: Boolean = false,
    val stickyLabel: String? = null,
    val isDigest: Boolean = false,
    val hasAttachment: Boolean = false,
    val hasImage: Boolean = false,
    val price: String? = null,
    val titleColorHex: String? = null,
    val titleBold: Boolean = false,
    val titleItalic: Boolean = false,
    val titleUnderline: Boolean = false,
    val isPoll: Boolean = false
)

data class ThreadDetailData(
    val tid: String,
    val fid: String = "",
    val forumName: String = "",
    val title: String,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val totalReplies: Int = 0,
    val authorUid: String? = null,
    val posts: List<PostItem> = emptyList(),
    val formHash: String? = null,
    val quickReplyAction: String? = null,
    val replyNotice: String? = null,
    val poll: ThreadPoll? = null,
    val accessDeniedMessage: String? = null
)

data class UserMedal(
    val iconUrl: String,
    val title: String
)

data class VerifiedModBadge(
    val title: String,
    val imageUrl: String? = null,
    val url: String? = null
)

data class PostRatingItem(
    val rater: String,
    val raterUid: String? = null,
    val avatarUrl: String? = null,
    val creditName: String,
    val scoreDelta: String,
    val time: String = "",
    val reason: String = ""
)

data class PostItem(
    val pid: String,
    val floorNumber: Int,
    val floorLabel: String,
    val author: String,
    val authorUid: String? = null,
    val avatarUrl: String? = null,
    val userGroup: String = "",
    val credits: String = "",
    val authorStats: List<Pair<String, String>> = emptyList(),
    val medals: List<UserMedal> = emptyList(),
    val verifiedBadges: List<VerifiedModBadge> = emptyList(),
    val locationTag: String? = null,
    val deviceTag: String? = null,
    val postTime: String = "",
    val lastEditInfo: String? = null,
    val lastEditTime: String? = null,
    val isAuthor: Boolean = false,
    val blocks: List<PostContentBlock> = emptyList(),
    val ratings: List<PostRatingItem> = emptyList(),
    val hasRatingLink: Boolean = false,
    val attachments: List<AttachmentItem> = emptyList(),
    val quoteUrl: String? = null,
    val pmUrl: String? = null,
    val editUrl: String? = null
)

enum class TextAlignMode {
    START, CENTER, END
}

data class RichSpan(
    val text: String = "",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val colorHex: String? = null,
    val fontScale: Float = 1.0f,
    val linkUrl: String? = null,
    val smileyUrl: String? = null
)

sealed interface PostContentBlock {
    data class RichParagraph(
        val spans: List<RichSpan>,
        val alignment: TextAlignMode = TextAlignMode.START,
        val backgroundImageUrl: String? = null,
        val isBannerCard: Boolean = false
    ) : PostContentBlock {
        val plainText: String
            get() = spans.joinToString("") { it.text }
    }

    data class Quote(
        val title: String,
        val spans: List<RichSpan>,
        val content: String = spans.joinToString("") { it.text },
        val preserveFormatting: Boolean = false,
        val sourceUrl: String? = null
    ) : PostContentBlock

    data class CodeBlock(
        val title: String = "代码",
        val code: String
    ) : PostContentBlock

    data class Table(
        val rows: List<List<String>>
    ) : PostContentBlock

    data class Image(
        val url: String,
        val caption: String? = null,
        val originalUrl: String? = null
    ) : PostContentBlock
    data class HiddenReplyRequired(
        val message: String,
        val requiresLogin: Boolean = false
    ) : PostContentBlock
    data class UnlockedNotice(val message: String) : PostContentBlock
    data class PaidContent(
        val message: String,
        val priceText: String,
        val buyUrl: String? = null,
        val tid: String? = null,
        val aid: String? = null
    ) : PostContentBlock
    data class Attachment(val item: AttachmentItem) : PostContentBlock
    data class Divider(val label: String? = null) : PostContentBlock
}

data class InlineLink(
    val label: String,
    val url: String
)

data class AttachmentItem(
    val aid: String,
    val fileName: String,
    val downloadUrl: String,
    val previewImageUrl: String? = null,
    val sizeText: String = "",
    val downloadsText: String = "",
    val priceText: String? = null,
    val isImage: Boolean = false,
    val needsPurchase: Boolean = false,
    val buyUrl: String? = null
)

data class SearchPageData(
    val keyword: String,
    val results: List<SearchResultItem> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val nextPageUrl: String? = null,
    val pageUrlTemplate: String? = null,
    val noticeMessage: String? = null
) {
    fun urlForPage(page: Int): String? {
        val target = page.coerceAtLeast(1)
        pageUrlTemplate?.takeIf { it.isNotBlank() }?.let { tpl ->
            return tpl.replace("{page}", target.toString())
        }
        if (target == currentPage + 1) return nextPageUrl
        return null
    }
}

data class SearchResultItem(
    val tid: String,
    val title: String,
    val forumName: String = "",
    val author: String = "",
    val replies: String = "",
    val views: String = "",
    val lastPostTime: String = ""
)

data class AuthSession(
    val username: String,
    val uid: String? = null,
    val avatarUrl: String? = null,
    val userGroup: String = "",
    val customTitle: String = "",
    val onlineStatus: String = "",
    val creditsSummary: List<Pair<String, String>> = emptyList(),
    val profileDetails: List<Pair<String, String>> = emptyList(),
    val medals: List<UserMedal> = emptyList(),
    val signature: String = "",
    val recentPosts: List<UserThreadRecord> = emptyList(),
    val unreadPmCount: Int = 0
)

data class LoginFormState(
    val formHash: String,
    val actionUrl: String,
    val securityQuestions: List<Pair<String, String>> = defaultSecurityQuestions,
    val seccodeImageUrl: String? = null,
    val secqaaQuestion: String? = null
) {
    companion object {
        val defaultSecurityQuestions = listOf(
            "0" to "无安全提问",
            "1" to "母亲的名字",
            "2" to "爷爷的名字",
            "3" to "父亲出生的城市",
            "4" to "您其中一位老师的名字",
            "5" to "您个人计算机的型号",
            "6" to "您最喜欢的餐馆名称",
            "7" to "证件的最后四位数字"
        )
    }
}

data class UserThreadRecord(
    val tid: String,
    val title: String,
    val forumName: String = "",
    val postTime: String = "",
    val statusText: String = ""
)

data class PmItem(
    val id: String,
    val sender: String,
    val senderUid: String? = null,
    val avatarUrl: String? = null,
    val fallbackAvatarUrls: List<String> = emptyList(),
    val subject: String,
    val preview: String = "",
    val time: String = "",
    val isUnread: Boolean = false,
    val detailUrl: String? = null,
    val pmid: Long = 0L,
    val isFromMe: Boolean = false,
    val explicitlyRead: Boolean = false
)

// Discuz reply subjects are often generated automatically, not message text.
internal fun PmItem.meaningfulSubject(): String? = subject.trim().takeUnless {
    it.isBlank() || it.startsWith("NOTIF_B64:") ||
        Regex("""^(?:re\s*[:：]|回[复覆復]\s*[:：])""", RegexOption.IGNORE_CASE).containsMatchIn(it) ||
        it in setOf("站内私信", "站內私信", "短消息", "私信") || it.all(Char::isDigit)
}

internal fun PmItem.displayBody(body: String?, loading: Boolean, inList: Boolean): String {
    val text = body?.takeIf { it.isNotBlank() } ?: preview.takeIf { it.isNotBlank() }
        ?: meaningfulSubject()?.takeIf { inList }
        ?: when {
            inList && isUnread -> "新私信"
            loading -> "正在加载正文…"
            inList -> "查看私信"
            else -> "正文加载失败，点击重试"
        }
    if (!inList) return text
    return (if (isFromMe) "我：" else "") + text.replace(Regex("""\s+"""), " ").trim()
}

data class PmConversation(
    val peerName: String,
    val peerUid: String? = null,
    val avatarUrl: String? = null,
    val fallbackAvatarUrls: List<String> = emptyList(),
    val messages: List<PmItem> = emptyList(),
    val unreadCount: Int = 0
) {
    val latestMessage: PmItem? get() = messages.lastOrNull()
}

data class ChatMessage(
    val id: String,
    val author: String,
    val uid: String? = null,
    val avatarUrl: String? = null,
    val fallbackAvatarUrls: List<String> = emptyList(),
    val content: String,
    val quoteText: String? = null,
    val quoteImageUrl: String? = null,
    val imageUrls: List<String> = emptyList(),
    val smileyUrls: List<String> = emptyList(),
    val timestamp: String,
    val isSelf: Boolean = false,
    val isSystem: Boolean = false
)

data class ChatRoomState(
    val messages: List<ChatMessage> = emptyList(),
    val onlineCount: Int? = null,
    val sendEndpoint: String? = "chat_ajax.php",
    val formHash: String? = null,
    val statusNote: String? = null,
    val requiresLogin: Boolean = false,
    val requiresLoginToSend: Boolean = true
)

data class NewThreadPostOptions(
    val usesig: Boolean = true,
    val parseUrlOff: Boolean = false,
    val smileyOff: Boolean = false,
    val bbcodeOff: Boolean = false,
    val emailNotify: Boolean = false,
    val addToBlog: Boolean = false,
    val isAnonymous: Boolean = false,
    val readPerm: String = "",
    val price: String = "",
    val tags: String = ""
)

data class NewThreadFormMeta(
    val fid: String,
    val forumName: String,
    val formHash: String,
    val actionUrl: String,
    val typeOptions: List<ThreadTypeFilter> = emptyList(),
    val canUploadAttach: Boolean = true,
    val postTime: String = "",
    val uid: String = "",
    val hash: String = "",
    val pollFields: PollFields? = null,
    val hasAttachPerm: Boolean = false,
    val hasAttachPrice: Boolean = false,
    val hasReadPerm: Boolean = false,
    val hasPrice: Boolean = false,
    val hasTags: Boolean = false,
    val hasEmailNotify: Boolean = false,
    val hasAddToBlog: Boolean = false,
    val hasAnonymous: Boolean = false,
    val defaultUseSig: Boolean = true,
    val maxAttachSizeKb: Int? = null,
    val allowedAttachExts: List<String> = emptyList(),
    val maxPrice: Int? = null,
    val priceUnit: String = "模载通汇"
)

internal fun String.smileyPath() = substringBefore('?').substringBefore('#')
    .substringAfter("/smilies/").removePrefix("./")

data class ForumSmileyItem(
    val code: String,
    val imageUrl: String
) {
    internal val path = imageUrl.smileyPath()
}

data class ForumSmileyPack(
    val stypeId: String,
    val name: String,
    val items: List<ForumSmileyItem>
)

data class SmiliesAjaxPage(
    val stypeId: String,
    val packName: String,
    val items: List<ForumSmileyItem>,
    val totalPages: Int,
    val otherPacks: List<Pair<String, String>>
)

data class RateCreditField(
    val fieldName: String,
    val creditName: String,
    val rangeText: String = "",
    val remainingText: String = "",
    val options: List<String> = emptyList(),
    val minVal: Int = -10,
    val maxVal: Int = 10
)

data class RateFormState(
    val tid: String,
    val pid: String,
    val actionUrl: String,
    val formHash: String,
    val hiddenFields: Map<String, String> = emptyMap(),
    val creditFields: List<RateCreditField> = emptyList(),
    val quickReasons: List<String> = emptyList(),
    val notifyDefault: Boolean = false,
    val errorMessage: String? = null
)

data class EditPostFormState(
    val tid: String,
    val pid: String,
    val actionUrl: String,
    val formHash: String,
    val isFirstPost: Boolean = false,
    val subject: String = "",
    val message: String = "",
    val typeId: String? = null,
    val hiddenFields: Map<String, String> = emptyMap(),
    val existingAttachments: List<AttachmentItem> = emptyList(),
    val errorMessage: String? = null
)

data class AtMentionItem(
    val noticeId: String,
    val sender: String,
    val message: String,
    val tid: String,
    val pid: String? = null,
    val targetUrl: String,
    val dismissUrl: String? = null
)

data class PendingUploadFile(
    val id: String = java.util.UUID.randomUUID().toString(),
    val fileName: String,
    val mimeType: String,
    val localFile: java.io.File,
    val description: String = "",
    val readPerm: String = "0",
    val price: String = "0"
) {
    val previewUri: String get() = localFile.toURI().toString()
    val isImage: Boolean get() = mimeType.startsWith("image/", ignoreCase = true)
}

data class ProfileSelectOption(
    val value: String,
    val label: String
)

data class ProfileEditData(
    val formHash: String = "",
    // Tab 1: Basic (typeid=2)
    val nickname: String = "",
    val customTitle: String = "",
    val gender: String = "",
    val genderOptions: List<ProfileSelectOption> = emptyList(),
    val birthday: String = "",
    val location: String = "",
    val site: String = "",
    val qq: String = "",
    val basicPassthrough: Map<String, String> = emptyMap(),
    // Tab 2a: Extended (typeid=3)
    val devicePrefix: String = "",
    val favWork1: String = "",
    val favWork2: String = "",
    val favWork3: String = "",
    val favWork1Options: List<ProfileSelectOption> = emptyList(),
    val favWork2Options: List<ProfileSelectOption> = emptyList(),
    val favWork3Options: List<ProfileSelectOption> = emptyList(),
    val extPassthrough: Map<String, String> = emptyMap(),
    // Tab 2b: Personalization (typeid=4)
    val avatarUrl: String = "",
    val avatarWidth: String = "160",
    val avatarHeight: String = "160",
    val bio: String = "",
    val signature: String = "",
    val personalPassthrough: Map<String, String> = emptyMap(),
    // Tab 3a: Options (typeid=5)
    val replyNotify: String = "1",
    val showEmail: Boolean = false,
    val newsletter: Boolean = true,
    val optionsPassthrough: Map<String, String> = emptyMap(),
    // Tab 3b: Account & Security (typeid=1)
    val email: String = "",
    val questionId: String = "0",
    val securityQuestions: List<ProfileSelectOption> = emptyList(),
    val securityPassthrough: Map<String, String> = emptyMap()
)
