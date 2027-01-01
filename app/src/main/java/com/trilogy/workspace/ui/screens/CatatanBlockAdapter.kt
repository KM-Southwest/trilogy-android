package com.trilogy.workspace.ui.screens

import android.util.Base64
import com.trilogy.workspace.data.LocalRecord
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Adapter skema 2-arah PC (SQLite `content_json` / `sort_order` / `security_envelope_json`)
 * <-> Android (`content` / `order_index` / `password_hash`) tanpa mengubah token checklist ☐ / ☑.
 */
object CatatanBlockAdapter {

    private const val PC_PW_AAD = "rwp:pw_wrap:v1"

    fun stripHtmlPreserveChecklist(raw: String): String {
        if (!raw.contains("<")) return raw
        return raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>|</div>|</li>|</tr>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun textToPcHtml(raw: String): String {
        if (raw.isEmpty()) return ""
        val lower = raw.lowercase()
        if ("<p" in lower || "<div" in lower || "<br" in lower) return raw
        return raw.split("\n").joinToString("") { line ->
            val esc = line
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            if (esc.isEmpty()) "<p><br/></p>" else "<p>$esc</p>"
        }
    }

    fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun createSaltedPasswordHash(password: String): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val hashHex = sha256Hex("$saltHex:$password")
        return "$saltHex$$hashHex"
    }

    /**
     * Verifikasi password notebook secara fail-closed:
     * 1. PC Vault Envelope (`security_envelope_json`): PBKDF2-HMAC-SHA256 + AES-256-GCM (AAD `rwp:pw_wrap:v1`)
     * 2. Salted SHA-256 (`salt$hash`) dari Android
     * 3. Legacy SHA-256 hex / plaintext jika ada
     * 4. Selain itu RETURN FALSE (tidak pernah membuka hanya karena input tidak kosong).
     */
    fun verifyNotebookPassword(nbData: JSONObject, enteredRaw: String): Boolean {
        val entered = enteredRaw.trim()
        if (entered.isEmpty()) return false

        // 1. Cek PC security_envelope_json (PBKDF2-HMAC-SHA256 + AES-256-GCM)
        val envRaw = nbData.optString("security_envelope_json", "").trim()
        if (envRaw.isNotEmpty() && envRaw != "null" && envRaw != "{}") {
            if (verifyPcSecurityEnvelope(envRaw, enteredRaw) ||
                (enteredRaw != entered && verifyPcSecurityEnvelope(envRaw, entered))
            ) {
                return true
            }
            // Jika notebook punya envelope PC, jangan fallback ke password lemah kecuali cocok
            val hasHash = nbData.optString("password_hash", nbData.optString("lock_hash", "")).isNotBlank()
            if (!hasHash) return false
        }

        // 2. Cek salted SHA-256 ("salt$hash") atau SHA-256 hex langsung
        val hash = nbData.optString("password_hash", nbData.optString("lock_hash", "")).trim()
        if (hash.isNotEmpty() && hash != "null") {
            if ("$" in hash) {
                val salt = hash.substringBefore("$")
                val expected = hash.substringAfter("$")
                if (salt.isNotEmpty() && expected.isNotEmpty()) {
                    return sha256Hex("$salt:$entered").equals(expected, ignoreCase = true) ||
                        sha256Hex("$salt:$enteredRaw").equals(expected, ignoreCase = true)
                }
            }
            return sha256Hex(entered).equals(hash, ignoreCase = true) ||
                sha256Hex(enteredRaw).equals(hash, ignoreCase = true)
        }

        // 3. Cek legacy plaintext jika pernah disimpan
        val plain = nbData.optString("password", nbData.optString("lock_pin", "")).trim()
        if (plain.isNotEmpty() && plain != "null") {
            return entered == plain || enteredRaw == plain
        }

        // 4. FAIL CLOSED — jangan pernah bypass dengan entered.isNotEmpty()
        return false
    }

