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
 * Ekspor file Excel `.xlsx` asli (OOXML) dengan styling warna header Maroon (#7E1E3A),
 * border tipis, format angka `#,##0`, dan lebar kolom otomatis.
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

    private fun buildStylesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0"/></numFmts>""" +
            """<fonts count="2">""" +
            """<font><sz val="11"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            """<fills count="3">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF7E1E3A"/></patternFill></fill>""" +
            """</fills>""" +
            """<borders count="2">""" +
            """<border><left/><right/><top/><bottom/><diagonal/></border>""" +
            """<border><left style="thin"><color rgb="FFD8C9D0"/></left><right style="thin"><color rgb="FFD8C9D0"/></right><top style="thin"><color rgb="FFD8C9D0"/></top><bottom style="thin"><color rgb="FFD8C9D0"/></bottom><diagonal/></border>""" +
            """</borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="3">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>""" +
            """</cellXfs>""" +
            """</styleSheet>"""

    private fun buildSheetXml(rows: List<List<Any>>): String {
        val widths = listOf(20, 12, 10, 14, 12, 16, 18, 18, 24, 28)
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        widths.forEachIndexed { idx, w ->
            val col = idx + 1
            sb.append("""<col min="$col" max="$col" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            val isHeader = rIdx == 0
            sb.append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${colLetter(cIdx)}$rNum"
                when {
                    isHeader -> sb.append("""<c r="$ref" s="1" t="inlineStr"><is><t>${escXml(cell.toString())}</t></is></c>""")
                    cell is Number -> sb.append("""<c r="$ref" s="2"><v>$cell</v></c>""")
                    else -> sb.append("""<c r="$ref" s="0" t="inlineStr"><is><t>${escXml(cell.toString())}</t></is></c>""")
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
            fun cleanStr(obj: org.json.JSONObject, key: String, fallback: String = ""): String {
                if (obj.isNull(key)) return fallback
                val v = obj.optString(key, fallback).trim()
                return if (v.isBlank() || v == "null") fallback else v
            }
            txs.forEach { r ->
                val d = r.data
                rows.add(
                    listOf(
                        cleanStr(d, "occurred_at", r.updatedAt).take(19),
                        cleanStr(d, "tx_type", ""),
                        cleanStr(d, "currency", "Rp"),
                        d.optDouble("amount", 0.0),
                        d.optDouble("fx_rate", 1.0),
                        d.optDouble("amount_idr", d.optDouble("amount", 0.0)),
                        cleanStr(d, "category_name", ""),
                        cleanStr(d, "account_name", "Belum Ditentukan"),
                        cleanStr(d, "item_name", ""),
                        cleanStr(d, "notes", ""),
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
                        """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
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
                        """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
                        """</Relationships>"""
                )
                put("xl/styles.xml", buildStylesXml())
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
