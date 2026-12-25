package com.example.docscan.core.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object PdfShare {

    fun share(context: Context, pdfPath: String, title: String) {
        val uri = exportUri(context, pdfPath, title)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun view(context: Context, pdfPath: String, title: String): Boolean {
        val uri = exportUri(context, pdfPath, title)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    private fun exportUri(context: Context, pdfPath: String, title: String): Uri {
        val exports = File(context.cacheDir, "exports").apply { mkdirs() }
        val named = File(exports, "${sanitize(title)}.pdf")
        File(pdfPath).copyTo(named, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", named)
    }

    internal fun sanitize(title: String): String =
        title.replace(Regex("[^\\p{L}\\p{M}\\p{N} _-]+"), "_")
            .trim()
            .take(80)
            .ifEmpty { "document" }
}
