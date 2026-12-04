package com.checkpointcollector.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

private fun ms(iso: String): Long = Instant.parse(iso).toEpochMilli()

private fun session(
    no: Int = 1,
    created: String = "2026-11-11T22:00:00Z",
    mob: String = "20260412",
    project: String = "P-1187",
    id: Long = no.toLong(),
) = SessionInfo(id, mob, project, no, ms(created), lastPointNo = 0)

private fun point(
    no: Int,
    desc: String = "Gravel pad",
    utc: String = "2026-11-11T22:16:59.412Z",
    source: TimeSource = TimeSource.GNSS,
    lat: Double? = 49.28273,
    lon: Double? = -123.1207,
    acc: Float? = 2.8f,
    photos: List<String> = emptyList(),
    avg: Int? = null,
    endUtc: String? = null,
    landCover: LandCover? = null,
    altM: Double? = 104.90259,
    objectId: Int = no,
) = PointRecord(
    no.toLong(), 1, no, desc, ms(utc), source, lat, lon, acc, photos, avg,
    endUtc?.let { ms(it) }, landCover, altM, objectId,
)

class NamingTest {
    @Test fun dayOfYear_nov11_is_315() {
        assertEquals(315, Naming.dayOfYear(ms("2026-11-11T22:41:07Z")))
    }

    @Test fun dayOfYear_uses_utc_not_local_time() {
        // 17:00 PST on Nov 11 is already Nov 12 in UTC.
        assertEquals(316, Naming.dayOfYear(ms("2026-11-12T01:00:00Z")))
    }

    @Test fun dayTag_is_three_digits() {
        assertEquals("005", Naming.dayTag(Naming.dayOfYear(ms("2026-01-05T00:00:00Z"))))
        assertEquals("365", Naming.dayTag(Naming.dayOfYear(ms("2026-12-31T23:59:59Z"))))
        assertEquals("366", Naming.dayTag(Naming.dayOfYear(ms("2028-12-31T12:00:00Z"))))
    }

    @Test fun csvName_follows_mob_proj_session_day() {
        assertEquals("20260412_P-1187_S01_315.csv", Naming.csvName(session(1)))
        assertEquals("20260412_P-1187_S12_315.csv", Naming.csvName(session(12)))
    }

    @Test fun photoName_includes_job_session_day_and_point() {
        assertEquals("20260412_P-1187_S01_315_P007_1.jpg", Naming.photoName(session(1), 7, 1))
        assertEquals("20260412_P-1187_S02_315_P123_3.jpg", Naming.photoName(session(2), 123, 3))
    }

    @Test fun clean_replaces_unsafe_characters() {
        assertEquals("P-11-87", Naming.clean("P 11/87"))
        assertEquals("P-1187", Naming.clean("  P-1187  "))
        assertEquals("P-1-2", Naming.clean("P_1_2"))
        assertEquals("X", Naming.clean("///"))
    }

    @Test fun zipName_single_day_range_and_year_change() {
        val a = session(1, "2026-11-11T10:00:00Z")
        val b = session(2, "2026-11-04T10:00:00Z")
        val c = session(3, "2027-01-05T10:00:00Z")
        assertEquals("export_2026_315", Naming.zipName(listOf(a)))
        assertEquals("export_2026_315", Naming.zipName(listOf(a, session(2, "2026-11-11T20:00:00Z"))))
        assertEquals("export_2026_308-315", Naming.zipName(listOf(a, b)))
        assertEquals("export_2026_308-2027_005", Naming.zipName(listOf(b, c)))
        assertEquals("export", Naming.zipName(emptyList()))
    }
}

class CsvTest {
    @Test fun quote_and_quoteText_escape_quotes_and_neutralize_formulas() {
        assertEquals("\"plain\"", Csv.quote("plain"))
        assertEquals("\"-12.3456\"", Csv.quote("-12.3456"))
        assertEquals("\"plain\"", Csv.quoteText("plain"))
        assertEquals("\"a,b\"", Csv.quoteText("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.quoteText("say \"hi\""))
        assertEquals("\"line1\nline2\"", Csv.quoteText("line1\nline2"))
        assertEquals("\"'-15cm from curb\"", Csv.quoteText("-15cm from curb"))
        assertEquals("\"'+2m offset\"", Csv.quoteText("+2m offset"))
        assertEquals("\"'=SUM(A1:A2)\"", Csv.quoteText("=SUM(A1:A2)"))
        assertEquals("\"'@note, check\"", Csv.quoteText("@note, check"))
    }

    @Test fun utcIso_has_milliseconds_and_z() {
        assertEquals("2026-11-11T22:16:59.412Z", Csv.utcIso(ms("2026-11-11T22:16:59.412Z")))
        assertEquals("2026-11-11T22:16:59.000Z", Csv.utcIso(ms("2026-11-11T22:16:59Z")))
    }

