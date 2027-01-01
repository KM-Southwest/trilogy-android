package com.trilogy.workspace.data

import android.content.Context
import android.content.Intent
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object TrilogyBundleBackup {
    private val moduleTables = mapOf(
        "planer" to listOf("plans", "reminders", "goals"),
        "keuangan" to listOf("accounts", "transactions", "debts", "receivables", "savings_goals", "planned_incomes", "recurring_rules"),
        "catatan" to listOf("notebooks", "notes", "pages", "page_blocks"),
    )

    fun exportBundle(context: Context, repo: LocalRepository): File {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
        val outFile = File(context.getExternalFilesDir(null), "Trilogy_Backup_${stamp}.trilogy")
        val rowCounts = JSONObject()

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            moduleTables.forEach { (mod, tables) ->
                var modRows = 0
                val modObj = JSONObject()
                tables.forEach { tbl ->
                    val arr = JSONArray()
                    repo.list(mod, tbl).forEach { r ->
                        arr.put(
                            JSONObject()
                                .put("sync_id", r.syncId)
                                .put("updated_at", r.updatedAt)
                                .put("data", r.data)
                        )
                    }
                    modRows += arr.length()
                    modObj.put(tbl, arr)
                }
                rowCounts.put(mod, modRows)
                zos.putNextEntry(ZipEntry("data/${mod}.json"))
                zos.write(modObj.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val manifest = JSONObject()
                .put("format", "trilogy-bundle-v1-android")
                .put("created_at", Instant.now().toString())
                .put("row_counts", rowCounts)
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val summary = "Backup .trilogy selesai: ${outFile.name}\n" +
            "Planer: ${rowCounts.optInt("planer")} · Keuangan: ${rowCounts.optInt("keuangan")} · Catatan: ${rowCounts.optInt("catatan")}"
        Toast.makeText(context, summary, Toast.LENGTH_LONG).show()

        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, outFile.name)
            putExtra(Intent.EXTRA_TEXT, summary + "\nLokasi: ${outFile.absolutePath}")
        }
        context.startActivity(Intent.createChooser(share, "Bagikan Info Backup .trilogy"))
        return outFile
    }
}
