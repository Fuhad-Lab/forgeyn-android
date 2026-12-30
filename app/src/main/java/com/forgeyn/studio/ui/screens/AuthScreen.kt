package com.forgeyn.studio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forgeyn.studio.data.AuthRepository
import com.forgeyn.studio.ui.AppViewModel
import com.forgeyn.studio.ui.components.MaterialIcon
import kotlinx.coroutines.launch

/**
 * THE SIGN-IN GATE — the /app home's auth-first law: an unauthenticated
 * launch shows the account lanes (social-first, then email), exactly
 * the platform's AppAuth surface. Provider buttons open Custom Tabs
 * that land back in the app via forgeyn://auth-callback.
 */
@Composable
fun AuthScreen(vm: AppViewModel) {
    val busy by vm.authBusy.collectAsState()
    val recovery by vm.pendingRecovery.collectAsState()
    var mode by remember { mutableStateOf("signin") } // signin | signup | forgot

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            text = when {
                recovery != null -> "Set a new password"
                mode == "signup" -> "Create your account"
                else -> "Welcome back"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                recovery != null -> "Choose a new password for your account."
                mode == "signup" -> "Build real apps with AI — free forever to start."
                else -> "Sign in to your Forgeyn Studio workspace."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))

        if (recovery != null) NewPasswordCard(vm, busy) else EmailAuthCard(vm, busy, mode, onModeChange = { mode = it })
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun EmailAuthCard(vm: AppViewModel, busy: Boolean, modeIn: String, onModeChange: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mode by remember { mutableStateOf(modeIn) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var sentEmail by remember { mutableStateOf("") }

    fun setMode(next: String) {
        mode = next
        onModeChange(next)
    }

    fun submit() {
        val mail = email.trim()
        if (mail.isBlank() || !mail.contains('@') || !mail.contains('.')) {
            error = "Enter a valid email address."
            return
        }
        if (mode != "forgot" && password.length < 8) {
            error = "Your password needs at least 8 characters."
            return
        }
        working = true
        error = null
        scope.launch {
            try {
                when (mode) {
                    "signin" -> if (vm.signIn(mail, password) is AuthRepository.SignInResult.VerificationRequired) {
                        sentEmail = mail
                        sent = true
                    }
                    "signup" -> if (vm.signUp(mail, password) is AuthRepository.SignInResult.VerificationRequired) {
                        sentEmail = mail
                        sent = true
                    }
                    "forgot" -> {
                        vm.resetPassword(mail)
                        vm.announce("If that account exists, a reset link is on its way.")
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Something went wrong. Please try again."
            } finally {
                working = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // ── the social-first stack (Custom Tab + deep link) ─────────────────
        SocialButton(
            icon = "login",
            label = "Continue with Google",
            enabled = !working && !busy,
        ) { vm.openGoogle(context) }
        Spacer(Modifier.height(8.dp))
        SocialButton(
            icon = "hub",
            label = "Continue with GitHub",
            enabled = !working && !busy,
        ) { vm.openGithub(context) }

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "or use email",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        }
        Spacer(Modifier.height(18.dp))

        if (sent) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                MaterialIcon("mark_email_read", size = 44, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text("Check your email", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(
                    "We sent a confirmation code to $sentEmail. Enter it to activate your account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c.isDigit() }.take(10) },
                    label = { Text("8-digit code") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (code.isBlank()) return@Button
                        working = true
                        error = null
                        scope.launch {
                            try {
                                vm.verifyCode(sentEmail, code)
                            } catch (e: Exception) {
                                error = e.message ?: "The code was not accepted. Please try again."
                            } finally {
                                working = false
                            }
                        }
                    },
                    enabled = !working && code.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (working) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Verify and sign in")
                    }
                }
                TextButton(onClick = { sent = false; code = "" }) { Text("Back to sign in") }
            }
            return
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        if (mode != "forgot") {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
        error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Button(onClick = { submit() }, enabled = !working && !busy, modifier = Modifier.fillMaxWidth()) {
            if (working) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(
                    when (mode) {
                        "signup" -> "Create account"
                        "forgot" -> "Send reset link"
                        else -> "Sign in"
                    },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = { setMode(if (mode == "signin") "signup" else "signin"); error = null },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(if (mode == "signin") "New here? Create an account" else "Already have an account? Sign in")
        }
        if (mode == "signin") {
            TextButton(
                onClick = { setMode("forgot"); error = null },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Forgot password?") }
        }
    }
}

@Composable
private fun NewPasswordCard(vm: AppViewModel, busy: Boolean) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("New password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = confirm,
            onValueChange = { confirm = it },
            label = { Text("Confirm password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = {
                if (password.length < 8) {
                    error = "Your password needs at least 8 characters."
                    return@Button
                }
                if (password != confirm) {
                    error = "The passwords don't match."
                    return@Button
                }
                working = true
                error = null
                scope.launch {
                    vm.completeRecovery(password)
                    working = false
                }
            },
            enabled = !working && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (working) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text("Set password and sign in")
            }
        }
        TextButton(onClick = { vm.cancelRecovery() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Cancel")
        }
    }
}

@Composable
private fun SocialButton(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        MaterialIcon(
            icon,
            size = 20,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        Text(label)
    }
}
