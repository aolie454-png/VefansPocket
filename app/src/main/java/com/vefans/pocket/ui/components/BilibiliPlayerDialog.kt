package com.vefans.pocket.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private val videoId = Regex("""(?:BV[0-9a-z]{10}|av[0-9]+)""", RegexOption.IGNORE_CASE)

internal fun videoLink(url: String): String {
    val value = url.trim()
    return when {
        value.startsWith("//") -> "https:$value"
        "://" in value.substringBefore('?').substringBefore('#') -> value
        else -> "https://$value"
    }
}

private fun HttpUrl.isShortVideo() =
    (host == "b23.tv" || host.endsWith(".b23.tv")) && pathSegments.first().isNotBlank()

private fun HttpUrl.pathVideoId(): String? {
    if (host != "bilibili.com" && !host.endsWith(".bilibili.com")) return null
    if (!pathSegments.first().equals("video", true)) return null
    return pathSegments.getOrNull(1)?.takeIf(videoId::matches)
}

private fun isShortVideo(url: String) = videoLink(url).toHttpUrlOrNull()?.isShortVideo() == true

fun isBilibiliVideoUrl(url: String): Boolean {
    if (!url.contains("bilibili.com", true) && !url.contains("b23.tv", true)) return false
    val parsed = videoLink(url).toHttpUrlOrNull() ?: return false
    return parsed.isShortVideo() || parsed.pathVideoId() != null
}

fun extractBilibiliDisplayId(url: String): String {
    val (bv, av) = extractBiliIds(url)
    return when {
        !bv.isNullOrBlank() -> bv
        !av.isNullOrBlank() -> "av$av"
        else -> "Bilibili"
    }
}

private fun playerUrl(bvid: String?, aid: String?, fallback: String): String {
    val query = when {
        !bvid.isNullOrBlank() -> "bvid=$bvid"
        !aid.isNullOrBlank() -> "aid=$aid"
        else -> return fallback
    }
    return "https://player.bilibili.com/player.html?$query&high_quality=1&danmaku=0&autoplay=1"
}

private fun extractBiliIds(url: String): Pair<String?, String?> {
    val id = videoLink(url).toHttpUrlOrNull()?.pathVideoId() ?: return null to null
    return if (id.startsWith("BV", true)) ("BV" + id.drop(2)) to null else null to id.drop(2)
}

private suspend fun resolveBilibiliUrl(rawUrl: String): String = withContext(Dispatchers.IO) {
    if (!isShortVideo(rawUrl)) return@withContext rawUrl
    runCatching {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val req = Request.Builder()
            .url(videoLink(rawUrl))
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .get()
            .build()
        client.newCall(req).execute().use { resp -> resp.request.url.toString() }
    }.getOrDefault(videoLink(rawUrl))
}

