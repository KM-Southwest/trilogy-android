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
 * Ekspor Laporan Summary Keuangan Multi-Halaman ke PDF asli (`PdfDocument`).
 * Otomatis membuat halaman baru saat baris melebihi batas halaman A4.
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
        txRows: List<Pair<String, String>> = emptyList(),
    ): Result<String> {
        return try {
            val doc = PdfDocument()
            val headerPaint = Paint().apply { color = Color.parseColor("#7E1E3A") }
            val titlePaint = Paint().apply { color = Color.WHITE; textSize = 19f; isFakeBoldText = true; isAntiAlias = true }
            val subPaint = Paint().apply { color = Color.parseColor("#F4EEF1"); textSize = 10.5f; isAntiAlias = true }
            val sectionPaint = Paint().apply { color = Color.parseColor("#7E1E3A"); textSize = 13f; isFakeBoldText = true; isAntiAlias = true }
            val labelPaint = Paint().apply { color = Color.parseColor("#222222"); textSize = 10.5f; isAntiAlias = true }
            val valuePaint = Paint().apply { color = Color.parseColor("#111111"); textSize = 10.5f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
            val linePaint = Paint().apply { color = Color.parseColor("#DDDDDD"); strokeWidth = 1f }
            val footerPaint = Paint().apply { color = Color.parseColor("#777777"); textSize = 9f; textAlign = Paint.Align.CENTER; isAntiAlias = true }

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
            var c: Canvas = page.canvas
            var y = 0f

            fun drawHeader(subtitle: String) {
                c.drawRect(0f, 0f, 595f, 84f, headerPaint)
                c.drawText("TRILOGY WORKSPACE — RISE WITH PURPOSE", 36f, 36f, titlePaint)
                c.drawText(subtitle, 36f, 60f, subPaint)
                y = 114f
            }

            fun nextPage(subtitle: String) {
                c.drawText("Halaman $pageNum · Trilogy Workspace", 297.5f, 822f, footerPaint)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                c = page.canvas
                drawHeader(subtitle)
            }

            fun ensureSpace(needed: Float, subtitle: String) {
                if (y + needed > 795f) nextPage(subtitle)
            }

            fun section(title: String, subtitle: String) {
                ensureSpace(44f, subtitle)
                c.drawText(title, 40f, y, sectionPaint)
                y += 8f
                c.drawLine(40f, y, 555f, y, linePaint)
                y += 18f
            }

            fun row(lbl: String, valStr: String, subtitle: String) {
                ensureSpace(20f, subtitle)
                c.drawText(lbl.take(58), 40f, y, labelPaint)
                c.drawText(valStr, 555f, y, valuePaint)
                y += 17f
            }

            val p1Sub = "Laporan Summary Keuangan · Periode: $periodLabel · Dicetak: ${LocalDate.now()}"
            drawHeader(p1Sub)

            section("Ringkasan Utama", p1Sub)
            row("Total Pemasukan", income, p1Sub)
            row("Total Pengeluaran", expense, p1Sub)
            row("Arus Kas Bersih", netFlow, p1Sub)
            row("Kekayaan Bersih (Net Worth)", netWorth, p1Sub)
            row("Rata-rata Pengeluaran / Hari Aktif", avgDaily, p1Sub)
            row("Proyeksi Pengeluaran / Bulan (30 hr)", avgMonthly, p1Sub)

            y += 14f
            section("Breakdown per Kategori", p1Sub)
            categories.forEach { (k, v) -> row(k, v, p1Sub) }

            y += 14f
            section("Top Pengeluaran Terbesar", p1Sub)
            topItems.forEach { (k, v) -> row(k, v, p1Sub) }

            if (txRows.isNotEmpty()) {
                val txSub = "Lampiran Rincian Transaksi · Periode: $periodLabel"
                nextPage(txSub)
                section("Rincian Transaksi (${txRows.size} baris)", txSub)
                txRows.forEach { (k, v) -> row(k, v, txSub) }
            }

            c.drawText("Halaman $pageNum · Trilogy Workspace", 297.5f, 822f, footerPaint)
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
                "Downloads/$fileName ($pageNum hal)"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val target = File(dir, fileName)
                FileOutputStream(target).use { out -> doc.writeTo(out) }
                "${target.absolutePath} ($pageNum hal)"
            }
            doc.close()
            Result.success(savedLocation)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
