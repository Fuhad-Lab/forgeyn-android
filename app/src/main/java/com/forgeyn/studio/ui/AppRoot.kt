package com.forgeyn.studio.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forgeyn.studio.ui.screens.AuthScreen
import com.forgeyn.studio.ui.screens.ChatScreen
import com.forgeyn.studio.ui.screens.HomeScreen
import com.forgeyn.studio.ui.screens.SettingsScreen

/**
 * THE APP ROOT — the screen stack renderer + the toast + the
 * deep-link consumption + the launch-time OTA check. The back gesture
 * pops the app's own stack (one place, honest behavior).
 */
@Composable
fun AppRoot(vm: AppViewModel, incomingDeepLink: Uri?) {
    val stack by vm.stack.collectAsState()
    val toast by vm.toast.collectAsState()
    val context = LocalContext.current
    var consumedDeepLink by remember { mutableStateOf<String?>(null) }

    // THE DEEP-LINK LANE: consume an incoming forgeyn://auth-callback
    // exactly once (cold launch or Custom-Tab handoff).
    LaunchedEffect(incomingDeepLink) {
        val uri = incomingDeepLink ?: return@LaunchedEffect
        if (consumedDeepLink == uri.toString()) return@LaunchedEffect
        consumedDeepLink = uri.toString()
        vm.handleDeepLink(uri)
    }

    // Launch-time OTA check (silent — a banner only on a real update).
    LaunchedEffect(Unit) { vm.checkForUpdates(context) }

    val screen = stack.lastOrNull() ?: AppViewModel.Screen.Auth

    BackHandler(enabled = stack.size > 1) {
        vm.goBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        when (screen) {
            is AppViewModel.Screen.Auth -> AuthScreen(vm)
            is AppViewModel.Screen.Home -> HomeScreen(vm)
            is AppViewModel.Screen.Settings -> SettingsScreen(vm)
            is AppViewModel.Screen.Chat -> ChatScreen(
                vm = vm,
                projectId = screen.projectId,
                title = screen.title,
                seedPrompt = screen.seedPrompt,
            )
        }

        // THE TOAST LAW: transient messages surface as an overlay snackbar —
        // never a blocking dialog, never a lost message.
        if (toast != null) {
            Snackbar(
                action = {
                    TextButton(onClick = { vm.consumeToast() }) { Text("OK") }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
            ) { Text(toast ?: "") }
        }
    }
}
