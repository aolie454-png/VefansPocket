package com.vefans.pocket.data.network

import okhttp3.RequestBody
import okio.BufferedSink
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

// A retryable HTTP status must never replay a write, even within OkHttp.
internal fun RequestBody.singleSubmission(): RequestBody = object : RequestBody() {
    override fun contentType() = this@singleSubmission.contentType()
    override fun contentLength() = this@singleSubmission.contentLength()
    override fun isOneShot() = true
    override fun writeTo(sink: BufferedSink) = this@singleSubmission.writeTo(sink)
}

class MirrorFailoverInterceptor(
    private val mirrorManager: MirrorManager
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val origUrl = original.url

        // Non-mirror external hosts pass straight through
        if (!mirrorManager.isMirrorHost(origUrl.host)) {
            return chain.proceed(
                original.newBuilder()
                    .header("User-Agent", VefansHttpClient.DESKTOP_USER_AGENT)
                    .build()
            )
        }

        val candidates = if (mirrorManager.autoFailover.value) {
            mirrorManager.getCandidateMirrors()
        } else {
            listOf(mirrorManager.activeMirror.value)
        }

        return tryMirrors(original, candidates, chain::proceed, mirrorManager::markMirrorResult) {
            mirrorManager.selectMirror(it, notifyUser = true)
        }
    }
}

internal fun tryMirrors(
    original: Request,
    candidates: List<String>,
    proceed: (Request) -> Response,
    report: (String, Boolean, Long?) -> Unit,
    select: (String) -> Unit
): Response {
    var lastException: IOException? = null
    val origUrl = original.url
    val safe = original.method.equals("GET", true) || original.method.equals("HEAD", true)
    val partialProfile = origUrl.encodedPath.endsWith("space.php", true) &&
        origUrl.query?.contains("viewpro", true) == true
    val routes = candidates.mapNotNull { base -> base.toHttpUrlOrNull()?.let { base to it } }

    for ((index, route) in routes.withIndex()) {
        val (mirrorBase, targetBase) = route
        val targetUrl = origUrl.newBuilder()
            .scheme(targetBase.scheme)
            .host(targetBase.host)
            .port(targetBase.port)
            .build()

        val reqBuilder = original.newBuilder()
            .url(targetUrl)
            .header("User-Agent", VefansHttpClient.DESKTOP_USER_AGENT)
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        if (original.header("Referer").isNullOrBlank()) {
            reqBuilder.header("Referer", "$mirrorBase/portal.php")
        }
        val requestWithHeaders = reqBuilder.build()

        val startNs = System.nanoTime()
        try {
            val response = proceed(requestWithHeaders)
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L

            if (response.code in 500..599 && safe && !partialProfile && index < routes.lastIndex) {
                response.close()
                report(mirrorBase, false, null)
                continue
            }
            if (response.code < 500) {
                report(mirrorBase, true, latencyMs)
                if (index > 0) select(mirrorBase)
            }
            return response
        } catch (io: IOException) {
            if (!safe) throw io
            report(mirrorBase, false, null)
            lastException = io
        }
    }
    throw lastException ?: IOException("所有镜像线路均无法连接，请检查网络或在「我的 → 设置 → 站点线路」中添加可用域名")
}

class VefansHttpClient(
    context: Context,
    val mirrorManager: MirrorManager,
    val cookieJar: MirrorAwareCookieJar
) {
    private val sharedConnectionPool = ConnectionPool(16, 5, TimeUnit.MINUTES)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .addNetworkInterceptor { chain ->
            val req = chain.request()
            if (req.method == "POST" && (!req.url.isHttps || req.url.port != 443 ||
                    !mirrorManager.isMirrorHost(req.url.host))) {
                throw IOException("无法向非论坛地址提交数据")
            }
            chain.proceed(req)
        }
        .connectionPool(sharedConnectionPool)
        .dispatcher(Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 12
        })
        .addInterceptor(MirrorFailoverInterceptor(mirrorManager))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val submitClient: OkHttpClient = okHttpClient.newBuilder()
        .retryOnConnectionFailure(false)
        .addInterceptor { chain ->
            val req = chain.request()
            val body = req.body
            chain.proceed(if (req.method == "POST" && body != null)
                req.newBuilder().post(body.singleSubmission()).build() else req)
        }
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // Dedicated high-concurrency client for images/avatars/medals so they never queue behind HTML requests
    private val imageOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        })
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    val imageLoader: ImageLoader = ImageLoader.Builder(context)
        .okHttpClient(imageOkHttpClient)
        .allowRgb565(true)
        .respectCacheHeaders(false)
        .components {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.28)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("vefans_image_cache"))
                .maxSizeBytes(200L * 1024L * 1024L)
                .build()
        }
        .crossfade(120)
        .build()

    companion object {
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}
