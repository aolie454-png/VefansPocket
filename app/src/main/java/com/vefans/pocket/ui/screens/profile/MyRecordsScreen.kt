package com.vefans.pocket.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.vefans.pocket.data.repository.VefansRepository

@Composable
fun MyRecordsScreen(
    isThreads: Boolean,
    repository: VefansRepository,
    onBack: () -> Unit,
    onOpenThread: (tid: String, title: String) -> Unit
) {
    val session by repository.session.collectAsState()
    UserPublishedThreadsOverlay(
        ownThreads = isThreads,
        uid = session?.uid,
        username = session?.username.orEmpty(),
        avatarUrl = session?.avatarUrl,
        repository = repository,
        onDismiss = onBack,
        onOpenThread = onOpenThread
    )
}
