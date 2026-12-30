package com.trilogy.workspace.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

data class LocalRecord(
    val moduleKey: String,
    val tableName: String,
    val syncId: String,
    val data: JSONObject,
    val updatedAt: String,
    val isDirty: Boolean = false,
    val deletedAt: String? = null,
)

/**
 * Penyimpanan lokal offline-first (app-private JSON store) untuk seluruh record yang disinkronkan.
 * Memungkinkan aplikasi terbuka instan tanpa internet & mengantrekan perubahan lokal (`isDirty`).
 */
class LocalRepository(context: Context) {
    private val file = File(context.filesDir, "trilogy_local_records.json")
    private val records = linkedMapOf<String, LocalRecord>()

    init {
        load()
    }

    private fun keyOf(mod: String, table: String, sid: String) = "$mod|$table|$sid"

    @Synchronized
    fun load() {
        records.clear()
        if (!file.isFile) return
        try {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val r = LocalRecord(
                    moduleKey = o.getString("module_key"),
                    tableName = o.getString("table_name"),
                    syncId = o.getString("sync_id"),
                    data = o.optJSONObject("data") ?: JSONObject(),
                    updatedAt = o.optString("updated_at", ""),
                    isDirty = o.optBoolean("is_dirty", false),
                    deletedAt = o.optString("deleted_at", "").let { if (it.isBlank() || it == "null") null else it }
                )
                records[keyOf(r.moduleKey, r.tableName, r.syncId)] = r
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun save() {
        val arr = JSONArray()
        records.values.forEach { r ->
            arr.put(
                JSONObject()
                    .put("module_key", r.moduleKey)
                    .put("table_name", r.tableName)
                    .put("sync_id", r.syncId)
                    .put("data", r.data)
                    .put("updated_at", r.updatedAt)
                    .put("is_dirty", r.isDirty)
                    .put("deleted_at", r.deletedAt ?: "")
            )
        }
        file.writeText(arr.toString(), Charsets.UTF_8)
    }

    @Synchronized
    fun upsert(record: LocalRecord, persist: Boolean = true) {
        val k = keyOf(record.moduleKey, record.tableName, record.syncId)
        val existing = records[k]
        if (existing != null && !record.isDirty && existing.isDirty && existing.updatedAt >= record.updatedAt) {
            return
        }
        records[k] = record
        if (persist) save()
    }

    @Synchronized
    fun upsertLocalEdit(mod: String, table: String, syncId: String, data: JSONObject) {
        val now = Instant.now().toString()
        data.put("updated_at", now)
        upsert(LocalRecord(mod, table, syncId, data, now, isDirty = true))
    }

    @Synchronized
    fun softDelete(mod: String, table: String, syncId: String) {
        val k = keyOf(mod, table, syncId)
        val existing = records[k] ?: return
        val now = Instant.now().toString()
        records[k] = existing.copy(updatedAt = now, isDirty = true, deletedAt = now)
        save()
    }

    @Synchronized
    fun restore(mod: String, table: String, syncId: String) {
        val k = keyOf(mod, table, syncId)
        val existing = records[k] ?: return
        val now = Instant.now().toString()
        records[k] = existing.copy(updatedAt = now, isDirty = true, deletedAt = null)
        save()
    }

    @Synchronized
    fun listDeleted(mod: String, table: String): List<LocalRecord> =
        records.values.filter {
            it.moduleKey == mod && it.tableName == table &&
                it.deletedAt != null && it.deletedAt.isNotBlank() && it.deletedAt != "null"
        }.sortedByDescending { it.deletedAt }

    @Synchronized
    fun markClean(mod: String, table: String, syncId: String) {
        val k = keyOf(mod, table, syncId)
        val existing = records[k] ?: return
        records[k] = existing.copy(isDirty = false)
    }

    @Synchronized
    fun list(mod: String, table: String): List<LocalRecord> =
        records.values.filter {
            it.moduleKey == mod && it.tableName == table &&
                (it.deletedAt == null || it.deletedAt.isBlank() || it.deletedAt == "null")
        }

    @Synchronized
    fun dirtyFor(mod: String): List<LocalRecord> =
        records.values.filter { it.moduleKey == mod && it.isDirty }

    @Synchronized
    fun countDirty(): Int = records.values.count { it.isDirty }

    @Synchronized
    fun clearAll() {
        records.clear()
        if (file.exists()) file.delete()
    }

    @Synchronized
    fun clearModule(mod: String) {
        val target = mod.trim().lowercase()
        val toRemove = records.entries.filter { it.value.moduleKey == target }.map { it.key }
        toRemove.forEach { records.remove(it) }
        save()
    }

    @Synchronized
    fun exportJsonString(): String {
        val arr = JSONArray()
        records.values.forEach { r ->
            arr.put(
                JSONObject()
                    .put("module_key", r.moduleKey)
                    .put("table_name", r.tableName)
                    .put("sync_id", r.syncId)
                    .put("data", r.data)
                    .put("updated_at", r.updatedAt)
                    .put("is_dirty", r.isDirty)
                    .put("deleted_at", r.deletedAt ?: "")
            )
        }
        return arr.toString()
    }

    @Synchronized
    fun importJsonString(rawJson: String): Int {
        val arr = JSONArray(rawJson)
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rawDel = o.optString("deleted_at", "")
            val del = if (rawDel.isBlank() || rawDel == "null") null else rawDel
            val r = LocalRecord(
                moduleKey = o.getString("module_key"),
                tableName = o.getString("table_name"),
                syncId = o.getString("sync_id"),
                data = o.optJSONObject("data") ?: JSONObject(),
                updatedAt = o.optString("updated_at", ""),
                isDirty = o.optBoolean("is_dirty", false),
                deletedAt = del
            )
            records[keyOf(r.moduleKey, r.tableName, r.syncId)] = r
            count++
        }
        save()
        return count
    }
}
