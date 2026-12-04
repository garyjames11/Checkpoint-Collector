package com.checkpointcollector

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.checkpointcollector.core.LandCover
import com.checkpointcollector.core.Naming
import com.checkpointcollector.core.PointRecord
import com.checkpointcollector.core.SessionData
import com.checkpointcollector.core.SessionInfo
import com.checkpointcollector.core.Stamp
import com.checkpointcollector.core.TimeSource
import java.io.File

/**
 * SQLite storage. Every write is a committed transaction, so a point is on disk the moment
 * Collect is tapped and survives the app crashing or being killed.
 */
class Repo(private val ctx: Context) : SQLiteOpenHelper(ctx, "checkpoints.db", null, 5) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE sessions(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, mob TEXT NOT NULL, project TEXT NOT NULL, " +
                "session_no INTEGER NOT NULL, created_utc_ms INTEGER NOT NULL, " +
                "last_point_no INTEGER NOT NULL DEFAULT 0, last_exported_utc_ms INTEGER)"
        )
        db.execSQL(
            "CREATE TABLE points(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, session_id INTEGER NOT NULL, " +
                "point_no INTEGER NOT NULL, description TEXT NOT NULL, utc_ms INTEGER NOT NULL, " +
                "time_source TEXT NOT NULL, lat REAL, lon REAL, hacc REAL, " +
                "photos TEXT NOT NULL DEFAULT '', averaging_sec INTEGER, " +
                "end_utc_ms INTEGER, land_cover TEXT, alt REAL, object_id INTEGER)"
        )
        db.execSQL("CREATE INDEX points_session ON points(session_id, point_no)")
        db.execSQL(
            "CREATE TABLE project_counters(" +
                "mob_key TEXT NOT NULL, project_key TEXT NOT NULL, " +
                "last_object_id INTEGER NOT NULL DEFAULT 0, " +
                "PRIMARY KEY (mob_key, project_key))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 -> v2: record the countdown (averaging) time per point. Existing points keep NULL.
        if (oldVersion < 2) db.execSQL("ALTER TABLE points ADD COLUMN averaging_sec INTEGER")
        // v2 -> v3: rename legacy mom column to mob.
        if (oldVersion < 3) db.execSQL("ALTER TABLE sessions RENAME COLUMN mom TO mob")
        // v3 -> v4: track session export timestamps, point occupation end UTC, and ASPRS land cover.
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE sessions ADD COLUMN last_exported_utc_ms INTEGER")
            db.execSQL("ALTER TABLE points ADD COLUMN end_utc_ms INTEGER")
            db.execSQL("ALTER TABLE points ADD COLUMN land_cover TEXT")
        }
        // v4 -> v5: store GNSS altitude and unique sequential object_id per (MOB, project).
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE points ADD COLUMN alt REAL")
            db.execSQL("ALTER TABLE points ADD COLUMN object_id INTEGER")
            db.execSQL(
                "CREATE TABLE project_counters(" +
                    "mob_key TEXT NOT NULL, project_key TEXT NOT NULL, " +
                    "last_object_id INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY (mob_key, project_key))"
            )
            backfillObjectIds(db)
        }
    }

    private fun backfillObjectIds(db: SQLiteDatabase) {
        val counters = LinkedHashMap<Pair<String, String>, Int>()
        val updates = ArrayList<Pair<Long, Int>>()
        db.rawQuery(
            "SELECT p.id, s.mob, s.project " +
                "FROM points p JOIN sessions s ON p.session_id = s.id " +
                "ORDER BY s.created_utc_ms ASC, s.session_no ASC, s.id ASC, p.point_no ASC, p.id ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val pointId = c.getLong(0)
                val key = Naming.clean(c.getString(1)) to Naming.clean(c.getString(2))
                val nextId = (counters[key] ?: 0) + 1
                counters[key] = nextId
                updates += pointId to nextId
            }
        }
        for ((pointId, objectId) in updates) {
            db.execSQL("UPDATE points SET object_id=? WHERE id=?", arrayOf(objectId, pointId))
        }
        for ((key, lastId) in counters) {
            db.execSQL(
                "INSERT OR REPLACE INTO project_counters(mob_key, project_key, last_object_id) VALUES(?, ?, ?)",
                arrayOf(key.first, key.second, lastId),
            )
        }
    }

    val photoDir: File get() = File(ctx.filesDir, "photos").also { it.mkdirs() }

    private fun Cursor.session() = SessionInfo(
        id = getLong(0), mob = getString(1), project = getString(2), sessionNo = getInt(3),
        createdUtcMs = getLong(4), lastPointNo = getInt(5),
        lastExportedUtcMs = if (isNull(6)) null else getLong(6),
    )

    private fun Cursor.point(): PointRecord {
        val pointNo = getInt(2)
        return PointRecord(
            id = getLong(0), sessionId = getLong(1), pointNo = pointNo, description = getString(3),
            utcMs = getLong(4), timeSource = TimeSource.valueOf(getString(5)),
            lat = if (isNull(6)) null else getDouble(6),
            lon = if (isNull(7)) null else getDouble(7),
            hAccM = if (isNull(8)) null else getFloat(8),
            photoFiles = getString(9).split("|").filter { it.isNotEmpty() },
            averagingSec = if (isNull(10)) null else getInt(10),
            endUtcMs = if (isNull(11)) null else getLong(11),
            landCover = if (isNull(12)) null else LandCover.fromCode(getString(12)),
            altM = if (isNull(13)) null else getDouble(13),
            objectId = if (isNull(14)) pointNo else getInt(14),
        )
    }

    private val sessionCols =
        "id, mob, project, session_no, created_utc_ms, last_point_no, last_exported_utc_ms"
    private val pointCols =
        "id, session_id, point_no, description, utc_ms, time_source, lat, lon, hacc, photos, averaging_sec, end_utc_ms, land_cover, alt, object_id"

    fun sessions(): List<SessionInfo> = readableDatabase.rawQuery(
        "SELECT $sessionCols FROM sessions ORDER BY created_utc_ms DESC, id DESC", null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.session()) } }

    fun session(id: Long): SessionInfo? = readableDatabase.rawQuery(
        "SELECT $sessionCols FROM sessions WHERE id=?", arrayOf(id.toString()),
    ).use { c -> if (c.moveToFirst()) c.session() else null }

    fun points(sessionId: Long): List<PointRecord> = readableDatabase.rawQuery(
        "SELECT $pointCols FROM points WHERE session_id=? ORDER BY point_no", arrayOf(sessionId.toString()),
    ).use { c -> buildList { while (c.moveToNext()) add(c.point()) } }

    fun point(id: Long): PointRecord? = readableDatabase.rawQuery(
        "SELECT $pointCols FROM points WHERE id=?", arrayOf(id.toString()),
    ).use { c -> if (c.moveToFirst()) c.point() else null }

    fun pointCount(sessionId: Long): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM points WHERE session_id=?", arrayOf(sessionId.toString()),
    ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    fun sessionData(ids: Collection<Long>): List<SessionData> =
        ids.mapNotNull { id -> session(id)?.let { SessionData(it, points(id)) } }

    /**
     * True if a session with this MOB + project + session number already exists on the same UTC
     * day. Such a session would produce the same file names on export, so it is not allowed.
     */
    fun sessionExists(mob: String, project: String, sessionNo: Int, nowUtcMs: Long): Boolean {
        val year = Naming.year(nowUtcMs)
        val day = Naming.dayOfYear(nowUtcMs)
        val cleanMob = Naming.clean(mob)
        val cleanProject = Naming.clean(project)
        return readableDatabase.rawQuery(
            "SELECT mob, project, created_utc_ms FROM sessions WHERE session_no=?",
            arrayOf(sessionNo.toString()),
        ).use { c ->
            var found = false
            while (c.moveToNext()) {
                val t = c.getLong(2)
                if (Naming.year(t) == year &&
                    Naming.dayOfYear(t) == day &&
                    Naming.clean(c.getString(0)) == cleanMob &&
                    Naming.clean(c.getString(1)) == cleanProject
                ) {
                    found = true
                    break
                }
            }
            found
        }
    }

    /** Suggests the smallest unused session number (>= 1) for this MOB + project on today's UTC day. */
    fun nextSuggestedSessionNo(mob: String, project: String, nowUtcMs: Long): Int {
        if (mob.isBlank() || project.isBlank()) return 1
        val year = Naming.year(nowUtcMs)
        val day = Naming.dayOfYear(nowUtcMs)
        val cleanMob = Naming.clean(mob)
        val cleanProject = Naming.clean(project)
        val used = HashSet<Int>()
        readableDatabase.rawQuery(
            "SELECT mob, project, session_no, created_utc_ms FROM sessions",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val t = c.getLong(3)
                if (Naming.year(t) == year &&
                    Naming.dayOfYear(t) == day &&
                    Naming.clean(c.getString(0)) == cleanMob &&
                    Naming.clean(c.getString(1)) == cleanProject
                ) {
                    used.add(c.getInt(2))
                }
            }
        }
        var n = 1
        while (n in used) n++
        return n
    }

    /** Creates a session with the session number the user typed in. */
    fun createSession(mob: String, project: String, sessionNo: Int, nowUtcMs: Long): SessionInfo {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow("sessions", null, ContentValues().apply {
                put("mob", mob); put("project", project); put("session_no", sessionNo)
                put("created_utc_ms", nowUtcMs); put("last_point_no", 0)
            })
            db.setTransactionSuccessful()
            return SessionInfo(id, mob, project, sessionNo, nowUtcMs, 0, null)
        } finally {
            db.endTransaction()
        }
    }

    /** Records when these sessions were exported (saved to phone or shared). */
    fun markExported(sessionIds: Collection<Long>, exportedUtcMs: Long) {
        if (sessionIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("last_exported_utc_ms", exportedUtcMs) }
            for (id in sessionIds) {
                db.update("sessions", cv, "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Next point number to be issued in this session (1 for a new session). */
    fun nextPointNo(sessionId: Long): Int = (session(sessionId)?.lastPointNo ?: 0) + 1

    /** Saves a point and advances session + per-(MOB, project) counters in one transaction. Numbers are never reused. */
    fun addPoint(
        sessionId: Long,
        description: String,
        stamp: Stamp,
        photos: List<String>,
        averagingSec: Int,
        landCover: LandCover? = null,
    ): PointRecord {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val (mob, project, last) = db.rawQuery(
                "SELECT mob, project, last_point_no FROM sessions WHERE id=?", arrayOf(sessionId.toString()),
            ).use { c ->
                check(c.moveToFirst()) { "Session $sessionId not found" }
                Triple(c.getString(0), c.getString(1), c.getInt(2))
            }
            val no = last + 1
            val mobKey = Naming.clean(mob)
            val projectKey = Naming.clean(project)
            val lastObjId = db.rawQuery(
                "SELECT last_object_id FROM project_counters WHERE mob_key=? AND project_key=?",
                arrayOf(mobKey, projectKey),
            ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
            val objectId = lastObjId + 1
            val id = db.insertOrThrow("points", null, ContentValues().apply {
                put("session_id", sessionId); put("point_no", no); put("description", description)
                put("utc_ms", stamp.utcMs); put("time_source", stamp.source.name)
                if (stamp.lat != null) put("lat", stamp.lat) else putNull("lat")
                if (stamp.lon != null) put("lon", stamp.lon) else putNull("lon")
                if (stamp.hAccM != null) put("hacc", stamp.hAccM) else putNull("hacc")
                put("photos", photos.joinToString("|"))
                put("averaging_sec", averagingSec)
                putNull("end_utc_ms")
                if (landCover != null) put("land_cover", landCover.code) else putNull("land_cover")
                if (stamp.altM != null) put("alt", stamp.altM) else putNull("alt")
                put("object_id", objectId)
            })
            db.execSQL("UPDATE sessions SET last_point_no=? WHERE id=?", arrayOf(no, sessionId))
            db.execSQL(
                "INSERT OR REPLACE INTO project_counters(mob_key, project_key, last_object_id) VALUES(?, ?, ?)",
                arrayOf(mobKey, projectKey, objectId),
            )
            db.setTransactionSuccessful()
            return PointRecord(
                id, sessionId, no, description, stamp.utcMs, stamp.source,
                stamp.lat, stamp.lon, stamp.hAccM, photos, averagingSec, null, landCover,
                stamp.altM, objectId,
            )
        } finally {
            db.endTransaction()
        }
    }

    /** Records the occupation end timestamp once the countdown completes. */
    fun setPointEndUtc(id: Long, endUtcMs: Long) {
        writableDatabase.update("points", ContentValues().apply {
            put("end_utc_ms", endUtcMs)
        }, "id=?", arrayOf(id.toString()))
    }

    /** Only the description, land cover, and photos are editable; the captured time and position are not. */
    fun updatePoint(id: Long, description: String, photos: List<String>, landCover: LandCover? = null) {
        writableDatabase.update("points", ContentValues().apply {
            put("description", description)
            put("photos", photos.joinToString("|"))
            if (landCover != null) put("land_cover", landCover.code) else putNull("land_cover")
        }, "id=?", arrayOf(id.toString()))
    }

    fun deletePoint(id: Long) {
        val p = point(id) ?: return
        writableDatabase.delete("points", "id=?", arrayOf(id.toString()))
        p.photoFiles.forEach { File(photoDir, it).delete() }
    }

    /** Deletes a point row without removing its photo files (used when cancelling a countdown). */
    fun deletePointKeepPhotos(id: Long) {
        writableDatabase.delete("points", "id=?", arrayOf(id.toString()))
    }

    fun deleteSession(id: Long) {
        val photos = points(id).flatMap { it.photoFiles }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("points", "session_id=?", arrayOf(id.toString()))
            db.delete("sessions", "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        photos.forEach { File(photoDir, it).delete() }
    }
}
