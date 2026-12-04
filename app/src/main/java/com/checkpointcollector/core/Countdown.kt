package com.checkpointcollector.core

object Countdown {
    const val MIN_SEC = 1
    const val MAX_SEC = 90
    const val DEFAULT_SEC = 30

    fun clamp(sec: Int): Int = sec.coerceIn(MIN_SEC, MAX_SEC)

    /** Whole seconds left, rounded up (shows 30 at the start, 1 until the very end, then 0). */
    fun remainingSeconds(totalSec: Int, elapsedMs: Long): Int {
        val remainingMs = totalSec * 1000L - elapsedMs
        return if (remainingMs <= 0) 0 else ((remainingMs + 999) / 1000).toInt()
    }

    /** 1.0 at the start down to 0.0 at the end, for the progress ring. */
    fun fractionRemaining(totalSec: Int, elapsedMs: Long): Float {
        val total = totalSec * 1000f
        return ((total - elapsedMs) / total).coerceIn(0f, 1f)
    }
}
