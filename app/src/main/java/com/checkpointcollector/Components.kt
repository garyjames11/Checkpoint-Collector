package com.checkpointcollector

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioManager
import android.media.ExifInterface
import android.media.ToneGenerator
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.checkpointcollector.core.Countdown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

object Palette {
    var darkMode by mutableStateOf(false)

    val Bg: Color get() = if (darkMode) Color(0xFF101714) else Color(0xFFF5F4EF)
    val Ink: Color get() = if (darkMode) Color(0xFFF0F4F1) else Color(0xFF14201B)
    val Muted: Color get() = if (darkMode) Color(0xFF9EB0A6) else Color(0xFF4A5750)
    val Line: Color get() = if (darkMode) Color(0xFF2B3A33) else Color(0xFFCBCFC8)
    val Accent: Color get() = if (darkMode) Color(0xFFFF9636) else Color(0xFFFF8A1F)
    val AccentInk: Color = Color(0xFF14201B)
    val Card: Color get() = if (darkMode) Color(0xFF1A2520) else Color(0xFFFFFFFF)
    val ChipBg: Color get() = if (darkMode) Color(0xFF223029) else Color(0xFFEBECE6)
    val Danger: Color get() = if (darkMode) Color(0xFFEF5350) else Color(0xFFB3261E)
    val Good: Color get() = if (darkMode) Color(0xFF4ADE80) else Color(0xFF1F6B3A)
    val GoodBg: Color get() = if (darkMode) Color(0xFF143522) else Color(0xFFE3F4E9)
    val Warn: Color get() = if (darkMode) Color(0xFFFBBF24) else Color(0xFFB45309)
    val HeaderBg: Color get() = if (darkMode) Color(0xFF0A100D) else Color(0xFF14201B)
    val HeaderInk: Color = Color(0xFFF5F8F6)
    val HeaderMuted: Color = Color(0xFFB4C2BA)
    val HeaderLine: Color = Color(0xFF2B3A33)
}

val Mono = FontFamily.Monospace

/** Crisp tactile confirmation when tapping Collect. */
fun vibrateTap(ctx: Context) {
    try {
        val vib = ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        vib?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) { /* best effort */ }
}

/** Distinct double-pulse vibration when an occupation countdown finishes. */
fun vibrateDone(ctx: Context) {
    try {
        val vib = ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 320), -1))
    } catch (_: Exception) { /* best effort */ }
}

// ───────────────────────────── Vector Icons ─────────────────────────────

@Composable
fun BackArrowIcon(color: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(size.width * 0.65f, size.height * 0.18f)
            lineTo(size.width * 0.30f, size.height * 0.50f)
            lineTo(size.width * 0.65f, size.height * 0.82f)
        }
        drawPath(path, color = color, style = stroke)
    }
}

@Composable
fun CloseIcon(color: Color, modifier: Modifier = Modifier.size(14.dp)) {
    Canvas(modifier) {
        val w = 2.dp.toPx()
        val p = size.width * 0.22f
        drawLine(color, Offset(p, p), Offset(size.width - p, size.height - p), w, StrokeCap.Round)
        drawLine(color, Offset(size.width - p, p), Offset(p, size.height - p), w, StrokeCap.Round)
    }
}

@Composable
fun CameraIcon(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = 1.8.dp.toPx()
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bodyTop = size.height * 0.28f
        val bodyH = size.height * 0.58f
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.08f, bodyTop),
            size = Size(size.width * 0.84f, bodyH),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = stroke,
        )
        val bump = Path().apply {
            moveTo(size.width * 0.30f, bodyTop)
            lineTo(size.width * 0.37f, size.height * 0.14f)
            lineTo(size.width * 0.63f, size.height * 0.14f)
            lineTo(size.width * 0.70f, bodyTop)
        }
        drawPath(bump, color = color, style = stroke)
        drawCircle(
            color = color,
            radius = size.minDimension * 0.16f,
            center = Offset(size.width * 0.50f, bodyTop + bodyH * 0.52f),
            style = stroke,
        )
    }
}

@Composable
fun CheckIcon(color: Color, modifier: Modifier = Modifier.size(14.dp)) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.52f)
            lineTo(size.width * 0.40f, size.height * 0.76f)
            lineTo(size.width * 0.84f, size.height * 0.26f)
        }
        drawPath(path, color = color, style = stroke)
    }
}

