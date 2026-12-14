package com.vefans.pocket.ui.navigation

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.local.UserAppSettings
import com.vefans.pocket.data.repository.VefansRepository
import com.vefans.pocket.data.update.AppUpdateInfo
import com.vefans.pocket.data.update.AppUpdateManager
import com.vefans.pocket.data.update.UpdateCheckResult
import com.vefans.pocket.ui.components.AppUpdateDialog
import com.vefans.pocket.ui.components.VefansHairline
import com.vefans.pocket.ui.screens.auth.LoginScreen
import com.vefans.pocket.ui.screens.boards.BoardsScreen
import com.vefans.pocket.ui.screens.chat.ChatRoomScreen
import com.vefans.pocket.ui.screens.forum.ForumScreen
import com.vefans.pocket.ui.screens.home.HomeScreen
import com.vefans.pocket.ui.screens.messages.MessagesScreen
import com.vefans.pocket.ui.screens.mirrors.MirrorsScreen
import com.vefans.pocket.ui.screens.post.CreateThreadScreen
import com.vefans.pocket.ui.screens.profile.MyRecordsScreen
import com.vefans.pocket.ui.screens.profile.ProfileScreen
import com.vefans.pocket.ui.screens.profile.SettingsScreen
import com.vefans.pocket.ui.screens.search.SearchScreen
import com.vefans.pocket.ui.screens.thread.ThreadScreen
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.launch

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("tab_home", "首页", Icons.Outlined.Home),
    BOARDS("tab_boards", "板块", Icons.Outlined.Dashboard),
    CHAT("tab_chat", "聊天室", Icons.Outlined.ChatBubbleOutline),
    MESSAGES("tab_messages", "消息", Icons.Outlined.MailOutline),
    PROFILE("tab_profile", "我的", Icons.Outlined.PersonOutline)
}

