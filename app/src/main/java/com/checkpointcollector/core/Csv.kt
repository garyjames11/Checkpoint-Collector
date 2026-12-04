package com.checkpointcollector.core

import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object Csv {
    const val HEADER =
        "\"ObjectId\",\"Lat\",\"Lon\",\"Alt\",\"name\",\"description\",\"changed\"," +
            "\"pictureFolder\",\"pictureName\",\"picturePath\",\"created\",\"altitude\"," +
            "\"mob\",\"project\",\"session\",\"utc_time\",\"end_utc\",\"time_source\"," +
            "\"hacc_m\",\"averaging_time\",\"land_cover\",\"asprs_class\""
    private const val EOL = "\r\n"

    private val UTC_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    private val UTC_DASH_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss").withZone(ZoneOffset.UTC)

    fun utcIso(utcMs: Long): String = UTC_FORMAT.format(java.time.Instant.ofEpochMilli(utcMs))

    fun utcDash(utcMs: Long): String = UTC_DASH_FORMAT.format(java.time.Instant.ofEpochMilli(utcMs))

    /** Always wraps a field in double quotes with RFC 4180 quote escaping. */
    fun quote(field: String): String = "\"" + field.replace("\"", "\"\"") + "\""

    /**
     * Wraps user-entered text in double quotes (RFC 4180) with spreadsheet formula neutralization
     * so text fields starting with '=', '+', '-', '@', tab, or CR are not interpreted as Excel formulas.
     */
    fun quoteText(field: String): String {
        val safe = if (field.isNotEmpty() && field[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$field"
        } else field
        return quote(safe)
    }

    fun row(s: SessionInfo, p: PointRecord): String {
        val altFormatted = p.altM?.let { String.format(Locale.ROOT, "%.4f", it) } ?: ""
        val hasPhotos = p.photoFiles.isNotEmpty()
        return listOf(
            p.objectId.toString(),
            p.lat?.let { String.format(Locale.ROOT, "%.7f", it) } ?: "",
            p.lon?.let { String.format(Locale.ROOT, "%.7f", it) } ?: "",
            altFormatted,
            quote(p.pointNo.toString()),
            quoteText(p.description),
            quote(""),
            quote(if (hasPhotos) "photos" else ""),
            quote(p.photoFiles.joinToString(";")),
            quote(p.photoFiles.joinToString(";") { "photos/$it" }),
            quote(utcDash(p.utcMs)),
            quote(altFormatted),
            quoteText(s.mob),
            quoteText(s.project),
            quote(Naming.sessionTag(s.sessionNo)),
            quote(utcIso(p.utcMs)),
            quote(p.endUtcMs?.let { utcIso(it) } ?: ""),
            quote(p.timeSource.name),
            quote(p.hAccM?.let { String.format(Locale.ROOT, "%.1f", it) } ?: ""),
            quote(p.averagingSec?.toString() ?: ""),
            quote(p.landCover?.code ?: ""),
            quote(p.landCover?.category ?: ""),
        ).joinToString(",")
    }

    fun build(s: SessionInfo, points: List<PointRecord>): String =
        buildString {
            append(HEADER).append(EOL)
            for (p in points.sortedBy { it.pointNo }) append(row(s, p)).append(EOL)
        }
}
