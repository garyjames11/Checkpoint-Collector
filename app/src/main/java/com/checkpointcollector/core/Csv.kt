package com.checkpointcollector.core

import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object Csv {
    const val HEADER =
        "mob,project,session,point,description,utc_time,utc_time_dash,end_utc,time_source,lat,lon,hacc_m,averaging_time,land_cover,asprs_class,photos"
    private const val EOL = "\r\n"

    private val UTC_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    private val UTC_DASH_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss").withZone(ZoneOffset.UTC)

    fun utcIso(utcMs: Long): String = UTC_FORMAT.format(java.time.Instant.ofEpochMilli(utcMs))

    fun utcDash(utcMs: Long): String = UTC_DASH_FORMAT.format(java.time.Instant.ofEpochMilli(utcMs))

    /**
     * RFC 4180 escaping plus spreadsheet formula neutralization so text fields starting with
     * '=', '+', '-', '@', tab, or CR are not interpreted as Excel formulas.
     */
    fun escape(field: String): String {
        val safe = if (field.isNotEmpty() && field[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$field"
        } else field
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else safe
    }

    fun row(s: SessionInfo, p: PointRecord): String = listOf(
        escape(s.mob),
        escape(s.project),
        Naming.sessionTag(s.sessionNo),
        p.pointNo.toString(),
        escape(p.description),
        utcIso(p.utcMs),
        utcDash(p.utcMs),
        p.endUtcMs?.let { utcIso(it) } ?: "",
        p.timeSource.name,
        p.lat?.let { String.format(Locale.ROOT, "%.7f", it) } ?: "",
        p.lon?.let { String.format(Locale.ROOT, "%.7f", it) } ?: "",
        p.hAccM?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "",
        p.averagingSec?.toString() ?: "",
        p.landCover?.code ?: "",
        p.landCover?.category ?: "",
        escape(p.photoFiles.joinToString(";")),
    ).joinToString(",")

    fun build(s: SessionInfo, points: List<PointRecord>): String =
        buildString {
            append(HEADER).append(EOL)
            for (p in points.sortedBy { it.pointNo }) append(row(s, p)).append(EOL)
        }
}
