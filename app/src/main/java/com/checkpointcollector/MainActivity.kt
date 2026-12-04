package com.checkpointcollector

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data class Collect(val sessionId: Long) : Screen
    data class Session(val sessionId: Long) : Screen
    data class Edit(val pointId: Long, val sessionId: Long) : Screen
    data class ExportSelect(val preselect: Set<Long>, val from: Screen) : Screen
    data class ExportDone(val result: ExportResult) : Screen
}

private val ScreenSaver = listSaver<Screen, Any>(
    save = { s ->
        when (s) {
            Screen.Home -> listOf("Home")
            is Screen.Collect -> listOf("Collect", s.sessionId)
            is Screen.Session -> listOf("Session", s.sessionId)
            is Screen.Edit -> listOf("Edit", s.pointId, s.sessionId)
            is Screen.ExportSelect -> listOf(
                "ExportSelect",
                s.preselect.toLongArray(),
                (s.from as? Screen.Session)?.sessionId ?: 0L,
            )
            is Screen.ExportDone -> listOf(
                "ExportDone",
                s.result.zipFile.absolutePath,
                s.result.sessions,
                s.result.points,
                s.result.photos,
                ArrayList(s.result.missingPhotos),
                s.result.sessionIds.toLongArray(),
            )
        }
    },
    restore = { list ->
        when (list[0] as String) {
            "Collect" -> Screen.Collect(list[1] as Long)
            "Session" -> Screen.Session(list[1] as Long)
            "Edit" -> Screen.Edit(list[1] as Long, list[2] as Long)
            "ExportSelect" -> {
                val preselect = (list[1] as LongArray).toSet()
                val fromId = list[2] as Long
                Screen.ExportSelect(preselect, if (fromId != 0L) Screen.Session(fromId) else Screen.Home)
            }
            "ExportDone" -> Screen.ExportDone(
                ExportResult(
                    zipFile = File(list[1] as String),
                    sessions = list[2] as Int,
                    points = list[3] as Int,
                    photos = list[4] as Int,
                    missingPhotos = (list[5] as List<*>).filterIsInstance<String>(),
                    sessionIds = (list.getOrNull(6) as? LongArray)?.toList() ?: emptyList(),
                )
            )
            else -> Screen.Home
        }
    },
)

class MainActivity : ComponentActivity() {
    private lateinit var env: AppEnv

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the screen on while the app is in front: it is used in the field.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        env = AppEnv(applicationContext)
        setContent {
            val colors = if (env.darkTheme) {
                darkColorScheme(
                    primary = Palette.Accent, onPrimary = Color(0xFF14201B),
                    background = Palette.Bg, surface = Palette.Card, onSurface = Palette.Ink,
                )
            } else {
                lightColorScheme(
                    primary = Palette.Ink, onPrimary = Color.White,
                    background = Palette.Bg, surface = Palette.Bg, onSurface = Palette.Ink,
                )
            }
            MaterialTheme(colorScheme = colors) { App(env) }
        }
    }

    override fun onStart() {
        super.onStart()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            env.gnss.start()
        }
    }

    override fun onStop() {
        env.gnss.stop()
        super.onStop()
    }

    override fun onDestroy() {
        env.gnss.stop()
        super.onDestroy()
    }
}

@Composable
fun App(env: AppEnv) {
    val ctx = LocalContext.current

    // On Android 12+, requesting ACCESS_FINE_LOCATION must also request ACCESS_COARSE_LOCATION.
    var locationNotice by rememberSaveable { mutableStateOf<String?>(null) }
    val locationPerms = remember {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val fine = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        when {
            fine -> {
                locationNotice = null
                env.gnss.start()
            }
            coarse -> {
                locationNotice = "Approximate location only — tap to enable Precise location for GNSS timestamps."
            }
            else -> {
                locationNotice = "Location permission needed for GNSS timestamps — tap to grant."
            }
        }
    }
    LaunchedEffect(Unit) {
        val hasFine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        when {
            hasFine -> {
                locationNotice = null
                env.gnss.start()
            }
            hasCoarse -> {
                locationNotice = "Approximate location only — tap to enable Precise location for GNSS timestamps."
                permission.launch(locationPerms)
            }
            else -> permission.launch(locationPerms)
        }
    }

    // Reopen where the user left off (also after a crash): back into the Collect screen.
    var screen: Screen by rememberSaveable(stateSaver = ScreenSaver) {
        val open = env.openSession
        mutableStateOf(if (open != 0L && env.repo.session(open) != null) Screen.Collect(open) else Screen.Home)
    }

    fun goHome() {
        env.openSession = 0L
        screen = Screen.Home
    }

    val s = screen
    BackHandler(enabled = s !is Screen.Home) {
        when (s) {
            is Screen.Collect -> goHome()
            is Screen.Session -> screen = Screen.Home
            is Screen.Edit -> screen = Screen.Session(s.sessionId)
            is Screen.ExportSelect -> screen = s.from
            is Screen.ExportDone -> goHome()
            Screen.Home -> {}
        }
    }

    Column(Modifier.fillMaxSize().background(Palette.Bg).statusBarsPadding().navigationBarsPadding()) {
        val notice = locationNotice
        if (notice != null && env.gnss.fix == null) {
            Text(
                text = notice,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Palette.Danger)
                    .clickable { permission.launch(locationPerms) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        when (s) {
            Screen.Home -> HomeScreen(
                env,
                onStart = { id -> env.openSession = id; screen = Screen.Collect(id) },
                onOpen = { id -> screen = Screen.Session(id) },
                onExport = { screen = Screen.ExportSelect(emptySet(), Screen.Home) },
            )
            is Screen.Collect -> CollectScreen(
                env, s.sessionId,
                onHome = { goHome() },
                onList = { screen = Screen.Session(s.sessionId) },
            )
            is Screen.Session -> SessionScreen(
                env, s.sessionId,
                onBack = { screen = Screen.Home },
                onEdit = { pid -> screen = Screen.Edit(pid, s.sessionId) },
                onCollect = { env.openSession = s.sessionId; screen = Screen.Collect(s.sessionId) },
                onExport = { screen = Screen.ExportSelect(setOf(s.sessionId), s) },
            )
            is Screen.Edit -> EditScreen(env, s.pointId, onBack = { screen = Screen.Session(s.sessionId) })
            is Screen.ExportSelect -> ExportSelectScreen(
                env, s.preselect,
                onBack = { screen = s.from },
                onDone = { r -> screen = Screen.ExportDone(r) },
            )
            is Screen.ExportDone -> ExportDoneScreen(env, s.result, onDone = { goHome() })
        }
    }
}
