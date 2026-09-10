package com.learnova.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.learnova.app.BuildConfig
import okhttp3.Cookie

object PrefsManager {
    private const val PREF_NAME = "learnova_prefs"
    private const val KEY_BASE_URL = "base_url"
    private const val KEY_COOKIES = "cookies_json"
    private const val KEY_USER_ID = "user_id"

    private lateinit var prefs: SharedPreferences
    private val gson = Gson()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    var baseUrl: String
        get() {
            val raw = prefs.getString(KEY_BASE_URL, BuildConfig.DEFAULT_BASE_URL)
                ?: BuildConfig.DEFAULT_BASE_URL
            return if (raw.endsWith("/")) raw else "$raw/"
        }
        set(value) {
            val normalized = value.trim().let { if (it.endsWith("/")) it else "$it/" }
            prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        }

    var currentUserId: String?
        get() = prefs.getString(KEY_USER_ID, null)
        set(value) = prefs.edit().putString(KEY_USER_ID, value).apply()

    fun saveCookies(host: String, cookies: List<Cookie>) {
        val all = loadAllCookiesMap().toMutableMap()
        val serialized = cookies.map { SerializableCookie.fromCookie(it) }
        all[host] = serialized
        prefs.edit().putString(KEY_COOKIES, gson.toJson(all)).apply()
    }

    fun getCookies(host: String): List<Cookie> {
        val all = loadAllCookiesMap()
        val now = System.currentTimeMillis()
        return (all[host] ?: emptyList())
            .filter { it.expiresAt > now }
            .mapNotNull { it.toCookie() }
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_COOKIES)
            .remove(KEY_USER_ID)
            .apply()
    }

    private fun loadAllCookiesMap(): Map<String, List<SerializableCookie>> {
        val json = prefs.getString(KEY_COOKIES, null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, List<SerializableCookie>>>() {}.type
            gson.fromJson(json, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    data class SerializableCookie(
        val name: String,
        val value: String,
        val expiresAt: Long,
        val domain: String,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean
    ) {
        fun toCookie(): Cookie? {
            return try {
                val builder = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .expiresAt(expiresAt)
                    .path(path)
                if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
                if (secure) builder.secure()
                if (httpOnly) builder.httpOnly()
                builder.build()
            } catch (_: Exception) {
                null
            }
        }

        companion object {
            fun fromCookie(cookie: Cookie) = SerializableCookie(
                name = cookie.name,
                value = cookie.value,
                expiresAt = cookie.expiresAt,
                domain = cookie.domain,
                path = cookie.path,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly
            )
        }
    }
}
