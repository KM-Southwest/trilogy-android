package com.trilogy.workspace.ui.screens

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.trilogy.workspace.data.LocalRecord
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Ekspor file Excel `.xlsx` asli (OOXML) menggunakan `ZipOutputStream` bawaan JVM/Android.
 * Tanpa dependency berat (Apache POI), tetap terbuka rapi di Microsoft Excel & Google Sheets.
 */
object SummaryXlsxHelper {
    private fun escXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun colLetter(idx: Int): String {
        var n = idx + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun buildSheetXml(rows: List<List<Any>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${colLetter(cIdx)}$rNum"
                when (cell) {
                    is Number -> sb.append("""<c r="$ref"><v>$cell</v></c>""")
                    else -> sb.append("""<c r="$ref" t="inlineStr"><is><t>${escXml(cell.toString())}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    fun exportTransactionsXlsx(context: Context, txs: List<LocalRecord>): Result<String> {
        return try {
            val rows = mutableListOf<List<Any>>(
                listOf("Tanggal", "Tipe", "Mata Uang", "Nominal Asal", "Kurs ke Rp", "Nominal (IDR)", "Kategori", "Akun", "Item", "Catatan")
            )
            txs.forEach { r ->
                val d = r.data
                rows.add(
                    listOf(
                        d.optString("occurred_at", r.updatedAt).take(19),
                        d.optString("tx_type", ""),
                        d.optString("currency", "Rp"),
                        d.optDouble("amount", 0.0),
                        d.optDouble("fx_rate", 1.0),
                        d.optDouble("amount_idr", d.optDouble("amount", 0.0)),
                        d.optString("category_name", ""),
                        d.optString("account_name", "Belum Ditentukan"),
                        d.optString("item_name", ""),
                        d.optString("notes", ""),
                    )
                )
            }

            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                fun put(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "[Content_Types].xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                        """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                        """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                        """<Default Extension="xml" ContentType="application/xml"/>""" +
                        """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                        """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
                        """</Types>"""
                )
                put(
                    "_rels/.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                        """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
                        """</Relationships>"""
                )
                put(
                    "xl/workbook.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                        """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""" +
                        """<sheets><sheet name="Transaksi" sheetId="1" r:id="rId1"/></sheets></workbook>"""
                )
                put(
                    "xl/_rels/workbook.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                        """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
                        """</Relationships>"""
                )
                put("xl/worksheets/sheet1.xml", buildSheetXml(rows))
            }

            val fileName = "Trilogy_Keuangan_${LocalDate.now()}.xlsx"
            val bytes = baos.toByteArray()
            val savedPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal membuat file Excel di Downloads.")
                context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
                "Downloads/$fileName"
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val target = File(dir, fileName)
                FileOutputStream(target).use { out -> out.write(bytes) }
                target.absolutePath
            }
            Result.success(savedPath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