    private fun verifyPcSecurityEnvelope(envJson: String, password: String): Boolean {
        return try {
            val env = JSONObject(envJson)
            val iterations = env.optInt("iterations", 310_000)
            val saltB64 = env.optString("pw_salt", "")
            val wrapped = env.optJSONObject("pw_wrapped") ?: return false
            val nonceB64 = wrapped.optString("nonce", "")
            val ctB64 = wrapped.optString("ct", "")
            if (saltB64.isEmpty() || nonceB64.isEmpty() || ctB64.isEmpty()) return false

            val salt = Base64.decode(saltB64, Base64.DEFAULT)
            val nonce = Base64.decode(nonceB64, Base64.DEFAULT)
            val ct = Base64.decode(ctB64, Base64.DEFAULT)

            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val kekBytes = skf.generateSecret(spec).encoded
            spec.clearPassword()

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val keySpec = SecretKeySpec(kekBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, nonce))
            cipher.updateAAD(PC_PW_AAD.toByteArray(Charsets.UTF_8))
            val dek = cipher.doFinal(ct)
            dek.size == 32
        } catch (_: Exception) {
            false
        }
    }

    fun extractBlockSortOrder(data: JSONObject): Int {
        return when {
            data.has("order_index") && !data.isNull("order_index") -> data.optInt("order_index", 0)
            data.has("sort_order") && !data.isNull("sort_order") -> data.optInt("sort_order", 0)
            else -> 0
        }
    }

    /**
     * Mengubah blok `spreadsheet` PC (`headers` + `cells` dict `"r,c"`) menjadi format tabel Android (`cells` 2D array).
     */
    fun pcSpreadsheetToAndroidTableJson(cj: JSONObject): String {
        val existingCells = cj.opt("cells")
        if (existingCells is JSONArray) {
            return cj.toString()
        }
        val headersArr = cj.optJSONArray("headers")
        val cellsObj = existingCells as? JSONObject ?: JSONObject()
        val bodyRows = cj.optInt("rows", 1).coerceAtLeast(1)
        val colCount = maxOf(
            cj.optInt("cols", 1).coerceAtLeast(1),
            headersArr?.length() ?: 0
        )

        val rowsOut = JSONArray()
        val headerRow = JSONArray()
        for (c in 0 until colCount) {
            headerRow.put(headersArr?.optString(c, "Kolom ${c + 1}") ?: "Kolom ${c + 1}")
        }
        rowsOut.put(headerRow)

        // Deteksi indeks baris terbesar yang terisi agar tidak kehilangan baris di atas `rows`
        var maxRowIdx = bodyRows - 1
        val keys = cellsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val r = k.substringBefore(",").toIntOrNull()
            if (r != null && r > maxRowIdx) maxRowIdx = r
        }
        val cappedMaxRow = maxRowIdx.coerceAtMost(49)

        for (r in 0..cappedMaxRow) {
            val rArr = JSONArray()
            for (c in 0 until colCount) {
                val raw = cellsObj.opt("$r,$c")
                val str = when (raw) {
                    null, JSONObject.NULL -> ""
                    is Boolean -> if (raw) "☑" else "☐"
                    else -> raw.toString()
                }
                rArr.put(str)
            }
            rowsOut.put(rArr)
        }

        val mergesOut = JSONArray()
        cj.optJSONArray("merges")?.let { mArr ->
            for (i in 0 until mArr.length()) {
                val o = mArr.optJSONObject(i) ?: continue
                mergesOut.put(
                    JSONObject()
                        .put("row", o.optInt("row", 0) + 1) // geser +1 karena baris 0 = headers
                        .put("col", o.optInt("col", 0))
                        .put("rowspan", o.optInt("rowspan", 1).coerceAtLeast(1))
                        .put("colspan", o.optInt("colspan", 1).coerceAtLeast(1))
                )
            }
        }

        return JSONObject()
            .put("title", cj.optString("title", "Tabel"))
            .put("rows", rowsOut.length())
            .put("cols", colCount)
            .put("cells", rowsOut)
            .put("merges", mergesOut)
            .toString()
    }

    /**
     * Mengubah tabel Android (`cells` 2D array) menjadi dict `content_json` spreadsheet PC (`headers` + `cells` dict `"r,c"`).
     */
    fun androidTableJsonToPcSpreadsheet(tableJson: String): JSONObject? {
        return try {
            val obj = JSONObject(tableJson)
            val cellsArr = obj.optJSONArray("cells") ?: return null
            if (cellsArr.length() == 0) return null
            val firstRow = cellsArr.optJSONArray(0) ?: return null
            val colCount = firstRow.length().coerceAtLeast(1)
            val headers = JSONArray()
            for (c in 0 until colCount) headers.put(firstRow.optString(c, "Kolom ${c + 1}"))

            val pcCells = JSONObject()
            val bodyRows = (cellsArr.length() - 1).coerceAtLeast(0)
            for (r in 1 until cellsArr.length()) {
                val row = cellsArr.optJSONArray(r) ?: continue
                for (c in 0 until row.length()) {
                    val v = row.optString(c, "")
                    if (v.isNotEmpty()) pcCells.put("${r - 1},$c", v)
                }
            }
            val pcMerges = JSONArray()
            obj.optJSONArray("merges")?.let { mArr ->
                for (i in 0 until mArr.length()) {
                    val o = mArr.optJSONObject(i) ?: continue
                    val mr = o.optInt("row", 0)
                    if (bodyRows > 0 && mr == 0) continue
                    pcMerges.put(
                        JSONObject()
                            .put("row", if (bodyRows > 0) mr - 1 else mr)
                            .put("col", o.optInt("col", 0))
                            .put("rowspan", o.optInt("rowspan", 1).coerceAtLeast(1))
                            .put("colspan", o.optInt("colspan", 1).coerceAtLeast(1))
                    )
                }
            }
            JSONObject()
                .put("title", obj.optString("title", "Tabel Mobile"))
                .put("rows", bodyRows.coerceAtLeast(1))
                .put("cols", colCount)
                .put("headers", headers)
                .put("col_types", JSONObject())
                .put("cells", pcCells)
                .put("col_widths", JSONObject())
                .put("merges", pcMerges)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Mengembalikan pasangan `(effectiveBlockType, effectiveContentString)` baik untuk blok
     * buatan Android (`content`) maupun blok dari PC (`content_json`).
     */
    fun extractBlockEffectiveTypeAndContent(data: JSONObject): Pair<String, String> {
        val rawType = data.optString("block_type", data.optString("type", "block")).lowercase()
        val androidContent = data.optString("content", data.optString("data_json", ""))
        if (androidContent.isNotBlank() && androidContent != "null") {
            val mappedType = if (rawType == "spreadsheet") "table" else rawType
            return mappedType to androidContent
        }

        val cjRaw = data.optString("content_json", "")
        if (cjRaw.isBlank() || cjRaw == "null" || cjRaw == "{}") {
            return rawType to ""
        }
        val cj = try {
            JSONObject(cjRaw)
        } catch (_: Exception) {
            return rawType to stripHtmlPreserveChecklist(cjRaw)
        }

        // Unwrap metadata blok Android yang disimpan di dalam content_json PC
        val wrappedType = cj.optString("raw_android_block_type", "").lowercase()
        if (wrappedType.isNotEmpty()) {
            if (wrappedType == "ink" || wrappedType == "pdf_ink") {
                val strokes = cj.optJSONArray("ink_strokes")
                return wrappedType to (strokes?.toString() ?: "[]")
            }
            val rawPayload = cj.optString("raw_content", "")
            if (rawPayload.isNotEmpty()) {
                return wrappedType to rawPayload
            }
        }

        return when (rawType) {
            "spreadsheet", "table" -> "table" to pcSpreadsheetToAndroidTableJson(cj)
            "callout" -> "callout" to stripHtmlPreserveChecklist(cj.optString("html", ""))
            "plain", "lined" -> {
                val strokes = cj.optJSONArray("ink_strokes")
                val htmlTxt = stripHtmlPreserveChecklist(cj.optString("html", ""))
                if (htmlTxt.isBlank() && strokes != null && strokes.length() > 0) {
                    "ink" to strokes.toString()
                } else {
                    rawType to htmlTxt
                }
            }
            "pdf_ppt" -> {
                val fname = cj.optString("filename", "Dokumen PDF/PPT")
                val annObj = cj.optJSONObject("annotations")
                val annCount = annObj?.length() ?: 0
                "pdf_note" to "[$fname] ($annCount halaman beranotasi)"
            }
            else -> rawType to stripHtmlPreserveChecklist(cj.optString("html", cjRaw))
        }
    }

    /**
     * Ekstrak isi teks halaman Android dengan fallback ke blok `plain`/`lined`/`callout` utama
     * jika record `pages` berasal dari PC (tidak memiliki `content`/`content_text`).
     */
    fun extractPageBody(page: LocalRecord, pageBlocks: List<LocalRecord>): String {
        val direct = page.data.optString("content_text", page.data.optString("content", ""))
        val strippedDirect = stripHtmlPreserveChecklist(direct)
        if (strippedDirect.isNotBlank() && strippedDirect != "null") {
            return strippedDirect
        }
        val primaryBlock = pageBlocks
            .sortedWith(compareBy({ extractBlockSortOrder(it.data) }, { it.updatedAt }))
            .firstOrNull {
                val bt = it.data.optString("block_type", "").lowercase()
                bt == "plain" || bt == "lined"
            } ?: return ""
        val cjRaw = primaryBlock.data.optString("content_json", "")
        if (cjRaw.isBlank() || cjRaw == "null") {
            return stripHtmlPreserveChecklist(primaryBlock.data.optString("content", ""))
        }
        return try {
            val cj = JSONObject(cjRaw)
            stripHtmlPreserveChecklist(cj.optString("html", ""))
        } catch (_: Exception) {
            stripHtmlPreserveChecklist(cjRaw)
        }
    }

    /**
     * Mengisi kedua skema (`content` + `order_index` untuk Android, `content_json` + `sort_order` untuk PC)
     * agar push balik ke PC tidak pernah menghasilkan `content_json = "{}"`.
     */
    fun applyDualSchemaToBlock(
        target: JSONObject,
        blockType: String,
        content: String,
        orderIndex: Int
    ): JSONObject {
        target.put("block_type", blockType)
        target.put("content", content)
        target.put("order_index", orderIndex)
        target.put("sort_order", orderIndex)

        val pcCj = when (blockType) {
            "table", "spreadsheet" -> androidTableJsonToPcSpreadsheet(content)
                ?: JSONObject().put("html", textToPcHtml(content))
            "ink", "pdf_ink" -> {
                val strokes = try { JSONArray(content) } catch (_: Exception) { JSONArray() }
                JSONObject()
                    .put("html", "")
                    .put("ink_strokes", strokes)
                    .put("raw_android_block_type", blockType)
            }
            "callout" -> JSONObject()
                .put("html", textToPcHtml(content))
                .put("accent", "#7E1E3A")
            "code" -> {
                val esc = content.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                JSONObject()
                    .put("html", "<pre><code>$esc</code></pre>")
                    .put("raw_android_block_type", "code")
                    .put("raw_content", content)
            }
            "query", "pdf_note", "audio_memo" -> JSONObject()
                .put("html", textToPcHtml(content))
                .put("raw_android_block_type", blockType)
                .put("raw_content", content)
            else -> JSONObject().put("html", textToPcHtml(content))
        }
        target.put("content_json", pcCj.toString())
        return target
    }
}
