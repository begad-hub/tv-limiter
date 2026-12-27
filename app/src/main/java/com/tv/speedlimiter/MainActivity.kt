package com.tv.speedlimiter

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var tvCap: TextView
    private lateinit var tvStatus: TextView
    private var selectedMbps = 2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvCap = findViewById(R.id.tvCap)
        tvStatus = findViewById(R.id.tvStatus)
        val prefs = getSharedPreferences("tv_speed_limiter", MODE_PRIVATE)
        selectedMbps = prefs.getInt("selected_mbps", 2).let {
            if (it == 2 || it == 4 || it == 6) it else 2
        }

        findViewById<Button>(R.id.btnCap2).setOnClickListener { selectCap(2) }
        findViewById<Button>(R.id.btnCap4).setOnClickListener { selectCap(4) }
        findViewById<Button>(R.id.btnCap6).setOnClickListener { selectCap(6) }
        findViewById<Button>(R.id.btnStartStop).apply {
            text = "VPN engine temporarily disabled"
            isEnabled = false
        }

        updateCap()
        tvStatus.text = "Screen test only — VPN engine is disabled"
    }

    private fun selectCap(mbps: Int) {
        selectedMbps = mbps
        getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit()
            .putInt("selected_mbps", mbps).apply()
        updateCap()
    }

    private fun updateCap() {
        tvCap.text = "Selected limit: $selectedMbps Mbps"
    }
}