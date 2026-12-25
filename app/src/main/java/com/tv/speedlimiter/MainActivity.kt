package com.tv.speedlimiter

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var tvStatus: TextView
    private lateinit var tvCap: TextView
    private lateinit var btnToggle: Button
    private var selectedMbps: Double = 5.0

    companion object { private const val VPN_REQUEST_CODE = 100 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvStatus = findViewById(R.id.tvStatus)
        tvCap = findViewById(R.id.tvCap)
        btnToggle = findViewById(R.id.btnToggle)

        findViewById<Button>(R.id.btnCap2).setOnClickListener { setCap(2.0) }
        findViewById<Button>(R.id.btnCap5).setOnClickListener { setCap(5.0) }
        findViewById<Button>(R.id.btnCap10).setOnClickListener { setCap(10.0) }
        findViewById<Button>(R.id.btnCap15).setOnClickListener { setCap(15.0) }

        btnToggle.setOnClickListener {
            if (ThrottleVpnService.isRunning) stopLimiter() else {
                val prepareIntent = VpnService.prepare(this)
                if (prepareIntent != null) startActivityForResult(prepareIntent, VPN_REQUEST_CODE)
                else startLimiter()
            }
        }
        updateUi()
    }

    private fun setCap(mbps: Double) {
        selectedMbps = mbps
        tvCap.text = "Cap: ${mbps.toInt()} Mbps"
        if (ThrottleVpnService.isRunning) {
            val intent = Intent(this, ThrottleVpnService::class.java).apply {
                action = ThrottleVpnService.ACTION_UPDATE_RATE
                putExtra(ThrottleVpnService.EXTRA_RATE_MBPS, selectedMbps)
            }
            startService(intent)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VPN_REQUEST_CODE && resultCode == Activity.RESULT_OK) startLimiter()
    }

    private fun startLimiter() {
        val intent = Intent(this, ThrottleVpnService::class.java).apply {
            action = ThrottleVpnService.ACTION_START
            putExtra(ThrottleVpnService.EXTRA_RATE_MBPS, selectedMbps)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        tvStatus.text = "Status: Running (${selectedMbps.toInt()} Mbps)"
        btnToggle.text = "Stop Limiter"
    }

    private fun stopLimiter() {
        val intent = Intent(this, ThrottleVpnService::class.java).apply { action = ThrottleVpnService.ACTION_STOP }
        startService(intent)
        tvStatus.text = "Status: Stopped"
        btnToggle.text = "Start Limiter"
    }

    private fun updateUi() {
        if (ThrottleVpnService.isRunning) {
            tvStatus.text = "Status: Running (${selectedMbps.toInt()} Mbps)"
            btnToggle.text = "Stop Limiter"
        } else {
            tvStatus.text = "Status: Stopped"
            btnToggle.text = "Start Limiter"
        }
    }
}
