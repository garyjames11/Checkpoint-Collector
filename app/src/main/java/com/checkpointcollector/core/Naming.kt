package com.checkpointcollector.core

import java.time.Instant
import java.time.ZoneOffset

/**
 * File naming. Pattern: MOB_PROJECT_Snn_DDD, where DDD is the UTC day of year (001-366)
 * of the day the session was created.
 */
object Naming {
    fun year(utcMs: Long): Int = Instant.ofEpochMilli(utcMs).atZone(ZoneOffset.UTC).year

    fun dayOfYear(utcMs: Long): Int = Instant.ofEpochMilli(utcMs).atZone(ZoneOffset.UTC).dayOfYear

    /** Keeps letters, digits, '.' and '-'. Everything else (spaces, '/', '_', ...) becomes '-'. */
    fun clean(s: String): String =
        s.trim().replace(Regex("[^A-Za-z0-9.-]+"), "-").trim('-').ifEmpty { "X" }

    fun sessionTag(n: Int): String = "S" + n.toString().padStart(2, '0')

    fun dayTag(dayOfYear: Int): String = dayOfYear.toString().padStart(3, '0')

    fun baseName(mob: String, project: String, sessionNo: Int, dayOfYear: Int): String =
        "${clean(mob)}_${clean(project)}_${sessionTag(sessionNo)}_${dayTag(dayOfYear)}"

    fun baseName(s: SessionInfo): String = baseName(s.mob, s.project, s.sessionNo, s.dayOfYear)

    fun csvName(s: SessionInfo): String = baseName(s) + ".csv"

    fun photoPrefix(s: SessionInfo, pointNo: Int): String =
        baseName(s) + "_P" + pointNo.toString().padStart(3, '0') + "_"

    fun photoName(s: SessionInfo, pointNo: Int, seq: Int): String = photoPrefix(s, pointNo) + seq + ".jpg"

    /** The photo number at the end of a name like ..._P007_2.jpg, or 0 if it can't be read. */
    fun photoSeq(fileName: String): Int =
        fileName.substringAfterLast('_').substringBefore('.').toIntOrNull() ?: 0

    /** Next free photo name for a point, given the photo names it already has. */
    fun nextPhotoName(s: SessionInfo, pointNo: Int, existing: List<String>): String =
        photoName(s, pointNo, (existing.maxOfOrNull { photoSeq(it) } ?: 0) + 1)

    /** export_2026_315, export_2026_308-315, or export_2026_308-2027_005 across a year change. */
    fun zipName(sessions: Collection<SessionInfo>): String {
        if (sessions.isEmpty()) return "export"
        val keys = sessions.map { it.year to it.dayOfYear }.sortedWith(compareBy({ it.first }, { it.second }))
        val first = keys.first()
        val last = keys.last()
        val a = "${first.first}_${dayTag(first.second)}"
        return when {
            first == last -> "export_$a"
            first.first == last.first -> "export_$a-${dayTag(last.second)}"
            else -> "export_$a-${last.first}_${dayTag(last.second)}"
        }
    }
}