@Composable
fun VefansAppShell(
    repository: VefansRepository,
    preferences: AppPreferences,
    settings: UserAppSettings
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val session by repository.session.collectAsState()
    val activeMirror by repository.mirrorManager.activeMirror.collectAsState()
    var portalCache by remember { mutableStateOf(repository.getCachedPortal()) }
    var pendingAutoUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

    LaunchedEffect(Unit) {
        repository.mirrorManager.failoverEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Silent background GitHub Releases update check once per launch
    LaunchedEffect(Unit) {
        val result = AppUpdateManager.checkForUpdate()
        if (result is UpdateCheckResult.UpdateAvailable &&
            result.info.versionName != settings.ignoredUpdateVersion
        ) {
            pendingAutoUpdate = result.info
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelTab = MainTab.entries.any { it.route == currentRoute }

    val colors = VefansTheme.colors

    fun navigateBoard(fid: String, name: String) {
        val enc = Uri.encode(name)
        navController.navigate("forum/$fid?name=$enc")
    }

    fun navigateThread(tid: String, title: String) {
        val enc = Uri.encode(title)
        navController.navigate("thread/$tid?title=$enc")
    }

    Scaffold(
        containerColor = colors.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isTopLevelTab) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .navigationBarsPadding()
                ) {
                    VefansHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val tint = if (selected) colors.primary else colors.inkMuted
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = tint,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    // Unread badge only shown when there actually are unread messages
                                    if (tab == MainTab.MESSAGES && (session?.unreadPmCount ?: 0) > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(colors.danger)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    fontSize = 10.5.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = tint,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = MainTab.HOME.route
            ) {
                composable(MainTab.HOME.route) {
                    HomeScreen(
                        repository = repository,
                        portalData = portalCache,
                        onPortalLoaded = { portalCache = it },
                        activeMirror = activeMirror,
                        onOpenSearch = { navController.navigate("search") },
                        onOpenMirrors = { navController.navigate("mirrors") },
                        onOpenBoard = ::navigateBoard,
                        onOpenThread = ::navigateThread
                    )
                }

                composable(MainTab.BOARDS.route) {
                    BoardsScreen(
                        repository = repository,
                        portalData = portalCache,
                        session = session,
                        settings = settings,
                        onPortalLoaded = { portalCache = it },
                        onTogglePinBoard = { fid -> scope.launch { preferences.togglePinnedBoard(fid) } },
                        onMovePinnedBoard = { fid, delta -> scope.launch { preferences.movePinnedBoard(fid, delta) } },
                        onToggleHideBoard = { fid -> scope.launch { preferences.toggleHiddenBoard(fid) } },
                        onSetAutoHideNewbie = { enabled -> scope.launch { preferences.setAutoHideNewbieBoard(enabled) } },
                        onOpenSearch = { navController.navigate("search") },
                        onOpenBoard = ::navigateBoard
                    )
                }

                composable(MainTab.CHAT.route) {
                    ChatRoomScreen(
                        repository = repository,
                        isLoggedIn = session != null,
                        activeMirror = activeMirror,
                        onOpenLogin = { navController.navigate("login") }
                    )
                }

                composable(MainTab.MESSAGES.route) {
                    MessagesScreen(
                        repository = repository,
                        isLoggedIn = session != null,
                        onOpenLogin = { navController.navigate("login") }
                    )
                }

                composable(MainTab.PROFILE.route) {
                    ProfileScreen(
                        repository = repository,
                        session = session,
                        onOpenLogin = { navController.navigate("login") },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenMyThreads = { navController.navigate("records/threads") },
                        onOpenMyReplies = { navController.navigate("records/replies") },
                        onOpenThread = ::navigateThread
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        repository = repository,
                        isLoggedIn = session != null,
                        settings = settings,
                        activeMirror = activeMirror,
                        onBack = { navController.popBackStack() },
                        onOpenMirrors = { navController.navigate("mirrors") },
                        onThemeModeChange = { tm -> scope.launch { preferences.setThemeMode(tm) } },
                        onFontScaleChange = { fs -> scope.launch { preferences.setFontScale(fs) } }
                    )
                }

                composable(
                    route = "forum/{fid}?name={name}",
                    arguments = listOf(
                        navArgument("fid") { type = NavType.StringType },
                        navArgument("name") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val fid = entry.arguments?.getString("fid").orEmpty()
                    val name = entry.arguments?.getString("name").orEmpty()
                    ForumScreen(
                        fid = fid,
                        initialName = name,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenBoard = ::navigateBoard,
                        onOpenThread = ::navigateThread,
                        onCreateThread = { f, fname ->
                            navController.navigate("create_thread/$f?name=${Uri.encode(fname)}")
                        }
                    )
                }

                composable(
                    route = "thread/{tid}?title={title}",
                    arguments = listOf(
                        navArgument("tid") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val tid = entry.arguments?.getString("tid").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    ThreadScreen(
                        tid = tid,
                        initialTitle = title,
                        repository = repository,
                        isLoggedIn = session != null,
                        onBack = { navController.popBackStack() },
                        onOpenLogin = { navController.navigate("login") },
                        onOpenThread = ::navigateThread,
                        onOpenBoard = ::navigateBoard
                    )
                }

                composable("search") {
                    SearchScreen(
                        repository = repository,
                        recentSearches = settings.recentSearches,
                        onClearHistory = { scope.launch { preferences.clearSearchHistory() } },
                        onBack = { navController.popBackStack() },
                        onOpenThread = ::navigateThread
                    )
                }

                composable("login") {
                    LoginScreen(
                        repository = repository,
                        savedUsername = settings.savedUsername,
                        activeMirror = activeMirror,
                        onBack = { navController.popBackStack() },
                        onLoginSuccess = {
                            navController.popBackStack()
                        }
                    )
                }

                composable(
                    route = "create_thread/{fid}?name={name}",
                    arguments = listOf(
                        navArgument("fid") { type = NavType.StringType },
                        navArgument("name") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val fid = entry.arguments?.getString("fid").orEmpty()
                    val name = entry.arguments?.getString("name").orEmpty()
                    CreateThreadScreen(
                        fid = fid,
                        initialForumName = name,
                        repository = repository,
                        isLoggedIn = session != null,
                        onBack = { navController.popBackStack() },
                        onOpenLogin = { navController.navigate("login") },
                        onThreadCreated = { newTid ->
                            navController.popBackStack()
                            if (!newTid.isNullOrBlank()) {
                                navigateThread(newTid, "新主题")
                            }
                        }
                    )
                }

                composable("mirrors") {
                    MirrorsScreen(
                        mirrorManager = repository.mirrorManager,
                        preferences = preferences,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("records/threads") {
                    MyRecordsScreen(
                        isThreads = true,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenThread = ::navigateThread
                    )
                }

                composable("records/replies") {
                    MyRecordsScreen(
                        isThreads = false,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenThread = ::navigateThread
                    )
                }
            }
        }
    }

    pendingAutoUpdate?.let { info ->
        AppUpdateDialog(
            info = info,
            showIgnoreOption = true,
            onIgnoreVersion = { ver -> scope.launch { preferences.setIgnoredUpdateVersion(ver) } },
            onDismiss = { pendingAutoUpdate = null }
        )
    }
}
