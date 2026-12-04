package com.checkpointcollector.core

enum class TimeSource { GNSS, SYSTEM }

/** ASPRS Edition 2 (v2) checkpoint land-cover classes grouped into NVA and VVA. */
enum class LandCover(val code: String, val label: String, val category: String) {
    NVA_OPEN("NVA_OPEN", "Open/ Flat", "NVA"),
    VVA_VEG("VVA_VEG", "Vegetation", "VVA");

    companion object {
        fun fromCode(code: String?): LandCover? = when (code) {
            null, "" -> null
            "NVA_OPEN" -> NVA_OPEN
            "VVA_VEG", "VVA_GRASS", "VVA_BRUSH", "VVA_FOREST" -> VVA_VEG
            else -> null
        }
    }
}

/** One collection session: a MOB number + project number + a session number typed in by the user. */
data class SessionInfo(
    val id: Long,
    val mob: String,
    val project: String,
    val sessionNo: Int,
    /** UTC time the session was created. Fixes the year and day-of-year used in file names. */
    val createdUtcMs: Long,
    /** Highest point number ever issued in this session. Never decreases, so numbers are never reused. */
    val lastPointNo: Int,
    /** UTC time this session was last exported (saved or shared), or null if never exported. */
    val lastExportedUtcMs: Long? = null,
) {
    val year: Int get() = Naming.year(createdUtcMs)
    val dayOfYear: Int get() = Naming.dayOfYear(createdUtcMs)
}

data class PointRecord(
    val id: Long,
    val sessionId: Long,
    val pointNo: Int,
    val description: String,
    val utcMs: Long,
    val timeSource: TimeSource,
    val lat: Double?,
    val lon: Double?,
    val hAccM: Float?,
    /** Photo file names (not paths), in capture order. */
    val photoFiles: List<String>,
    /** Countdown length in seconds that was set when the point was collected. Null for older points. */
    val averagingSec: Int? = null,
    /** UTC time when the occupation countdown completed (start + monotonic elapsed). Null if not recorded. */
    val endUtcMs: Long? = null,
    /** ASPRS 2.2 land-cover classification (NVA/VVA). Null for older points. */
    val landCover: LandCover? = null,
    /** GNSS altitude in meters (WGS84 ellipsoid height from Android Location). Null if unavailable. */
    val altM: Double? = null,
    /** Unique sequential ID per (MOB, project) across sessions and days. */
    val objectId: Int = pointNo,
)

data class SessionData(val session: SessionInfo, val points: List<PointRecord>)
