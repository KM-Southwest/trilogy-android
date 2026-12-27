package com.trilogy.workspace.ui.screens

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mengambil kurs live ke IDR dari API publik gratis tanpa API key (`open.er-api.com`).
 */
object FxRateFetcher {
    @Volatile
    private var cachedRates: Map<String, Double>? = null

    suspend fun fetchRatesToIdr(): Result<Map<String, Double>> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://open.er-api.com/v6/latest/IDR")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(RuntimeException("HTTP $code"))
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            val rates = JSONObject(body).optJSONObject("rates")
                ?: return@withContext Result.failure(RuntimeException("Format kurs tidak valid."))
            val result = linkedMapOf("Rp" to 1.0)
            listOf("USD", "EUR", "SGD", "JPY", "MYR").forEach { cur ->
                val perIdr = rates.optDouble(cur, 0.0)
                if (perIdr > 0.0) {
                    result[cur] = 1.0 / perIdr
                }
            }
            cachedRates = result
            Result.success(result)
        } catch (e: Exception) {
            cachedRates?.let { return@withContext Result.success(it) }
            Result.failure(e)
        }
    }
}
