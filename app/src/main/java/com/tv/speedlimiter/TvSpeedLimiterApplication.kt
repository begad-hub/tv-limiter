package com.tv.speedlimiter

import android.app.Application
import android.os.Build
import android.util.Log
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions
import java.util.concurrent.Executors

class TvSpeedLimiterApplication : Application() {
    companion object {
        @Volatile var engineSetupComplete = false
            private set
        @Volatile var engineSetupOk = false
            private set
        private val executor = Executors.newSingleThreadExecutor()
    }

    override fun onCreate() {
        super.onCreate()
        executor.execute {
            try {
                Libbox.touch()
                val options = SetupOptions().apply {
                    basePath = filesDir.absolutePath
                    workingPath = filesDir.absolutePath
                    tempPath = cacheDir.absolutePath
                    fixAndroidStack = true
                    commandServerListenPort = 0
                    commandServerSecret = ""
                    logMaxLines = 3000L
                    debug = false
                    crashReportSource = "TV Speed Limiter"
                    appVersion = "1"
                    appMarketingVersion = "1.0"
                    platformMetadata = """{"os":"Android ${Build.VERSION.RELEASE}","sdk":${Build.VERSION.SDK_INT},"manufacturer":"${Build.MANUFACTURER}","model":"${Build.MODEL}"}"""
                }
                Libbox.setup(options)
                engineSetupOk = true
                getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit().putBoolean("engine_setup_ok", true).apply()
            } catch (error: Throwable) {
                Log.e("TVSpeedLimiter", "Unable to initialize embedded engine", error)
                engineSetupOk = false
                getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit().putBoolean("engine_setup_ok", false).apply()
            } finally {
                engineSetupComplete = true
            }
        }
    }
}
