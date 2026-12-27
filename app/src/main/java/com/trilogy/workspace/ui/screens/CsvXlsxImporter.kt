package com.trilogy.workspace.ui.screens

import android.content.Context
import android.net.Uri
import com.trilogy.workspace.data.LocalRepository
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Impor transaksi dari file `.csv` atau `.xlsx` (OOXML) langsung ke `LocalRepository`.
 */
object CsvXlsxImporter {
    private fun extractXlsxRows(context: Context, uri: Uri): List<List<String>> {
        val stream = context.contentResolver.openInputStream(uri) ?: return emptyList()
        var sheetXml = ""
        val sharedStrings = mutableListOf<String>()
        ZipInputStream(stream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "xl/worksheets/sheet1.xml") {
                    sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                } else if (entry.name == "xl/sharedStrings.xml") {
                    val ssXml = zis.readBytes().toString(Charsets.UTF_8)
                    Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(ssXml).forEach {
                        sharedStrings.add(unescapeXml(it.groupValues[1]))
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (sheetXml.isEmpty()) return emptyList()
        val rows = mutableListOf<List<String>>()
        val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex("<c[^>]*?(t=\"([^\"]+)\")?[^>]*>(.*?)</c>", RegexOption.DOT_MATCHES_ALL)
        rowRegex.findAll(sheetXml).forEach { rm ->
            val cols = mutableListOf<String>()
            cellRegex.findAll(rm.groupValues[1]).forEach { cm ->
                val cType = cm.groupValues[2]
                val body = cm.groupValues[3]
                val value = when (cType) {
                    "inlineStr" -> Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1)?.let { unescapeXml(it) } ?: ""
                    "s" -> {
                        val idx = Regex("<v>(.*?)</v>").find(body)?.groupValues?.get(1)?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    else -> Regex("<v>(.*?)</v>").find(body)?.groupValues?.get(1) ?: ""
                }
                cols.add(value)
            }
            if (cols.isNotEmpty()) rows.add(cols)
        }
        return rows
    }

    private fun unescapeXml(s: String): String = s
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    fun importIntoRepo(context: Context, uri: Uri, repo: LocalRepository): Result<Int> {
        return try {
            val mime = context.contentResolver.getType(uri) ?: ""
            val name = uri.lastPathSegment?.lowercase() ?: ""
            val rows: List<List<String>> = if (name.endsWith(".xlsx") || mime.contains("spreadsheetml")) {
                extractXlsxRows(context, uri)
            } else {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: return Result.failure(RuntimeException("Gagal membaca file."))
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                    lines.map { line -> line.split(",").map { it.trim().trim('"') } }.toList()
                }
            }
            if (rows.size < 2) return Result.success(0)
            var imported = 0
            val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
            rows.drop(1).forEach { cols ->
                if (cols.size >= 5) {
                    val isFullExport = cols.size >= 9
                    val dt = cols[0].ifBlank { nowStr }
                    val ty = cols[1].lowercase().let { if (it in listOf("income", "expense", "transfer")) it else "expense" }
                    val currency = if (isFullExport) cols[2].ifBlank { "Rp" } else "Rp"
                    val amt = (if (isFullExport) cols[3] else cols[4]).replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                    val fx = if (isFullExport) cols[4].toDoubleOrNull() ?: 1.0 else 1.0
                    val amtIdr = if (isFullExport) cols[5].toDoubleOrNull() ?: (amt * fx) else amt
                    val cat = if (isFullExport) cols[6] else ""
                    val acc = if (isFullExport) cols[7].ifBlank { "Belum Ditentukan" } else cols[2].ifBlank { "Belum Ditentukan" }
                    val item = if (isFullExport) cols[8].ifBlank { ty } else cols[3].ifBlank { ty }
                    val notes = if (isFullExport && cols.size > 9) cols[9] else ""
                    if (amtIdr > 0.0) {
                        val sid = "tx-imp-${UUID.randomUUID().toString().take(10)}"
                        val obj = JSONObject()
                            .put("tx_type", ty)
                            .put("currency", currency)
                            .put("amount", amt)
                            .put("fx_rate", fx)
                            .put("amount_idr", amtIdr)
                            .put("category_name", cat)
                            .put("account_name", acc)
                            .put("item_name", item)
                            .put("notes", notes)
                            .put("occurred_at", dt)
                            .put("created_at", nowStr)
                        repo.upsertLocalEdit("keuangan", "transactions", sid, obj)
                        imported++
                    }
                }
            }
            Result.success(imported)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
