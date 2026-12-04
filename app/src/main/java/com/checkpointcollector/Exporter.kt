package com.checkpointcollector

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.checkpointcollector.core.Export
import com.checkpointcollector.core.Naming
import java.io.File
import java.io.FileOutputStream

class ExportResult(
    val zipFile: File,
    val sessions: Int,
    val points: Int,
    val photos: Int,
    val missingPhotos: List<String>,
    val sessionIds: List<Long>,
) {
    val name: String get() = zipFile.name
    val sizeBytes: Long get() = zipFile.length()
}

object Exporter {
    private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L

    /** Builds one ZIP (csv/ and photos/ folders) in a unique cache subdirectory so active shares are never broken. */
    fun build(
        ctx: Context,
        repo: Repo,
        sessionIds: Collection<Long>,
        includeCsv: Boolean,
        includePhotos: Boolean,
    ): ExportResult {
        val data = repo.sessionData(sessionIds)
        require(data.isNotEmpty()) { "No sessions selected" }

        val plan = Export.plan(data, includeCsv, includePhotos) { name ->
            val f = File(repo.photoDir, name)
            if (f.isFile) ({ f.inputStream() }) else null
        }

        val root = File(ctx.cacheDir, "exports").also { it.mkdirs() }
        val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
        root.listFiles()?.forEach { child ->
            if (child.lastModified() < cutoff) child.deleteRecursively()
        }

        val runDir = File(root, System.currentTimeMillis().toString()).also { it.mkdirs() }
        val zip = File(runDir, Naming.zipName(data.map { it.session }) + ".zip")
        FileOutputStream(zip).use { Export.write(it, plan.entries) }

        return ExportResult(
            zipFile = zip,
            sessions = data.size,
            points = data.sumOf { it.points.size },
            photos = plan.entries.count { it.path.startsWith("photos/") },
            missingPhotos = plan.missingPhotos,
            sessionIds = data.map { it.session.id },
        )
    }

    /** Copies the ZIP to a location the user picked in the system "save as" screen. */
    fun saveTo(ctx: Context, r: ExportResult, dest: Uri) {
        val out = ctx.contentResolver.openOutputStream(dest)
            ?: throw java.io.IOException("Could not open the chosen location")
        out.use { o -> r.zipFile.inputStream().use { it.copyTo(o) } }
    }

    fun shareIntent(ctx: Context, r: ExportResult): Intent {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", r.zipFile)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share export")
    }
}
