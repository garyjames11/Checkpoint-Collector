package com.checkpointcollector

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.checkpointcollector.core.Countdown
import com.checkpointcollector.core.Csv
import com.checkpointcollector.core.DayKey
import com.checkpointcollector.core.Export
import com.checkpointcollector.core.LandCover
import com.checkpointcollector.core.Naming
import com.checkpointcollector.core.SessionInfo
import com.checkpointcollector.core.TimeSource
import com.checkpointcollector.core.TimeStamping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_DAY: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH).withZone(ZoneOffset.UTC)

private val TIMER_PRESETS = listOf(5, 15, 30, 60, 90)

private val DESC_PRESETS = listOf(
    "Paintline",
    "Road",
    "Gravel",
    "Short grass",
    "Brush",
    "Forested",
)

private fun dayLabel(s: SessionInfo): String =
    MONTH_DAY.format(Instant.ofEpochMilli(s.createdUtcMs)) + " · day " + Naming.dayTag(s.dayOfYear)

private fun clockUtc(ms: Long): String = Csv.utcIso(ms).substring(11, 23) + "Z"

private val StringListSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

private val LongSetSaver = Saver<Set<Long>, LongArray>(
    save = { it.toLongArray() },
    restore = { it.toSet() },
)

// ───────────────────────────── Home ─────────────────────────────

@Composable
fun HomeScreen(
    env: AppEnv,
    onStart: (Long) -> Unit,
    onOpen: (Long) -> Unit,
    onExport: () -> Unit,
) {
    var mob by rememberSaveable { mutableStateOf(env.lastMob) }
    var project by rememberSaveable { mutableStateOf(env.lastProject) }
    var sessionManuallyEdited by rememberSaveable { mutableStateOf(false) }
    var sessionText by rememberSaveable {
        mutableStateOf(
            env.repo.nextSuggestedSessionNo(env.lastMob, env.lastProject, System.currentTimeMillis()).toString()
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    val sessions = remember(env.version) { env.repo.sessions() }

    LaunchedEffect(mob, project, env.version) {
        if (!sessionManuallyEdited) {
            sessionText = env.repo.nextSuggestedSessionNo(mob, project, System.currentTimeMillis()).toString()
        }
    }

    val sessionNo = sessionText.toIntOrNull()
    val valid = mob.isNotBlank() && project.isNotBlank() && sessionNo != null && sessionNo >= 1

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Checkpoint Collector", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                    Text("LiDAR verification · ASPRS 2.2", fontSize = 13.sp, color = Palette.Muted)
                }
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Palette.Card)
                        .border(1.dp, Palette.Line, CircleShape)
                        .clickable { env.toggleTheme() }
                        .semantics { contentDescription = if (env.darkTheme) "Switch to light mode" else "Switch to dark mode" },
                    contentAlignment = Alignment.Center,
                ) {
                    ThemeIcon(env.darkTheme, Palette.Ink)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Start a session", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
            Spacer(Modifier.height(10.dp))

            Card {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = mob,
                        onValueChange = { mob = it.trim(); sessionManuallyEdited = false; error = null },
                        label = { Text("MOB number") },
                        placeholder = { Text("2026####") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = project,
                        onValueChange = { project = it; sessionManuallyEdited = false; error = null },
                        label = { Text("Project number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = sessionText,
                        onValueChange = { v ->
                            sessionText = v.filter { it.isDigit() }.take(3)
                            sessionManuallyEdited = sessionText.isNotEmpty()
                            error = null
                        },
                        label = { Text("Session number") },
                        placeholder = { Text("1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    error?.let { Text(it, color = Palette.Danger, fontSize = 13.sp) }
                    BigButton("New session", enabled = valid, onClick = {
                        val no = sessionNo ?: return@BigButton
                        val cleanMob = mob.trim()
                        val cleanProject = project.trim()
                        val now = System.currentTimeMillis()
                        if (env.repo.sessionExists(cleanMob, cleanProject, no, now)) {
                            error = "Session ${Naming.sessionTag(no)} already exists for this MOB and project today. " +
                                "Open it from the list below or use a different number."
                        } else {
                            env.lastMob = cleanMob
                            env.lastProject = cleanProject
                            val s = env.repo.createSession(cleanMob, cleanProject, no, now)
                            env.bump()
                            onStart(s.id)
                        }
                    })
                }
            }
        }

        item(key = "sessions_header") {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("SAVED SESSIONS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.Muted)
                if (sessions.isNotEmpty()) {
                    TextButton(onClick = onExport) {
                        Text("Export", fontWeight = FontWeight.Bold, color = Palette.Ink)
                    }
                }
            }
            if (sessions.isEmpty()) {
                Text("Sessions you save will appear here.", color = Palette.Muted, fontSize = 14.sp)
            }
        }

        items(sessions, key = { it.id }) { s ->
            val n = remember(env.version, s.id) { env.repo.pointCount(s.id) }
            Card(onClick = { onOpen(s.id) }) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(s.mob, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Palette.Ink)
                            if (s.lastExportedUtcMs != null) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Palette.GoodBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    CheckIcon(Palette.Good, Modifier.size(11.dp))
                                    Text("Exported", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Palette.Good)
                                }
                            }
                        }
                        Text(
                            "${s.project} · ${Naming.sessionTag(s.sessionNo)} · $n points",
                            fontSize = 14.sp,
                            color = Palette.Muted,
                        )
                    }
                    Text(dayLabel(s), fontSize = 12.sp, color = Palette.Muted)
                }
            }
        }

        item(key = "footer") {
            Text(
                "Sessions are stored on this phone until exported",
                fontSize = 12.sp,
                color = Palette.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
            )
        }
    }
}

