package com.vefans.pocket.ui.screens.profile

import androidx.activity.compose.BackHandler
import com.vefans.pocket.ui.components.DiscardChangesDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vefans.pocket.data.model.ProfileEditData
import com.vefans.pocket.data.model.ProfileSelectOption
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.ErrorStateView
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.MonoStatText
import com.vefans.pocket.ui.components.VefansAvatar
import com.vefans.pocket.ui.components.VefansCard
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansSecondaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@Composable
fun ProfileEditScreen(
    repository: VefansRepository,
    onBack: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = 基本资料, 1 = 个性扩展, 2 = 提醒与安全
    var loadedData by remember { mutableStateOf<ProfileEditData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    // Tab 0: Basic
    var nickname by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var birthday by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("") }
    var qq by remember { mutableStateOf("") }

    // Tab 1: Personalization & Extended
    var avatarUrl by remember { mutableStateOf("") }
    var avatarWidth by remember { mutableStateOf("160") }
    var avatarHeight by remember { mutableStateOf("160") }
    var pendingAvatarUpload by remember { mutableStateOf<com.vefans.pocket.data.model.PendingUploadFile?>(null) }
    var devicePrefix by remember { mutableStateOf("") }
    var favWork1 by remember { mutableStateOf("") }
    var favWork2 by remember { mutableStateOf("") }
    var favWork3 by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var signature by remember { mutableStateOf("") }

    // Tab 2: Options & Security
    var replyNotifyEnabled by remember { mutableStateOf(true) }
    var showEmail by remember { mutableStateOf(false) }
    var newsletter by remember { mutableStateOf(true) }
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newPasswordConfirm by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var questionId by remember { mutableStateOf("0") }
    var securityAnswer by remember { mutableStateOf("") }

    // Selector dialog state: title, options, currentValue, onSelect
    var pickerDialog by remember {
        mutableStateOf<Triple<String, List<ProfileSelectOption>, Pair<String, (String) -> Unit>>?>(null)
    }

    // Security and notification fields submit separately even though they share one tab.
    fun fields(section: Int): List<Any?> = when (section) {
        0 -> listOf(nickname, customTitle, gender, birthday, location, site, qq)
        1 -> listOf(avatarUrl, avatarWidth, avatarHeight, pendingAvatarUpload, devicePrefix,
            favWork1, favWork2, favWork3, bio, signature)
        2 -> listOf(replyNotifyEnabled, showEmail, newsletter)
        else -> listOf(email, questionId, oldPassword, newPassword, newPasswordConfirm, securityAnswer)
    }

    fun dirty(section: Int, data: ProfileEditData) = fields(section) != when (section) {
        0 -> listOf(data.nickname, data.customTitle, data.gender, data.birthday, data.location, data.site, data.qq)
        1 -> listOf(data.avatarUrl, data.avatarWidth, data.avatarHeight, null, data.devicePrefix,
            data.favWork1, data.favWork2, data.favWork3, data.bio, data.signature)
        2 -> listOf(data.replyNotify == "1", data.showEmail, data.newsletter)
        else -> listOf(data.email, data.questionId, "", "", "", "")
    }

    fun applyLoaded(data: ProfileEditData, savedSection: Int?, submitted: List<Any?>?) {
        val old = loadedData
        fun replace(section: Int) = old == null || replaceProfileSection(
            section == savedSection, fields(section) == submitted, dirty(section, old)
        )
        if (replace(0)) {
            nickname = data.nickname
            customTitle = data.customTitle
            gender = data.gender
            birthday = data.birthday
            location = data.location
            site = data.site
            qq = data.qq
        }
        if (replace(1)) {
            avatarUrl = data.avatarUrl
            avatarWidth = data.avatarWidth
            avatarHeight = data.avatarHeight
            pendingAvatarUpload?.localFile?.delete()
            pendingAvatarUpload = null
            devicePrefix = data.devicePrefix
            favWork1 = data.favWork1
            favWork2 = data.favWork2
            favWork3 = data.favWork3
            bio = data.bio
            signature = data.signature
        }
        if (replace(2)) {
            replyNotifyEnabled = data.replyNotify == "1"
            showEmail = data.showEmail
            newsletter = data.newsletter
        }
        if (replace(3)) {
            email = data.email
            questionId = data.questionId
            oldPassword = ""
            newPassword = ""
            newPasswordConfirm = ""
            securityAnswer = ""
        }
        loadedData = data
    }

    fun load(savedSection: Int? = null, submitted: List<Any?>? = null) {
        if (isLoading && loadedData != null) return
        isLoading = true
        scope.launch {
            errorMsg = null
            when (val res = repository.loadProfileEditData()) {
                is ActionResult.Success -> applyLoaded(res.data, savedSection, submitted)
                is ActionResult.Error -> {
                    errorMsg = res.message
                    if (loadedData != null) Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    var preparingAvatar by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { pendingAvatarUpload?.localFile?.delete() }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            preparingAvatar = true
            try {
                val file = repository.stageUpload(uri)
                pendingAvatarUpload?.localFile?.delete()
                pendingAvatarUpload = file
                Toast.makeText(context, "已选择头像，点右上角保存生效", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "无法读取头像", Toast.LENGTH_SHORT).show()
            } finally {
                preparingAvatar = false
            }
        }
    }

    var confirmDiscard by remember { mutableStateOf(false) }
    fun exitProfile() {
        if (isSaving || preparingAvatar) return
        val data = loadedData
        if (data != null && (0..3).any { dirty(it, data) }) confirmDiscard = true else onBack()
    }
    BackHandler { exitProfile() }
    if (confirmDiscard) DiscardChangesDialog({ confirmDiscard = false }, onBack)

    fun saveCurrentTab() {
        if (isSaving || isLoading || preparingAvatar) return
        val section = selectedTab
        val submitted = fields(section)
        val current = loadedData ?: return
        scope.launch {
            isSaving = true
            val res = when (section) {
                0 -> repository.saveProfileBasic(
                    current = current,
                    nickname = nickname,
                    customTitle = customTitle,
                    gender = gender,
                    birthday = birthday,
                    location = location,
                    site = site,
                    qq = qq
                )
                1 -> repository.saveProfilePersonalAndExt(
                    current = current,
                    devicePrefix = devicePrefix,
                    favWork1 = favWork1,
                    favWork2 = favWork2,
                    favWork3 = favWork3,
                    avatarUrl = avatarUrl,
                    avatarWidth = avatarWidth,
                    avatarHeight = avatarHeight,
                    bio = bio,
                    signature = signature,
                    avatarUpload = pendingAvatarUpload
                )
                else -> repository.saveProfileOptions(
                    current = current,
                    replyNotify = if (replyNotifyEnabled) "1" else "0",
                    showEmail = showEmail,
                    newsletter = newsletter
                )
            }
            when (res) {
                is ActionResult.Success -> {
                    Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                    load(section, submitted)
                }
                is ActionResult.Error -> {
                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                }
            }
            isSaving = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
            .imePadding()
    ) {
        VefansTopBar(
            title = "编辑个人资料",
            onBack = ::exitProfile,
            actions = {
                if (loadedData != null && selectedTab != 2) {
                    TextButton(
                        enabled = !isSaving && !isLoading && !preparingAvatar,
                        onClick = { saveCurrentTab() }
                    ) {
                        Text(
                            text = if (isSaving) "保存中..." else "保存",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSaving) colors.inkMuted else colors.primary
                        )
                    }
                } else {
                    IconButton(enabled = !isLoading && !isSaving, onClick = { load() }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Outlined.Refresh, "刷新", tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        )

        // 3-tab segmented switcher matching MessagesScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = dimens.screenHorizontalPadding, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("基本资料", "个性扩展", "提醒与安全").forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) colors.primary else colors.surfaceRaised,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = idx }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) colors.onPrimary else colors.inkSecondary
                        )
                    }
                }
            }
        }
        VefansHairline()

        when {
            isLoading && loadedData == null -> LoadingStateView("正在读取个人资料...")
            errorMsg != null && loadedData == null -> ErrorStateView(
                message = errorMsg ?: "加载失败",
                onRetry = { load() }
            )
            loadedData != null -> {
                val data = loadedData!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = dimens.screenHorizontalPadding,
                        vertical = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            item {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        ProfileTextFieldRow("昵称", nickname, { nickname = it }, "留空则显示用户名")
                                        VefansHairline()
                                        ProfileTextFieldRow("自定义头衔", customTitle, { customTitle = it }, "展示在用户名下方")
                                        VefansHairline()
                                        // Gender segmented pills
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "性别",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.inkSecondary,
                                                modifier = Modifier.width(86.dp)
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (data.genderOptions.isEmpty()) Text("保留原设置", color = colors.inkMuted)
                                                data.genderOptions.forEach { (v, label) ->
                                                    val active = gender == v
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (active) colors.primary else colors.surfaceRaised,
                                                        modifier = Modifier.clickable { gender = v }
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = if (active) colors.onPrimary else colors.inkSecondary,
                                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        VefansHairline()
                                        ProfileTextFieldRow("生日", birthday, { birthday = it }, "格式：YYYY-MM-DD")
                                        VefansHairline()
                                        ProfileTextFieldRow("来自地区", location, { location = it }, "如：北京、广东")
                                        VefansHairline()
                                        ProfileTextFieldRow("QQ", qq, { qq = it }, "选填")
                                        VefansHairline()
                                        ProfileTextFieldRow("个人网站", site, { site = it }, "https://...")
                                    }
                                }
                            }
                            item {
                                VefansPrimaryButton(
                                    text = "保存基本资料",
                                    loading = isSaving,
                                    onClick = { saveCurrentTab() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        1 -> {
                            // Card 1: Avatar
                            item {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "头像",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.inkSecondary
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            VefansAvatar(
                                                avatarUrl = avatarUrl.takeIf { it.isNotBlank() }
                                                    ?: repository.session.value?.avatarUrl,
                                                name = nickname.ifBlank { repository.session.value?.username ?: "我" },
                                                size = 56.dp
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                VefansSecondaryButton(
                                                    text = pendingAvatarUpload?.fileName?.let { "已选：$it" } ?: "从相册选择上传",
                                                    onClick = {
                                                        avatarPicker.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                )
                                                Text(
                                                    text = "老用户因原站 CDN 缓存，推荐直接粘贴外链更新头像（宽高建议 160×160）。",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.inkMuted
                                                )
                                            }
                                        }
                                        VefansHairline()
                                        ProfileTextFieldRow(
                                            label = "头像外链",
                                            value = avatarUrl,
                                            onValueChange = { avatarUrl = it },
                                            placeholder = "https://...（粘贴图片直链）",
                                            horizontalPadding = 0.dp
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                ProfileTextFieldRow(
                                                    label = "宽度",
                                                    value = avatarWidth,
                                                    onValueChange = { avatarWidth = it },
                                                    placeholder = "160",
                                                    labelWidth = 44.dp,
                                                    horizontalPadding = 0.dp
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                ProfileTextFieldRow(
                                                    label = "高度",
                                                    value = avatarHeight,
                                                    onValueChange = { avatarHeight = it },
                                                    placeholder = "160",
                                                    labelWidth = 44.dp,
                                                    horizontalPadding = 0.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Card 2: Extended (Device Prefix & Favorite Works)
                            item {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        ProfileTextFieldRow(
                                            label = "设备前缀",
                                            value = devicePrefix,
                                            onValueChange = { devicePrefix = it },
                                            placeholder = "如填「我的」，发帖显示「使用我的Win10发送」"
                                        )
                                        VefansHairline()
                                        ProfilePickerRow(
                                            label = "最爱作品 1",
                                            selectedLabel = data.favWork1Options.firstOrNull { it.value == favWork1 }?.label ?: "未选择",
                                            onClick = {
                                                pickerDialog = Triple(
                                                    "选择最爱作品 1",
                                                    data.favWork1Options,
                                                    favWork1 to { favWork1 = it }
                                                )
                                            }
                                        )
                                        VefansHairline()
                                        ProfilePickerRow(
                                            label = "最爱作品 2",
                                            selectedLabel = data.favWork2Options.firstOrNull { it.value == favWork2 }?.label ?: "未选择",
                                            onClick = {
                                                pickerDialog = Triple(
                                                    "选择最爱作品 2",
                                                    data.favWork2Options,
                                                    favWork2 to { favWork2 = it }
                                                )
                                            }
                                        )
                                        VefansHairline()
                                        ProfilePickerRow(
                                            label = "最爱作品 3",
                                            selectedLabel = data.favWork3Options.firstOrNull { it.value == favWork3 }?.label ?: "未选择",
                                            onClick = {
                                                pickerDialog = Triple(
                                                    "选择最爱作品 3",
                                                    data.favWork3Options,
                                                    favWork3 to { favWork3 = it }
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            // Card 3: Bio & Signature
                            item {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ProfileMultilineField(
                                            label = "自我介绍",
                                            value = bio,
                                            onValueChange = { bio = it },
                                            placeholder = "介绍一下自己...",
                                            byteLimit = 200
                                        )
                                        VefansHairline()
                                        ProfileMultilineField(
                                            label = "个人签名",
                                            value = signature,
                                            onValueChange = { signature = it },
                                            placeholder = "支持 Discuz BBCode 与 [img] 外链...",
                                            byteLimit = 2000,
                                            minLines = 4
                                        )
                                    }
                                }
                            }

                            item {
                                VefansPrimaryButton(
                                    text = "保存个性与扩展资料",
                                    loading = isSaving,
                                    onClick = { saveCurrentTab() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        2 -> {
                            // Card 1: Notification preferences
                            item {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        ProfileSwitchRow(
                                            title = "回帖短信提醒",
                                            subtitle = "有人回复你的主题时发送站内通知",
                                            checked = replyNotifyEnabled,
                                            onCheckedChange = { replyNotifyEnabled = it }
                                        )
                                        VefansHairline()
                                        ProfileSwitchRow(
                                            title = "公开 Email 地址",
                                            subtitle = "允许其他成员在资料页查看你的邮箱",
                                            checked = showEmail,
                                            onCheckedChange = { showEmail = it }
                                        )
                                        VefansHairline()
                                        ProfileSwitchRow(
                                            title = "接收论坛邮件",
                                            subtitle = "同意接收来自论坛的系统邮件通知",
                                            checked = newsletter,
                                            onCheckedChange = { newsletter = it }
                                        )
                                        VefansHairline()
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp)
                                        ) {
                                            VefansPrimaryButton(
                                                text = "保存提醒偏好",
                                                loading = isSaving,
                                                onClick = { saveCurrentTab() },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }

                            // Card 2: Account & Security (typeid=1)
                            item {
                                VefansCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "账号安全（修改密码 / 邮箱 / 安全提问需填原密码）",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.inkSecondary,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                        )
                                        VefansHairline()
                                        ProfileTextFieldRow(
                                            label = "原密码",
                                            value = oldPassword,
                                            onValueChange = { oldPassword = it },
                                            placeholder = "必填，用于验证身份",
                                            isPassword = true
                                        )
                                        VefansHairline()
                                        ProfileTextFieldRow(
                                            label = "新密码",
                                            value = newPassword,
                                            onValueChange = { newPassword = it },
                                            placeholder = "不修改密码请留空",
                                            isPassword = true
                                        )
                                        VefansHairline()
                                        ProfileTextFieldRow(
                                            label = "确认新密码",
                                            value = newPasswordConfirm,
                                            onValueChange = { newPasswordConfirm = it },
                                            placeholder = "再次输入新密码",
                                            isPassword = true
                                        )
                                        VefansHairline()
                                        ProfileTextFieldRow(
                                            label = "Email",
                                            value = email,
                                            onValueChange = { email = it },
                                            placeholder = "绑定邮箱"
                                        )
                                        VefansHairline()
                                        ProfilePickerRow(
                                            label = "安全提问",
                                            selectedLabel = data.securityQuestions.firstOrNull { it.value == questionId }?.label ?: "无安全提问",
                                            onClick = {
                                                pickerDialog = Triple(
                                                    "选择安全提问",
                                                    data.securityQuestions,
                                                    questionId to { questionId = it }
                                                )
                                            }
                                        )
                                        if (questionId != "0" && questionId.isNotBlank()) {
                                            VefansHairline()
                                            ProfileTextFieldRow(
                                                label = "提问回答",
                                                value = securityAnswer,
                                                onValueChange = { securityAnswer = it },
                                                placeholder = "输入安全提问答案"
                                            )
                                        }
                                        VefansHairline()
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp)
                                        ) {
                                            VefansSecondaryButton(
                                                text = "更新账号安全设置",
                                                enabled = !isSaving && !isLoading && oldPassword.isNotBlank(),
                                                onClick = {
                                                    scope.launch {
                                                        val submitted = fields(3)
                                                        isSaving = true
                                                        when (
                                                            val res = repository.saveProfileSecurity(
                                                                current = data,
                                                                oldPassword = oldPassword,
                                                                newPassword = newPassword,
                                                                newPasswordConfirm = newPasswordConfirm,
                                                                email = email,
                                                                questionId = questionId,
                                                                answer = securityAnswer
                                                            )
                                                        ) {
                                                            is ActionResult.Success -> {
                                                                Toast.makeText(context, res.data, Toast.LENGTH_SHORT).show()
                                                                load(3, submitted)
                                                            }
                                                            is ActionResult.Error -> {
                                                                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                                            }
                                                        }
                                                        isSaving = false
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pickerDialog?.let { (title, options, selectionPair) ->
        val (currentVal, onSelect) = selectionPair
        AlertDialog(
            onDismissRequest = { pickerDialog = null },
            containerColor = colors.surface,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(options, key = { "${it.value}_${it.label}" }) { opt ->
                        val active = opt.value == currentVal
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) colors.surfaceRaised else colors.surface)
                                .clickable {
                                    onSelect(opt.value)
                                    pickerDialog = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) colors.primary else colors.inkPrimary
                            )
                            if (active) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerDialog = null }) {
                    Text("取消", color = colors.inkSecondary)
                }
            }
        )
    }
}

@Composable
private fun ProfileTextFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean = false,
    labelWidth: androidx.compose.ui.unit.Dp = 86.dp,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp
) {
    val colors = VefansTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            modifier = Modifier.width(labelWidth)
        )
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ProfilePickerRow(
    label: String,
    selectedLabel: String,
    onClick: () -> Unit
) {
    val colors = VefansTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            modifier = Modifier.width(86.dp)
        )
        Text(
            text = selectedLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ProfileMultilineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    byteLimit: Int,
    minLines: Int = 3
) {
    val colors = VefansTheme.colors
    val currentBytes = remember(value) { value.toByteArray(Charsets.UTF_8).size }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkSecondary
            )
            MonoStatText(
                text = "$currentBytes/$byteLimit 字节",
                color = if (currentBytes > byteLimit) colors.danger else colors.inkMuted
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.surfaceRaised,
            border = BorderStroke(0.75.dp, colors.hairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    minLines = minLines,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ProfileSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = VefansTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary
            )
        )
    }
}

internal fun replaceProfileSection(saved: Boolean, unchangedSinceSubmit: Boolean, dirty: Boolean) =
    if (saved) unchangedSinceSubmit else !dirty
