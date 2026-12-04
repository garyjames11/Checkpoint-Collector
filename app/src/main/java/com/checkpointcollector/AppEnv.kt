package com.checkpointcollector

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.checkpointcollector.core.Countdown
import com.checkpointcollector.core.LandCover

/** App-wide objects plus the small settings that must survive restarts. */
class AppEnv(val ctx: Context) {
    val repo = Repo(ctx)
    val gnss = GnssTracker(ctx)
    private val prefs = ctx.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Incremented after any database change so screens re-read their data. */
    var version by mutableIntStateOf(0)
        private set

    fun bump() { version++ }

    var darkTheme by mutableStateOf(prefs.getBoolean("dark_theme", false))
        private set

    fun toggleTheme() {
        darkTheme = !darkTheme
        Palette.darkMode = darkTheme
        prefs.edit().putBoolean("dark_theme", darkTheme).apply()
    }

    init {
        Palette.darkMode = darkTheme
    }

    var countdownSec by mutableIntStateOf(Countdown.clamp(prefs.getInt("countdown", Countdown.DEFAULT_SEC)))
        private set

    fun setCountdown(sec: Int) {
        countdownSec = Countdown.clamp(sec)
        prefs.edit().putInt("countdown", countdownSec).apply()
    }

    var lastMob: String
        get() = prefs.getString("last_mob", "") ?: ""
        set(v) { prefs.edit().putString("last_mob", v).apply() }

    var lastProject: String
        get() = prefs.getString("last_project", "") ?: ""
        set(v) { prefs.edit().putString("last_project", v).apply() }

    var lastLandCover: LandCover
        get() = LandCover.fromCode(prefs.getString("last_land_cover", null)) ?: LandCover.NVA_OPEN
        set(v) { prefs.edit().putString("last_land_cover", v.code).apply() }

    /** Recently typed custom descriptions (up to 5), newest first. */
    fun recentDescriptions(): List<String> =
        (prefs.getString("recent_descs", "") ?: "")
            .split("\u001F")
            .filter { it.isNotBlank() }

    fun recordDescription(desc: String) {
        val clean = desc.trim()
        if (clean.isEmpty() || clean.length > 48 || clean.contains('\n')) return
        val updated = buildList {
            add(clean)
            for (item in recentDescriptions()) {
                if (!item.equals(clean, ignoreCase = true) && size < 5) add(item)
            }
        }
        prefs.edit().putString("recent_descs", updated.joinToString("\u001F")).apply()
    }

    /** The session the user was in, so a restart or crash reopens the Collect screen. */
    var openSession: Long
        get() = prefs.getLong("open_session", 0L)
        set(v) { prefs.edit().putLong("open_session", v).apply() }

    // Unsaved form contents, kept per session so typing is not lost if the app dies.
    fun loadDraftDesc(sessionId: Long): String =
        if (prefs.getLong("draft_session", 0L) == sessionId) prefs.getString("draft_desc", "") ?: "" else ""

    fun loadDraftPhotos(sessionId: Long): List<String> =
        if (prefs.getLong("draft_session", 0L) == sessionId)
            (prefs.getString("draft_photos", "") ?: "").split("|").filter { it.isNotEmpty() }
        else emptyList()

    fun loadDraftLandCover(sessionId: Long): LandCover =
        if (prefs.getLong("draft_session", 0L) == sessionId)
            LandCover.fromCode(prefs.getString("draft_land_cover", null)) ?: lastLandCover
        else lastLandCover

    fun saveDraft(sessionId: Long, desc: String, photos: List<String>, landCover: LandCover = lastLandCover) {
        prefs.edit()
            .putLong("draft_session", sessionId)
            .putString("draft_desc", desc)
            .putString("draft_photos", photos.joinToString("|"))
            .putString("draft_land_cover", landCover.code)
            .apply()
    }

    fun clearDraft() {
        prefs.edit()
            .remove("draft_session")
            .remove("draft_desc")
            .remove("draft_photos")
            .remove("draft_land_cover")
            .apply()
    }
}
