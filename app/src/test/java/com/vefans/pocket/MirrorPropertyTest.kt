package com.vefans.pocket

import com.vefans.pocket.data.network.VefansHttpClient
import com.vefans.pocket.data.network.tryMirrors
import okhttp3.*
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class MirrorPropertyTest {
    @Test fun allThreeMirrorOutcomesRespectMethodAndResponseOwnership() {
        val routes = List(3) { "https://m$it.example" }
        val outcomes = listOf(200, 403, 500, 599, -1)
        for (method in listOf("GET", "HEAD", "POST", "PUT", "DELETE")) {
            for (path in listOf("portal.php", "space.php?action=viewpro&uid=1")) {
                val request = Request.Builder().url("${routes.first()}/$path")
                    .method(method, if (method in listOf("POST", "PUT")) "x".toRequestBody() else null)
                    .header("Referer", "https://m0.example/viewthread.php?tid=7").build()
                for (a in outcomes) for (b in outcomes) for (c in outcomes) {
                    val trace = listOf(a, b, c)
                    val safe = method == "GET" || method == "HEAD"
                    val stop = trace.indices.first { i ->
                        !safe || i == trace.lastIndex || trace[i] in 200..499 ||
                            (trace[i] >= 500 && path.startsWith("space"))
                    }
                    val context = "$method $path $trace"
                    var calls = 0
                    var selected: String? = null
                    val result = try {
                        tryMirrors(request, routes, { req ->
                            val i = calls++
                            assertEquals("m$i.example", req.url.host)
                            assertEquals(request.header("Referer"), req.header("Referer"))
                            assertEquals(VefansHttpClient.DESKTOP_USER_AGENT, req.header("User-Agent"))
                            if (trace[i] < 0) throw IOException("offline $i")
                            Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                                .code(trace[i]).message("response").body("body $i".toResponseBody()).build()
                        }, { _, _, _ -> }) { selected = it }
                    } catch (e: IOException) {
                        assertEquals(context, "offline $stop", e.message)
                        null
                    }
                    assertEquals(context, stop + 1, calls)
                    assertEquals(context, trace[stop], result?.code ?: -1)
                    result?.use { assertEquals(context, "body $stop", it.body!!.string()) }
                    assertEquals(context, routes[stop].takeIf { stop > 0 && trace[stop] in 200..499 }, selected)
                }
            }
        }
    }
}
