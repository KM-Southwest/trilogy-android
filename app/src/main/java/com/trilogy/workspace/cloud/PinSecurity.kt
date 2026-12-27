package com.trilogy.workspace.cloud

import com.trilogy.workspace.data.LocalRepository
import org.json.JSONObject
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Verifikasi PIN kompatibel 100% dengan `shell/security.py` & PWA:
 * PBKDF2-HMAC-SHA256, 120.000 iterasi, output 32 byte (hex).
 */
object PinSecurity {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) return ByteArray(0)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (pin.isEmpty() || saltHex.isBlank() || expectedHashHex.isBlank()) return false
        return try {
            val salt = hexToBytes(saltHex)
            if (salt.isEmpty()) return false
            val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val derived = factory.generateSecret(spec).encoded
            bytesToHex(derived).equals(expectedHashHex.trim(), ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun getSyncedPins(repo: LocalRepository): JSONObject? {
        return repo.list("planer", "security_pins")
            .firstOrNull { it.syncId == "suite-pins" }
            ?.data
    }

    fun isMasterPinEnabled(repo: LocalRepository): Boolean {
        val pins = getSyncedPins(repo) ?: return false
        val master = pins.optJSONObject("master_pin") ?: return false
        return master.optBoolean("enabled", false) &&
            master.optString("salt", "").isNotBlank() &&
            master.optString("hash", "").isNotBlank()
    }

    fun verifyMasterPin(repo: LocalRepository, entered: String): Boolean {
        val master = getSyncedPins(repo)?.optJSONObject("master_pin") ?: return true
        return verifyPin(entered, master.optString("salt", ""), master.optString("hash", ""))
    }

    fun isModulePinEnabled(repo: LocalRepository, moduleKey: String): Boolean {
        val mod = getSyncedPins(repo)
            ?.optJSONObject("module_pins")
            ?.optJSONObject(moduleKey)
            ?: return false
        return mod.optBoolean("enabled", false) &&
            mod.optString("salt", "").isNotBlank() &&
            mod.optString("hash", "").isNotBlank()
    }

    fun verifyModulePin(repo: LocalRepository, moduleKey: String, entered: String): Boolean {
        val mod = getSyncedPins(repo)
            ?.optJSONObject("module_pins")
            ?.optJSONObject(moduleKey)
            ?: return true
        return verifyPin(entered, mod.optString("salt", ""), mod.optString("hash", ""))
    }

    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        return bytesToHex(salt) to bytesToHex(derived)
    }

    private fun getOrCreatePinsObj(repo: LocalRepository): JSONObject {
        val existing = getSyncedPins(repo)
        return if (existing != null) JSONObject(existing.toString()) else JSONObject()
    }

    fun setMasterPin(repo: LocalRepository, pin: String) {
        val (salt, hash) = hashPin(pin)
        val root = getOrCreatePinsObj(repo)
        root.put("master_pin", JSONObject().put("enabled", true).put("salt", salt).put("hash", hash))
        repo.upsertLocalEdit("planer", "security_pins", "suite-pins", root)
    }

    fun disableMasterPin(repo: LocalRepository) {
        val root = getOrCreatePinsObj(repo)
        val cur = root.optJSONObject("master_pin") ?: JSONObject()
        cur.put("enabled", false)
        root.put("master_pin", cur)
        repo.upsertLocalEdit("planer", "security_pins", "suite-pins", root)
    }

    fun setModulePin(repo: LocalRepository, moduleKey: String, pin: String) {
        val (salt, hash) = hashPin(pin)
        val root = getOrCreatePinsObj(repo)
        val mods = root.optJSONObject("module_pins") ?: JSONObject()
        mods.put(moduleKey, JSONObject().put("enabled", true).put("salt", salt).put("hash", hash))
        root.put("module_pins", mods)
        repo.upsertLocalEdit("planer", "security_pins", "suite-pins", root)
    }

    fun disableModulePin(repo: LocalRepository, moduleKey: String) {
        val root = getOrCreatePinsObj(repo)
        val mods = root.optJSONObject("module_pins") ?: JSONObject()
        val cur = mods.optJSONObject(moduleKey) ?: JSONObject()
        cur.put("enabled", false)
        mods.put(moduleKey, cur)
        root.put("module_pins", mods)
        repo.upsertLocalEdit("planer", "security_pins", "suite-pins", root)
    }
}
