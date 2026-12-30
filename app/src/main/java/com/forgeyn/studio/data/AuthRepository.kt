package com.forgeyn.studio.data

import com.forgeyn.studio.core.AppBuildConfig
import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.core.edgeBody
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * THE AUTH REPOSITORY — every session operation the platform serves,
 * through the SAME edge functions the website uses:
 *
 *   auth-session {action:"sign-in"|"sign-up"|"verify-code"|
 *                        "resend-verification"|"refresh"|"sign-out"|
 *                        "google-start"|"reset-password"|"update-password",
 *                 …, device_hash}
 *   auth-oauth    {action:"github-start", origin?, app_redirect?} and
 *                 {action:"github-exchange", otc}
 *
 * THE DEEP-LINK OAUTH LAW (the owner's order behind this whole
 * rewrite): a provider sign-in runs in a Chrome Custom Tab and lands
 * back IN THE APP via forgeyn://auth-callback — never on the website's
 * /auth page:
 *
 *   • Google — google-start {redirectTo: forgeyn://auth-callback} →
 *     authorize_url → Custom Tab → Supabase callback → the deep link
 *     with #access_token=…&refresh_token=… (the platform's registered
 *     Supabase uri_allow-list entry, wildcard pattern included).
 *   • GitHub — github-start {app_redirect: forgeyn://auth-callback} →
 *     authorize_url → Custom Tab → GitHub → the edge callback → the
 *     deep link with ?auth=github&status=ok&otc=… (the backend's
 *     registered app-redirect lane mints the redirect).
 *   • The app then runs device-confirm (the post-issuance
 *     One-Account-Per-Device gate) exactly like the web gateway does.
 */
class AuthRepository(
    private val edge: EdgeClient,
    private val session: SessionManager,
    private val config: AppBuildConfig,
) {
    class AuthException(message: String) : Exception(message)

    // ── email / password (auth-session lane) ──────────────────────────────────

    /** Returns true when a session was minted; false when a verification email is required first. */
    suspend fun signIn(email: String, password: String, deviceHash: String): SignInResult {
        val res = edge.postJson(
            "auth-session",
            edgeBody(
                "action" to p("sign-in"),
                "email" to p(email),
                "password" to p(password),
                "device_hash" to p(deviceHash),
            ),
        )
        return resultFrom(res)
    }

    suspend fun signUp(email: String, password: String, deviceHash: String): SignInResult {
        val res = edge.postJson(
            "auth-session",
            edgeBody(
                "action" to p("sign-up"),
                "email" to p(email),
                "password" to p(password),
                "device_hash" to p(deviceHash),
            ),
        )
        return resultFrom(res)
    }

    suspend fun verifyCode(email: String, code: String, deviceHash: String): SignInResult {
        val res = edge.postJson(
            "auth-session",
            edgeBody(
                "action" to p("verify-code"),
                "email" to p(email),
                "code" to p(code),
                "device_hash" to p(deviceHash),
            ),
        )
        return resultFrom(res)
    }

    suspend fun resendVerification(email: String) {
        edge.postJson(
            "auth-session",
            edgeBody("action" to p("resend-verification"), "email" to p(email)),
        )
    }

    suspend fun resetPassword(email: String) {
        // redirectTo = the app deep link → the recovery email hands the
        // recovery session back to the app (the Set a new password lane).
        edge.postJson(
            "auth-session",
            edgeBody("action" to p("reset-password"), "email" to p(email), "redirectTo" to p(config.authDeepLink)),
        )
    }

    suspend fun updatePassword(accessToken: String, password: String) {
        edge.postJson(
            "auth-session",
            edgeBody("action" to p("update-password"), "access_token" to p(accessToken), "password" to p(password)),
        )
    }

    // ── OAuth providers (Custom Tab + deep link) ───────────────────────────────

    /** Google — returns the authorize_url the app opens in a Custom Tab. */
    suspend fun googleStart(): String {
        val res = edge.postJson(
            "auth-session",
            edgeBody(
                "action" to p("google-start"),
                "redirectTo" to p(config.authDeepLink),
            ),
        )
        val url = res["authorize_url"]?.jsonPrimitive?.content
            ?: throw AuthException("Google sign-in is unavailable right now. Please try email.")
        return url
    }

    /** GitHub — returns the authorize_url (the registered app_redirect rides the HMAC state). */
    suspend fun githubStart(): String {
        val res = edge.postJson(
            "auth-oauth",
            edgeBody(
                "action" to p("github-start"),
                "app_redirect" to p(config.authDeepLink),
            ),
        )
        val url = res["authorize_url"]?.jsonPrimitive?.content
            ?: throw AuthException("GitHub sign-in is unavailable right now. Please try email.")
        return url
    }

    /** Redeem the one-time code that rode the deep link (GitHub lane). */
    suspend fun githubExchange(otc: String, deviceHash: String) {
        val res = edge.postJson(
            "auth-oauth",
            edgeBody(
                "action" to p("github-exchange"),
                "otc" to p(otc),
            ),
        )
        val parsed = SessionManager.parseSessionPayload(res, null)
            ?: throw AuthException("The sign-in response was incomplete. Please try again.")
        adoptAndConfirm(parsed, deviceHash)
    }

    /** device-confirm — the post-issuance gate every redirect-minted session runs (the web gateway's law). */
    suspend fun deviceConfirm(access: String, refresh: String, expiresAt: Long, deviceHash: String) {
        try {
            edge.postJson(
                "auth-session",
                edgeBody(
                    "action" to p("device-confirm"),
                    "access_token" to p(access),
                    "refresh_token" to p(refresh),
                    "device_hash" to p(deviceHash),
                ),
            )
        } catch (e: Exception) {
            // A rejected device binding revokes the session — honest sign-out.
            session.signOutLocal()
            throw AuthException(e.message ?: "We couldn't verify this device. Please try again.")
        }
    }

    /** Adopt OAuth-fragment tokens, then run the device gate. */
    suspend fun adoptAndConfirm(s: com.forgeyn.studio.core.StoredSession, deviceHash: String) {
        session.adopt(s.accessToken, s.refreshToken, s.expiresAtSec, s.userId, s.email)
        deviceConfirm(s.accessToken, s.refreshToken, s.expiresAtSec, deviceHash)
    }

    suspend fun signOut() {
        session.revokeAndClear()
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    sealed class SignInResult {
        data class SignedIn(val email: String) : SignInResult()
        data class VerificationRequired(val email: String) : SignInResult()
    }

    private fun resultFrom(res: JsonObject): SignInResult {
        val parsed = SessionManager.parseSessionPayload(res, null)
        if (parsed != null) {
            session.adopt(parsed.accessToken, parsed.refreshToken, parsed.expiresAtSec, parsed.userId, parsed.email)
            return SignInResult.SignedIn(parsed.email)
        }
        val verification = (res["verification_required"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
        if (verification) {
            val user = res["user"] as? JsonObject
            val email = user?.get("email")?.jsonPrimitive?.content ?: ""
            return SignInResult.VerificationRequired(email)
        }
        throw AuthException("The sign-in response was incomplete. Please try again.")
    }

    private fun p(value: String) = kotlinx.serialization.json.JsonPrimitive(value)
}
