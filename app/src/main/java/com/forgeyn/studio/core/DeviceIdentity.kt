package com.forgeyn.studio.core

import android.provider.Settings
import java.util.UUID

/**
 * THE DEVICE FINGERPRINT (the One-Account-Per-Device lane).
 *
 * The web collects a ThumbmarkJS visitor id and the backend's device
 * judge enforces one account per device; the native app supplies the
 * same lane with the platform-native device identifier:
 *
 *  • Settings.Secure.ANDROID_ID — a per-device + per-signing-key value
 *    that resets only on factory reset or when the app's signing key
 *    changes; it is exactly the "stable per install identity" the
 *    judge wants and it is never a credential.
 *  • Fallback (some OEMs return null): a random UUID minted ONCE and
 *    kept in the encrypted store — stable for this install.
 *
 * The shape must satisfy the platform's edge regex
 * ^[A-Za-z0-9._:-]{10,200}$ — the "android:" prefix plus 16 hex chars
 * is 24 characters of exactly that alphabet.
 */
object DeviceIdentity {

    /** The canonical device_hash for auth calls (stable per install). */
    fun deviceHash(context: android.content.Context, secureStore: SecureStore): String {
        val androidId = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) {
            null
        }
        val hex = androidId?.trim()?.takeIf { it.length in 8..32 && it.all { c -> c.isDigit() || c in 'a'..'f' || c in 'A'..'F' } }
        if (hex != null) return "android:$hex"

        // Null/odd ANDROID_ID (rare OEM builds) → the one-time UUID lane.
        val existing = secureStore.deviceIdFallback
        if (existing != null) return existing
        val generated = "android-uuid:${UUID.randomUUID()}"
        secureStore.deviceIdFallback = generated
        return generated
    }

    /** The pure validity check (mirrors the edge's DEVICE_RE) — unit-tested. */
    fun isValidDeviceHash(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val v = value.trim()
        if (v.length !in 10..200) return false
        return v.all { c -> c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '.' || c == '_' || c == ':' || c == '-' }
    }
}