@Composable
fun ThemeIcon(isDark: Boolean, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = 1.8.dp.toPx()
        val c = Offset(size.width / 2f, size.height / 2f)
        if (isDark) {
            // Sun icon (tap to switch to bright sunlight mode)
            val r = size.minDimension * 0.22f
            drawCircle(color, r, c, style = Stroke(w))
            val inner = size.minDimension * 0.34f
            val outer = size.minDimension * 0.46f
            for (i in 0 until 8) {
                val rad = Math.toRadians(i * 45.0)
                val cos = kotlin.math.cos(rad).toFloat()
                val sin = kotlin.math.sin(rad).toFloat()
                drawLine(
                    color,
                    Offset(c.x + cos * inner, c.y + sin * inner),
                    Offset(c.x + cos * outer, c.y + sin * outer),
                    w,
                    StrokeCap.Round,
                )
            }
        } else {
            // Crescent moon icon (tap to switch to low-light dark mode)
            val path = Path().apply {
                moveTo(size.width * 0.62f, size.height * 0.18f)
                cubicTo(
                    size.width * 0.30f, size.height * 0.20f,
                    size.width * 0.18f, size.height * 0.58f,
                    size.width * 0.42f, size.height * 0.78f,
                )
                cubicTo(
                    size.width * 0.62f, size.height * 0.92f,
                    size.width * 0.84f, size.height * 0.76f,
                    size.width * 0.82f, size.height * 0.62f,
                )
                cubicTo(
                    size.width * 0.58f, size.height * 0.68f,
                    size.width * 0.46f, size.height * 0.42f,
                    size.width * 0.62f, size.height * 0.18f,
                )
                close()
            }
            drawPath(path, color = color, style = Stroke(w, join = StrokeJoin.Round))
        }
    }
}

// ───────────────────────────── Core UI Controls ─────────────────────────────

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.Accent,
            contentColor = Palette.AccentInk,
            disabledContainerColor = Palette.Line,
            disabledContentColor = Palette.Muted,
        ),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Palette.Ink) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.Danger,
            contentColor = Color.White,
            disabledContainerColor = Palette.Line,
            disabledContentColor = Palette.Muted,
        ),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SmallLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.Muted)
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val base = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(Palette.Card)
        .border(1.dp, Palette.Line, RoundedCornerShape(14.dp))
    Box(if (onClick != null) base.clickable(onClick = onClick) else base) { content() }
}

@Composable
fun SelectablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentSelected: Boolean = false,
) {
    val bg = when {
        selected && accentSelected -> Palette.Accent
        selected -> Palette.Ink
        else -> Palette.ChipBg
    }
    val fg = when {
        selected && accentSelected -> Palette.AccentInk
        selected -> Palette.Bg
        else -> Palette.Ink
    }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) bg else Palette.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BackBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, modifier = Modifier.height(48.dp)) {
                BackArrowIcon(Palette.Ink)
                Spacer(Modifier.width(4.dp))
                Text("Back", fontSize = 16.sp, color = Palette.Ink, fontWeight = FontWeight.SemiBold)
            }
            Text(
                title,
                fontSize = 14.sp,
                color = Palette.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

// ───────────────────────────── EXIF-Aware Photos ─────────────────────────────

private fun decodeOrientedBitmap(file: File, sampleSize: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val raw = BitmapFactory.decodeFile(file.path, opts) ?: return null
    val orientation = try {
        ExifInterface(file.path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return raw
    }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw) raw.recycle()
    return rotated
}

/** EXIF-corrected photo thumbnail, decoded off the main thread, with optional tap-to-preview and remove. */
@Composable
fun Thumb(
    file: File,
    size: Dp,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val bmp: ImageBitmap? by produceState<ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            try {
                decodeOrientedBitmap(file, sampleSize = 6)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    }
    Box(Modifier.size(size)) {
        val shape = RoundedCornerShape(12.dp)
        val img = bmp
        val base = Modifier.size(size).clip(shape)
        val mod = if (onClick != null) base.clickable(onClick = onClick) else base
        if (img != null) {
            Image(
                img, contentDescription = "Photo ${file.name}",
                modifier = mod,
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(mod.background(Palette.Line))
        }
        if (onRemove != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(3.dp).size(24.dp).clip(CircleShape)
                    .background(Color(0xCC14201B)).clickable(onClick = onRemove)
                    .semantics { contentDescription = "Remove photo" },
                contentAlignment = Alignment.Center,
            ) { CloseIcon(Color.White, Modifier.size(11.dp)) }
        }
    }
}

/** Matching square dashed-border tile to capture a new photo. */
@Composable
fun PhotoAddTile(size: Dp, onClick: () -> Unit) {
    val borderColor = Palette.Muted
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Palette.Card)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Add photo" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 1.5.dp.toPx()
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(w / 2f, w / 2f),
                size = Size(this.size.width - w, this.size.height - w),
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(
                    width = w,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                ),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CameraIcon(Palette.Ink, Modifier.size(22.dp))
            Text("Photo", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
        }
    }
}

