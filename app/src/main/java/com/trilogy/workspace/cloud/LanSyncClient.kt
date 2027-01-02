package com.trilogy.workspace.cloud

import android.content.Context
import android.os.Build
import com.trilogy.workspace.data.LocalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.time.Instant

data class LanDiscoveredPc(
    val deviceId: String,
    val url: String,
    val port: Int,
)

data class LanSyncResult(
    val pulledRows: Int,
    val serverTime: String,
    val url: String,
)

class LanSyncClient(context: Context) {
    private val prefs = context.getSharedPreferences("trilogy_lan_sync", Context.MODE_PRIVATE)

    var deviceId: String
        get() = prefs.getString("device_id", "") ?: ""
        set(v) = prefs.edit().putString("device_id", v).apply()

    var pairingToken: String
        get() = prefs.getString("pairing_token", "") ?: ""
        set(v) = prefs.edit().putString("pairing_token", v).apply()

    var lastUrl: String
        get() = prefs.getString("last_url", "") ?: ""
        set(v) = prefs.edit().putString("last_url", v.trimEnd('/')).apply()

    var lastSyncAt: String
        get() = prefs.getString("last_sync_at", "") ?: ""
        set(v) = prefs.edit().putString("last_sync_at", v).apply()

    val isPaired: Boolean
        get() = deviceId.isNotBlank() && pairingToken.isNotBlank()

    private val localDeviceName: String
        get() {
            val mfr = Build.MANUFACTURER.orEmpty().trim()
            val mdl = Build.MODEL.orEmpty().trim()
            val raw = if (mdl.startsWith(mfr, ignoreCase = true)) mdl else "$mfr $mdl".trim()
            return raw.ifBlank { "HP Android" }.take(48)
        }

    fun getSyncHistory(): List<String> {
        val raw = prefs.getString("sync_history", "") ?: ""
        return if (raw.isBlank()) emptyList() else raw.split("||").filter { it.isNotBlank() }
    }

    private fun recordSyncHistory(entry: String) {
        val updated = (listOf(entry) + getSyncHistory()).take(5)
        prefs.edit().putString("sync_history", updated.joinToString("||")).apply()
    }

    fun unpair() {
        prefs.edit().clear().apply()
    }

    fun pairFromQrJson(raw: String): Result<Pair<String, String>> = runCatching {
        val obj = JSONObject(raw.trim())
        require(obj.optString("app") == "trilogy-workspace") { "Format QR bukan Pairing Trilogy Workspace." }
        val url = obj.optString("url").trimEnd('/')
        val did = obj.optString("device_id").trim()
        val tok = obj.optString("token").trim()
        require(url.startsWith("http") && did.isNotBlank() && tok.isNotBlank()) { "Data QR tidak lengkap." }
        lastUrl = url
        deviceId = did
        pairingToken = tok
        did to url
    }

    /**
     * Mendengarkan UDP Broadcast Beacon PC (port 5059) di Wi-Fi/Hotspot yang sama.
     * Otomatis menemukan IP terbaru PC meski baru ganti Wi-Fi atau restart laptop!
     */
    suspend fun discoverPcOnLan(timeoutMs: Int = 4000): LanDiscoveredPc? = withContext(Dispatchers.IO) {
        var sock: DatagramSocket? = null
        try {
            sock = DatagramSocket(5059).apply {
                broadcast = true
                soTimeout = timeoutMs
                reuseAddress = true
            }
            val buf = ByteArray(1024)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(pkt)
                } catch (_: SocketTimeoutException) {
                    break
                }
                val txt = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                val obj = runCatching { JSONObject(txt) }.getOrNull() ?: continue
                if (obj.optString("app") == "trilogy-workspace") {
                    val port = obj.optInt("port", 5050)
                    val did = obj.optString("device_id", "")
                    val ip = pkt.address?.hostAddress ?: continue
                    val foundUrl = "http://$ip:$port"
                    if (isPaired && did == deviceId) {
                        lastUrl = foundUrl
                    }
                    return@withContext LanDiscoveredPc(deviceId = did, url = foundUrl, port = port)
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { sock?.close() }
        }
    }

