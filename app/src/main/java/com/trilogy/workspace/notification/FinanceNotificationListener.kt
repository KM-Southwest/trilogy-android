package com.trilogy.workspace.notification

import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.regex.Pattern

/**
 * Listener notifikasi opsional (100% lokal, tanpa internet) untuk mendeteksi
 * kandidat transaksi masuk/keluar dari m-banking atau e-wallet dan menyimpannya
 * sebagai draft lokal agar bisa ditinjau user di tab Keuangan.
 */
class FinanceNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notif = sbn ?: return
        val pkg = notif.packageName.orEmpty().lowercase()
        val extras = notif.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val combined = "$title $text".trim()
        if (combined.length < 6) return

        val knownApps = listOf(
            "bca", "mandiri", "livin", "bri", "brimo", "bni", "dana",
            "gopay", "gojek", "ovo", "shopeepay", "shopee", "jago", "seabank", "blu", "jenius"
        )
        val fromBank = knownApps.any { pkg.contains(it) || combined.lowercase().contains(it) }
        if (!fromBank) return

        val matcher = AMOUNT_PATTERN.matcher(combined)
        if (!matcher.find()) return
        val rawNum = matcher.group(1)?.replace(".", "")?.replace(",", "")?.trim().orEmpty()
        val amount = rawNum.toDoubleOrNull() ?: return
        if (amount <= 0.0) return

        val low = combined.lowercase()
        val txType = if (
            listOf("terima", "masuk", "transfer masuk", "cashback", "refund", "diterima", "top up berhasil")
                .any { it in low }
        ) "income" else "expense"

        saveDraft(
            context = applicationContext,
            title = title.ifBlank { pkg },
            text = text,
            txType = txType,
            amount = amount
        )
    }

    companion object {
        private const val PREF_NAME = "trilogy_fin_notif_drafts"
        private const val KEY_DRAFTS = "drafts_json"
        private val AMOUNT_PATTERN = Pattern.compile("(?:rp\\.?|idr)\\s*([0-9][0-9.,]*)", Pattern.CASE_INSENSITIVE)

        private fun saveDraft(
            context: Context,
            title: String,
            text: String,
            txType: String,
            amount: Double
        ) {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val arr = try {
                JSONArray(prefs.getString(KEY_DRAFTS, "[]"))
            } catch (_: Exception) {
                JSONArray()
            }
            val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
            val item = JSONObject()
                .put("id", "nf-${System.currentTimeMillis()}")
                .put("title", title.take(60))
                .put("text", text.take(160))
                .put("tx_type", txType)
                .put("amount", amount)
                .put("detected_at", now)
            arr.put(item)
            // Keep max 25 latest drafts
            val trimmed = JSONArray()
            val start = (arr.length() - 25).coerceAtLeast(0)
            for (i in start until arr.length()) {
                trimmed.put(arr.get(i))
            }
            prefs.edit().putString(KEY_DRAFTS, trimmed.toString()).apply()
        }

        fun loadDrafts(context: Context): List<JSONObject> {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val arr = try {
                JSONArray(prefs.getString(KEY_DRAFTS, "[]"))
            } catch (_: Exception) {
                return emptyList()
            }
            return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.reversed()
        }

        fun removeDraft(context: Context, id: String) {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val arr = try {
                JSONArray(prefs.getString(KEY_DRAFTS, "[]"))
            } catch (_: Exception) {
                return
            }
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("id") != id) out.put(obj)
            }
            prefs.edit().putString(KEY_DRAFTS, out.toString()).apply()
        }
    }
}
