package com.vefans.pocket.data.network

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent CookieJar with mirror-pool session sharing:
 * Cookies received from any mirror in the Vefans mirror pool are persisted and replayed across
 * all whitelisted mirror domains so automatic domain failover NEVER drops login sessions.
 * Third-party domains remain strictly isolated by exact host.
 */
class MirrorAwareCookieJar(
    context: Context,
    private val mirrorManager: MirrorManager
) : CookieJar {

    private val prefs = context.getSharedPreferences("vefans_cookie_store", Context.MODE_PRIVATE)
    private val mirrorCookies = ConcurrentHashMap<String, Cookie>()
    private val externalCookies = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    init {
        loadFromDisk()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        if (mirrorManager.isMirrorHost(url.host)) {
            var changed = false
            for (cookie in cookies) {
                if (cookie.expiresAt < now || cookie.value.equals("deleted", ignoreCase = true)) {
                    mirrorCookies.remove(cookie.name)
                } else {
                    mirrorCookies[cookie.name] = cookie
                }
                changed = true
            }
            if (changed) saveToDisk()
        } else {
            val hostMap = externalCookies.getOrPut(url.host.lowercase()) { ConcurrentHashMap() }
            for (cookie in cookies) {
                if (cookie.expiresAt < now) {
                    hostMap.remove(cookie.name)
                } else {
                    hostMap[cookie.name] = cookie
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return if (mirrorManager.isMirrorHost(url.host)) {
            val expired = mutableListOf<String>()
            val valid = mirrorCookies.values.filter { c ->
                val ok = c.expiresAt >= now
                if (!ok) expired.add(c.name)
                ok
            }
            if (expired.isNotEmpty()) {
                expired.forEach { mirrorCookies.remove(it) }
                saveToDisk()
            }
            valid
        } else {
            externalCookies[url.host.lowercase()]?.values?.filter { it.expiresAt >= now }.orEmpty()
        }
    }

    fun getMirrorCookieHeader(): String {
        val now = System.currentTimeMillis()
        return mirrorCookies.values
            .filter { it.expiresAt >= now }
            .joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun hasSessionCookies(): Boolean {
        val now = System.currentTimeMillis()
        return mirrorCookies.entries.any { (name, cookie) ->
            cookie.expiresAt >= now &&
                (name.endsWith("_auth", ignoreCase = true) || name.equals("cdb_auth", ignoreCase = true)) &&
                cookie.value.isNotBlank()
        }
    }

    fun clearAll() {
        mirrorCookies.clear()
        externalCookies.clear()
        prefs.edit().clear().apply()
    }

    private fun saveToDisk() {
        val editor = prefs.edit().clear()
        mirrorCookies.forEach { (name, cookie) ->
            val serialized = listOf(
                cookie.name,
                cookie.value,
                cookie.expiresAt.toString(),
                cookie.path,
                cookie.secure.toString(),
                cookie.httpOnly.toString()
            ).joinToString("\t")
            editor.putString(name, serialized)
        }
        editor.apply()
    }

    private fun loadFromDisk() {
        val now = System.currentTimeMillis()
        prefs.all.forEach { (_, raw) ->
            val str = raw as? String ?: return@forEach
            val parts = str.split("\t")
            if (parts.size >= 6) {
                val expiresAt = parts[2].toLongOrNull() ?: return@forEach
                if (expiresAt >= now) {
                    val cookie = Cookie.Builder()
                        .name(parts[0])
                        .value(parts[1])
                        .expiresAt(expiresAt)
                        .domain("vefans.com")
                        .path(parts[3].ifBlank { "/" })
                        .apply {
                            if (parts[4].toBoolean()) secure()
                            if (parts[5].toBoolean()) httpOnly()
                        }
                        .build()
                    mirrorCookies[cookie.name] = cookie
                }
            }
        }
    }
}
