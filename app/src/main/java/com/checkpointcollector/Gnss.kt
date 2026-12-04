package com.checkpointcollector

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.checkpointcollector.core.GnssFix

/**
 * Listens to the GPS provider only (not network location) so that the time and position
 * come from the GNSS receiver. The latest fix is kept with its elapsed-realtime stamp so
 * [com.checkpointcollector.core.TimeStamping] can age it exactly.
 */
class GnssTracker(ctx: Context) : LocationListener {
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /** Latest fix. Compose reads this so the UI refreshes on each new fix. */
    var fix: GnssFix? by mutableStateOf(null)
        private set

    private var running = false

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        return try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            running = true
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    fun stop() {
        if (!running) return
        lm.removeUpdates(this)
        running = false
    }

    fun gpsEnabled(): Boolean = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)

    override fun onLocationChanged(l: Location) {
        fix = GnssFix(
            utcMs = l.time,
            elapsedRealtimeNanos = l.elapsedRealtimeNanos,
            lat = l.latitude,
            lon = l.longitude,
            hAccM = if (l.hasAccuracy()) l.accuracy else null,
            altM = if (l.hasAltitude()) l.altitude else null,
        )
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
}
