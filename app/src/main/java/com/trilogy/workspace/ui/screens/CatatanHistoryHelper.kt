package com.trilogy.workspace.ui.screens

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

data class PageVersionEntry(
    val timestamp: String,
    val title: String,
    val body: String
)

/**
 * Riwayat versi lokal per halaman (disimpan app-private, tidak membebani payload Supabase).
 * Menyimpan hingga 5 snapshot terakhir sebelum tombol Simpan menimpa isi halaman.
 */
object CatatanHistoryHelper {
    private const val FILE_NAME = "catatan_page_history.json"
    private const val MAX_PER_PAGE = 5

    private fun readRoot(context: Context): JSONObject {
        val f = File(context.filesDir, FILE_NAME)
        if (!f.isFile) return JSONObject()
        return try {
            JSONObject(f.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            JSONObject()
        }
    }

    private fun writeRoot(context: Context, root: JSONObject) {
        try {
            File(context.filesDir, FILE_NAME).writeText(root.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    fun saveSnapshot(context: Context, pageSyncId: String, title: String, body: String) {
        if (pageSyncId.isBlank()) return
        val root = readRoot(context)
        val arr = root.optJSONArray(pageSyncId) ?: JSONArray()
        val last = if (arr.length() > 0) arr.optJSONObject(0) else null
        if (last != null && last.optString("title") == title && last.optString("body") == body) return

        val next = JSONArray()
        next.put(
            JSONObject()
                .put("ts", Instant.now().toString())
                .put("title", title)
                .put("body", body)
        )
        for (i in 0 until arr.length().coerceAtMost(MAX_PER_PAGE - 1)) {
            next.put(arr.get(i))
        }
        root.put(pageSyncId, next)
        writeRoot(context, root)
    }

    fun listSnapshots(context: Context, pageSyncId: String): List<PageVersionEntry> {
        val arr = readRoot(context).optJSONArray(pageSyncId) ?: return emptyList()
        val out = mutableListOf<PageVersionEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                PageVersionEntry(
                    timestamp = o.optString("ts", ""),
                    title = o.optString("title", ""),
                    body = o.optString("body", "")
                )
            )
        }
        return out
    }
}
