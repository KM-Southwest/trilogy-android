package com.trilogy.workspace.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.trilogy.workspace.data.LocalRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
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

    fun exportHtml(
        context: Context,
        title: String,
        body: String,
        blocks: List<LocalRecord> = emptyList()
    ): Result<String> {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val escTitle = esc(title)
        val escBody = esc(body).replace("\n", "<br/>")
        val blocksHtml = buildString {
            blocks.forEach { b ->
                val (kind, raw) = CatatanBlockAdapter.extractBlockEffectiveTypeAndContent(b.data)
                when (kind) {
                    "table" -> {
                        val parsed = try { JSONObject(raw) } catch (_: Exception) { null }
                        val cellsArr = parsed?.optJSONArray("cells")
                        if (cellsArr != null && cellsArr.length() > 0) {
                            val grid = mutableListOf<List<String>>()
                            for (r in 0 until cellsArr.length()) {
                                val rArr = cellsArr.optJSONArray(r) ?: continue
                                grid.add(List(rArr.length()) { c -> rArr.optString(c, "") })
                            }
                            append("<table style='border-collapse:collapse;margin:14px 0;width:100%;'>")
                            grid.forEachIndexed { rIdx, row ->
                                append("<tr>")
                                row.forEach { cell ->
                                    val disp = if (cell.trim().startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(cell, grid) else cell
                                    val tag = if (rIdx == 0) "th" else "td"
                                    val bg = if (rIdx == 0) "background:#2a1922;" else ""
                                    append("<$tag style='border:1px solid #444;padding:6px;$bg'>${esc(disp)}</$tag>")
                                }
                                append("</tr>")
                            }
                            append("</table>")
                        }
                    }
                    "callout" -> append("<blockquote style='border-left:4px solid #FACC15;padding:8px 12px;background:#1e161f;'>${esc(raw).replace("\n", "<br/>")}</blockquote>")
                    "code" -> append("<pre style='background:#0c0a0d;padding:10px;border-radius:6px;overflow-x:auto;'><code>${esc(raw)}</code></pre>")
                    "pdf_note" -> append("<div style='padding:8px;border:1px solid #555;border-radius:6px;margin:8px 0;'>${esc(raw).replace("\n", "<br/>")}</div>")
                }
            }
        }
        val html = "<!DOCTYPE html><html lang=\"id\"><head><meta charset=\"utf-8\"/><title>$escTitle</title>" +
            "<style>body{font-family:sans-serif;max-width:760px;margin:24px auto;padding:16px;line-height:1.6;background:#120E14;color:#F4EEF1;}</style>" +
            "</head><body><h1>$escTitle</h1><div>$escBody</div>$blocksHtml</body></html>"
        return saveToDownloads(context, "Trilogy_${safeName(title)}_${LocalDate.now()}.html", "text/html", html.toByteArray(Charsets.UTF_8))
    }

    /**
     * Ekspor Markdown (.md) bersih termasuk heading, token checklist (☐ / ☑),
     * tabel Markdown (dengan evaluasi formula read-only), callout, dan blok kode.
     */
    fun exportMarkdown(
        context: Context,
        title: String,
        body: String,
        blocks: List<LocalRecord> = emptyList()
    ): Result<String> {
        val sb = StringBuilder()
        sb.append("# ").append(title.ifBlank { "Catatan" }).append("\n\n")
        sb.append(body.trimEnd()).append("\n")
        blocks.forEach { b ->
            val kind = b.data.optString("block_type", b.data.optString("type", "block"))
            val raw = b.data.optString("content", b.data.optString("data_json", ""))
            sb.append("\n")
            when (kind) {
                "table" -> {
                    val parsed = try { JSONObject(raw) } catch (_: Exception) { null }
                    val cellsArr = parsed?.optJSONArray("cells")
                    if (cellsArr != null && cellsArr.length() > 0) {
                        val grid = mutableListOf<List<String>>()
                        for (r in 0 until cellsArr.length()) {
                            val rArr = cellsArr.optJSONArray(r) ?: continue
                            val cols = mutableListOf<String>()
                            for (c in 0 until rArr.length()) cols.add(rArr.optString(c, ""))
                            grid.add(cols)
                        }
                        grid.forEachIndexed { rIdx, row ->
                            val line = row.joinToString(" | ") { cell ->
                                if (cell.trim().startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(cell, grid) else cell
                            }
                            sb.append("| ").append(line).append(" |\n")
                            if (rIdx == 0) {
                                sb.append("| ").append(row.joinToString(" | ") { "---" }).append(" |\n")
                            }
                        }
                    }
                }
                "callout" -> sb.append("> ").append(raw.replace("\n", "\n> ")).append("\n")
                "code" -> sb.append("```\n").append(raw).append("\n```\n")
                "ink", "pdf_ink" -> sb.append("_[Sketsa Ink tersimpan di Trilogy Workspace]_\n")
                else -> sb.append(raw).append("\n")
            }
        }
        return saveToDownloads(
            context,
            "Trilogy_${safeName(title)}_${LocalDate.now()}.md",
            "text/markdown",
            sb.toString().toByteArray(Charsets.UTF_8)
        )
    }

    fun exportPdf(context: Context, title: String, body: String): Result<String> =
        exportVisualPdf(context, title, body, emptyList())

    /**
     * Ekspor satu blok tabel menjadi file CSV (RFC-4180) dengan evaluasi formula read-only
     * tanpa mengubah token checklist ☐ / ☑ yang tersimpan.
     */
    fun exportTableCsv(context: Context, title: String, tableJson: String): Result<String> {
        return try {
            val parsed = JSONObject(tableJson)
            val cellsArr = parsed.optJSONArray("cells")
                ?: throw IllegalArgumentException("Data tabel kosong.")
            val grid = mutableListOf<List<String>>()
            for (r in 0 until cellsArr.length()) {
                val rArr = cellsArr.optJSONArray(r) ?: continue
                val cols = mutableListOf<String>()
                for (c in 0 until rArr.length()) cols.add(rArr.optString(c, ""))
                grid.add(cols)
            }
            val csv = grid.joinToString("\n") { row ->
                row.joinToString(",") { cell ->
                    val disp = if (cell.trim().startsWith("=")) {
                        CatatanFormulaEngine.evaluateCellDisplay(cell, grid)
                    } else cell
                    if (disp.contains(",") || disp.contains("\"") || disp.contains("\n")) {
                        "\"${disp.replace("\"", "\"\"")}\""
                    } else disp
                }
            }
            saveToDownloads(
                context,
                "Trilogy_${safeName(title)}_Tabel_${LocalDate.now()}.csv",
                "text/csv",
                csv.toByteArray(Charsets.UTF_8)
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Ekspor satu Notebook beserta grup (notes), halaman (pages), dan bloknya (page_blocks)
     * sebagai file JSON portabel (.trilogy_nb.json) ke folder Downloads.
     */
    fun exportNotebookBundle(
        context: Context,
        notebook: LocalRecord,
        notes: List<LocalRecord>,
        pages: List<LocalRecord>,
        blocks: List<LocalRecord>
    ): Result<String> {
        return try {
            val nbTitle = notebook.data.optString("title", notebook.data.optString("name", "Notebook"))
            val noteArr = JSONArray()
            notes.forEach { noteArr.put(JSONObject().put("sync_id", it.syncId).put("data", it.data)) }
            val pageArr = JSONArray()
            pages.forEach { pageArr.put(JSONObject().put("sync_id", it.syncId).put("data", it.data)) }
            val blockArr = JSONArray()
            blocks.forEach { blockArr.put(JSONObject().put("sync_id", it.syncId).put("data", it.data)) }
            val bundle = JSONObject()
                .put("format", "trilogy_notebook_v1")
                .put("exported_at", java.time.Instant.now().toString())
                .put("notebook", JSONObject().put("sync_id", notebook.syncId).put("data", notebook.data))
                .put("notes", noteArr)
                .put("pages", pageArr)
                .put("page_blocks", blockArr)
            saveToDownloads(
                context,
                "Trilogy_${safeName(nbTitle)}_${LocalDate.now()}.trilogy_nb.json",
                "application/json",
                bundle.toString(2).toByteArray(Charsets.UTF_8)
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Impor file backup notebook (.trilogy_nb.json) ke LocalRepository.
     * Mengembalikan jumlah total item (notebook + notes + pages + blocks) yang berhasil diimpor.
     */
    fun importNotebookBundle(
        rawJson: String,
        upsertFn: (table: String, syncId: String, data: JSONObject) -> Unit
    ): Result<Int> {
        return try {
            val root = JSONObject(rawJson)
            val fmt = root.optString("format", "")
            if (fmt != "trilogy_notebook_v1") {
                return Result.failure(IllegalArgumentException("Format file bukan backup notebook Trilogy (trilogy_notebook_v1)."))
            }
            var count = 0
            root.optJSONObject("notebook")?.let { nb ->
                val sid = nb.optString("sync_id", "").ifBlank { "nb-${java.util.UUID.randomUUID().toString().take(10)}" }
                val data = nb.optJSONObject("data") ?: JSONObject()
                upsertFn("notebooks", sid, data)
                count++
            }
            listOf("notes", "pages", "page_blocks").forEach { table ->
                val arr = root.optJSONArray(table) ?: return@forEach
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sid = o.optString("sync_id", "").ifBlank { "$table-${java.util.UUID.randomUUID().toString().take(10)}" }
                    val data = o.optJSONObject("data") ?: continue
                    upsertFn(table, sid, data)
                    count++
                }
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Ekspor PDF visual: merender judul, teks, heading, token checklist (☐ / ☑),
     * grid tabel (dengan evaluasi formula read-only), serta coretan ink langsung ke halaman PDF.
     */
    fun exportVisualPdf(
        context: Context,
        title: String,
        body: String,
        blocks: List<LocalRecord>
    ): Result<String> {
        return try {
            val doc = PdfDocument()
            val titlePaint = Paint().apply { color = Color.parseColor("#7E1E3A"); textSize = 18f; isFakeBoldText = true; isAntiAlias = true }
            val h1Paint = Paint().apply { color = Color.parseColor("#4A192C"); textSize = 13.5f; isFakeBoldText = true; isAntiAlias = true }
            val textPaint = Paint().apply { color = Color.parseColor("#222222"); textSize = 11f; isAntiAlias = true }
            val mutedPaint = Paint().apply { color = Color.parseColor("#666666"); textSize = 9.5f; isAntiAlias = true }
            val linePaint = Paint().apply { color = Color.parseColor("#CCCCCC"); strokeWidth = 0.8f; style = Paint.Style.STROKE }
            val hdrFillPaint = Paint().apply { color = Color.parseColor("#EFE5E8"); style = Paint.Style.FILL }

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
            var c = page.canvas
            var y = 56f

            fun newPageIfNeeded(requiredHeight: Float) {
                if (y + requiredHeight > 800f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                    c = page.canvas
                    y = 48f
                }
            }

            c.drawText(title.ifBlank { "Catatan" }, 40f, y, titlePaint)
            y += 10f
            c.drawLine(40f, y, 555f, y, linePaint)
            y += 20f

            fun drawWrappedText(rawLine: String, paint: Paint, lineH: Float) {
                val maxWidth = 515f
                if (rawLine.isEmpty()) {
                    newPageIfNeeded(lineH)
                    y += lineH
                    return
                }
                var start = 0
                while (start < rawLine.length) {
                    val count = paint.breakText(rawLine, start, rawLine.length, true, maxWidth, null)
                        .coerceAtLeast(1)
                    var end = start + count
                    if (end < rawLine.length) {
                        val lastSpace = rawLine.lastIndexOf(' ', end - 1)
                        if (lastSpace > start) end = lastSpace
                    }
                    val seg = rawLine.substring(start, end).trimEnd()
                    newPageIfNeeded(lineH)
                    c.drawText(seg, 40f, y, paint)
                    y += lineH
                    start = if (end < rawLine.length && rawLine[end] == ' ') end + 1 else end
                }
            }

            body.split("\n").forEach { rawLine ->
                if (rawLine.trimStart().startsWith("# ")) {
                    drawWrappedText(rawLine.trimStart().removePrefix("# "), h1Paint, 20f)
                } else {
                    drawWrappedText(rawLine, textPaint, 15f)
                }
            }

            blocks.forEach { b ->
                val kind = b.data.optString("block_type", b.data.optString("type", "block"))
                val raw = b.data.optString("content", b.data.optString("data_json", ""))
                y += 10f
                newPageIfNeeded(30f)
                c.drawText("[${kind.uppercase()}]", 40f, y, mutedPaint)
                y += 10f

                when (kind) {
                    "table" -> {
                        val parsed = try { JSONObject(raw) } catch (_: Exception) { null }
                        val cellsArr = parsed?.optJSONArray("cells")
                        if (cellsArr != null && cellsArr.length() > 0) {
                            val grid = mutableListOf<List<String>>()
                            for (r in 0 until cellsArr.length()) {
                                val rArr = cellsArr.optJSONArray(r) ?: continue
                                val cols = mutableListOf<String>()
                                for (col in 0 until rArr.length()) cols.add(rArr.optString(col, ""))
                                grid.add(cols)
                            }
                            val maxCols = (grid.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
                            val colW = (515f / maxCols).coerceAtMost(170f)
                            val rowH = 20f
                            grid.forEachIndexed { rIdx, row ->
                                newPageIfNeeded(rowH + 4f)
                                if (rIdx == 0) {
                                    c.drawRect(40f, y, 40f + colW * maxCols, y + rowH, hdrFillPaint)
                                }
                                row.forEachIndexed { colIdx, cellVal ->
                                    val disp = if (cellVal.trim().startsWith("=")) {
                                        CatatanFormulaEngine.evaluateCellDisplay(cellVal, grid)
                                    } else cellVal
                                    val x = 40f + colIdx * colW
                                    c.drawRect(x, y, x + colW, y + rowH, linePaint)
                                    val p = if (rIdx == 0) Paint(textPaint).apply { isFakeBoldText = true; textSize = 9.5f }
                                    else Paint(textPaint).apply { textSize = 9.5f }
                                    c.drawText(disp.take(22), x + 4f, y + 13.5f, p)
                                }
                                y += rowH
                            }
                        }
                    }
                    "ink", "pdf_ink" -> {
                        val arr = try { JSONArray(raw) } catch (_: Exception) { null }
                        if (arr != null && arr.length() > 0) {
                            val boxH = 140f
                            newPageIfNeeded(boxH + 8f)
                            val bgPaint = Paint().apply { color = Color.parseColor("#F9F7F8"); style = Paint.Style.FILL }
                            c.drawRect(40f, y, 555f, y + boxH, bgPaint)
                            c.drawRect(40f, y, 555f, y + boxH, linePaint)

                            var maxX = 1f
                            var maxY = 1f
                            for (i in 0 until arr.length()) {
                                val pts = arr.optJSONObject(i)?.optJSONArray("points") ?: continue
                                for (j in 0 until pts.length()) {
                                    val p = pts.optJSONArray(j) ?: continue
                                    maxX = maxOf(maxX, p.optDouble(0).toFloat())
                                    maxY = maxOf(maxY, p.optDouble(1).toFloat())
                                }
                            }
                            val scale = minOf(500f / maxX, (boxH - 16f) / maxY)
                            for (i in 0 until arr.length()) {
                                val o = arr.optJSONObject(i) ?: continue
                                val pts = o.optJSONArray("points") ?: continue
                                if (pts.length() < 2) continue
                                val tool = o.optString("tool", "pen")
                                val colStr = o.optString("color", "#7E1E3A")
                                val strokeCol = try { Color.parseColor(colStr) } catch (_: Exception) { Color.parseColor("#7E1E3A") }
                                val alphaF = o.optDouble("alpha", 1.0).toFloat().coerceIn(0.05f, 1f)
                                val strokePaint = Paint().apply {
                                    color = strokeCol
                                    alpha = (alphaF * 255).toInt()
                                    strokeWidth = (o.optDouble("width", 4.0).toFloat() * scale).coerceAtLeast(1.2f)
                                    style = Paint.Style.STROKE
                                    strokeCap = Paint.Cap.ROUND
                                    strokeJoin = Paint.Join.ROUND
                                    isAntiAlias = true
                                }
                                val p0 = pts.optJSONArray(0) ?: continue
                                val pLast = pts.optJSONArray(pts.length() - 1) ?: continue
                                val x0 = 48f + p0.optDouble(0).toFloat() * scale
                                val y0 = y + 8f + p0.optDouble(1).toFloat() * scale
                                val x1 = 48f + pLast.optDouble(0).toFloat() * scale
                                val y1 = y + 8f + pLast.optDouble(1).toFloat() * scale
                                when (tool) {
                                    "line" -> c.drawLine(x0, y0, x1, y1, strokePaint)
                                    "rect" -> c.drawRect(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1), strokePaint)
                                    "circle" -> c.drawOval(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1), strokePaint)
                                    "arrow" -> {
                                        c.drawLine(x0, y0, x1, y1, strokePaint)
                                        val ang = kotlin.math.atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                                        val hl = (10f * scale).coerceAtLeast(5f)
                                        c.drawLine(x1, y1, (x1 - hl * kotlin.math.cos(ang - 0.5)).toFloat(), (y1 - hl * kotlin.math.sin(ang - 0.5)).toFloat(), strokePaint)
                                        c.drawLine(x1, y1, (x1 - hl * kotlin.math.cos(ang + 0.5)).toFloat(), (y1 - hl * kotlin.math.sin(ang + 0.5)).toFloat(), strokePaint)
                                    }
                                    else -> {
                                        val path = Path()
                                        path.moveTo(x0, y0)
                                        for (j in 1 until pts.length()) {
                                            val pj = pts.optJSONArray(j) ?: continue
                                            path.lineTo(48f + pj.optDouble(0).toFloat() * scale, y + 8f + pj.optDouble(1).toFloat() * scale)
                                        }
                                        c.drawPath(path, strokePaint)
                                    }
                                }
                            }
                            y += boxH + 6f
                        }
                    }
                    else -> {
                        raw.split("\n").forEach { ln ->
                            ln.chunked(84).forEach { chunk ->
                                newPageIfNeeded(15f)
                                c.drawText(chunk, 40f, y, textPaint)
                                y += 14f
                            }
                        }
                    }
                }
            }

            doc.finishPage(page)
            val baos = ByteArrayOutputStream()
            doc.writeTo(baos)
            doc.close()
            saveToDownloads(context, "Trilogy_${safeName(title)}_${LocalDate.now()}.pdf", "application/pdf", baos.toByteArray())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
