package com.tv.speedlimiter

import kotlin.math.min

/** Thread-safe token-bucket rate limiter for shaping traffic inside a VpnService loop. */
class TokenBucket(
    @Volatile var bytesPerSecond: Long,
    private val burstMillis: Long = 100L
) {
    private var availableTokens: Double = 0.0
    private var lastRefillNanos: Long = System.nanoTime()
    private val lock = Any()

    fun setRateMbps(mbps: Double) {
        synchronized(lock) {
            bytesPerSecond = ((mbps * 1_000_000.0) / 8.0).toLong().coerceAtLeast(16_000L)
            availableTokens = min(availableTokens, maxBurstBytes())
        }
    }

    private fun maxBurstBytes(): Double =
        (bytesPerSecond * (burstMillis / 1000.0)).coerceAtLeast(4_096.0)

    private fun refill() {
        val now = System.nanoTime()
        val elapsedSec = (now - lastRefillNanos) / 1_000_000_000.0
        if (elapsedSec > 0) {
            availableTokens = min(maxBurstBytes(), availableTokens + elapsedSec * bytesPerSecond)
            lastRefillNanos = now
        }
    }

    /** Blocks until [byteCount] tokens are available, then consumes them. */
    fun consume(byteCount: Int) {
        var remaining = byteCount.toDouble()
        while (remaining > 0) {
            val sleepMs: Long
            synchronized(lock) {
                refill()
                if (availableTokens >= remaining) {
                    availableTokens -= remaining
                    return
                }
                val needed = remaining - availableTokens
                availableTokens = 0.0
                sleepMs = ((needed / bytesPerSecond) * 1000.0).toLong().coerceIn(1L, 100L)
            }
            try {
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }
}
