package com.tv.speedlimiter

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var tvCap: TextView
    private lateinit var tvStatus: TextView
    private lateinit var startStopButton: Button
    private var selectedMbps = 2
    private var launchStartRequested = false
    private val handler = Handler(Looper.getMainLooper())
    private var setupDeadline = 0L

    companion object { private const val VPN_PERMISSION_REQUEST = 4102 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvStatus = findViewById(R.id.tvStatus)
        tvCap = findViewById(R.id.tvCap)
        startStopButton = findViewById(R.id.btnStartStop)
        val prefs = getSharedPreferences("tv_speed_limiter", MODE_PRIVATE)
        selectedMbps = prefs.getInt("selected_mbps", 2).let { if (it in listOf(2, 4, 6)) it else 2 }
        findViewById<Button>(R.id.btnCap2).setOnClickListener { setCap(2) }
        findViewById<Button>(R.id.btnCap4).setOnClickListener { setCap(4) }
        findViewById<Button>(R.id.btnCap6).setOnClickListener { setCap(6) }
        startStopButton.setOnClickListener { if (isVpnRunning()) stopLimiter() else requestVpnPermission() }
        updateUi()
        tvStatus.text = "Preparing speed limiter…"
        setupDeadline = SystemClock.elapsedRealtime() + 30000L
        handler.post(setupCheck)
    }

    private val setupCheck = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed || launchStartRequested) return
            if (TvSpeedLimiterApplication.engineSetupComplete) {
                if (TvSpeedLimiterApplication.engineSetupOk) {
                    launchStartRequested = true
                    requestVpnPermission()
                } else tvStatus.text = "Engine setup failed. Please report this error."
            } else if (SystemClock.elapsedRealtime() >= setupDeadline) {
                tvStatus.text = "Engine is taking too long to start. Try reopening the app."
            } else handler.postDelayed(this, 300)
        }
    }

    private fun setCap(mbps: Int) {
        selectedMbps = mbps
        getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit().putInt("selected_mbps", mbps).apply()
        if (isVpnRunning()) {
            val intent = Intent(this, ThrottleVpnService::class.java).apply {
                action = ThrottleVpnService.ACTION_UPDATE_RATE
                putExtra(ThrottleVpnService.EXTRA_RATE_MBPS, mbps)
            }
            ContextCompat.startForegroundService(this, intent)
        }
        updateUi()
    }

    private fun requestVpnPermission() {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(prepareIntent, VPN_PERMISSION_REQUEST)
        } else startLimiter()
    }

    @Deprecated("Required for Android VPN consent result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VPN_PERMISSION_REQUEST) {
            if (resultCode == RESULT_OK) startLimiter()
            else { tvStatus.text = "VPN permission was not granted"; updateUi() }
        }
    }

    private fun startLimiter() {
        val intent = Intent(this, ThrottleVpnService::class.java).apply {
            action = ThrottleVpnService.ACTION_START
            putExtra(ThrottleVpnService.EXTRA_RATE_MBPS, selectedMbps)
        }
        ContextCompat.startForegroundService(this, intent)
        tvStatus.text = "Starting embedded VPN engine…"
        updateUi()
    }

    private fun stopLimiter() {
        startService(Intent(this, ThrottleVpnService::class.java).setAction(ThrottleVpnService.ACTION_STOP))
        getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit().putBoolean("vpn_running", false).apply()
        updateUi()
    }

    private fun isVpnRunning() = getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).getBoolean("vpn_running", false)

    private fun updateUi() {
        tvCap.text = "Selected limit: $selectedMbps Mbps"
        val running = isVpnRunning()
        if (TvSpeedLimiterApplication.engineSetupComplete) tvStatus.text = if (running) "Limiter active" else "VPN is off"
        startStopButton.text = if (running) "Stop limiter" else "Start limiter"
    }

    override fun onResume() { super.onResume(); updateUi() }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
