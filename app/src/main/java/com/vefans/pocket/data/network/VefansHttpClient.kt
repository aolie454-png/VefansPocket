package com.vefans.pocket.data.network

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
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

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

        var lastException: IOException? = null
        var lastResponse: Response? = null

        for ((index, mirrorBase) in candidates.withIndex()) {
            val targetBase = mirrorBase.toHttpUrlOrNull() ?: continue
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
                lastResponse?.close()
                val response = chain.proceed(requestWithHeaders)
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L

                val isSafeMethod = original.method.equals("GET", ignoreCase = true) ||
                    original.method.equals("HEAD", ignoreCase = true)
                val isKnownPartial500 = origUrl.encodedPath.endsWith("space.php", ignoreCase = true) &&
                    origUrl.query?.contains("viewpro", ignoreCase = true) == true
                if (response.code in 500..599 && isSafeMethod && !isKnownPartial500 && index < candidates.lastIndex) {
                    mirrorManager.markMirrorResult(mirrorBase, online = false)
                    lastResponse = response
                    continue
                }

                if (response.code < 500) {
                    mirrorManager.markMirrorResult(mirrorBase, online = true, latencyMs = latencyMs)
                }
                if (index > 0 && response.code < 500) {
                    mirrorManager.selectMirror(mirrorBase, notifyUser = true)
                }
                return response
            } catch (io: IOException) {
                if (!original.method.equals("GET", ignoreCase = true) &&
                    !original.method.equals("HEAD", ignoreCase = true)
                ) {
                    throw io
                }
                mirrorManager.markMirrorResult(mirrorBase, online = false)
                lastException = io
            }
        }

        lastResponse?.let { return it }
        throw lastException ?: IOException("所有镜像线路均无法连接，请检查网络或在「我的 → 设置 → 站点线路」中添加可用域名")
    }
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

        val POST_USER_AGENT: String
            get() = "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; VefansPocket Build/VefansPocket) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
