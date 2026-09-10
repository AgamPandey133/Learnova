package com.learnova.app

import android.app.Application
import com.learnova.app.data.local.PrefsManager
import com.learnova.app.data.remote.RetrofitClient

class LearnovaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PrefsManager.init(this)
        RetrofitClient.init(this)
    }
}
