package com.learnova.app.data.remote

import android.content.Context
import com.learnova.app.data.local.PrefsManager
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    private var currentBaseUrl: String = ""
    private var retrofit: Retrofit? = null
    private var apiInstance: LearnovaApi? = null

    val cookieJar = PersistentCookieJar()

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun init(@Suppress("UNUSED_PARAMETER") context: Context) {
        rebuildIfNeeded()
    }

    fun rebuildIfNeeded() {
        val targetUrl = PrefsManager.baseUrl
        if (retrofit == null || currentBaseUrl != targetUrl) {
            currentBaseUrl = targetUrl
            retrofit = Retrofit.Builder()
                .baseUrl(targetUrl)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
            apiInstance = retrofit!!.create(LearnovaApi::class.java)
        }
    }

    val api: LearnovaApi
        get() {
            rebuildIfNeeded()
            return apiInstance!!
        }
}
