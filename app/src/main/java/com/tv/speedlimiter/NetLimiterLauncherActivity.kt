package com.tv.speedlimiter

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * A dedicated Android TV launcher entry that opens the separately installed NetLimiter app.
 * It does not start or control NetLimiter's VPN service.
 */
class NetLimiterLauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launchIntent = packageManager.getLaunchIntentForPackage(NETLIMITER_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        } else {
            Toast.makeText(
                this,
                "NetLimiter is not installed. Install it first, then try again.",
                Toast.LENGTH_LONG
            ).show()
        }
        finish()
    }

    companion object {
        private const val NETLIMITER_PACKAGE = "com.elbhoty.netlimiter"
    }
}
