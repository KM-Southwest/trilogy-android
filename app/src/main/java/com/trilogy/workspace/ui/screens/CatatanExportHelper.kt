package com.trilogy.workspace.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

object CatatanExportHelper {
    private fun saveToDownloads(context: Context, fileName: String, mime: String, bytes: ByteArray): Result<String> {
        return try {
            val loc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal membuat file di Downloads.")
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                "Downloads/$fileName"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val target = File(dir, fileName)
                FileOutputStream(target).use { it.write(bytes) }
                target.absolutePath
            }
            Result.success(loc)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun safeName(title: String): String =
        title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32).ifBlank { "Catatan" }

    fun exportHtml(context: Context, title: String, body: String): Result<String> {
        val escTitle = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val escBody = body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br/>")
        val html = "<!DOCTYPE html><html lang=\"id\"><head><meta charset=\"utf-8\"/><title>$escTitle</title>" +
            "<style>body{font-family:sans-serif;max-width:760px;margin:24px auto;padding:16px;line-height:1.6;background:#120E14;color:#F4EEF1;}</style>" +
            "</head><body><h1>$escTitle</h1><div>$escBody</div></body></html>"
        return saveToDownloads(context, "Trilogy_${safeName(title)}_${LocalDate.now()}.html", "text/html", html.toByteArray(Charsets.UTF_8))
    }

    fun exportPdf(context: Context, title: String, body: String): Result<String> {
        return try {
            val doc = PdfDocument()
            val titlePaint = Paint().apply { color = Color.parseColor("#7E1E3A"); textSize = 18f; isFakeBoldText = true; isAntiAlias = true }
            val textPaint = Paint().apply { color = Color.parseColor("#222222"); textSize = 11f; isAntiAlias = true }
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
            var c = page.canvas
            var y = 56f
            c.drawText(title.ifBlank { "Catatan" }, 40f, y, titlePaint)
            y += 28f
            body.split("\n").forEach { rawLine ->
                val chunks = if (rawLine.isEmpty()) listOf("") else rawLine.chunked(82)
                chunks.forEach { chunk ->
                    if (y > 800f) {
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                        c = page.canvas
                        y = 48f
                    }
                    c.drawText(chunk, 40f, y, textPaint)
                    y += 16f
                }
            }
            doc.finishPage(page)
            val baos = java.io.ByteArrayOutputStream()
            doc.writeTo(baos)
            doc.close()
            saveToDownloads(context, "Trilogy_${safeName(title)}_${LocalDate.now()}.pdf", "application/pdf", baos.toByteArray())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
