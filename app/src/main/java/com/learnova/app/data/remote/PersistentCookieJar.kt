package com.learnova.app.data.remote

import com.learnova.app.data.local.PrefsManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class PersistentCookieJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isNotEmpty()) {
            // Merge with existing cookies for this host, replacing by name
            val existing = PrefsManager.getCookies(url.host).associateBy { it.name }.toMutableMap()
            for (cookie in cookies) {
                if (cookie.expiresAt <= System.currentTimeMillis() || cookie.value.isEmpty()) {
                    existing.remove(cookie.name)
                } else {
                    existing[cookie.name] = cookie
                }
            }
            PrefsManager.saveCookies(url.host, existing.values.toList())
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        return PrefsManager.getCookies(url.host)
    }
}
