package com.tv.speedlimiter

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var tvCap: TextView
    private lateinit var tvStatus: TextView
    private var selectedMbps: Int = 2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvCap = findViewById(R.id.tvCap)

        val preferences = getSharedPreferences("tv_speed_limiter", MODE_PRIVATE)
        selectedMbps = preferences.getInt("selected_mbps", 2).let {
            if (it in listOf(2, 4, 6)) it else 2
        }

        findViewById<Button>(R.id.btnCap2).setOnClickListener { setCap(2) }
        findViewById<Button>(R.id.btnCap4).setOnClickListener { setCap(4) }
        findViewById<Button>(R.id.btnCap6).setOnClickListener { setCap(6) }

        updateUi()
    }

    private fun setCap(mbps: Int) {
        selectedMbps = mbps
        getSharedPreferences("tv_speed_limiter", MODE_PRIVATE)
            .edit()
            .putInt("selected_mbps", mbps)
            .apply()
        updateUi()
    }

    private fun updateUi() {
        tvCap.text = "Selected limit: $selectedMbps Mbps"
        tvStatus.text = "VPN engine is being integrated"
    }
}