    @Test fun utcDash_formats_as_yyyy_MM_dd_HH_mm_ss() {
        assertEquals("2026-06-18-09-45-26", Csv.utcDash(ms("2026-06-18T09:45:26.789Z")))
        assertEquals("2026-11-11-22-16-59", Csv.utcDash(ms("2026-11-11T22:16:59.412Z")))
    }

    @Test fun header_first_12_columns_match_old_report_template_exactly() {
        val expectedFirst12 =
            "\"ObjectId\",\"Lat\",\"Lon\",\"Alt\",\"name\",\"description\",\"changed\"," +
                "\"pictureFolder\",\"pictureName\",\"picturePath\",\"created\",\"altitude\""
        assertTrue(Csv.HEADER, Csv.HEADER.startsWith("$expectedFirst12,"))
        val cols = Csv.HEADER.split(",")
        assertEquals(22, cols.size)
        assertEquals(
            listOf(
                "\"mob\"", "\"project\"", "\"session\"", "\"utc_time\"", "\"end_utc\"",
                "\"time_source\"", "\"hacc_m\"", "\"averaging_time\"", "\"land_cover\"", "\"asprs_class\"",
            ),
            cols.subList(12, cols.size),
        )
    }

    @Test fun row_matches_old_report_quoting_with_altitude_objectId_photos_and_extra_fields() {
        val row = Csv.row(
            session(1),
            point(
                7,
                photos = listOf("a.jpg", "b.jpg"),
                avg = 30,
                endUtc = "2026-11-11T22:17:29.412Z",
                landCover = LandCover.NVA_OPEN,
                altM = 104.90259,
                objectId = 42,
            ),
        )
        assertEquals(
            "42,49.2827300,-123.1207000,104.9026,\"7\",\"Gravel pad\",\"\",\"photos\",\"a.jpg;b.jpg\",\"photos/a.jpg;photos/b.jpg\",\"2026-11-11-22-16-59\",\"104.9026\",\"20260412\",\"P-1187\",\"S01\",\"2026-11-11T22:16:59.412Z\",\"2026-11-11T22:17:29.412Z\",\"GNSS\",\"2.8\",\"30\",\"NVA_OPEN\",\"NVA\"",
            row,
        )
    }

    @Test fun negative_altitude_is_not_formula_neutralized() {
        val row = Csv.row(session(1), point(1, altM = -12.3456))
        val cols = row.split(",")
        assertEquals("-12.3456", cols[3])
        assertEquals("\"-12.3456\"", cols[11])
    }

    @Test fun averaging_time_is_the_countdown_seconds_or_blank_for_old_points() {
        val withAvg = Csv.row(session(1), point(1, avg = 90)).split(",")
        val without = Csv.row(session(1), point(1, avg = null)).split(",")
        val idx = Csv.HEADER.split(",").indexOf("\"averaging_time\"")
        assertEquals("\"90\"", withAvg[idx])
        assertEquals("\"\"", without[idx])
        assertEquals(Csv.HEADER.split(",").size, withAvg.size)
    }

    @Test fun row_numbers_use_dot_decimal_in_any_locale() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val row = Csv.row(session(1), point(1, altM = 104.9026))
            assertTrue(row, row.contains("49.2827300,-123.1207000,104.9026"))
            assertTrue(row, row.contains("\"104.9026\""))
            assertTrue(row, row.contains("\"2.8\""))
        } finally {
            Locale.setDefault(old)
        }
    }

    @Test fun row_without_position_or_photos_leaves_fields_empty() {
        val row = Csv.row(
            session(1),
            point(3, source = TimeSource.SYSTEM, lat = null, lon = null, acc = null, altM = null, objectId = 15),
        )
        assertEquals(
            "15,,,,\"3\",\"Gravel pad\",\"\",\"\",\"\",\"\",\"2026-11-11-22-16-59\",\"\",\"20260412\",\"P-1187\",\"S01\",\"2026-11-11T22:16:59.412Z\",\"\",\"SYSTEM\",\"\",\"\",\"\",\"\"",
            row,
        )
    }

    @Test fun description_with_comma_is_quoted_in_row() {
        val row = Csv.row(session(1), point(2, desc = "Pad, NE corner"))
        assertTrue(row, row.startsWith("2,49.2827300,-123.1207000,104.9026,\"2\",\"Pad, NE corner\","))
    }

    @Test fun build_has_header_sorted_points_and_crlf() {
        val csv = Csv.build(session(1), listOf(point(3), point(1), point(2)))
        val lines = csv.split("\r\n")
        assertEquals(Csv.HEADER, lines[0])
        assertEquals(listOf("\"1\"", "\"2\"", "\"3\""), lines.subList(1, 4).map { it.split(",")[4] })
        assertEquals("", lines[4]) // trailing CRLF
        assertEquals(5, lines.size)
    }

    @Test fun landCover_has_two_classes_and_maps_legacy_vva_codes() {
        assertEquals(listOf(LandCover.NVA_OPEN, LandCover.VVA_VEG), LandCover.entries)
        assertEquals("Open/ Flat", LandCover.NVA_OPEN.label)
        assertEquals("NVA", LandCover.NVA_OPEN.category)
        assertEquals("Vegetation", LandCover.VVA_VEG.label)
        assertEquals("VVA", LandCover.VVA_VEG.category)
        assertEquals(LandCover.NVA_OPEN, LandCover.fromCode("NVA_OPEN"))
        assertEquals(LandCover.VVA_VEG, LandCover.fromCode("VVA_VEG"))
        assertEquals(LandCover.VVA_VEG, LandCover.fromCode("VVA_GRASS"))
        assertEquals(LandCover.VVA_VEG, LandCover.fromCode("VVA_BRUSH"))
        assertEquals(LandCover.VVA_VEG, LandCover.fromCode("VVA_FOREST"))
        assertNull(LandCover.fromCode(null))
        assertNull(LandCover.fromCode(""))
        assertNull(LandCover.fromCode("UNKNOWN"))
    }
}

