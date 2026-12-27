package com.trilogy.workspace.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Ekspor Laporan Summary Keuangan ke file PDF asli memakai `android.graphics.pdf.PdfDocument`.
 * Disimpan langsung ke folder `Downloads/Trilogy_Summary_<tanggal>.pdf` (Android 10+)
 * atau app Documents folder (Android 8–9) tanpa butuh FileProvider / izin storage tambahan.
 */
object SummaryPdfHelper {
    fun exportSummaryPdf(
        context: Context,
        periodLabel: String,
        income: String,
        expense: String,
        netFlow: String,
        netWorth: String,
        avgDaily: String,
        avgMonthly: String,
        categories: List<Pair<String, String>>,
        topItems: List<Pair<String, String>>,
    ): Result<String> {
        return try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 portrait (pt)
            val page = doc.startPage(pageInfo)
            val c: Canvas = page.canvas

            val headerPaint = Paint().apply { color = Color.parseColor("#7E1E3A") }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 20f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val subPaint = Paint().apply {
                color = Color.parseColor("#F4EEF1")
                textSize = 11f
                isAntiAlias = true
            }
            val sectionPaint = Paint().apply {
                color = Color.parseColor("#7E1E3A")
                textSize = 13f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val labelPaint = Paint().apply {
                color = Color.parseColor("#222222")
                textSize = 11f
                isAntiAlias = true
            }
            val valuePaint = Paint().apply {
                color = Color.parseColor("#111111")
                textSize = 11f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
                isAntiAlias = true
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#DDDDDD")
                strokeWidth = 1f
            }

            // Header bar
            c.drawRect(0f, 0f, 595f, 92f, headerPaint)
            c.drawText("TRILOGY WORKSPACE — RISE WITH PURPOSE", 36f, 40f, titlePaint)
            c.drawText("Laporan Summary Keuangan · Periode: $periodLabel · Dicetak: ${LocalDate.now()}", 36f, 66f, subPaint)

            var y = 128f
            fun row(lbl: String, valStr: String) {
                if (y > 790f) return
                c.drawText(lbl, 40f, y, labelPaint)
                c.drawText(valStr, 555f, y, valuePaint)
                y += 18f
            }

            c.drawText("Ringkasan Utama", 40f, y, sectionPaint)
            y += 10f
            c.drawLine(40f, y, 555f, y, linePaint)
            y += 18f
            row("Total Pemasukan", income)
            row("Total Pengeluaran", expense)
            row("Arus Kas Bersih", netFlow)
            row("Kekayaan Bersih (Net Worth)", netWorth)
            row("Rata-rata Pengeluaran / Hari Aktif", avgDaily)
            row("Proyeksi Pengeluaran / Bulan (30 hr)", avgMonthly)

            y += 16f
            c.drawText("Breakdown per Kategori", 40f, y, sectionPaint)
            y += 10f
            c.drawLine(40f, y, 555f, y, linePaint)
            y += 18f
            categories.take(12).forEach { (k, v) -> row(k, v) }

            y += 16f
            c.drawText("Top Pengeluaran Terbesar", 40f, y, sectionPaint)
            y += 10f
            c.drawLine(40f, y, 555f, y, linePaint)
            y += 18f
            topItems.take(10).forEach { (k, v) -> row(k, v) }

            doc.finishPage(page)

            val fileName = "Trilogy_Summary_${LocalDate.now()}.pdf"
            val savedLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal membuat file di Downloads.")
                context.contentResolver.openOutputStream(uri)?.use { out -> doc.writeTo(out) }
                "Downloads/$fileName"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val target = File(dir, fileName)
                FileOutputStream(target).use { out -> doc.writeTo(out) }
                target.absolutePath
            }
            doc.close()
            Result.success(savedLocation)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
