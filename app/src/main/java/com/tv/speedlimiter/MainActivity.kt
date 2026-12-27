package com.tv.speedlimiter

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var tvCap: TextView
    private lateinit var tvStatus: TextView
    private lateinit var testButton: Button
    private var selectedMbps = 2
    private val handler = Handler(Looper.getMainLooper())
    private val vpnRequestCode = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvCap = findViewById(R.id.tvCap)
        tvStatus = findViewById(R.id.tvStatus)
        testButton = findViewById(R.id.btnStartStop)
        selectedMbps = getSharedPreferences("tv_speed_limiter", MODE_PRIVATE)
            .getInt("selected_mbps", 2).let { if (it in listOf(2, 4, 6)) it else 2 }

        findViewById<Button>(R.id.btnCap2).setOnClickListener { selectCap(2) }
        findViewById<Button>(R.id.btnCap4).setOnClickListener { selectCap(4) }
        findViewById<Button>(R.id.btnCap6).setOnClickListener { selectCap(6) }
        testButton.text = "Test VPN engine"
        testButton.isEnabled = true
        testButton.setOnClickListener { testEngine() }
        updateCap()
        tvStatus.text = "Screen ready. VPN test has not started."
    }

    private fun testEngine() {
        testButton.isEnabled = false
        testButton.text = "Checking engine…"
        tvStatus.text = "Checking embedded engine setup…"
        waitForEngineSetup(0)
    }

    private fun waitForEngineSetup(attempt: Int) {
        if (TvSpeedLimiterApplication.engineSetupComplete) {
            if (!TvSpeedLimiterApplication.engineSetupOk) {
                tvStatus.text = "Engine initialization failed. Screen is still working."
                testButton.text = "Test VPN engine"
                testButton.isEnabled = true
                return
            }
            val consent = VpnService.prepare(this)
            if (consent != null) {
                tvStatus.text = "Please approve the Android VPN request."
                @Suppress("DEPRECATION")
                startActivityForResult(consent, vpnRequestCode)
            } else {
                startVpnService()
            }
            return
        }
        if (attempt >= 100) {
            tvStatus.text = "Engine setup timed out. Screen is still working."
            testButton.text = "Test VPN engine"
            testButton.isEnabled = true
            return
        }
        handler.postDelayed({ waitForEngineSetup(attempt + 1) }, 300)
    }

    @Deprecated("Deprecated by Android; retained for broad TV compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == vpnRequestCode) {
            if (resultCode == Activity.RESULT_OK) startVpnService()
            else {
                tvStatus.text = "VPN permission was not granted."
                testButton.text = "Test VPN engine"
                testButton.isEnabled = true
            }
        }
    }

    private fun startVpnService() {
        tvStatus.text = "Starting VPN service…"
        val intent = Intent(this, ThrottleVpnService::class.java).apply {
            action = ThrottleVpnService.ACTION_START
            putExtra(ThrottleVpnService.EXTRA_RATE_MBPS, selectedMbps)
        }
        try {
            ContextCompat.startForegroundService(this, intent)
            tvStatus.text = "VPN start requested. Check whether Android shows the VPN icon."
        } catch (error: Throwable) {
            tvStatus.text = "Could not start VPN service: ${error.javaClass.simpleName}"
            testButton.text = "Test VPN engine"
            testButton.isEnabled = true
        }
    }

    private fun selectCap(mbps: Int) {
        selectedMbps = mbps
        getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit()
            .putInt("selected_mbps", mbps).apply()
        updateCap()
    }

    private fun updateCap() { tvCap.text = "Selected limit: $selectedMbps Mbps" }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}