class TimeStampingTest {
    private val fixElapsed = 1_000_000_000_000L
    private val fix = GnssFix(ms("2026-11-11T22:41:07.300Z"), fixElapsed, 49.28273, -123.1207, 2.8f, 104.9)

    @Test fun fresh_fix_time_is_carried_forward_by_elapsed_time() {
        val s = TimeStamping.capture(fix, fixElapsed + 250_000_000L, systemUtcMs = 0L)
        assertEquals(TimeSource.GNSS, s.source)
        assertEquals(ms("2026-11-11T22:41:07.550Z"), s.utcMs)
        assertEquals(49.28273, s.lat)
        assertEquals(-123.1207, s.lon)
        assertEquals(2.8f, s.hAccM)
        assertEquals(104.9, s.altM)
    }

    @Test fun wrong_phone_clock_is_ignored_when_gnss_is_fresh() {
        val wrongClock = ms("2019-01-01T00:00:00Z")
        val s = TimeStamping.capture(fix, fixElapsed, systemUtcMs = wrongClock)
        assertEquals(fix.utcMs, s.utcMs)
        assertEquals(TimeSource.GNSS, s.source)
    }

    @Test fun stale_fix_falls_back_to_system_clock_without_position() {
        val sys = ms("2026-11-11T22:41:20.000Z")
        val s = TimeStamping.capture(fix, fixElapsed + 6_000_000_000L, sys)
        assertEquals(TimeSource.SYSTEM, s.source)
        assertEquals(sys, s.utcMs)
        assertNull(s.lat)
        assertNull(s.lon)
        assertNull(s.hAccM)
        assertNull(s.altM)
    }

    @Test fun no_fix_uses_system_clock() {
        val sys = ms("2026-11-11T22:41:20.000Z")
        val s = TimeStamping.capture(null, fixElapsed, sys)
        assertEquals(TimeSource.SYSTEM, s.source)
        assertEquals(sys, s.utcMs)
    }

    @Test fun age_limit_is_inclusive_at_5000_ms() {
        assertEquals(TimeSource.GNSS, TimeStamping.capture(fix, fixElapsed + 5_000_000_000L, 0L).source)
        assertEquals(TimeSource.SYSTEM, TimeStamping.capture(fix, fixElapsed + 5_001_000_000L, 0L).source)
    }

    @Test fun fix_from_the_future_is_rejected() {
        assertEquals(TimeSource.SYSTEM, TimeStamping.capture(fix, fixElapsed - 1_000_000L, 0L).source)
    }
}

class CountdownTest {
    @Test fun clamp_keeps_1_to_90() {
        assertEquals(1, Countdown.clamp(0))
        assertEquals(1, Countdown.clamp(-5))
        assertEquals(1, Countdown.clamp(1))
        assertEquals(45, Countdown.clamp(45))
        assertEquals(90, Countdown.clamp(90))
        assertEquals(90, Countdown.clamp(91))
    }

    @Test fun remaining_rounds_up_and_hits_zero_at_the_end() {
        assertEquals(30, Countdown.remainingSeconds(30, 0))
        assertEquals(30, Countdown.remainingSeconds(30, 1))
        assertEquals(30, Countdown.remainingSeconds(30, 999))
        assertEquals(29, Countdown.remainingSeconds(30, 1_000))
        assertEquals(1, Countdown.remainingSeconds(30, 29_001))
        assertEquals(1, Countdown.remainingSeconds(30, 29_999))
        assertEquals(0, Countdown.remainingSeconds(30, 30_000))
        assertEquals(0, Countdown.remainingSeconds(30, 45_000))
    }

