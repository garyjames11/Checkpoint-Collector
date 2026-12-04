package com.checkpointcollector.core

/** A GNSS position fix as delivered by Android's GPS provider. */
data class GnssFix(
    /** Location.getTime(): UTC time of the fix from the GNSS receiver. */
    val utcMs: Long,
    /** Location.getElapsedRealtimeNanos(): when the fix happened on the device's monotonic clock. */
    val elapsedRealtimeNanos: Long,
    val lat: Double,
    val lon: Double,
    val hAccM: Float?,
    val altM: Double? = null,
)

data class Stamp(
    val utcMs: Long,
    val source: TimeSource,
    val lat: Double?,
    val lon: Double?,
    val hAccM: Float?,
    val altM: Double? = null,
)

object TimeStamping {
    /** A fix older than this is not used for time or position. */
    const val MAX_FIX_AGE_MS = 5_000L

    /**
     * Captures time and position at the instant Collect is tapped.
     *
     * With a recent GNSS fix, UTC is the receiver's time carried forward by the monotonic time
     * elapsed since that fix (immune to the phone clock being wrong or being changed). Without
     * one, it falls back to the system clock, flagged as SYSTEM, with no position.
     */
    fun capture(
        fix: GnssFix?,
        nowElapsedRealtimeNanos: Long,
        systemUtcMs: Long,
        maxAgeMs: Long = MAX_FIX_AGE_MS,
    ): Stamp {
        if (fix != null) {
            val ageMs = (nowElapsedRealtimeNanos - fix.elapsedRealtimeNanos) / 1_000_000L
            if (ageMs in 0..maxAgeMs) {
                return Stamp(fix.utcMs + ageMs, TimeSource.GNSS, fix.lat, fix.lon, fix.hAccM, fix.altM)
            }
        }
        return Stamp(systemUtcMs, TimeSource.SYSTEM, null, null, null, null)
    }
}