/** Full-screen EXIF-corrected preview so field crews can verify photo clarity before moving on. */
@Composable
fun PhotoViewerDialog(file: File, onDismiss: () -> Unit) {
    val bmp: ImageBitmap? by produceState<ImageBitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            try {
                decodeOrientedBitmap(file, sampleSize = 2)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xF00A100D)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    file.name,
                    color = Color(0xFFC9D1CC),
                    fontFamily = Mono,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF223029))
                        .clickable(onClick = onDismiss)
                        .semantics { contentDescription = "Close preview" },
                    contentAlignment = Alignment.Center,
                ) { CloseIcon(Color.White, Modifier.size(16.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                val img = bmp
                if (img != null) {
                    Image(
                        img,
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Text("Loading photo…", color = Color(0xFFC9D1CC), fontSize = 14.sp)
                }
            }
        }
    }
}

// ───────────────────────────── Countdown Popup ─────────────────────────────

/**
 * Countdown popup. Starts as soon as it is shown, stays awake across the occupation window,
 * beeps and double-vibrates at 0, then calls [onDone] with the actual monotonic elapsed ms.
 * Includes a two-step Cancel action so an accidental tap or bumped pole can discard the point.
 */
@Composable
fun TimerDialog(totalSec: Int, pointNo: Int, onCancel: () -> Unit, onDone: (elapsedMs: Long) -> Unit) {
    val ctx = LocalContext.current
    val startMs = rememberSaveable { SystemClock.elapsedRealtime() }
    var elapsedMs by remember { mutableLongStateOf((SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(startMs, totalSec) {
        while (elapsedMs < totalSec * 1000L) {
            delay(50)
            elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
        }
        val finalElapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(totalSec * 1000L)
        vibrateDone(ctx)
        var tone: ToneGenerator? = null
        try {
            tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            delay(700)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            /* best effort */
        } finally {
            tone?.release()
        }
        onDone(finalElapsed)
    }

    val secondsLeft = Countdown.remainingSeconds(totalSec, elapsedMs)
    val fraction = Countdown.fractionRemaining(totalSec, elapsedMs)

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        // Keep the dialog's own window awake for the full countdown.
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val prev = dialogView.keepScreenOn
            dialogView.keepScreenOn = true
            onDispose { dialogView.keepScreenOn = prev }
        }

        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(Palette.HeaderBg).padding(28.dp)
                .semantics { contentDescription = "$secondsLeft seconds remaining" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Point ${pointNo.toString().padStart(2, '0')} · Hold steady",
                color = Palette.HeaderMuted,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(200.dp)) {
                    val w = 12.dp.toPx()
                    val inset = w / 2
                    val arcSize = Size(size.width - w, size.height - w)
                    val topLeft = Offset(inset, inset)
                    drawArc(Color(0xFF2E3B34), 0f, 360f, false, topLeft, arcSize, style = Stroke(w))
                    drawArc(
                        Palette.Accent, -90f, 360f * fraction, false, topLeft, arcSize,
                        style = Stroke(w, cap = StrokeCap.Round),
                    )
                }
                Text(
                    secondsLeft.toString(),
                    color = Palette.HeaderInk,
                    fontSize = 80.sp,
                    fontFamily = Mono,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!confirmCancel) {
                TextButton(onClick = { confirmCancel = true }) {
                    Text("Cancel", color = Palette.HeaderMuted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Discard point $pointNo?", color = Palette.HeaderInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = { confirmCancel = false }) {
                            Text("Keep going", color = Palette.HeaderMuted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = onCancel) {
                            Text("Discard", color = Palette.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
