package com.forgeyn.studio

import com.forgeyn.studio.core.DeviceIdentity
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.data.ChatRepository
import com.forgeyn.studio.data.OtaRepository
import com.forgeyn.studio.ui.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure platform laws the app ports. */
class PlatformLawsTest {

    // ── THE OTA VERSION LAW ───────────────────────────────────────────────────

    @Test
    fun `version compare follows the numeric segment law`() {
        assertTrue(OtaRepository.isNewer("2.0.1", "2.0.0"))
        assertTrue(OtaRepository.isNewer("2.1", "2.0.9"))
        assertTrue(OtaRepository.isNewer("3", "2.9.9.9"))
        assertTrue(OtaRepository.isNewer("2.0.0.1", "2.0.0"))
        assertFalse(OtaRepository.isNewer("2.0.0", "2.0.0"))
        assertFalse(OtaRepository.isNewer("1.9", "2.0"))
        assertFalse(OtaRepository.isNewer("2.0.0", "2.0.1"))
    }

    @Test
    fun `malformed versions are never newer (fail-safe)`() {
        assertFalse(OtaRepository.isNewer("", "2.0.0"))
        assertFalse(OtaRepository.isNewer("abc", "2.0.0"))
        assertFalse(OtaRepository.isNewer("2.0", "not-a-version"))
        assertFalse(OtaRepository.isNewer("v2.0.0", "2.0.0"))
        // The platform's own manifest regex:
        assertFalse(OtaRepository.VERSION_RE.matches("2.0.0.0.0")) // max 4 segments
        assertTrue(OtaRepository.VERSION_RE.matches("2.0.0"))
    }

    // ── THE REFRESH MARGIN LAW (120s) ─────────────────────────────────────────

    @Test
    fun `refresh when expiry is within the 2-minute margin`() {
        val nowMs = 1_800_000_000_000L // a realistic epoch-millis
        // 121s away → fresh (expiry in UNIX SECONDS, now in millis — the platform's units)
        val freshExpirySec = (nowMs + 121_000L) / 1000
        assertFalse(SessionManager.needsRefresh(freshExpirySec, nowMs))
        // 119s away → refresh (strictly inside the margin, the web's law)
        assertTrue(SessionManager.needsRefresh((nowMs + 119_000L) / 1000, nowMs))
        // past → refresh
        assertTrue(SessionManager.needsRefresh((nowMs - 1) / 1000, nowMs))
        // missing expiry → refresh
        assertTrue(SessionManager.needsRefresh(0, nowMs))
    }

    // ── THE DEVICE HASH LAW (the edge regex ^[A-Za-z0-9._:-]{10,200}$) ───────

    @Test
    fun `device hashes satisfy the platform edge regex`() {
        assertTrue(DeviceIdentity.isValidDeviceHash("android:0123456789abcdef"))
        assertTrue(DeviceIdentity.isValidDeviceHash("android-uuid:550e8400-e29b-41d4-a716-446655440000"))
        assertFalse(DeviceIdentity.isValidDeviceHash(null))
        assertFalse(DeviceIdentity.isValidDeviceHash("short"))
        assertFalse(DeviceIdentity.isValidDeviceHash("spaces are not allowed"))
        assertFalse(DeviceIdentity.isValidDeviceHash("no-symbols!"))
    }

    // ── THE TITLE LAW (deriveChatTitle, the web's exact rules) ───────────────

    @Test
    fun `deriveChatTitle mirrors the web`() {
        assertEquals("Build A Small Web App", ChatRepository.deriveChatTitle("build a small web app"))
        assertEquals("New Chat", ChatRepository.deriveChatTitle("   \n  "))
        assertEquals("One Two Three Four Five Six", ChatRepository.deriveChatTitle("one two three four five six seven eight"))
        val long = "word ".repeat(40)
        assertTrue(ChatRepository.deriveChatTitle(long).length <= 48)
        assertEquals("Hello World", ChatRepository.deriveChatTitle("hello world!!".replace("!!", "!")))
    }

    // ── THE OAUTH FRAGMENT PARSER ─────────────────────────────────────────────

    @Test
    fun `oauth fragments parse to token maps`() {
        val map = AppViewModel.parseFragment("access_token=abc.def&refresh_token=ghi&expires_in=3600&type=recovery")
        assertEquals("abc.def", map["access_token"])
        assertEquals("ghi", map["refresh_token"])
        assertEquals("recovery", map["type"])
        assertNull(map["missing"])
    }

    @Test
    fun `url-encoded fragments decode`() {
        val map = AppViewModel.parseFragment("error=access_denied&error_description=You%20cancelled")
        assertEquals("access_denied", map["error"])
        assertEquals("You cancelled", map["error_description"])
    }
}
