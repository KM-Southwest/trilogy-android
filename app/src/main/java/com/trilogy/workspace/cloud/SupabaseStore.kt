package com.trilogy.workspace.cloud

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Penyimpanan aman berbasis Android Keystore (perangkat tepercaya).
 * Menyimpan token Supabase & passphrase sehingga tidak perlu diketik ulang tiap buka aplikasi.
 */
class SecureStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "trilogy_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        context.getSharedPreferences("trilogy_fallback_prefs", Context.MODE_PRIVATE)
    }

    var supabaseUrl: String
        get() = prefs.getString("supabase_url", DEFAULT_SUPABASE_URL) ?: DEFAULT_SUPABASE_URL
        set(v) = prefs.edit().putString("supabase_url", v.trim()).apply()

    var supabaseKey: String
        get() = prefs.getString("supabase_key", DEFAULT_SUPABASE_KEY) ?: DEFAULT_SUPABASE_KEY
        set(v) = prefs.edit().putString("supabase_key", v.trim()).apply()

    var userId: String
        get() = prefs.getString("user_id", "") ?: ""
        set(v) = prefs.edit().putString("user_id", v).apply()

    var userEmail: String
        get() = prefs.getString("user_email", "") ?: ""
        set(v) = prefs.edit().putString("user_email", v).apply()

    var accessToken: String
        get() = prefs.getString("access_token", "") ?: ""
        set(v) = prefs.edit().putString("access_token", v).apply()

    var refreshToken: String
        get() = prefs.getString("refresh_token", "") ?: ""
        set(v) = prefs.edit().putString("refresh_token", v).apply()

    var passphrase: String
        get() = prefs.getString("passphrase", "") ?: ""
        set(v) = prefs.edit().putString("passphrase", v).apply()

    var encryptRecords: Boolean
        get() = prefs.getBoolean("encrypt_records", true)
        set(v) = prefs.edit().putBoolean("encrypt_records", v).apply()

    var themePreset: String
        get() = prefs.getString("theme_preset", "obsidian_maroon") ?: "obsidian_maroon"
        set(v) = prefs.edit().putString("theme_preset", v).apply()

    var appMode: String
        get() = prefs.getString("app_mode", "Dalam") ?: "Dalam"
        set(v) = prefs.edit().putString("app_mode", v).apply()

    var syncLockedNotebooks: Boolean
        get() = prefs.getBoolean("sync_locked_notebooks", false)
        set(v) = prefs.edit().putBoolean("sync_locked_notebooks", v).apply()

    var lastSyncAt: String
        get() = prefs.getString("last_sync_at", "") ?: ""
        set(v) = prefs.edit().putString("last_sync_at", v).apply()

    var reminderHours: Int
        get() = prefs.getInt("reminder_hours", 24)
        set(v) = prefs.edit().putInt("reminder_hours", v.coerceIn(1, 720)).apply()

    var lastSyncIso: String
        get() = prefs.getString("last_sync_iso", "") ?: ""
        set(v) = prefs.edit().putString("last_sync_iso", v).apply()

    var lastFullBackupMillis: Long
        get() = prefs.getLong("last_full_backup_ms", 0L)
        set(v) = prefs.edit().putLong("last_full_backup_ms", v).apply()

    var snoozeUntilMillis: Long
        get() = prefs.getLong("snooze_until_ms", 0L)
        set(v) = prefs.edit().putLong("snooze_until_ms", v).apply()

    var autoSyncOnBackground: Boolean
        get() = prefs.getBoolean("auto_sync_bg", true)
        set(v) = prefs.edit().putBoolean("auto_sync_bg", v).apply()

    fun isFullBackupDue(): Boolean {
        val now = System.currentTimeMillis()
        if (now < snoozeUntilMillis) return false
        if (lastFullBackupMillis == 0L) return isSignedIn()
        return (now - lastFullBackupMillis) >= reminderHours * 3600_000L
    }

    fun snoozeBackupReminder(hours: Int = 2) {
        snoozeUntilMillis = System.currentTimeMillis() + hours * 3600_000L
    }

    fun isSignedIn(): Boolean = userId.isNotEmpty() && accessToken.isNotEmpty()

    fun clearSession() {
        prefs.edit()
            .remove("user_id")
            .remove("user_email")
            .remove("access_token")
            .remove("refresh_token")
            .apply()
    }

    companion object {
        const val DEFAULT_SUPABASE_URL = "https://gjvaytafdfooeskvpwuz.supabase.co"
        const val DEFAULT_SUPABASE_KEY = "sb_publishable_9wQ2WiStCQv4hWKgDMMPUw_HqqO3ITL"
    }
}
