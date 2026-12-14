package com.vefans.pocket.ui.screens.auth

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vefans.pocket.data.model.LoginFormState
import com.vefans.pocket.data.repository.ActionResult
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.ui.components.LoadingStateView
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.components.VefansPrimaryButton
import com.vefans.pocket.ui.components.VefansTopBar
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    repository: VefansRepository,
    savedUsername: String,
    activeMirror: String,
    onBack: () -> Unit,
    onLoginSuccess: () -> Unit
) {
    val colors = VefansTheme.colors
    val dimens = VefansTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var formState by remember { mutableStateOf<LoginFormState?>(null) }
    var isLoadingForm by remember { mutableStateOf(true) }
    var username by remember(savedUsername) { mutableStateOf(savedUsername) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var selectedQuestionId by remember { mutableStateOf("0") }
    var answer by remember { mutableStateOf("") }
    var seccode by remember { mutableStateOf("") }
    var questionMenuExpanded by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        isLoadingForm = true
        when (val res = repository.fetchLoginForm()) {
            is ActionResult.Success -> formState = res.data
            is ActionResult.Error -> errorMsg = res.message
        }
        isLoadingForm = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding()
    ) {
        VefansTopBar(
            title = "登录模载账号",
            onBack = onBack
        )

        if (isLoadingForm && formState == null) {
            LoadingStateView("正在拉取安全登录凭证...")
        } else {
            val form = formState ?: LoginFormState(
                formHash = "",
                actionUrl = "logging.php?action=login&loginsubmit=true"
            )
            val questions = form.securityQuestions
            val selectedQuestionLabel = questions.firstOrNull { it.first == selectedQuestionId }?.second ?: "无安全提问"

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(dimens.screenHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "账号登录",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.inkPrimary
                )
                Text(
                    text = "线路：${activeMirror.removePrefix("https://")}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted
                )

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.hairline
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("用户名或邮箱") },
                    leadingIcon = { Icon(Icons.Outlined.Person, null, tint = colors.inkMuted) },
                    singleLine = true,
                    shape = dimens.cardShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = colors.inkMuted) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "切换密码可见",
                                tint = colors.inkMuted
                            )
                        }
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = dimens.cardShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Security question dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = dimens.cardShape,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { questionMenuExpanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Shield, null, tint = colors.inkMuted)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("安全提问（未设置保持默认）", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                                Text(selectedQuestionLabel, style = MaterialTheme.typography.bodyLarge, color = colors.inkPrimary)
                            }
                            Icon(Icons.Outlined.ArrowDropDown, null, tint = colors.inkSecondary)
                        }
                    }

                    DropdownMenu(
                        expanded = questionMenuExpanded,
                        onDismissRequest = { questionMenuExpanded = false }
                    ) {
                        questions.forEach { (qid, qLabel) ->
                            DropdownMenuItem(
                                text = { Text(qLabel) },
                                onClick = {
                                    selectedQuestionId = qid
                                    questionMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (selectedQuestionId != "0") {
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it },
                        label = { Text("安全提问回答") },
                        singleLine = true,
                        shape = dimens.cardShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Dynamic seccode if required by server
                if (!form.seccodeImageUrl.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = seccode,
                            onValueChange = { seccode = it },
                            label = { Text("验证码") },
                            singleLine = true,
                            shape = dimens.cardShape,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        AsyncImage(
                            model = form.seccodeImageUrl,
                            contentDescription = "验证码图片",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(110.dp)
                                .height(46.dp)
                                .background(colors.surface)
                        )
                    }
                }

                errorMsg?.let { err ->
                    Surface(
                        shape = dimens.cardShape,
                        color = colors.stickyBg,
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.danger,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                VefansPrimaryButton(
                    text = "登录",
                    loading = isSubmitting,
                    enabled = username.isNotBlank() && password.isNotBlank(),
                    onClick = {
                        scope.launch {
                            isSubmitting = true
                            errorMsg = null
                            when (val res = repository.login(
                                username = username.trim(),
                                password = password,
                                questionId = selectedQuestionId,
                                answer = answer.trim(),
                                seccode = seccode.trim(),
                                formState = form
                            )) {
                                is ActionResult.Success -> {
                                    Toast.makeText(context, res.message ?: "登录成功", Toast.LENGTH_SHORT).show()
                                    onLoginSuccess()
                                }
                                is ActionResult.Error -> {
                                    errorMsg = res.message
                                }
                            }
                            isSubmitting = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
            }
        }
    }
}