private fun openInBilibiliApp(context: Context, bvid: String?, aid: String?, fallbackUrl: String) {
    val appUri = when {
        !bvid.isNullOrBlank() -> "bilibili://video/$bvid"
        !aid.isNullOrBlank() -> "bilibili://video/$aid"
        else -> null
    }
    if (appUri != null) {
        val started = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(appUri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
        if (started) return
    }
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BilibiliPlayerDialog(
    rawUrl: String,
    onDismiss: () -> Unit
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current

    var resolvedUrl by remember(rawUrl) { mutableStateOf<String?>(if (isShortVideo(rawUrl)) null else videoLink(rawUrl)) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    LaunchedEffect(rawUrl) {
        if (resolvedUrl == null) {
            resolvedUrl = resolveBilibiliUrl(rawUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                customViewCallback?.onCustomViewHidden()
                webViewRef?.apply {
                    loadUrl("about:blank")
                    onPause()
                    destroy()
                }
            }
        }
    }

    val finalUrl = resolvedUrl
    val (bvid, aid) = remember(finalUrl) {
        if (finalUrl != null) extractBiliIds(finalUrl) else (null to null)
    }
    val embedUrl = remember(bvid, aid, finalUrl) { finalUrl?.let { playerUrl(bvid, aid, it) } }
    val videoLabel = when {
        !bvid.isNullOrBlank() -> bvid
        !aid.isNullOrBlank() -> "av$aid"
        else -> "Bilibili 视频"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        if (customFullscreenView != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            (customFullscreenView?.parent as? ViewGroup)?.removeView(customFullscreenView)
                            addView(customFullscreenView)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(0.75.dp, colors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact player header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "B站视频",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.inkPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = videoLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = colors.surfaceRaised,
                            modifier = Modifier.clickable {
                                openInBilibiliApp(context, bvid, aid, finalUrl ?: videoLink(rawUrl))
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = "在 B站打开",
                                    tint = colors.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "在B站打开",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "关闭",
                                tint = colors.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    VefansHairline()

                    // 16:9 embedded Bilibili player
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        if (embedUrl == null) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        setBackgroundColor(android.graphics.Color.BLACK)
                                        settings.apply {
                                            javaScriptEnabled = true
                                            domStorageEnabled = true
                                            mediaPlaybackRequiresUserGesture = false
                                            useWideViewPort = true
                                            loadWithOverviewMode = true
                                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                            userAgentString =
                                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val u = request?.url?.toString().orEmpty()
                                                // Prevent Bilibili embed from hijacking into bilibili:// or store redirects
                                                return u.startsWith("bilibili://") || u.startsWith("intent://")
                                            }
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                                customFullscreenView = view
                                                customViewCallback = callback
                                            }

                                            override fun onHideCustomView() {
                                                customFullscreenView = null
                                                customViewCallback?.onCustomViewHidden()
                                                customViewCallback = null
                                            }
                                        }
                                        loadUrl(embedUrl, mapOf("Referer" to "https://www.bilibili.com/"))
                                        webViewRef = this
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class BiliMetaInfo(
    val title: String,
    val coverUrl: String
)

private val biliMetaCache = ConcurrentHashMap<String, BiliMetaInfo>()

private suspend fun fetchBiliMeta(bvid: String?, aid: String?): BiliMetaInfo? = withContext(Dispatchers.IO) {
    val key = bvid?.takeIf { it.isNotBlank() } ?: aid?.takeIf { it.isNotBlank() }?.let { "av$it" } ?: return@withContext null
    biliMetaCache[key]?.let { return@withContext it }
    val apiUrl = when {
        !bvid.isNullOrBlank() -> "https://api.bilibili.com/x/web-interface/view?bvid=$bvid"
        !aid.isNullOrBlank() -> "https://api.bilibili.com/x/web-interface/view?aid=$aid"
        else -> return@withContext null
    }
    runCatching {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder()
            .url(apiUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .header("Referer", "https://www.bilibili.com/")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val obj = JSONObject(resp.body?.string().orEmpty())
            if (obj.optInt("code", -1) != 0) return@runCatching null
            val data = obj.optJSONObject("data") ?: return@runCatching null
            val title = data.optString("title").trim()
            val pic = data.optString("pic").trim().let {
                if (it.startsWith("http://")) it.replaceFirst("http://", "https://") else it
            }
            if (title.isBlank() && pic.isBlank()) null
            else BiliMetaInfo(title = title, coverUrl = pic).also { biliMetaCache[key] = it }
        }
    }.getOrNull()
}

/**
 * Inline 16:9 Bilibili video widget embedded directly at the link's position inside a post.
 * Never auto-plays: shows real cover + play button until tapped, then plays in-place.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InlineBilibiliPlayerCard(
    rawUrl: String,
    linkLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = VefansTheme.colors
    val context = LocalContext.current

    var resolvedUrl by remember(rawUrl) { mutableStateOf<String?>(if (isShortVideo(rawUrl)) null else videoLink(rawUrl)) }
    var isPlaying by remember(rawUrl) { mutableStateOf(false) }
    var meta by remember(rawUrl) { mutableStateOf<BiliMetaInfo?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(rawUrl) {
        val url = resolvedUrl ?: resolveBilibiliUrl(rawUrl).also { resolvedUrl = it }
        val (bv, av) = extractBiliIds(url)
        meta = fetchBiliMeta(bv, av)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    loadUrl("about:blank")
                    onPause()
                    destroy()
                }
            }
        }
    }

    val finalUrl = resolvedUrl ?: videoLink(rawUrl)
    val (bvid, aid) = remember(finalUrl) { extractBiliIds(finalUrl) }
    val videoLabel = remember(bvid, aid) {
        when {
            !bvid.isNullOrBlank() -> bvid
            !aid.isNullOrBlank() -> "av$aid"
            else -> "Bilibili"
        }
    }
    val embedUrl = remember(bvid, aid, finalUrl) { playerUrl(bvid, aid, finalUrl) }
    val displayTitle = meta?.title?.takeIf { it.isNotBlank() }
        ?: linkLabel?.takeIf { it.isNotBlank() && !it.startsWith("http", true) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header bar matching the player widget style
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "B站视频",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = videoLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceRaised,
                    modifier = Modifier.clickable {
                        openInBilibiliApp(context, bvid, aid, finalUrl)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = "在B站打开",
                            tint = colors.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "在B站打开",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary
                        )
                    }
                }
            }

            // 16:9 Video Area: cover preview by default (no autoplay), switches to live WebView player on tap
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color(0xFF11141B)),
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying && resolvedUrl == null) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                } else if (!isPlaying) {
                    if (!meta?.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = meta?.coverUrl,
                            contentDescription = displayTitle ?: videoLabel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { isPlaying = true }
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f))
                                .clickable { isPlaying = true }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { isPlaying = true }
                        )
                    }

                    // Center play button
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.64f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .size(54.dp)
                            .clickable { isPlaying = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = "点击播放",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    if (!displayTitle.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.56f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.BLACK)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    userAgentString =
                                        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val u = request?.url?.toString().orEmpty()
                                        return u.startsWith("bilibili://") || u.startsWith("intent://")
                                    }
                                }
                                loadUrl(embedUrl, mapOf("Referer" to "https://www.bilibili.com/"))
                                webViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
