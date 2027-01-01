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

    /** RFC-4180 CSV line parser supporting quoted commas, escaped quotes, and `;` or `,`. */
    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString().trim())
        return result
    }

    fun importIntoRepo(context: Context, uri: Uri, repo: LocalRepository): Result<Int> {
        return try {
            val mime = context.contentResolver.getType(uri) ?: ""
            val name = uri.lastPathSegment?.lowercase() ?: ""
            val rows: List<List<String>> = if (name.endsWith(".xlsx") || mime.contains("spreadsheetml")) {
                extractXlsxRows(context, uri)
            } else {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: return Result.failure(RuntimeException("Gagal membaca file."))
                val rawLines = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { it.toList() }
                if (rawLines.isEmpty()) return Result.success(0)
                val header = rawLines.first()
                val delim = if (header.count { it == ';' } > header.count { it == ',' }) ';' else ','
                rawLines.filter { it.isNotBlank() }.map { parseCsvLine(it, delim) }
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
                    val amt = parseMoneyAmount(if (isFullExport) cols[3] else cols[4])
                    val fx = if (isFullExport) parseMoneyAmount(cols[4]).takeIf { it > 0.0 } ?: 1.0 else 1.0
                    val amtIdr = if (isFullExport) parseMoneyAmount(cols[5]).takeIf { it > 0.0 } ?: (amt * fx) else amt
                    val rawCat = if (isFullExport) cols[6] else ""
                    val acc = if (isFullExport) cols[7].ifBlank { "Belum Ditentukan" } else cols[2].ifBlank { "Belum Ditentukan" }
                    val rawItem = if (isFullExport) cols[8].ifBlank { ty } else cols[3].ifBlank { ty }
                    val (item, cat) = applyMerchantRules(repo, rawItem, rawCat, ty)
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
