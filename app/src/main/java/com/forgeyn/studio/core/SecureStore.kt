package com.forgeyn.studio.core

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * THE SECURED STORE — the platform's storage law, translated to native
 * Android. On the web the law is "no sqlite, no localStorage, no
 * sessionStorage — only Supabase and secured cookies": cookies because
 * they are HttpOnly/Secure and unreadable by third-party scripts. A
 * native app has no browser, so the sanctioned equivalent is the
 * Android Keystore-backed encrypted store:
 *
 *  • EncryptedSharedPreferences (AES-256-GCM keys, hardware-backed by
 *    the Android Keystore — no other process can read a byte)
 *  • nothing ever in plain SharedPreferences, sqlite, or any file
 *    readable by other apps; no WebView is ever created, so no
 *    script-readable surface exists at all
 *  • backups are excluded (data_extraction_rules + allowBackup=false)
 *    — Keystore keys cannot leave the device, so a restored copy
 *    could never decrypt anyway.
 *
 * Contents (the whole state of this store):
 *  • the session tokens (access/refresh/expiry/user) — the "cookie jar"
 *  • the stable device fingerprint fallback (when ANDROID_ID is absent)
 *  • the theme choice + the OTA "skip this version" note — UI state only
 */
class SecureStore(context: Context) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "forgeyn_secure_store",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    // ── the session (the "secured cookie" lane) ──────────────────────────────

    fun saveSession(access: String, refresh: String, expiresAtSec: Long, userId: String, email: String) {
        prefs.edit()
            .putString(K_ACCESS, access)
            .putString(K_REFRESH, refresh)
            .putLong(K_EXPIRY, expiresAtSec)
            .putString(K_USER_ID, userId)
            .putString(K_EMAIL, email)
            .apply()
    }

    fun readSession(): StoredSession? {
        val access = prefs.getString(K_ACCESS, null) ?: return null
        val refresh = prefs.getString(K_REFRESH, null) ?: return null
        if (access.isBlank() || refresh.isBlank()) return null
        return StoredSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtSec = prefs.getLong(K_EXPIRY, 0L),
            userId = prefs.getString(K_USER_ID, null) ?: "",
            email = prefs.getString(K_EMAIL, null) ?: "",
        )
    }

    fun clearSession() {
        prefs.edit()
            .remove(K_ACCESS).remove(K_REFRESH).remove(K_EXPIRY)
            .remove(K_USER_ID).remove(K_EMAIL)
            .apply()
    }

    // ── the device fingerprint fallback ──────────────────────────────────────

    var deviceIdFallback: String?
        get() = prefs.getString(K_DEVICE_FALLBACK, null)
        set(value) {
            prefs.edit().putString(K_DEVICE_FALLBACK, value).apply()
        }

    // ── UI state ─────────────────────────────────────────────────────────────

    var themeMode: String
        get() = prefs.getString(K_THEME, ThemeMode.SYSTEM) ?: ThemeMode.SYSTEM
        set(value) {
            prefs.edit().putString(K_THEME, value).apply()
        }

    var otaSkippedVersion: String?
        get() = prefs.getString(K_OTA_SKIP, null)
        set(value) {
            prefs.edit().putString(K_OTA_SKIP, value).apply()
        }

    /** The pending post-OAuth recovery flow marker (see MainActivity's deep-link parsing). */
    var pendingRecovery: Boolean
        get() = prefs.getBoolean(K_PENDING_RECOVERY, false)
        set(value) {
            prefs.edit().putBoolean(K_PENDING_RECOVERY, value).apply()
        }

    private companion object {
        const val K_ACCESS = "session_access"
        const val K_REFRESH = "session_refresh"
        const val K_EXPIRY = "session_expiry"
        const val K_USER_ID = "session_user_id"
        const val K_EMAIL = "session_email"
        const val K_DEVICE_FALLBACK = "device_fallback"
        const val K_THEME = "theme_mode"
        const val K_OTA_SKIP = "ota_skipped_version"
        const val K_PENDING_RECOVERY = "pending_recovery"
    }
}

/** The session material exactly as the platform mints it (a Supabase JWT session). */
data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtSec: Long,
    val userId: String,
    val email: String,
)

object ThemeMode {
    const val LIGHT = "light"
    const val DARK = "dark"
    const val SYSTEM = "system"
    fun from(value: String): String = when (value) {
        LIGHT, DARK -> value
        else -> SYSTEM
    }
}
