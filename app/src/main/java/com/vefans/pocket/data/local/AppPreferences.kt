package com.vefans.pocket.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vefans.pocket.data.model.StyleMode
import com.vefans.pocket.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vefansDataStore: DataStore<Preferences> by preferencesDataStore(name = "vefans_prefs")

data class UserAppSettings(
    val styleMode: StyleMode = StyleMode.MODERN,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontScale: Float = 1.0f,
    val activeMirror: String = DEFAULT_MIRRORS.first(),
    val autoFailover: Boolean = true,
    val customMirrors: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val savedUsername: String = "",
    val pinnedBoardFids: List<String> = emptyList(),
    val hiddenBoardFids: Set<String> = emptySet(),
    val autoHideNewbieBoard: Boolean = true,
    val checkedInAccounts: Set<String> = emptySet(),
    val ignoredUpdateVersion: String = ""
) {
    companion object {
        val DEFAULT_MIRRORS = listOf(
            "https://bbs.vefans.com",
            "https://bbs.kingto.info",
            "https://www.kingto.uk",
            "https://bbs.18wos.org",
            "https://www.18wos.net"
        )
    }
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val STYLE_MODE = stringPreferencesKey("style_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val ACTIVE_MIRROR = stringPreferencesKey("active_mirror")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
        val CUSTOM_MIRRORS = stringPreferencesKey("custom_mirrors")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val SAVED_USERNAME = stringPreferencesKey("saved_username")
        val PINNED_BOARD_FIDS = stringPreferencesKey("pinned_board_fids")
        val HIDDEN_BOARD_FIDS = stringPreferencesKey("hidden_board_fids")
        val AUTO_HIDE_NEWBIE = booleanPreferencesKey("auto_hide_newbie_board")
        val CHECKED_ACCOUNTS = androidx.datastore.preferences.core.stringSetPreferencesKey("checked_accounts")
        val IGNORED_UPDATE_VERSION = stringPreferencesKey("ignored_update_version")
    }

    val settingsFlow: Flow<UserAppSettings> = context.vefansDataStore.data.map { prefs ->
        val style = prefs[Keys.STYLE_MODE]?.let { runCatching { StyleMode.valueOf(it) }.getOrNull() }
            ?: StyleMode.MODERN
        val theme = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f
        val activeMirror = prefs[Keys.ACTIVE_MIRROR]
            ?.let { if (it == "https://bbs.18wos.net") "https://www.18wos.net" else it }
            ?.let(::normalizeMirrorUrl)
            ?: UserAppSettings.DEFAULT_MIRRORS.first()
        val autoFailover = prefs[Keys.AUTO_FAILOVER] ?: true
        val customMirrors = prefs[Keys.CUSTOM_MIRRORS]
            ?.split("|")
            ?.map { it.trim() }
            ?.mapNotNull(::normalizeMirrorUrl)
            ?: emptyList()
        val recentSearches = prefs[Keys.RECENT_SEARCHES]
            ?.split("\n")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        val savedUsername = prefs[Keys.SAVED_USERNAME].orEmpty()
        val pinnedBoardFids = prefs[Keys.PINNED_BOARD_FIDS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?: emptyList()
        val hiddenBoardFids = prefs[Keys.HIDDEN_BOARD_FIDS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
        val autoHideNewbieBoard = prefs[Keys.AUTO_HIDE_NEWBIE] ?: true
        val checkedInAccounts = prefs[Keys.CHECKED_ACCOUNTS].orEmpty()
        val ignoredUpdateVersion = prefs[Keys.IGNORED_UPDATE_VERSION].orEmpty()

        UserAppSettings(
            styleMode = style,
            themeMode = theme,
            fontScale = fontScale,
            activeMirror = activeMirror,
            autoFailover = autoFailover,
            customMirrors = customMirrors,
            recentSearches = recentSearches,
            savedUsername = savedUsername,
            pinnedBoardFids = pinnedBoardFids,
            hiddenBoardFids = hiddenBoardFids,
            autoHideNewbieBoard = autoHideNewbieBoard,
            checkedInAccounts = checkedInAccounts,
            ignoredUpdateVersion = ignoredUpdateVersion
        )
    }

    suspend fun setStyleMode(mode: StyleMode) {
        context.vefansDataStore.edit { it[Keys.STYLE_MODE] = mode.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.vefansDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setFontScale(scale: Float) {
        context.vefansDataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setActiveMirror(url: String) {
        val normalized = normalizeMirrorUrl(url) ?: return
        context.vefansDataStore.edit { it[Keys.ACTIVE_MIRROR] = normalized }
    }

    suspend fun setAutoFailover(enabled: Boolean) {
        context.vefansDataStore.edit { it[Keys.AUTO_FAILOVER] = enabled }
    }

    suspend fun addCustomMirror(url: String) {
        val normalized = normalizeMirrorUrl(url) ?: return
        context.vefansDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_MIRRORS]?.split("|")?.filter { it.isNotBlank() }?.toMutableList()
                ?: mutableListOf()
            if (normalized !in current && normalized !in UserAppSettings.DEFAULT_MIRRORS) {
                current.add(normalized)
                prefs[Keys.CUSTOM_MIRRORS] = current.joinToString("|")
            }
        }
    }

    suspend fun removeCustomMirror(url: String) {
        val normalized = normalizeMirrorUrl(url) ?: return
        context.vefansDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_MIRRORS]?.split("|")?.filter { it.isNotBlank() && it != normalized }
                ?: emptyList()
            prefs[Keys.CUSTOM_MIRRORS] = current.joinToString("|")
            if (prefs[Keys.ACTIVE_MIRROR] == normalized) {
                prefs[Keys.ACTIVE_MIRROR] = UserAppSettings.DEFAULT_MIRRORS.first()
            }
        }
    }

    suspend fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.vefansDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]?.split("\n")?.filter { it.isNotBlank() && it != clean }
                ?.toMutableList() ?: mutableListOf()
            current.add(0, clean)
            prefs[Keys.RECENT_SEARCHES] = current.take(12).joinToString("\n")
        }
    }

    suspend fun clearSearchHistory() {
        context.vefansDataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }

    suspend fun setSavedUsername(username: String) {
        context.vefansDataStore.edit { it[Keys.SAVED_USERNAME] = username }
    }

    suspend fun togglePinnedBoard(fid: String) {
        val clean = fid.trim()
        if (clean.isEmpty()) return
        context.vefansDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_BOARD_FIDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableList() ?: mutableListOf()
            if (clean in current) {
                current.remove(clean)
            } else {
                current.add(clean)
            }
            prefs[Keys.PINNED_BOARD_FIDS] = current.joinToString(",")
        }
    }

    suspend fun movePinnedBoard(fid: String, delta: Int) {
        val clean = fid.trim()
        context.vefansDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_BOARD_FIDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableList() ?: return@edit
            val idx = current.indexOf(clean)
            if (idx == -1) return@edit
            val target = (idx + delta).coerceIn(0, current.lastIndex)
            if (target == idx) return@edit
            val item = current.removeAt(idx)
            current.add(target, item)
            prefs[Keys.PINNED_BOARD_FIDS] = current.joinToString(",")
        }
    }

    suspend fun toggleHiddenBoard(fid: String) {
        val clean = fid.trim()
        if (clean.isEmpty()) return
        context.vefansDataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_BOARD_FIDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet() ?: mutableSetOf()
            if (clean in current) {
                current.remove(clean)
            } else {
                current.add(clean)
            }
            prefs[Keys.HIDDEN_BOARD_FIDS] = current.joinToString(",")
        }
    }

    suspend fun setAutoHideNewbieBoard(enabled: Boolean) {
        context.vefansDataStore.edit { it[Keys.AUTO_HIDE_NEWBIE] = enabled }
    }

    suspend fun markNewbieCheckedIn(username: String) {
        if (username.isBlank()) return
        context.vefansDataStore.edit { prefs ->
            prefs[Keys.CHECKED_ACCOUNTS] = prefs[Keys.CHECKED_ACCOUNTS].orEmpty() + username
        }
    }

    suspend fun setIgnoredUpdateVersion(version: String) {
        context.vefansDataStore.edit { it[Keys.IGNORED_UPDATE_VERSION] = version.trim() }
    }

    companion object {
        private val trustedHosts = UserAppSettings.DEFAULT_MIRRORS.map { it.removePrefix("https://") }.toSet() +
            setOf("bbs.18wos.net", "www.vefans.com", "www.kingto.info", "bbs.kingto.uk", "www.18wos.org")

        fun normalizeMirrorUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val uri = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return null
            val host = uri.host?.lowercase() ?: return null
            if (uri.scheme != "https" || uri.port !in setOf(-1, 443) || uri.userInfo != null ||
                uri.query != null || uri.fragment != null || !uri.path.isNullOrBlank()) return null
            return "https://$host".takeIf { host in trustedHosts }
        }
    }
}
