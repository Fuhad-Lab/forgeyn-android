package com.forgeyn.studio.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forgeyn.studio.AppContainer
import com.forgeyn.studio.core.StoredSession
import com.forgeyn.studio.data.AuthRepository
import com.forgeyn.studio.data.ChatRepository
import com.forgeyn.studio.data.OtaRepository
import com.forgeyn.studio.ota.OtaInstaller
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * THE APP STATE — one ViewModel, the whole app (a four-screen native
 * app: a hand-managed back stack beats a navigation framework).
 *
 * Owns: the boot restore, the deep-link OAuth completion (THE core of
 * this rewrite — provider sign-in lands back IN THE APP), the screen
 * stack, and the OTA lifecycle (check → banner → download → install).
 */
class AppViewModel(val container: AppContainer) : ViewModel() {

    // ── the screens ───────────────────────────────────────────────────────────

    sealed class Screen {
        data object Auth : Screen()
        data object Home : Screen()
        data object Settings : Screen()
        data class Chat(
            val projectId: String,
            val title: String,
            val seedPrompt: String? = null,
        ) : Screen()
    }

    private val _stack = MutableStateFlow<List<Screen>>(listOf(Screen.Auth))
    val stack: StateFlow<List<Screen>> = _stack
    val screen: Screen get() = _stack.value.last()

    fun navigate(to: Screen) {
        _stack.value = (_stack.value + to).takeLast(8)
    }

    fun goBack(): Boolean = if (_stack.value.size > 1) {
        _stack.value = _stack.value.dropLast(1)
        true
    } else {
        false
    }

    fun resetTo(screen: Screen) {
        _stack.value = listOf(screen)
    }

    // ── session / boot ────────────────────────────────────────────────────────

    val session = container.session.session
    val deviceHash: String get() = container.deviceHash
    val config = container.config

    /** A transient, user-facing message (OAuth result, OTA events…). */
    val toast = MutableStateFlow<String?>(null)

    fun consumeToast() {
        toast.value = null
    }

    fun announce(message: String) {
        toast.value = message
    }

    init {
        // THE FIRST SCREEN LAW: a stored session (60-day refresh lane) boots
        // straight into the app; no session → the sign-in gate.
        _stack.value = listOf(if (session.value != null) Screen.Home else Screen.Auth)
        viewModelScope.launch { watchSession() }
    }

    private suspend fun watchSession() {
        // When the session flips to null (signed out / revoked), land on Auth.
        session.collect { s ->
            if (s == null && _stack.value.last() != Screen.Auth) {
                resetTo(Screen.Auth)
            }
        }
    }

    // ── THE DEEP-LINK OAUTH LANE ──────────────────────────────────────────────

    /** The recovery session parsed from a deep link, awaiting a new password. */
    val pendingRecovery = MutableStateFlow<StoredSession?>(null)
    val authBusy = MutableStateFlow(false)

    /**
     * Handle an incoming forgeyn://auth-callback deep link — the Custom
     * Tab handoff that ends provider sign-in IN THE APP:
     *
     *  • fragment form #access_token=…&refresh_token=…&type=recovery|signup|…
     *    → adopt + device-confirm (or park as a recovery flow)
     *  • query form ?auth=github&status=ok&otc=… → github-exchange + device-confirm
     *  • query form ?auth=github&status=error&message=… → honest error
     *  • fragment form #error=… → honest error
     */
    fun handleDeepLink(uri: Uri) {
        val fragment = uri.fragment ?: ""
        val fragmentParams = parseFragment(fragment)

        // Google / recovery fragment lane.
        val access = fragmentParams["access_token"]
        val refresh = fragmentParams["refresh_token"]
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            val expiresIn = fragmentParams["expires_in"]?.toLongOrNull()
            val expiresAt = System.currentTimeMillis() / 1000 + (expiresIn ?: 3600L)
            val type = fragmentParams["type"]
            if (type == "recovery") {
                // Park the recovery session — the New Password screen completes it.
                pendingRecovery.value = StoredSession(access, refresh, expiresAt, "", "")
                container.secureStore.pendingRecovery = true
                toast.value = "Choose a new password to finish"
                return
            }
            completeOAuth(StoredSession(access, refresh, expiresAt, "", ""))
            return
        }

