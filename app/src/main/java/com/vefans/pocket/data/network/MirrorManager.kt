package com.vefans.pocket.data.network

import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.local.UserAppSettings
import com.vefans.pocket.data.model.MirrorNode
import com.vefans.pocket.data.model.MirrorStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

class MirrorManager(
    private val preferences: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val builtInLabels = mapOf(
        "https://bbs.vefans.com" to "主站线路 (vefans.com)",
        "https://bbs.kingto.info" to "镜像线路 1 (kingto.info)",
        "https://www.kingto.uk" to "镜像线路 2 (kingto.uk)",
        "https://bbs.18wos.org" to "镜像线路 3 (18wos.org)",
        "https://www.18wos.net" to "镜像线路 4 (www.18wos.net)"
    )

    private val _mirrors = MutableStateFlow(buildMirrorNodes(emptyList()))
    val mirrors: StateFlow<List<MirrorNode>> = _mirrors.asStateFlow()

    private val _activeMirror = MutableStateFlow(UserAppSettings.DEFAULT_MIRRORS.first())
    val activeMirror: StateFlow<String> = _activeMirror.asStateFlow()

    private val _autoFailover = MutableStateFlow(true)
    val autoFailover: StateFlow<Boolean> = _autoFailover.asStateFlow()

    private val _failoverEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val failoverEvents: SharedFlow<String> = _failoverEvents.asSharedFlow()

    @Volatile
    private var mirrorHostsCache: Set<String> = buildHostSet(UserAppSettings.DEFAULT_MIRRORS)

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile
    private var hasAutoProbedOnLaunch = false

    init {
        scope.launch {
            preferences.settingsFlow.collect { settings ->
                _activeMirror.value = settings.activeMirror
                _autoFailover.value = settings.autoFailover
                val existingStatus = _mirrors.value.associateBy { it.url }
                val updated = buildMirrorNodes(settings.customMirrors).map { node ->
                    existingStatus[node.url]?.let { prev ->
                        node.copy(latencyMs = prev.latencyMs, status = prev.status)
                    } ?: node
                }
                _mirrors.value = updated
                mirrorHostsCache = buildHostSet(updated.map { it.url })

                // Auto-race mirrors once in the background on startup to pick the fastest node
                if (!hasAutoProbedOnLaunch && settings.autoFailover) {
                    hasAutoProbedOnLaunch = true
                    launch {
                        runCatching { probeAllMirrors(autoSelectFastest = true) }
                    }
                }
            }
        }
    }

    private fun buildMirrorNodes(customUrls: List<String>): List<MirrorNode> {
        val builtIns = UserAppSettings.DEFAULT_MIRRORS.map { url ->
            MirrorNode(
                url = url,
                label = builtInLabels[url] ?: url.removePrefix("https://"),
                isBuiltIn = true
            )
        }
        val customs = customUrls
            .filter { it !in UserAppSettings.DEFAULT_MIRRORS }
            .map { url ->
                MirrorNode(
                    url = url,
                    label = "自定义线路 (${url.removePrefix("https://").removePrefix("http://")})",
                    isBuiltIn = false
                )
            }
        return builtIns + customs
    }

    private fun buildHostSet(urls: List<String>): Set<String> {
        val set = mutableSetOf(
            "bbs.vefans.com", "www.vefans.com", "vefans.com",
            "bbs.kingto.info", "www.kingto.info", "kingto.info",
            "www.kingto.uk", "bbs.kingto.uk", "kingto.uk",
            "bbs.18wos.org", "www.18wos.org", "18wos.org",
            "bbs.18wos.net", "www.18wos.net", "18wos.net"
        )
        urls.forEach { u ->
            u.toHttpUrlOrNull()?.host?.lowercase()?.let { set.add(it) }
        }
        return set
    }

    fun isMirrorHost(host: String): Boolean {
        return host.lowercase() in mirrorHostsCache
    }

    fun allMirrorUrls(): List<String> = _mirrors.value.map { it.url }

    fun getCandidateMirrors(excludeUrl: String? = null): List<String> {
        val current = _activeMirror.value
        val all = _mirrors.value
        val ordered = buildList {
            if (current != excludeUrl) add(current)
            // Prefer already verified online mirrors sorted by latency
            all.filter { it.url != current && it.url != excludeUrl && it.status == MirrorStatus.ONLINE }
                .sortedBy { it.latencyMs ?: Long.MAX_VALUE }
                .forEach { add(it.url) }
            // Then unknown mirrors
            all.filter { it.url != current && it.url != excludeUrl && it.status == MirrorStatus.UNKNOWN }
                .forEach { add(it.url) }
            // Finally previously failed ones as last resort
            all.filter { it.url != current && it.url != excludeUrl && it.status == MirrorStatus.FAILED }
                .forEach { add(it.url) }
        }
        return ordered.distinct()
    }

    fun selectMirror(url: String, notifyUser: Boolean = false) {
        val normalized = AppPreferences.normalizeMirrorUrl(url) ?: return
        val changed = _activeMirror.value != normalized
        _activeMirror.value = normalized
        scope.launch {
            preferences.setActiveMirror(normalized)
        }
        if (changed && notifyUser) {
            val host = normalized.removePrefix("https://").removePrefix("http://")
            _failoverEvents.tryEmit("当前线路不可用，已自动切换至 $host")
        }
    }

    fun markMirrorResult(url: String, online: Boolean, latencyMs: Long? = null) {
        val normalized = AppPreferences.normalizeMirrorUrl(url) ?: return
        _mirrors.update { list ->
            list.map { node ->
                if (node.url == normalized) {
                    node.copy(
                        status = if (online) MirrorStatus.ONLINE else MirrorStatus.FAILED,
                        latencyMs = if (online) (latencyMs ?: node.latencyMs) else null
                    )
                } else node
            }
        }
    }

    suspend fun probeAllMirrors(autoSelectFastest: Boolean = false) = coroutineScope {
        val snapshot = _mirrors.value
        _mirrors.value = snapshot.map { it.copy(status = MirrorStatus.CHECKING) }

        val results = snapshot.map { node ->
            async(Dispatchers.IO) {
                var ok = false
                val elapsed = measureTimeMillis {
                    ok = runCatching {
                        val req = Request.Builder()
                            .url("${node.url}/logging.php?action=login")
                            .header("User-Agent", VefansHttpClient.DESKTOP_USER_AGENT)
                            .head()
                            .build()
                        probeClient.newCall(req).execute().use { resp ->
                            resp.isSuccessful || resp.code in 300..399
                        }
                    }.getOrDefault(false)
                }
                node.copy(
                    status = if (ok) MirrorStatus.ONLINE else MirrorStatus.FAILED,
                    latencyMs = if (ok) elapsed else null
                )
            }
        }.awaitAll()

        _mirrors.value = results
        if (autoSelectFastest) {
            val fastest = results
                .filter { it.status == MirrorStatus.ONLINE }
                .minByOrNull { it.latencyMs ?: Long.MAX_VALUE }
            if (fastest != null) {
                selectMirror(fastest.url, notifyUser = false)
            }
        }
    }

    fun buildUrl(pathOrUrl: String): String {
        val trimmed = pathOrUrl.trim()
        if (trimmed.isEmpty()) return _activeMirror.value
        val active = _activeMirror.value.trimEnd('/')
        if (trimmed.startsWith("//")) {
            return rewriteToActiveMirror("https:$trimmed")
        }
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return rewriteToActiveMirror(trimmed)
        }
        val cleanPath = trimmed.removePrefix("./").removePrefix("../")
        return if (cleanPath.startsWith("/")) {
            "$active$cleanPath"
        } else {
            "$active/$cleanPath"
        }
    }

    /**
     * Rewrites any known mirror-pool URL (e.g., hardcoded http://bbs.vefans.com/attachments/...)
     * to the currently active working mirror so images and internal links never break when one domain is blocked.
     */
    fun rewriteToActiveMirror(rawUrl: String): String {
        val parsed = rawUrl.toHttpUrlOrNull() ?: return rawUrl
        if (!isMirrorHost(parsed.host)) return rawUrl
        val active = _activeMirror.value.toHttpUrlOrNull() ?: return rawUrl
        return parsed.newBuilder()
            .scheme(active.scheme)
            .host(active.host)
            .port(active.port)
            .build()
            .toString()
    }
}
