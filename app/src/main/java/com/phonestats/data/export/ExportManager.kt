package com.phonestats.data.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets

data class ExportPayload(
    val suggestedFileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

class ExportManager(private val context: Context) {
    suspend fun writeToUri(uri: Uri, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Unable to open destination URI for writing")
        }
    }

    suspend fun createShareIntent(payload: ExportPayload): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            // Prune stale temporary exports older than 24h.
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000L
            exportDir.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff) file.delete()
            }

            val file = File(exportDir, payload.suggestedFileName)
            file.writeBytes(payload.bytes)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            Intent(Intent.ACTION_SEND).apply {
                type = payload.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun toPayload(
        baseName: String,
        formats: List<ExportFormat>,
        singleCsvContent: String?,
        zipBytes: ByteArray?
    ): ExportPayload {
        return if (formats.size == 1 && singleCsvContent != null) {
            ExportPayload(
                suggestedFileName = "${baseName}_${formats.first().suffix}.csv",
                mimeType = "text/csv",
                bytes = singleCsvContent.toByteArray(StandardCharsets.UTF_8)
            )
        } else {
            ExportPayload(
                suggestedFileName = "${baseName}.zip",
                mimeType = "application/zip",
                bytes = zipBytes ?: ByteArray(0)
            )
        }
    }
}
