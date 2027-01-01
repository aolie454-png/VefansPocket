package com.vefans.pocket.ui.navigation

import com.vefans.pocket.ui.library.*
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import android.widget.Toast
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.vefans.pocket.ui.screens.profile.ProfileEditScreen
import com.vefans.pocket.ui.screens.profile.ProfileScreen
import com.vefans.pocket.ui.screens.profile.SettingsScreen
import com.vefans.pocket.ui.screens.profile.UserProfileScreen
import com.vefans.pocket.ui.screens.search.SearchScreen
import com.vefans.pocket.ui.screens.thread.ThreadScreen
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object VefansClipboardGuard {
    private const val PREF_NAME = "vefans_clipboard_guard"
    private const val KEY_LAST_HANDLED = "last_handled_clip"

    @Volatile
    var lastSelfCopiedUrl: String? = null

    fun markHandled(context: Context, text: String) {
        lastSelfCopiedUrl = text
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_HANDLED, text)
            .apply()
    }

    fun isAlreadyHandled(context: Context, text: String): Boolean {
        if (text == lastSelfCopiedUrl) return true
        val saved = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_HANDLED, null)
        return text == saved
    }
}

private val VEFANS_KNOWN_HOSTS = setOf(
    "bbs.vefans.com",
    "vefans.com",
    "www.vefans.com",
    "bbs.kingto.info",
    "www.kingto.uk",
    "kingto.uk",
    "bbs.18wos.org",
    "www.18wos.net",
    "bbs.18wos.net"
)

internal sealed interface ClipboardTarget {
    data class Thread(val tid: String, val page: Int, val pid: String, val last: Boolean) : ClipboardTarget
    data class Post(val pid: String) : ClipboardTarget
    data class Board(val fid: String) : ClipboardTarget
    data class User(val uid: String, val name: String) : ClipboardTarget
}

internal fun parseVefansClipboardLink(rawText: String, extraHosts: Set<String>): ClipboardTarget? {
    val url = Regex("""https?://[^\s<>"'\]）】]+""", RegexOption.IGNORE_CASE).find(rawText)?.value
        ?: return null
    val link = url.trimEnd('。', '，', ',', '！', '.', '!', '；')
    val wrapped = link.endsWith(')') && link.count { it == ')' } > link.count { it == '(' }
    return forumLinkTarget(if (wrapped) link.dropLast(1) else link, extraHosts)
}