// ───────────────────────────── Collect ─────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectScreen(env: AppEnv, sessionId: Long, onHome: () -> Unit, onList: () -> Unit) {
    val ctx = LocalContext.current
    val session = remember(env.version) { env.repo.session(sessionId) }
    if (session == null) {
        LaunchedEffect(Unit) { onHome() }
        return
    }

    var desc by rememberSaveable(sessionId) { mutableStateOf(env.loadDraftDesc(sessionId)) }
    val photos = rememberSaveable(sessionId, saver = StringListSaver) {
        mutableStateListOf<String>().also { it.addAll(env.loadDraftPhotos(sessionId)) }
    }
    var landCoverCode by rememberSaveable(sessionId) {
        mutableStateOf(env.loadDraftLandCover(sessionId).code)
    }
    val landCover = LandCover.fromCode(landCoverCode) ?: LandCover.NVA_OPEN

    var timerPoint by rememberSaveable(sessionId) { mutableIntStateOf(0) }
    var timerPointId by rememberSaveable(sessionId) { mutableLongStateOf(0L) }
    var timerStartUtcMs by rememberSaveable(sessionId) { mutableLongStateOf(0L) }
    var pending by rememberSaveable(sessionId) { mutableStateOf("") }
    var viewingPhoto by rememberSaveable(sessionId) { mutableStateOf<String?>(null) }

    val nextNo = remember(env.version) { env.repo.nextPointNo(sessionId) }
    val savedCount = remember(env.version) { env.repo.pointCount(sessionId) }
    val last = remember(env.version) { env.repo.points(sessionId).lastOrNull() }
    val descChips = remember(env.version) {
        buildList {
            addAll(DESC_PRESETS)
            for (r in env.recentDescriptions()) {
                if (none { it.equals(r, ignoreCase = true) }) add(r)
            }
        }
    }

    // Refresh the live telemetry preview a few times a second.
    var tick by remember { mutableLongStateOf(SystemClock.elapsedRealtimeNanos()) }
    LaunchedEffect(Unit) {
        while (true) {
            tick = SystemClock.elapsedRealtimeNanos()
            delay(250)
        }
    }
    val preview = TimeStamping.capture(env.gnss.fix, tick, System.currentTimeMillis())

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (pending.isNotEmpty()) {
            if (ok) {
                photos.add(pending)
                env.saveDraft(sessionId, desc, photos, landCover)
            } else {
                File(env.repo.photoDir, pending).delete()
            }
            pending = ""
        }
    }

    fun takePhoto() {
        var seq = photos.size + 1
        var name = Naming.photoName(session, nextNo, seq)
        while (File(env.repo.photoDir, name).exists()) {
            seq++
            name = Naming.photoName(session, nextNo, seq)
        }
        pending = name
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(env.repo.photoDir, name))
        camera.launch(uri)
    }

    fun applyPreset(preset: String) {
        val current = desc.trim()
        desc = when {
            current.isEmpty() || descChips.any { it.equals(current, ignoreCase = true) } -> preset
            current.contains(preset, ignoreCase = true) -> current
            else -> "$current, $preset"
        }
        env.saveDraft(sessionId, desc, photos, landCover)
    }

    fun collect() {
        vibrateTap(ctx)
        // Capture time and position first, before anything else happens.
        val stamp = TimeStamping.capture(env.gnss.fix, SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis())
        val trimmedDesc = desc.trim()
        val rec = env.repo.addPoint(sessionId, trimmedDesc, stamp, photos.toList(), env.countdownSec, landCover)
        if (trimmedDesc.isNotEmpty()) env.recordDescription(trimmedDesc)
        env.lastLandCover = landCover
        env.clearDraft()
        env.bump()
        timerStartUtcMs = stamp.utcMs
        timerPointId = rec.id
        timerPoint = rec.pointNo
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(
            title = "${session.mob} · ${session.project} · ${Naming.sessionTag(session.sessionNo)} · d${Naming.dayTag(session.dayOfYear)}",
            onBack = onHome,
            trailing = {
                TextButton(onClick = onList) {
                    Text("$savedCount saved", fontWeight = FontWeight.Bold, color = Palette.Ink)
                }
            },
        )

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Dark survey-instrument telemetry header
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Palette.HeaderBg)
                    .border(1.dp, Palette.HeaderLine, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "PT",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Palette.HeaderMuted,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        Text(
                            nextNo.toString().padStart(2, '0'),
                            fontSize = 44.sp,
                            fontFamily = Mono,
                            fontWeight = FontWeight.Bold,
                            color = Palette.HeaderInk,
                        )
                    }
                    // Calm GNSS vs SYSTEM pill (no flickering text)
                    val isGnss = preview.source == TimeSource.GNSS
                    val dotColor = if (isGnss) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                    val pillBg = if (isGnss) Color(0xFF1A3A28) else Color(0xFF3B2810)
                    val pillText = if (isGnss) {
                        "GNSS" + (preview.hAccM?.let { String.format(Locale.ROOT, " · ±%.1f m", it) } ?: "")
                    } else {
                        "SYSTEM · no fix"
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillBg)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                        Text(pillText, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.HeaderInk)
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.HeaderLine))

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        Csv.utcIso(preview.utcMs).replace("T", " ").take(19) + " UTC",
                        fontFamily = Mono,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Palette.HeaderInk,
                    )
                    val pos = if (preview.lat != null && preview.lon != null) {
                        String.format(Locale.ROOT, "%.6f, %.6f", preview.lat, preview.lon) +
                            (preview.altM?.let { String.format(Locale.ROOT, " · %.1f m", it) } ?: "")
                    } else {
                        "Waiting for GNSS fix…"
                    }
                    Text(pos, fontFamily = Mono, fontSize = 13.sp, color = Palette.HeaderMuted)
                }
            }

            // ASPRS 2.2 surface class selector (NVA / VVA)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallLabel("ASPRS 2.2 surface class")
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LandCover.entries.forEach { lc ->
                        SelectablePill(
                            text = "${lc.label} - ${lc.category}",
                            selected = lc == landCover,
                            onClick = {
                                landCoverCode = lc.code
                                env.lastLandCover = lc
                                env.saveDraft(sessionId, desc, photos, lc)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Description + quick presets (wraps cleanly so pills never spill off-screen)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it; env.saveDraft(sessionId, it, photos, landCover) },
                    label = { Text("Description") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    descChips.forEach { preset ->
                        val active = desc.trim().equals(preset, ignoreCase = true)
                        SelectablePill(
                            text = preset,
                            selected = active,
                            onClick = { applyPreset(preset) },
                        )
                    }
                }
            }

            // Glove-friendly Countdown Timer Card (presets + fine stepper)
            Card {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Countdown timer", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                            Text("Starts after Collect · 1–90 s", fontSize = 12.sp, color = Palette.Muted)
                        }
                        Text("${env.countdownSec} s", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Palette.Ink)
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TIMER_PRESETS.forEach { sec ->
                            SelectablePill(
                                text = "${sec}s",
                                selected = env.countdownSec == sec,
                                accentSelected = true,
                                onClick = { env.setCountdown(sec) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(-5 to "−5", -1 to "−1", 1 to "+1", 5 to "+5").forEach { (delta, label) ->
                            SelectablePill(
                                text = label,
                                selected = false,
                                onClick = { env.setCountdown(env.countdownSec + delta) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Photos row with matching square tile + tap-to-preview
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallLabel("Photos (optional · tap to preview)")
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    photos.toList().forEach { name ->
                        Thumb(
                            file = File(env.repo.photoDir, name),
                            size = 68.dp,
                            onClick = { viewingPhoto = name },
                            onRemove = {
                                photos.remove(name)
                                File(env.repo.photoDir, name).delete()
                                env.saveDraft(sessionId, desc, photos, landCover)
                            },
                        )
                    }
                    PhotoAddTile(size = 68.dp, onClick = { takePhoto() })
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BigButton("Collect point ${nextNo.toString().padStart(2, '0')}", onClick = { collect() })
            Text(
                if (last != null) {
                    "Last: Pt ${last.pointNo} · ${Csv.utcIso(last.utcMs).replace("T", " ").dropLast(5)}Z" +
                        (last.landCover?.let { " · ${it.category}" } ?: "")
                } else {
                    "No points collected yet"
                },
                fontSize = 12.sp,
                color = Palette.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (timerPoint != 0) {
        TimerDialog(
            totalSec = env.countdownSec,
            pointNo = timerPoint,
            onCancel = {
                if (timerPointId != 0L) env.repo.deletePointKeepPhotos(timerPointId)
                env.saveDraft(sessionId, desc, photos, landCover)
                env.bump()
                timerPoint = 0
                timerPointId = 0L
                timerStartUtcMs = 0L
            },
            onDone = { elapsedMs ->
                if (timerPointId != 0L && timerStartUtcMs != 0L) {
                    env.repo.setPointEndUtc(timerPointId, timerStartUtcMs + elapsedMs)
                    env.bump()
                }
                desc = ""
                photos.clear()
                timerPoint = 0
                timerPointId = 0L
                timerStartUtcMs = 0L
            },
        )
    }

    viewingPhoto?.let { name ->
        PhotoViewerDialog(File(env.repo.photoDir, name), onDismiss = { viewingPhoto = null })
    }
}

// ───────────────────────────── Session data ─────────────────────────────

@Composable
fun SessionScreen(
    env: AppEnv,
    sessionId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onCollect: () -> Unit,
    onExport: () -> Unit,
) {
    val session = remember(env.version) { env.repo.session(sessionId) }
    val points = remember(env.version) { env.repo.points(sessionId) }
    var confirmDelete by rememberSaveable(sessionId) { mutableStateOf(false) }
    if (session == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Session data", onBack)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(session.mob, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Palette.Ink)
                if (session.lastExportedUtcMs != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Palette.GoodBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CheckIcon(Palette.Good, Modifier.size(12.dp))
                        Text("Exported", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.Good)
                    }
                }
            }
            Text(
                "Project ${session.project} · ${Naming.sessionTag(session.sessionNo)} · ${dayLabel(session)}",
                fontSize = 14.sp,
                color = Palette.Muted,
            )
            Text(
                "${points.size} points · ${points.sumOf { it.photoFiles.size }} photos · times are UTC. Tap a point to edit or delete.",
                fontSize = 13.sp,
                color = Palette.Muted,
            )
        }
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(points.reversed(), key = { it.id }) { p ->
                Card(onClick = { onEdit(p.id) }) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Palette.ChipBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                p.pointNo.toString().padStart(2, '0'),
                                fontFamily = Mono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Palette.Ink,
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(
                                p.description.ifBlank { "(no description)" },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = Palette.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(clockUtc(p.utcMs), fontFamily = Mono, fontSize = 12.sp, color = Palette.Muted)
                                p.landCover?.let { lc ->
                                    Text(
                                        lc.category,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Palette.Ink,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Palette.ChipBg)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        if (p.photoFiles.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                CameraIcon(Palette.Muted, Modifier.size(16.dp))
                                Text("${p.photoFiles.size}", fontFamily = Mono, fontSize = 13.sp, color = Palette.Muted)
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BigButton("Export", onClick = onExport)
            OutlineButton("Continue collecting", onClick = onCollect)
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Delete this session", color = Palette.Danger)
            }
        }
    }

    if (confirmDelete) {
        val unexportedWarning = if (session.lastExportedUtcMs == null && points.isNotEmpty()) {
            "Warning: this session has NOT been exported yet.\n\n"
        } else ""
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete session?") },
            text = {
                Text(
                    unexportedWarning +
                        "This removes all ${points.size} points and their photos from this phone. Export first if you need them."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    if (env.openSession == sessionId) env.openSession = 0L
                    env.repo.deleteSession(sessionId)
                    env.bump()
                    onBack()
                }) { Text("Delete", color = Palette.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

// ───────────────────────────── Edit point ─────────────────────────────

@Composable
fun EditScreen(env: AppEnv, pointId: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val point = remember(pointId) { env.repo.point(pointId) }
    if (point == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val session = remember(point.sessionId) { env.repo.session(point.sessionId) }
    if (session == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var desc by rememberSaveable(pointId) { mutableStateOf(point.description) }
    var landCoverCode by rememberSaveable(pointId) { mutableStateOf(point.landCover?.code ?: "") }
    val landCover = LandCover.fromCode(landCoverCode)
    val photos = rememberSaveable(pointId, saver = StringListSaver) {
        mutableStateListOf<String>().also { it.addAll(point.photoFiles) }
    }
    var pending by rememberSaveable(pointId) { mutableStateOf("") }
    var confirmDelete by rememberSaveable(pointId) { mutableStateOf(false) }
    var viewingPhoto by rememberSaveable(pointId) { mutableStateOf<String?>(null) }
    // Photos added or removed here take effect on Save; removed files are deleted on Save.
    val removed = rememberSaveable(pointId, saver = StringListSaver) { mutableStateListOf<String>() }
    val added = rememberSaveable(pointId, saver = StringListSaver) { mutableStateListOf<String>() }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (pending.isNotEmpty()) {
            if (ok) { photos.add(pending); added.add(pending) } else File(env.repo.photoDir, pending).delete()
            pending = ""
        }
    }

    fun takePhoto() {
        var seq = photos.size + removed.size + 1
        var name = Naming.photoName(session, point.pointNo, seq)
        while (File(env.repo.photoDir, name).exists()) {
            seq++
            name = Naming.photoName(session, point.pointNo, seq)
        }
        pending = name
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(env.repo.photoDir, name))
        camera.launch(uri)
    }

    fun discardUnsaved() { added.forEach { File(env.repo.photoDir, it).delete() } }

    BackHandler {
        discardUnsaved()
        onBack()
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Edit point", onBack = { discardUnsaved(); onBack() })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("POINT NUMBER", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.Muted)
                    Text(
                        point.pointNo.toString().padStart(2, '0'),
                        fontSize = 48.sp,
                        fontFamily = Mono,
                        fontWeight = FontWeight.Bold,
                        color = Palette.Ink,
                    )
                }
                Text(
                    "${session.mob}\n${session.project} · ${Naming.sessionTag(session.sessionNo)}",
                    fontFamily = Mono,
                    fontSize = 13.sp,
                    color = Palette.Muted,
                    textAlign = TextAlign.End,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallLabel("ASPRS 2.2 surface class")
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LandCover.entries.forEach { lc ->
                        SelectablePill(
                            text = "${lc.label} - ${lc.category}",
                            selected = lc == landCover,
                            onClick = { landCoverCode = lc.code },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            Card {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Captured values (locked)", fontSize = 12.sp, color = Palette.Muted)
                    Text(
                        "Start: " + Csv.utcIso(point.utcMs).replace("T", " ").dropLast(1) + " UTC",
                        fontFamily = Mono,
                        fontSize = 13.sp,
                        color = Palette.Ink,
                    )
                    point.endUtcMs?.let { endMs ->
                        Text(
                            "End:   " + Csv.utcIso(endMs).replace("T", " ").dropLast(1) + " UTC",
                            fontFamily = Mono,
                            fontSize = 13.sp,
                            color = Palette.Ink,
                        )
                    }
                    Text(
                        "Averaging: " + (point.averagingSec?.let { "$it s" } ?: "not recorded") +
                            " · ${point.timeSource.name}",
                        fontFamily = Mono,
                        fontSize = 13.sp,
                        color = Palette.Ink,
                    )
                    Text(
                        if (point.lat != null && point.lon != null)
                            String.format(Locale.ROOT, "%.6f, %.6f", point.lat, point.lon) +
                                (point.altM?.let { String.format(Locale.ROOT, " · %.1f m", it) } ?: "") +
                                (point.hAccM?.let { String.format(Locale.ROOT, "  ±%.1f m", it) } ?: "")
                        else "No position",
                        fontFamily = Mono,
                        fontSize = 13.sp,
                        color = Palette.Ink,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallLabel("Photos (tap to preview)")
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    photos.toList().forEach { name ->
                        Thumb(
                            file = File(env.repo.photoDir, name),
                            size = 68.dp,
                            onClick = { viewingPhoto = name },
                            onRemove = {
                                photos.remove(name)
                                if (name in added) {
                                    added.remove(name)
                                    File(env.repo.photoDir, name).delete()
                                } else {
                                    removed.add(name)
                                }
                            },
                        )
                    }
                    PhotoAddTile(size = 68.dp, onClick = { takePhoto() })
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BigButton("Save changes", onClick = {
                env.repo.updatePoint(pointId, desc.trim(), photos.toList(), landCover)
                removed.forEach { File(env.repo.photoDir, it).delete() }
                env.bump()
                onBack()
            })
            OutlineButton("Delete point", onClick = { confirmDelete = true }, color = Palette.Danger)
            Text(
                "Point numbers are never reused or renumbered",
                fontSize = 12.sp,
                color = Palette.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete point ${point.pointNo}?") },
            text = { Text("The point and its photos will be removed from this session.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    discardUnsaved()
                    env.repo.deletePoint(pointId)
                    env.bump()
                    onBack()
                }) { Text("Delete", color = Palette.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    viewingPhoto?.let { name ->
        PhotoViewerDialog(File(env.repo.photoDir, name), onDismiss = { viewingPhoto = null })
    }
}

// ───────────────────────────── Export ─────────────────────────────

@Composable
fun ExportSelectScreen(env: AppEnv, preselect: Set<Long>, onBack: () -> Unit, onDone: (ExportResult) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessions = remember(env.version) { env.repo.sessions() }
    val groups = remember(sessions) { Export.groupByDay(sessions) }
    var selected by rememberSaveable(stateSaver = LongSetSaver) {
        mutableStateOf(
            // Default: everything from the newest day, since days are usually exported together.
            if (preselect.isNotEmpty()) preselect else groups.firstOrNull()?.second?.map { it.id }?.toSet() ?: emptySet()
        )
    }
    var csv by rememberSaveable { mutableStateOf(true) }
    var photosOn by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    if (sessions.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val data = remember(selected, env.version) { env.repo.sessionData(selected) }
    val pointCount = data.sumOf { it.points.size }
    val photoCount = data.sumOf { d -> d.points.sumOf { it.photoFiles.size } }

    Column(Modifier.fillMaxSize()) {
        BackBar("Export", onBack)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text("Choose sessions", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
            Text("Everything selected goes into one ZIP.", fontSize = 14.sp, color = Palette.Muted)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { (_: DayKey, list: List<SessionInfo>) ->
                item(key = "h${list.first().id}") {
                    val ids = list.map { it.id }.toSet()
                    val all = selected.containsAll(ids)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(dayLabel(list.first()).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.Muted)
                        TextButton(onClick = { selected = if (all) selected - ids else selected + ids }) {
                            Text(if (all) "Clear day" else "Select day", fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                        }
                    }
                }
                items(list, key = { it.id }) { s ->
                    val n = remember(env.version, s.id) { env.repo.pointCount(s.id) }
                    val on = s.id in selected
                    Card(onClick = { selected = if (on) selected - s.id else selected + s.id }) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = on,
                                onCheckedChange = { selected = if (it) selected + s.id else selected - s.id },
                                colors = CheckboxDefaults.colors(checkedColor = Palette.Ink, checkmarkColor = Palette.Bg),
                            )
                            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                                Text("${s.mob} · ${Naming.sessionTag(s.sessionNo)}", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Palette.Ink)
                                Text("${s.project} · $n points", fontSize = 13.sp, color = Palette.Muted)
                            }
                            if (s.lastExportedUtcMs != null) {
                                CheckIcon(Palette.Good, Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 14.dp, bottom = 8.dp)) {
                    Text("INCLUDE IN ZIP", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.Muted)
                    Spacer(Modifier.height(6.dp))
                    Card {
                        Column {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(csv, { csv = it }, colors = CheckboxDefaults.colors(checkedColor = Palette.Ink, checkmarkColor = Palette.Bg))
                                Text("CSV files", fontSize = 16.sp, color = Palette.Ink)
                            }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(photosOn, { photosOn = it }, colors = CheckboxDefaults.colors(checkedColor = Palette.Ink, checkmarkColor = Palette.Bg))
                                Text("Photos", fontSize = 16.sp, color = Palette.Ink)
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "${data.size} sessions · $pointCount points · $photoCount photos",
                fontSize = 14.sp,
                color = Palette.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = Palette.Danger, fontSize = 13.sp) }
            BigButton(
                if (busy) "Creating ZIP…" else "Create ZIP",
                enabled = !busy && selected.isNotEmpty() && (csv || photosOn),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val r = withContext(Dispatchers.IO) { Exporter.build(ctx, env.repo, selected, csv, photosOn) }
                            onDone(r)
                        } catch (e: Exception) {
                            error = "Export failed: ${e.message}"
                        } finally {
                            busy = false
                        }
                    }
                },
            )
            DangerButton(
                text = if (data.size == 1) "Delete selected session" else "Delete selected sessions",
                enabled = !busy && data.isNotEmpty(),
                onClick = { confirmDelete = true },
            )
        }
    }

    if (confirmDelete && data.isNotEmpty()) {
        val sessionCount = data.size
        val unexportedCount = data.count { it.session.lastExportedUtcMs == null && it.points.isNotEmpty() }
        val unexportedWarning = when {
            unexportedCount == 1 -> "Warning: 1 selected session has NOT been exported yet.\n\n"
            unexportedCount > 1 -> "Warning: $unexportedCount selected sessions have NOT been exported yet.\n\n"
            else -> ""
        }
        val sessionLabel = if (sessionCount == 1) "1 session" else "$sessionCount sessions"
        val pointLabel = if (pointCount == 1) "1 point" else "$pointCount points"
        val photoLabel = if (photoCount == 1) "1 photo" else "$photoCount photos"
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (sessionCount == 1) "Delete selected session?" else "Delete $sessionCount sessions?") },
            text = {
                Text(
                    unexportedWarning +
                        "This removes $sessionLabel ($pointLabel, $photoLabel) from this phone. Export first if you need them."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val toDelete = data.map { it.session.id }
                    for (id in toDelete) {
                        if (env.openSession == id) env.openSession = 0L
                        env.repo.deleteSession(id)
                    }
                    selected = emptySet()
                    error = null
                    env.bump()
                }) { Text("Delete", color = Palette.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ExportDoneScreen(env: AppEnv, result: ExportResult, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    fun recordExported() {
        env.repo.markExported(result.sessionIds, System.currentTimeMillis())
        env.bump()
    }

    // The system "save as" screen: pick Downloads (or any folder) and the file is written there.
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { Exporter.saveTo(ctx, result, uri) }
                    recordExported()
                    statusIsError = false
                    status = "Saved to the location you chose."
                } catch (e: Exception) {
                    statusIsError = true
                    status = "Could not save: ${e.message}"
                }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("ZIP created", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        Text(
            "${result.sessions} sessions · ${result.points} points · ${result.photos} photos",
            fontSize = 15.sp,
            color = Palette.Muted,
        )
        Spacer(Modifier.height(20.dp))
        Card {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(result.name, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Palette.Ink)
                Text(
                    "${"%.1f".format(Locale.ROOT, result.sizeBytes / 1_048_576.0)} MB · tap Save to phone to download it",
                    fontSize = 13.sp,
                    color = Palette.Muted,
                )
            }
        }
        if (result.missingPhotos.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                "${result.missingPhotos.size} photo file(s) were missing on the phone and are not in the ZIP.",
                color = Palette.Danger,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            status?.let {
                Text(
                    it,
                    fontSize = 13.sp,
                    color = if (statusIsError) Palette.Danger else Palette.Good,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BigButton("Save to phone (Downloads)", onClick = { save.launch(result.name) })
            OutlineButton("Share ZIP", onClick = {
                recordExported()
                ctx.startActivity(Exporter.shareIntent(ctx, result))
            })
            OutlineButton("Done", onClick = onDone)
        }
    }
}
