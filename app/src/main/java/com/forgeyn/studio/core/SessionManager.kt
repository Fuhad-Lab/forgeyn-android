package com.forgeyn.studio.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicReference

/**
 * THE SESSION MANAGER — the native translation of the platform's
 * session law.
 *
 * On the web the Supabase JWT lives in an HttpOnly cookie and the
 * same-origin proxy attaches it + refreshes near-expiry sessions
 * transparently. The native app holds the same tokens in the
 * Keystore-encrypted store (the "secured cookie" equivalent) and does
 * exactly what the proxy does:
 *
 *  • attaches `Authorization: Bearer <access_token>` to every
 *    authenticated edge call
 *  • refreshes when expiry is within REFRESH_MARGIN_MS (120s — the
 *    platform's own margin), single-flight, via the auth-session edge
 *    {action:"refresh"} lane (never any direct Supabase dial)
 *  • one retry when a call answered 401 with a stale token (refresh,
 *    then replay once — then sign the user out honestly).
 */
class SessionManager(
    private val store: SecureStore,
    private val edge: EdgeClient,
) {
    private val mutex = Mutex()

    private val _session = MutableStateFlow<StoredSession?>(store.readSession())
    val session: StateFlow<StoredSession?> = _session

    private val refreshing = AtomicReference<StoredSession?>(null)

    /** The platform's refresh margin — 2 minutes before expiry. */
    val signedIn: Boolean get() = _session.value != null
    val userId: String get() = _session.value?.userId ?: ""
    val email: String get() = _session.value?.email ?: ""

    /** Adopt tokens minted by any flow (sign-in / OAuth deep link / exchange). */
    fun adopt(access: String, refresh: String, expiresAtSec: Long, userId: String, email: String) {
        val s = StoredSession(access, refresh, expiresAtSec, userId, email)
        store.saveSession(access, refresh, expiresAtSec, userId, email)
        _session.value = s
    }

    fun signOutLocal() {
        store.clearSession()
        _session.value = null
    }

    /**
     * A valid, fresh Bearer — refreshing first when inside the margin.
     * Returns null when there is no session.
     */
    suspend fun bearer(): String? {
        val current = _session.value ?: return null
        if (!needsRefresh(current.expiresAtSec, nowMs())) return current.accessToken
        return refresh(current.refreshToken)?.accessToken ?: current.accessToken
    }

    /**
     * One-shot 401 recovery: refresh and return the new Bearer, or null
     * when unrecoverable (the caller signs the user out honestly).
     */
    suspend fun refreshAfter401(): String? {
        val current = _session.value ?: return null
        return refresh(current.refreshToken)?.accessToken
    }

    /** The refresh lane: auth-session {action:"refresh"} — single-flight. */
    private suspend fun refresh(refreshToken: String): StoredSession? = mutex.withLock {
        val live = _session.value
        // Another coroutine may have refreshed while this one waited.
        if (live != null && !needsRefresh(live.expiresAtSec, nowMs())) return live
        return try {
            val res = edge.postJson(
                "auth-session",
                buildJsonObject {
                    put("action", "refresh")
                    put("refresh_token", refreshToken)
                },
            )
            val s = parseSessionPayload(res, live) ?: return null
            store.saveSession(s.accessToken, s.refreshToken, s.expiresAtSec, s.userId, s.email)
            _session.value = s
            s
        } catch (_: Exception) {
            null
        }
    }

    /** Sign-out lane (best-effort revoke server-side, always local-clear). */
    suspend fun revokeAndClear() {
        val current = _session.value
        if (current != null) {
            try {
                edge.postJson(
                    "auth-session",
                    buildJsonObject {
                        put("action", "sign-out")
                        put("access_token", current.accessToken)
                        put("refresh_token", current.refreshToken)
                    },
                )
            } catch (_: Exception) {
                // Best-effort by law (the web's gateway behaves the same).
            }
        }
        signOutLocal()
    }

    companion object {
        const val REFRESH_MARGIN_MS = 120_000L

        fun nowMs(): Long = System.currentTimeMillis()

        /** The pure margin law (unit-tested): refresh when expiry-now < margin. */
        fun needsRefresh(expiresAtSec: Long, nowMs: Long): Boolean =
            expiresAtSec <= 0 || (expiresAtSec * 1000 - nowMs) < REFRESH_MARGIN_MS

        /** Parse the platform's {session:{access_token,refresh_token,expires_at}, user:{id,email}} payload. */
        fun parseSessionPayload(res: kotlinx.serialization.json.JsonObject, previous: StoredSession?): StoredSession? {
            val sessionObj = res["session"]?.jsonObject ?: return null
            val access = sessionObj["access_token"]?.jsonPrimitive?.content ?: return null
            val refresh = sessionObj["refresh_token"]?.jsonPrimitive?.content ?: return null
            val expiresAt = sessionObj["expires_at"]?.jsonPrimitive?.long
                ?: (nowMs() / 1000 + 3600)
            val userObj = res["user"]?.jsonObject
            val userId = userObj?.get("id")?.jsonPrimitive?.content ?: previous?.userId ?: ""
            val email = userObj?.get("email")?.jsonPrimitive?.content ?: previous?.email ?: ""
            if (access.isBlank() || refresh.isBlank()) return null
            return StoredSession(access, refresh, expiresAt, userId, email)
        }
    }
}
