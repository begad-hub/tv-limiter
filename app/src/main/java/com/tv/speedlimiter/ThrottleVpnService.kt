package com.tv.speedlimiter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

class ThrottleVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private val downloadBucket = TokenBucket(bytesPerSecond = (5_000_000L / 8L))

    companion object {
        const val ACTION_START = "com.tv.speedlimiter.START"
        const val ACTION_STOP = "com.tv.speedlimiter.STOP"
        const val ACTION_UPDATE_RATE = "com.tv.speedlimiter.UPDATE_RATE"
        const val EXTRA_RATE_MBPS = "rate_mbps"
        private const val CHANNEL_ID = "tv_speed_limiter_vpn"
        private const val NOTIF_ID = 1001
        private const val TAG = "ThrottleVpnService"
        @Volatile var isRunning: Boolean = false
            private set
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_RATE -> {
                downloadBucket.setRateMbps(intent.getDoubleExtra(EXTRA_RATE_MBPS, 5.0))
                return START_STICKY
            }
            ACTION_START, null -> {
                val mbps = intent?.getDoubleExtra(EXTRA_RATE_MBPS, 5.0) ?: 5.0
                downloadBucket.setRateMbps(mbps)
                startForeground(NOTIF_ID, buildNotification("Limiting at ${mbps.toInt()} Mbps"))
                startVpn()
            }
        }
        return START_STICKY
    }

    private fun startVpn() {
        if (running.get()) return
        try {
            val builder = Builder()
                .setSession("TV Speed Limiter")
                .setMtu(1500)
                .addAddress("10.120.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .addDisallowedApplication(packageName)

            vpnInterface = builder.establish() ?: run {
                Log.e(TAG, "Failed to establish VPN interface")
                stopSelf()
                return
            }
            running.set(true)
            isRunning = true

            workerThread = Thread({
                val fd = vpnInterface?.fileDescriptor ?: return@Thread
                val input = FileInputStream(fd)
                val output = FileOutputStream(fd)
                val buffer = ByteBuffer.allocate(32767)
                while (running.get() && !Thread.currentThread().isInterrupted) {
                    val length = try { input.read(buffer.array()) } catch (_: Exception) { break }
                    if (length > 0) {
                        // Prototype only: no TCP/UDP userspace relay is implemented.
                        // Do not treat this as functional internet pass-through or a real speed cap.
                        downloadBucket.consume(length)
                        try { output.write(buffer.array(), 0, length) } catch (_: Exception) { break }
                        buffer.clear()
                    }
                }
            }, "VpnShaperLoop").also { it.start() }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting VPN", e)
            stopVpn()
        }
    }

    private fun stopVpn() {
        running.set(false)
        isRunning = false
        workerThread?.interrupt()
        workerThread = null
        try { vpnInterface?.close() } catch (_: Exception) { }
        vpnInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun buildNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "TV Speed Limiter", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            return Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("TV Speed Limiter")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .build()
        }
        @Suppress("DEPRECATION")
        return Notification.Builder(this)
            .setContentTitle("TV Speed Limiter")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .build()
    }
}
