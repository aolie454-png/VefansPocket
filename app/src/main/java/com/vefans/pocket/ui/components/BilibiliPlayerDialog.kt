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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInNew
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vefans.pocket.ui.theme.VefansTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private val BILI_BV_REGEX = Regex("""BV[0-9A-Za-z]{10}""")
private val BILI_AV_REGEX = Regex("""(?:/video/|bilibili\.com/video/)av(\d+)""", RegexOption.IGNORE_CASE)

fun isBilibiliVideoUrl(url: String): Boolean {
    val lower = url.lowercase()
    return (lower.contains("bilibili.com/video/") && (BILI_BV_REGEX.containsMatchIn(url) || BILI_AV_REGEX.containsMatchIn(url))) ||
        lower.contains("b23.tv/")
}

fun extractBilibiliDisplayId(url: String): String {
    val (bv, av) = extractBiliIds(url)
    return when {
        !bv.isNullOrBlank() -> bv
        !av.isNullOrBlank() -> "av$av"
        else -> "Bilibili"
    }
}

private fun extractBiliIds(url: String): Pair<String?, String?> {
    val bv = BILI_BV_REGEX.find(url)?.value
    val av = BILI_AV_REGEX.find(url)?.groupValues?.getOrNull(1)
    return bv to av
}

private suspend fun resolveBilibiliUrl(rawUrl: String): String = withContext(Dispatchers.IO) {
    if (!rawUrl.contains("b23.tv", ignoreCase = true)) return@withContext rawUrl
    runCatching {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val req = Request.Builder()
            .url(rawUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .get()
            .build()
        client.newCall(req).execute().use { resp -> resp.request.url.toString() }
    }.getOrDefault(rawUrl)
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

    var resolvedUrl by remember(rawUrl) { mutableStateOf<String?>(if (rawUrl.contains("b23.tv", true)) null else rawUrl) }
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
    val embedUrl = remember(bvid, aid, finalUrl) {
        when {
            !bvid.isNullOrBlank() -> "https://player.bilibili.com/player.html?bvid=$bvid&high_quality=1&danmaku=0&autoplay=1"
            !aid.isNullOrBlank() -> "https://player.bilibili.com/player.html?aid=$aid&high_quality=1&danmaku=0&autoplay=1"
            else -> finalUrl
        }
    }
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
                                openInBilibiliApp(context, bvid, aid, finalUrl ?: rawUrl)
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
