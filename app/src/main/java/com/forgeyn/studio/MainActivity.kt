package com.forgeyn.studio

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import com.forgeyn.studio.ui.AppRoot
import com.forgeyn.studio.ui.AppViewModel
import com.forgeyn.studio.ui.theme.ForgeynTheme

/**
 * THE SINGLE ACTIVITY — the whole app is Compose; the activity owns
 * only the deep-link lane (forgeyn://auth-callback — the OAuth Custom
 * Tab handoff) and edge-to-edge.
 */
class MainActivity : ComponentActivity() {

    private lateinit var vm: AppViewModel

    /** The deep link that arrived before the composition existed (cold launch). */
    private var coldDeepLink by mutableStateOf<Uri?>(null)
    private var handledDeepLink: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ForgeynApp).container
        vm = ViewModelProvider(this, AppViewModel.Factory(container))[AppViewModel::class.java]

        // THE COLD-LAUNCH DEEP LINK: the OAuth round-trip may have launched
        // the app fresh — consume it before first frame.
        intent?.let { coldDeepLink = deepLinkFrom(it) }

        setContent {
            ForgeynTheme {
                AppRoot(vm, coldDeepLink)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask: a Custom Tab handing the OAuth result to a running
        // app arrives here — THE app-mode fix (never the website's /auth).
        deepLinkFrom(intent)?.let { coldDeepLink = it }
    }

    private fun deepLinkFrom(intent: Intent): Uri? {
        val data = intent.data ?: return null
        if (data.scheme != "forgeyn" || data.host != "auth-callback") return null
        return data
    }
}