internal fun forumLinkTarget(url: String, extraHosts: Set<String>): ClipboardTarget? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    if (parsed.host !in VEFANS_KNOWN_HOSTS && extraHosts.none { it.equals(parsed.host, true) }) return null
    fun param(key: String) = parsed.queryParameterNames.firstOrNull { it.equals(key, true) }?.let { parsed.queryParameter(it) }
    fun id(key: String) = param(key)?.takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }
    val path = parsed.pathSegments.lastOrNull { it.isNotEmpty() }.orEmpty().lowercase()
    val thread = Regex("""thread-(\d+)(?:-(\d+))?(?:-\d+)*(?:\.html?)?""").matchEntire(path)
    val tid = id("tid") ?: id("ptid") ?: thread?.groupValues?.get(1)
    val goto = param("goto")
    if (tid != null) {
        val page = (param("page") ?: thread?.groupValues?.get(2))?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val fragment = parsed.fragment.orEmpty().lowercase()
        val pid = id("pid") ?: Regex("""(?:pid|post_)(\d+)""").matchEntire(fragment)?.groupValues?.get(1)
        return ClipboardTarget.Thread(tid, page, pid.orEmpty(), goto.equals("lastpost", true) || fragment == "lastpost")
    }
    if (goto.equals("findpost", true)) id("pid")?.let { return ClipboardTarget.Post(it) }
    val fid = id("fid") ?: Regex("""forum-(\d+)(?:-\d+)*(?:\.html?)?""").matchEntire(path)?.groupValues?.get(1)
    if (fid != null) return ClipboardTarget.Board(fid)
    val uid = id("uid").orEmpty()
    val name = param("username").orEmpty().trim()
    if (path in setOf("space.php", "space.html", "space.htm", "space") && (uid.isNotEmpty() || name.isNotEmpty())) return ClipboardTarget.User(uid, name)
    return null
}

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
    val unreadPmCount by repository.unreadPmCount.collectAsState()
    val unreadAtCount by repository.unreadAtCount.collectAsState()
    val totalUnreadMessages = unreadPmCount + unreadAtCount
    val activeMirror by repository.mirrorManager.activeMirror.collectAsState()
    var portalCache by remember(session?.username) { mutableStateOf(repository.getCachedPortal()) }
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
    var pmOverlay by remember { mutableStateOf(false) }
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

    val appContext = LocalContext.current
    fun openTarget(target: ClipboardTarget): Unit {
        when (target) {
            is ClipboardTarget.Thread -> {
                val title = Uri.encode("主题 #" + target.tid)
                navController.navigate("thread/" + target.tid + "?title=$title&page=" + target.page +
                    "&pid=" + target.pid + "&last=" + target.last)
            }
            is ClipboardTarget.Post -> scope.launch {
                val resolved = repository.findPostLocation(null, target.pid)
                if (resolved != null) {
                    openTarget(ClipboardTarget.Thread(resolved.first, resolved.second, target.pid, false))
                } else {
                    Toast.makeText(appContext, "无法定位该楼层", Toast.LENGTH_SHORT).show()
                }
            }
            is ClipboardTarget.Board -> navigateBoard(target.fid, "板块 #" + target.fid)
            is ClipboardTarget.User -> navController.navigate(
                "user?uid=" + Uri.encode(target.uid) + "&name=" + Uri.encode(target.name)
            )
        }
    }

    fun openForumLink(url: String): Boolean {
        val hosts = repository.mirrorManager.allMirrorUrls().mapNotNull { Uri.parse(it).host }.toSet()
        val target = forumLinkTarget(repository.mirrorManager.buildUrl(url), hosts) ?: return false
        openTarget(target)
        return true
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, repository, session?.username) {
        if (session == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                repository.refreshMessageBadge()
                delay(15_000L)
            }
        }
    }

    // Auto-detect forum links on resume, once per copied link.
    DisposableEffect(lifecycleOwner, repository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    // Brief delay so Android 10+ grants window focus for clipboard reads
                    delay(260L)
                    val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clipText = runCatching {
                        cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(appContext)?.toString()?.trim()
                    }.getOrNull().orEmpty()
                    if (clipText.isBlank() || VefansClipboardGuard.isAlreadyHandled(appContext, clipText)) {
                        return@launch
                    }
                    val customHosts = repository.mirrorManager.mirrors.value.map { it.host.lowercase() }.toSet()
                    val target = parseVefansClipboardLink(clipText, customHosts) ?: return@launch
                    VefansClipboardGuard.markHandled(appContext, clipText)
                    openTarget(target)
                    Toast.makeText(appContext, "已打开剪贴板中的论坛链接", Toast.LENGTH_SHORT).show()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val library = remember(session?.username) { ReaderLibrary(appContext.applicationContext, session?.username.orEmpty()) }
    Scaffold(
        containerColor = colors.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isTopLevelTab && !(currentRoute == MainTab.MESSAGES.route && pmOverlay)) {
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
                                        contentDescription = if (tab == MainTab.MESSAGES && totalUnreadMessages > 0) "消息，有未读消息" else tab.label,
                                        tint = tint,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    if (tab == MainTab.MESSAGES && totalUnreadMessages > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 3.dp, y = (-2).dp)
                                                .size(8.dp)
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
        LibraryHost(library, repository, Modifier.fillMaxSize().background(colors.canvas).padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = MainTab.HOME.route
            ) {
                composable(MainTab.HOME.route) {
                    androidx.compose.runtime.key(session?.username) {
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
                }

                composable(MainTab.BOARDS.route) {
                    androidx.compose.runtime.key(session?.username) {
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
                }

                composable(MainTab.CHAT.route) {
                    androidx.compose.runtime.key(session?.username) {
                        ChatRoomScreen(
                            repository = repository,
                            isLoggedIn = session != null,
                            activeMirror = activeMirror,
                            onOpenLogin = { navController.navigate("login") }
                        )
                    }
                }

                composable(MainTab.MESSAGES.route) {
                    androidx.compose.runtime.key(session?.username) {
                        MessagesScreen(
                            onOverlayChange = { pmOverlay = it },
                            onOpenForumLink = ::openForumLink,
                            repository = repository,
                            isLoggedIn = session != null,
                            onOpenLogin = { navController.navigate("login") },
                            onOpenThread = ::navigateThread
                        )
                    }
                }

                composable(MainTab.PROFILE.route) {
                    ProfileScreen(
                        repository = repository,
                        session = session,
                        onOpenLogin = { navController.navigate("login") },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenProfileEdit = { navController.navigate("profile_edit") },
                        onLibrary = { navController.navigate("library/$it") },
                        onOpenMyThreads = { navController.navigate("records/threads") },
                        onOpenThread = ::navigateThread
                    )
                }

                composable("library/{section}") { entry ->
                    val tab = entry.arguments?.getString("section")?.toIntOrNull()?.coerceIn(0, 3) ?: 0
                    androidx.compose.runtime.key(library.owner) {
                        LibraryScreen(tab, repository, back = { navController.popBackStack() }, open = open@{ row ->
                            if (navController.currentBackStackEntry != entry) return@open
                            navigateThread(row.id, row.title)
                        }, draft = draft@{ row ->
                            if (navController.currentBackStackEntry != entry) return@draft
                            when (row.type) {
                                "发帖" -> navController.navigate("create_thread/" + row.id + "?name=" + Uri.encode("板块 #" + row.id))
                                "编辑" -> navController.navigate("thread/" + row.id + "?pid=" + row.pid + "&edit=true")
                                else -> navigateThread(row.id, row.title)
                            }
                        })
                    }
                }

                composable("profile_edit") {
                    androidx.compose.runtime.key(session?.username) {
                        ProfileEditScreen(
                            repository = repository,
                            onBack = { navController.popBackStack() }
                        )
                    }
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
                    androidx.compose.runtime.key(session?.username) {
                        ForumScreen(
                            onOpenForumLink = ::openForumLink,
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
                }

                composable(
                    route = "thread/{tid}?title={title}&page={page}&pid={pid}&last={last}&edit={edit}",
                    arguments = listOf(
                        navArgument("tid") { type = NavType.StringType },
                        navArgument("page") { type = NavType.IntType; defaultValue = 1 },
                        navArgument("pid") { type = NavType.StringType; defaultValue = "" },
                        navArgument("edit") { type = NavType.BoolType; defaultValue = false },
                        navArgument("last") { type = NavType.BoolType; defaultValue = false },
                        navArgument("title") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val tid = entry.arguments?.getString("tid").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    androidx.compose.runtime.key(session?.username) {
                        ThreadScreen(
                            tid = tid,
                            initialTitle = title,
                            initialPage = entry.arguments?.getInt("page") ?: 1,
                            initialPid = entry.arguments?.getString("pid").orEmpty(),
                            onLocate = { page, pid ->
                                if (navController.currentBackStackEntry == entry) navController.navigate("thread/" + tid + "?title=" + Uri.encode(title) +
                                    "&page=" + page + "&pid=" + pid)
                            },
                            editDraftOnOpen = entry.arguments?.getBoolean("edit") ?: false,
                            initialLast = entry.arguments?.getBoolean("last") ?: false,
                            onOpenForumLink = ::openForumLink,
                            repository = repository,
                            isLoggedIn = session != null,
                            onBack = { navController.popBackStack() },
                            onOpenLogin = { navController.navigate("login") },
                            onOpenThread = ::navigateThread,
                            onOpenUserProfile = { uid, name ->
                                val encUid = Uri.encode(uid.orEmpty())
                                val encName = Uri.encode(name)
                                navController.navigate("user?uid=$encUid&name=$encName")
                            }
                        )
                    }
                }

                composable(
                    route = "user?uid={uid}&name={name}",
                    arguments = listOf(
                        navArgument("uid") { type = NavType.StringType; defaultValue = "" },
                        navArgument("name") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val uid = entry.arguments?.getString("uid")?.takeIf { it.isNotBlank() }
                    val name = entry.arguments?.getString("name").orEmpty()
                    UserProfileScreen(
                        uid = uid,
                        initialUsername = name,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenThread = ::navigateThread
                    )
                }

                composable("search") {
                    SearchScreen(
                        repository = repository,
                        recentSearches = if (library.hidden) emptyList() else library.searches,
                        onClearHistory = { library.search(null) },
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
                    androidx.compose.runtime.key(session?.username) {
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