    @Test fun one_second_timer_works() {
        assertEquals(1, Countdown.remainingSeconds(1, 0))
        assertEquals(0, Countdown.remainingSeconds(1, 1_000))
    }

    @Test fun fraction_goes_from_one_to_zero() {
        assertEquals(1.0, Countdown.fractionRemaining(30, 0).toDouble(), 0.0001)
        assertEquals(0.5, Countdown.fractionRemaining(30, 15_000).toDouble(), 0.0001)
        assertEquals(0.0, Countdown.fractionRemaining(30, 60_000).toDouble(), 0.0001)
    }
}

class ExportTest {
    private fun noPhotos(): (String) -> (() -> java.io.InputStream)? = { null }

    @Test fun groupByDay_newest_day_first_sessions_in_order() {
        val s1 = session(1, "2026-11-11T10:00:00Z")
        val s2 = session(2, "2026-11-11T20:00:00Z")
        val s3 = session(1, "2026-11-04T10:00:00Z", project = "P-1164", id = 9)
        val groups = Export.groupByDay(listOf(s3, s2, s1))
        assertEquals(listOf(DayKey(2026, 315), DayKey(2026, 308)), groups.map { it.first })
        assertEquals(listOf(1, 2), groups[0].second.map { it.sessionNo })
    }

    @Test fun plan_has_one_csv_per_session_and_photos_folder() {
        val s1 = session(1)
        val s2 = session(2)
        val data = listOf(
            SessionData(s2, listOf(point(1))),
            SessionData(s1, listOf(point(1, photos = listOf("p1.jpg")), point(2, photos = listOf("p2.jpg", "p3.jpg")))),
        )
        val plan = Export.plan(data, true, true) { name -> { ByteArrayInputStream(name.toByteArray()) } }
        assertEquals(
            listOf(
                "csv/20260412_P-1187_S01_315.csv",
                "csv/20260412_P-1187_S02_315.csv",
                "photos/p1.jpg",
                "photos/p2.jpg",
                "photos/p3.jpg",
            ),
            plan.entries.map { it.path },
        )
        assertTrue(plan.missingPhotos.isEmpty())
    }

    @Test fun csv_and_photos_are_selectable() {
        val data = listOf(SessionData(session(1), listOf(point(1, photos = listOf("p1.jpg")))))
        val src: (String) -> (() -> java.io.InputStream)? = { { ByteArrayInputStream(byteArrayOf(1)) } }
        assertEquals(listOf("photos/p1.jpg"), Export.plan(data, false, true, src).entries.map { it.path })
        assertEquals(listOf("csv/20260412_P-1187_S01_315.csv"), Export.plan(data, true, false, src).entries.map { it.path })
        assertTrue(Export.plan(data, false, false, src).entries.isEmpty())
    }

    @Test fun missing_photo_files_are_reported_not_fatal() {
        val data = listOf(SessionData(session(1), listOf(point(1, photos = listOf("gone.jpg")))))
        val plan = Export.plan(data, true, true, noPhotos())
        assertEquals(listOf("gone.jpg"), plan.missingPhotos)
        assertEquals(1, plan.entries.size)
    }

    @Test fun zip_round_trips_names_and_bytes() {
        val photoBytes = ByteArray(1000) { (it % 251).toByte() }
        val data = listOf(SessionData(session(1), listOf(point(1, desc = "Pad, \"NE\"", photos = listOf("p1.jpg")))))
        val plan = Export.plan(data, true, true) { name -> if (name == "p1.jpg") ({ ByteArrayInputStream(photoBytes) }) else null }
        val out = ByteArrayOutputStream()
        Export.write(out, plan.entries)

        val found = mutableMapOf<String, ByteArray>()
        val methods = mutableMapOf<String, Int>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                methods[e.name] = e.method
                found[e.name] = z.readBytes()
            }
        }
        assertEquals(setOf("csv/20260412_P-1187_S01_315.csv", "photos/p1.jpg"), found.keys)
        assertEquals(ZipEntry.DEFLATED, methods["csv/20260412_P-1187_S01_315.csv"])
        assertEquals(ZipEntry.STORED, methods["photos/p1.jpg"])
        assertTrue(photoBytes.contentEquals(found["photos/p1.jpg"]!!))
        val csv = String(found["csv/20260412_P-1187_S01_315.csv"]!!, Charsets.UTF_8)
        assertTrue(csv, csv.contains("\"Pad, \"\"NE\"\"\""))
        assertFalse(csv.contains("\n\n"))
    }
}
