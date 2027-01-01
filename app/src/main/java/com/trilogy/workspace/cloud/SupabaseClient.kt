package com.trilogy.workspace.cloud

import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.data.LocalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SyncSummary(
    val planerCount: Int = 0,
    val keuanganCount: Int = 0,
    val catatanCount: Int = 0,
    val pushedCount: Int = 0,
    val decryptErrors: Int = 0,
)

/**
 * Client Supabase Auth & Delta Sync (`sync_records`) kompatibel penuh dengan desktop & PWA.
 * Mendukung auto-refresh token saat 400/401/403 JWT expired.
 */
class SupabaseClient(private val store: SecureStore) {

    private fun baseUrl(): String = store.supabaseUrl.trimEnd('/')

    private fun request(
        method: String,
        path: String,
        body: String? = null,
        auth: Boolean = true,
        retryAuth: Boolean = true,
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<Int, String> {
        val url = URL("${baseUrl()}$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 25_000
            setRequestProperty("apikey", store.supabaseKey)
            setRequestProperty("Content-Type", "application/json")
            if (auth && store.accessToken.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer ${store.accessToken}")
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } } ?: ""
        conn.disconnect()

        val low = text.lowercase()
        val isAuthExpired = code == 401 || (code in listOf(400, 403) &&
            listOf("unauthorized", "accessdenied", "jwt", "exp", "expired").any { it in low })
        if (isAuthExpired && auth && retryAuth && !path.contains("/auth/v1/token") && store.refreshToken.isNotEmpty()) {
            if (refreshSessionBlocking()) {
                return request(method, path, body, auth = true, retryAuth = false, extraHeaders = extraHeaders)
            }
        }
        return code to text
    }

    private fun applyAuthJson(text: String, fallbackEmail: String = ""): Boolean {
        val obj = JSONObject(text)
        val token = obj.optString("access_token", "")
        if (token.isEmpty()) return false
        store.accessToken = token
        store.refreshToken = obj.optString("refresh_token", store.refreshToken)
        val user = obj.optJSONObject("user")
        if (user != null) {
            store.userId = user.optString("id", store.userId)
            store.userEmail = user.optString("email", fallbackEmail.ifEmpty { store.userEmail })
        } else if (fallbackEmail.isNotEmpty()) {
            store.userEmail = fallbackEmail
        }
        return true
    }

    private fun refreshSessionBlocking(): Boolean {
        return try {
            val payload = JSONObject().put("refresh_token", store.refreshToken).toString()
            val (code, text) = request("POST", "/auth/v1/token?grant_type=refresh_token", payload, auth = false, retryAuth = false)
            code in 200..299 && applyAuthJson(text)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun signIn(email: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().put("email", email.trim()).put("password", password).toString()
            val (code, text) = request("POST", "/auth/v1/token?grant_type=password", payload, auth = false)
            if (code in 200..299 && applyAuthJson(text, email.trim())) {
                Result.success(store.userEmail)
            } else {
                Result.failure(RuntimeException("Login gagal (HTTP $code): $text"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteModuleRecords(moduleKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!store.isSignedIn() || store.userId.isBlank()) {
            return@withContext Result.failure(RuntimeException("Belum login ke akun Supabase."))
        }
        val mod = moduleKey.trim().lowercase()
        if (mod !in listOf("planer", "keuangan", "catatan")) {
            return@withContext Result.failure(RuntimeException("Modul tidak dikenal: $moduleKey"))
        }
        try {
            val (code, text) = request(
                "DELETE",
                "/rest/v1/sync_records?user_id=eq.${store.userId}&module_key=eq.$mod",
                body = null,
                auth = true
            )
            if (code in 200..299) {
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("Gagal hapus cloud (HTTP $code): $text"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun runFullSync(
        repo: LocalRepository,
        passphrase: String,
        forceFullPull: Boolean = false,
        onProgress: (String) -> Unit = {}
    ): Result<SyncSummary> = withContext(Dispatchers.IO) {
        if (!store.isSignedIn()) return@withContext Result.failure(RuntimeException("Belum login."))
        try {
            var errors = 0
            var totalPushed = 0
            var maxServerUpdatedAt = store.lastSyncIso
            val counts = mutableMapOf("planer" to 0, "keuangan" to 0, "catatan" to 0)
            for (mod in listOf("planer", "keuangan", "catatan")) {
                // 1. Push dirty local edits in batches of 100
                val dirty = repo.dirtyFor(mod)
                if (dirty.isNotEmpty()) {
                    onProgress("Mengunggah $mod (${dirty.size} data)…")
                }
                for (chunk in dirty.chunked(100)) {
                    val payloadArr = JSONArray()
                    chunk.forEach { rec ->
                        val row = JSONObject()
                            .put("user_id", store.userId)
                            .put("module_key", rec.moduleKey)
                            .put("table_name", rec.tableName)
                            .put("sync_id", rec.syncId)
                            .put("updated_at", rec.updatedAt)
                            .put("deleted_at", rec.deletedAt ?: JSONObject.NULL)
                        if (store.encryptRecords && passphrase.isNotEmpty()) {
                            row.put("payload_json", JSONObject.NULL)
                            row.put("payload_enc", TwEncCrypto.encryptJsonToBase64(rec.data.toString(), passphrase))
                        } else {
                            row.put("payload_json", rec.data)
                            row.put("payload_enc", JSONObject.NULL)
                        }
                        payloadArr.put(row)
                    }
                    val (pCode, pText) = request(
                        "POST",
                        "/rest/v1/sync_records",
                        payloadArr.toString(),
                        extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
                    )
                    if (pCode !in 200..299) {
                        return@withContext Result.failure(RuntimeException("Push $mod gagal (HTTP $pCode): $pText"))
                    }
                    chunk.forEach { repo.markClean(it.moduleKey, it.tableName, it.syncId) }
                    totalPushed += chunk.size
                }

                // 2. Pull remote records incrementally (updated_at > lastSyncIso) & decrypt in parallel
                val sinceIso = if (forceFullPull) "" else store.lastSyncIso
                onProgress(if (sinceIso.isNotEmpty()) "Menarik perubahan $mod…" else "Menarik data $mod dari cloud…")
                val uid = URLEncoder.encode("eq.${store.userId}", "UTF-8")
                val mk = URLEncoder.encode("eq.$mod", "UTF-8")
                val sinceParam = if (sinceIso.isNotEmpty()) "&updated_at=${URLEncoder.encode("gt.$sinceIso", "UTF-8")}" else ""
                val (code, text) = request("GET", "/rest/v1/sync_records?user_id=$uid&module_key=$mk$sinceParam&order=updated_at.asc")
                if (code !in 200..299) {
                    return@withContext Result.failure(RuntimeException("Gagal tarik $mod (HTTP $code): $text"))
                }
                val arr = JSONArray(text)
                val total = arr.length()
                val doneCounter = AtomicInteger(0)
                val errCounter = AtomicInteger(0)
                val recordsList = List(total) { i -> arr.getJSONObject(i) }

                val decodedList = coroutineScope {
                    recordsList.chunked(8).map { batch ->
                        async(Dispatchers.Default) {
                            batch.mapNotNull { rec ->
                                val table = rec.optString("table_name", "")
                                val sid = rec.optString("sync_id", "")
                                val updatedAt = rec.optString("updated_at", "")
                                val del = if (rec.isNull("deleted_at")) null else rec.optString("deleted_at", "").let {
                                    if (it.isBlank() || it == "null") null else it
                                }
                                val enc = rec.optString("payload_enc", "")
                                val decoded: JSONObject? = if (enc.isNotEmpty() && enc != "null") {
                                    try {
                                        JSONObject(TwEncCrypto.decryptJsonFromBase64(enc, passphrase))
                                    } catch (_: Exception) {
                                        errCounter.incrementAndGet()
                                        null
                                    }
                                } else {
                                    rec.optJSONObject("payload_json")
                                }
                                val cur = doneCounter.incrementAndGet()
                                if (cur % 10 == 0 || cur == total) {
                                    onProgress("Mendekripsi $mod… ($cur/$total)")
                                }
                                if (decoded != null && table.isNotEmpty() && sid.isNotEmpty()) {
                                    LocalRecord(mod, table, sid, decoded, updatedAt, isDirty = false, deletedAt = del)
                                } else {
                                    null
                                }
                            }
                        }
                    }.awaitAll().flatten()
                }
                decodedList.forEach { rec ->
                    if (rec.updatedAt.isNotBlank() && rec.updatedAt > maxServerUpdatedAt) {
                        maxServerUpdatedAt = rec.updatedAt
                    }
                    repo.upsert(rec, persist = false)
                }
                errors += errCounter.get()
                counts[mod] = decodedList.size
            }
            repo.save()
            if (errors == 0 && maxServerUpdatedAt.isNotBlank()) {
                store.lastSyncIso = maxServerUpdatedAt
            }
            Result.success(
                SyncSummary(
                    planerCount = counts["planer"] ?: 0,
                    keuanganCount = counts["keuangan"] ?: 0,
                    catatanCount = counts["catatan"] ?: 0,
                    pushedCount = totalPushed,
                    decryptErrors = errors,
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullSummary(passphrase: String): Result<SyncSummary> = withContext(Dispatchers.IO) {
        if (!store.isSignedIn()) return@withContext Result.failure(RuntimeException("Belum login."))
        try {
            var errors = 0
            val counts = mutableMapOf("planer" to 0, "keuangan" to 0, "catatan" to 0)
            for (mod in listOf("planer", "keuangan", "catatan")) {
                val uid = URLEncoder.encode("eq.${store.userId}", "UTF-8")
                val mk = URLEncoder.encode("eq.$mod", "UTF-8")
                val (code, text) = request("GET", "/rest/v1/sync_records?user_id=$uid&module_key=$mk&order=updated_at.asc")
                if (code !in 200..299) {
                    return@withContext Result.failure(RuntimeException("Gagal tarik $mod (HTTP $code): $text"))
                }
                val arr = JSONArray(text)
                var okCount = 0
                for (i in 0 until arr.length()) {
                    val rec = arr.getJSONObject(i)
                    val enc = rec.optString("payload_enc", "")
                    if (enc.isNotEmpty() && enc != "null") {
                        try {
                            TwEncCrypto.decryptJsonFromBase64(enc, passphrase)
                            okCount += 1
                        } catch (_: Exception) {
                            errors += 1
                        }
                    } else {
                        okCount += 1
                    }
                }
                counts[mod] = okCount
            }
            Result.success(
                SyncSummary(
                    planerCount = counts["planer"] ?: 0,
                    keuanganCount = counts["keuangan"] ?: 0,
                    catatanCount = counts["catatan"] ?: 0,
                    decryptErrors = errors,
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