    suspend fun pairWithPc(urlRaw: String, syncPin: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = urlRaw.trim().trimEnd('/')
            require(base.startsWith("http")) { "URL harus diawali http://" }
            val conn = (URL("$base/sync/pair").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-Device-Name", localDeviceName)
                if (syncPin.isNotBlank()) setRequestProperty("X-Sync-Pin", syncPin.trim())
            }
            val pairBody = JSONObject().put("device_name", localDeviceName).toString()
            conn.outputStream.use { it.write(pairBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.let { BufferedReader(InputStreamReader(it)).readText() } ?: ""
            require(code in 200..299) { "Pairing gagal (HTTP $code): $body" }
            val obj = JSONObject(body)
            val did = obj.getString("device_id")
            val tok = obj.getString("pairing_token")
            deviceId = did
            pairingToken = tok
            lastUrl = base
            did
        }
    }

    /**
     * Auto LAN Delta Sync (0 kuota internet, memakai `pairing_token` persisten).
     */
    suspend fun runLanDeltaSync(repo: LocalRepository, urlOverride: String = ""): Result<LanSyncResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(isPaired) { "Belum di-pair dengan PC." }
                val targetUrl = urlOverride.trim().trimEnd('/').ifBlank {
                    val found = discoverPcOnLan(timeoutMs = 3500)
                    if (found != null && found.deviceId == deviceId) found.url else lastUrl
                }
                require(targetUrl.startsWith("http")) { "PC tidak ditemukan di Wi-Fi yang sama." }

                // Pack dirty / recent records per module to send to PC
                val incoming = JSONObject()
                listOf("planer", "keuangan", "catatan").forEach { mod ->
                    val modObj = JSONObject()
                    val tables = when (mod) {
                        "planer" -> listOf("plans", "reminders", "goals")
                        "keuangan" -> listOf("accounts", "transactions", "debts", "receivables", "savings_goals", "planned_incomes", "recurring_rules")
                        else -> listOf("notebooks", "notes", "pages", "page_blocks")
                    }
                    tables.forEach { tbl ->
                        val arr = JSONArray()
                        repo.list(mod, tbl).forEach { r ->
                            arr.put(JSONObject().put("sync_id", r.syncId).put("updated_at", r.updatedAt).put("data", r.data))
                        }
                        if (arr.length() > 0) modObj.put(tbl, arr)
                    }
                    incoming.put(mod, modObj)
                }

                val reqBody = JSONObject()
                    .put("since", lastSyncAt)
                    .put("device_name", localDeviceName)
                    .put("incoming", incoming)

                val conn = (URL("$targetUrl/sync/delta").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Pairing-Token", pairingToken)
                    setRequestProperty("X-Device-Name", localDeviceName)
                }
                conn.outputStream.use { it.write(reqBody.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.let { BufferedReader(InputStreamReader(it)).readText() } ?: ""
                require(code in 200..299) { "LAN Sync gagal (HTTP $code): $body" }

                val resp = JSONObject(body)
                val modsObj = resp.optJSONObject("modules")
                var pulled = 0
                if (modsObj != null) {
                    val mKeys = modsObj.keys()
                    while (mKeys.hasNext()) {
                        val mod = mKeys.next()
                        val tablesObj = modsObj.optJSONObject(mod) ?: continue
                        val tKeys = tablesObj.keys()
                        while (tKeys.hasNext()) {
                            val tbl = tKeys.next()
                            val arr = tablesObj.optJSONArray(tbl) ?: continue
                            for (i in 0 until arr.length()) {
                                val row = arr.optJSONObject(i) ?: continue
                                val sid = row.optString("sync_id").ifBlank {
                                    "pc-${mod}-${tbl}-${row.optString("id", i.toString())}"
                                }
                                repo.upsertLocalEdit(mod, tbl, sid, row)
                                pulled++
                            }
                        }
                    }
                }
                val serverTime = resp.optString("server_time", Instant.now().toString())
                lastUrl = targetUrl
                lastSyncAt = serverTime
                val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm"))
                recordSyncHistory("$stamp · $pulled baris · 0 kuota")
                LanSyncResult(pulledRows = pulled, serverTime = serverTime, url = targetUrl)
            }
        }
}
