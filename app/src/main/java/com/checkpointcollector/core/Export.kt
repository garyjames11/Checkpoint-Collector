package com.checkpointcollector.core

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExportEntry(val path: String, val open: () -> InputStream)

class ExportPlan(val entries: List<ExportEntry>, val missingPhotos: List<String>)

data class DayKey(val year: Int, val dayOfYear: Int)

object Export {
    /** Groups sessions by UTC day, newest day first; within a day, S01 first. */
    fun groupByDay(sessions: List<SessionInfo>): List<Pair<DayKey, List<SessionInfo>>> =
        sessions
            .groupBy { DayKey(it.year, it.dayOfYear) }
            .toList()
            .sortedWith(compareByDescending<Pair<DayKey, List<SessionInfo>>> { it.first.year }
                .thenByDescending { it.first.dayOfYear })
            .map { (k, v) -> k to v.sortedBy { it.sessionNo } }

    /**
     * csv/<name>.csv for each session and photos/<name>.jpg for each photo recorded on a point.
     * [photoSource] returns null when the photo file no longer exists; it is listed as missing.
     */
    fun plan(
        data: List<SessionData>,
        includeCsv: Boolean,
        includePhotos: Boolean,
        photoSource: (String) -> (() -> InputStream)?,
    ): ExportPlan {
        val entries = mutableListOf<ExportEntry>()
        val missing = mutableListOf<String>()
        val ordered = data.sortedWith(compareBy({ it.session.year }, { it.session.dayOfYear }, { it.session.sessionNo }))
        if (includeCsv) {
            for (d in ordered) {
                val bytes = Csv.build(d.session, d.points).toByteArray(Charsets.UTF_8)
                entries += ExportEntry("csv/" + Naming.csvName(d.session)) { bytes.inputStream() }
            }
        }
        if (includePhotos) {
            for (d in ordered) for (p in d.points.sortedBy { it.pointNo }) for (name in p.photoFiles) {
                val src = photoSource(name)
                if (src == null) missing += name else entries += ExportEntry("photos/$name", src)
            }
        }
        return ExportPlan(entries, missing)
    }

    fun write(out: OutputStream, entries: List<ExportEntry>) {
        ZipOutputStream(out).use { zip ->
            val buf = ByteArray(16 * 1024)
            for (e in entries) {
                val store = e.path.endsWith(".jpg", ignoreCase = true) ||
                    e.path.endsWith(".jpeg", ignoreCase = true)
                val entry = ZipEntry(e.path)
                if (store) {
                    val crc = CRC32()
                    var size = 0L
                    e.open().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            crc.update(buf, 0, n)
                            size += n
                        }
                    }
                    entry.method = ZipEntry.STORED
                    entry.size = size
                    entry.compressedSize = size
                    entry.crc = crc.value
                }
                zip.putNextEntry(entry)
                e.open().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        zip.write(buf, 0, n)
                    }
                }
                zip.closeEntry()
            }
        }
    }
}