        val query = uri.getQueryParameterNames().associateWith { key -> uri.getQueryParameter(key) ?: "" }
        val status = query["status"]

        // GitHub OTC lane.
        if (query["auth"] == "github" && status == "ok") {
            val otc = query["otc"]
            if (!otc.isNullOrBlank()) {
                authBusy.value = true
                viewModelScope.launch {
                    try {
                        container.auth.githubExchange(otc, deviceHash)
                        toast.value = "Signed in with GitHub!"
                    } catch (e: Exception) {
                        toast.value = e.message ?: "GitHub sign-in failed. Please try again."
                    } finally {
                        authBusy.value = false
                    }
                }
            }
            return
        }
        if (query["auth"] == "github" && status == "error") {
            toast.value = friendlyAuthError(query["message"] ?: "GitHub sign-in failed. Please try again.")
            return
        }

        // Provider error fragment (#error=access_denied…).
        val error = fragmentParams["error"] ?: fragmentParams["error_description"]
        if (error != null) {
            toast.value = friendlyAuthError(error)
        }
    }

    /** Adopt OAuth tokens + run the device gate (the web gateway's law). */
    private fun completeOAuth(s: StoredSession) {
        authBusy.value = true
        viewModelScope.launch {
            try {
                container.auth.adoptAndConfirm(s, deviceHash)
                toast.value = "Signed in!"
            } catch (e: Exception) {
                toast.value = e.message ?: "Sign-in failed. Please try again."
            } finally {
                authBusy.value = false
            }
        }
    }

    /** The recovery lane's finish: set the new password with the recovery session. */
    fun completeRecovery(password: String) {
        val s = pendingRecovery.value ?: return
        viewModelScope.launch {
            authBusy.value = true
            try {
                container.auth.updatePassword(s.accessToken, password)
                container.auth.deviceConfirm(s.accessToken, s.refreshToken, s.expiresAtSec, deviceHash)
                pendingRecovery.value = null
                container.secureStore.pendingRecovery = false
                toast.value = "Password updated — you're signed in"
            } catch (e: Exception) {
                toast.value = e.message ?: "The password could not be updated."
            } finally {
                authBusy.value = false
            }
        }
    }

    fun cancelRecovery() {
        pendingRecovery.value = null
        container.secureStore.pendingRecovery = false
    }

    // ── OTA ───────────────────────────────────────────────────────────────────

    val otaManifest = MutableStateFlow<OtaRepository.UpdateManifest?>(null)
    val otaProgress = MutableStateFlow<Pair<Long, Long>?>(null)
    val otaDownloaded = MutableStateFlow<File?>(null)
    val otaBusy = MutableStateFlow(false)
    private var otaCheckJob: Job? = null

    /** Launch-time check (silent; only banners a REAL newer version). */
    fun checkForUpdates(context: Context, force: Boolean = false) {
        if (!force && otaManifest.value != null) return
        otaCheckJob?.cancel()
        otaCheckJob = viewModelScope.launch {
            val manifest = container.ota.check() ?: return@launch
            if (OtaRepository.isNewer(manifest.version, config.appVersion)) {
                if (container.secureStore.otaSkippedVersion == manifest.version && !force) return@launch
                otaManifest.value = manifest
            } else {
                otaManifest.value = null
            }
            // Prune stale downloads.
            OtaInstaller.prune(context.filesDir, config.appVersion)
        }
    }

    /** "Download update" → the app's private ota dir. */
    fun downloadUpdate(context: Context) {
        val manifest = otaManifest.value ?: return
        if (otaBusy.value) return
        viewModelScope.launch {
            otaBusy.value = true
            try {
                val apk = container.ota.downloadApk(manifest, context.filesDir) { done, total ->
                    otaProgress.value = done to total
                }
                otaDownloaded.value = apk
                toast.value = "Update downloaded — tap Install"
            } catch (e: Exception) {
                toast.value = "The update could not be downloaded. Please try again."
            } finally {
                otaBusy.value = false
                otaProgress.value = null
            }
        }
    }

    fun installUpdate(context: Context): Boolean {
        val apk = otaDownloaded.value ?: return false
        val ok = OtaInstaller.install(context, apk)
        if (!ok) toast.value = "The installer could not be opened."
        return ok
    }

    fun skipUpdate() {
        otaManifest.value?.let { container.secureStore.otaSkippedVersion = it.version }
        otaManifest.value = null
    }

    // ── providers' public surface for the auth screen ────────────────────────

    /** The email/password lanes — called from a Compose coroutine scope; they throw on failure. */
    suspend fun signIn(email: String, password: String): com.forgeyn.studio.data.AuthRepository.SignInResult =
        container.auth.signIn(email, password, deviceHash)

    suspend fun signUp(email: String, password: String): com.forgeyn.studio.data.AuthRepository.SignInResult =
        container.auth.signUp(email, password, deviceHash)

    suspend fun verifyCode(email: String, code: String): com.forgeyn.studio.data.AuthRepository.SignInResult =
        container.auth.verifyCode(email, code, deviceHash)

    suspend fun resendVerification(email: String) = container.auth.resendVerification(email)

    suspend fun resetPassword(email: String) = container.auth.resetPassword(email)

    /** THE CHAT MINT (the web's startChatFlow): create the chat project, then hand (projectId, title) back for navigation. */
    fun startChat(prompt: String, onError: (String) -> Unit = {}, onReady: (projectId: String, title: String) -> Unit) {
        viewModelScope.launch {
            try {
                val projectId = container.chat.createChatProject(prompt)
                val title = ChatRepository.deriveChatTitle(prompt)
                onReady(projectId, title)
            } catch (e: Exception) {
                toast.value = e.message ?: "The chat could not be started. Please try again."
                onError(e.message ?: "")
            }
        }
    }

    /** Sign out: best-effort revoke + local clear (the session flow resets to Auth). */
    fun signOut() {
        viewModelScope.launch {
            container.auth.signOut()
        }
    }

    fun openGoogle(context: Context): Job = viewModelScope.launch {
        authBusy.value = true
        try {
            val url = container.auth.googleStart()
            openCustomTab(context, url)
        } catch (e: Exception) {
            toast.value = e.message ?: "Google sign-in failed. Please try email."
        } finally {
            authBusy.value = false
        }
    }

    fun openGithub(context: Context): Job = viewModelScope.launch {
        authBusy.value = true
        try {
            val url = container.auth.githubStart()
            openCustomTab(context, url)
        } catch (e: Exception) {
            toast.value = e.message ?: "GitHub sign-in failed. Please try email."
        } finally {
            authBusy.value = false
        }
    }

    private fun openCustomTab(context: Context, url: String) {
        // THE CUSTOM TAB LAW: OAuth NEVER runs in an embedded WebView
        // (Google blocks it) and never inside the app's own process —
        // the provider page opens in a Chrome Custom Tab, and the
        // platform's registered deep link hands the result back to THIS
        // app. Degrades to the plain VIEW intent when no tab-capable
        // browser exists.
        try {
            val tab = androidx.browser.customtabs.CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(false)
                .build()
            tab.launchUrl(context, Uri.parse(url))
        } catch (e: Exception) {
            try {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (e2: Exception) {
                toast.value = "The sign-in page could not be opened."
            }
        }
    }

    companion object {
        /** Parse `#a=1&b=2` into a map (URL-decoded). */
        fun parseFragment(fragment: String): Map<String, String> {
            if (fragment.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (pair in fragment.split('&')) {
                val i = pair.indexOf('=')
                if (i <= 0) continue
                val k = java.net.URLDecoder.decode(pair.substring(0, i), "UTF-8")
                val v = java.net.URLDecoder.decode(pair.substring(i + 1), "UTF-8")
                out[k] = v
            }
            return out
        }

        /** The backend's machine error codes → the platform's own friendly copy (the web's table). */
        fun friendlyAuthError(message: String): String = when {
            message.contains("exchange_failed", true) -> "GitHub could not complete the sign-in. Please try again."
            message.contains("session_failed", true) -> "Your session could not be created. Please try again."
            message.contains("no_email", true) -> "Your GitHub account has no public email. Add one on GitHub, then try again."
            message.contains("access_denied", true) -> "The sign-in was cancelled."
            else -> message.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }.take(140)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(container) as T
    }
}
