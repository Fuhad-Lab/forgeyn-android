package com.forgeyn.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forgeyn.studio.core.ThemeMode
import com.forgeyn.studio.data.SettingsRepository
import com.forgeyn.studio.data.TiersRepository
import com.forgeyn.studio.ui.AppViewModel
import com.forgeyn.studio.ui.components.MaterialIcon
import com.forgeyn.studio.ui.components.UserAvatar
import kotlinx.coroutines.launch

/**
 * THE SETTINGS SURFACE — account, display name, the model pick, theme,
 * the usage/credits panel, OTA updates, and sign-out: the platform's
 * settings lanes (db-ops settings + tier-ops usage), native.
 */
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val session by vm.session.collectAsState()
    val email = session?.email ?: ""
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var settings by remember { mutableStateOf<SettingsRepository.UserSettings?>(null) }
    var usage by remember { mutableStateOf<TiersRepository.Usage?>(null) }
    var displayName by remember { mutableStateOf("") }
    var nameDirty by remember { mutableStateOf(false) }
    var nameSaving by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf(vm.container.secureStore.themeMode) }
    var signingOut by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        settings = try { vm.container.settings.get() } catch (e: Exception) { null }
        displayName = settings?.displayName ?: ""
        usage = try { vm.container.tiers.usage() } catch (e: Exception) { null }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // ── the header ───────────────────────────────────────────────────────
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { vm.goBack() },
            ) {
                MaterialIcon("arrow_back", size = 22, tint = MaterialTheme.colorScheme.onSurface)
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        }

        // ── account card ─────────────────────────────────────────────────────
        Section { contentPadding ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(contentPadding),
            ) {
                UserAvatar(email, sizeDp = 44)
                Column(Modifier.weight(1f)) {
                    Text(
                        displayName.ifBlank { email.substringBefore('@') },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    usage?.let {
                        TierChip(it.tier)
                    }
                }
            }
        }

        // ── display name ─────────────────────────────────────────────────────
        Section(title = "Profile") { contentPadding ->
            Column(Modifier.padding(contentPadding)) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        nameDirty = true
                    },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    enabled = nameDirty && displayName.isNotBlank() && !nameSaving,
                    onClick = {
                        nameSaving = true
                        scope.launch {
                            try {
                                vm.container.settings.updateDisplayName(displayName.trim())
                                nameDirty = false
                                vm.announce("Name saved")
                            } catch (e: Exception) {
                                vm.announce(e.message ?: "The name could not be saved.")
                            } finally {
                                nameSaving = false
                            }
                        }
                    },
                ) {
                    if (nameSaving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Save name")
                }
            }
        }

        // ── the model pick (opens the catalog sheet) ──────────────────────────
        Section(title = "Models") { contentPadding ->
            Column(Modifier.padding(contentPadding)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showModels = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    MaterialIcon("memory", size = 20, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Default model",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            currentModelLabel(settings, vm),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MaterialIcon("chevron_right", size = 20, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ── theme ────────────────────────────────────────────────────────────
        Section(title = "Appearance") { contentPadding ->
            Column(Modifier.padding(contentPadding)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip("Light", ThemeMode.LIGHT, themeMode) {
                        themeMode = ThemeMode.LIGHT
                        vm.container.secureStore.themeMode = ThemeMode.LIGHT
                        vm.announce("Theme follows your choice; system dark mode still applies across the app")
                    }
                    ThemeChip("Dark", ThemeMode.DARK, themeMode) {
                        themeMode = ThemeMode.DARK
                        vm.container.secureStore.themeMode = ThemeMode.DARK
                    }
                    ThemeChip("System", ThemeMode.SYSTEM, themeMode) {
                        themeMode = ThemeMode.SYSTEM
                        vm.container.secureStore.themeMode = ThemeMode.SYSTEM
                    }
                }
            }
        }

        // ── usage / credits ───────────────────────────────────────────────────
        Section(title = "Usage") { contentPadding ->
            Column(Modifier.padding(contentPadding)) {
                val u = usage
                if (u == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Loading…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    UsageRow("Credits available", formatFc(u.availableFc))
                    UsageRow("Credits granted", formatFc(u.grantFc))
                    UsageRow("Credits used", formatFc(u.chargedFc))
                    u.walletResetAt?.let {
                        Text(
                            "Wallet resets ${formatResetAt(it)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (u.circuitBroken) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "The credits circuit breaker is active — usage pauses until it resets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    for (w in u.warnings.take(2)) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            w,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // ── the app lane (OTA + version) ─────────────────────────────────────
        Section(title = "App") { contentPadding ->
            Column(Modifier.padding(contentPadding)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Version ${vm.config.appVersion}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.checkForUpdates(context, force = true) }) {
                        Text("Check for updates")
                    }
                }
                OtaSection(vm)
            }
        }

        // ── sign out ─────────────────────────────────────────────────────────
        Section { contentPadding ->
            Box(Modifier.padding(contentPadding)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !signingOut) {
                            signingOut = true
                            scope.launch {
                                try {
                                    vm.signOut()
                                } finally {
                                    signingOut = false
                                }
                            }
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    ) {
                        MaterialIcon("logout", size = 20, tint = MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (signingOut) "Signing out…" else "Sign out",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showModels) {
        ModelSheet(
            vm = vm,
            currentModelId = settings?.aiModel,
            myTier = usage?.tier,
            onDismiss = { showModels = false },
            onPicked = {
                settings = settings?.copy(aiModel = it) ?: SettingsRepository.UserSettings("", it, null, false)
            },
        )
    }
}

@Composable
private fun Section(title: String? = null, content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            title?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 2.dp),
                )
            }
            content(androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun TierChip(tier: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.padding(top = 6.dp),
    ) {
        Text(
            tier.replaceFirstChar { it.uppercaseChar() },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun ThemeChip(label: String, mode: String, current: String, onClick: () -> Unit) {
    FilterChip(
        selected = current == mode,
        onClick = onClick,
        label = { Text(label) },
    )
}

@Composable
private fun UsageRow(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun OtaSection(vm: AppViewModel) {
    val manifest by vm.otaManifest.collectAsState()
    val busy by vm.otaBusy.collectAsState()
    val progress by vm.otaProgress.collectAsState()
    val downloaded by vm.otaDownloaded.collectAsState()
    val context = LocalContext.current

    val m = manifest ?: return
    Column(Modifier.padding(top = 4.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "Update available — v${m.version}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                m.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (downloaded != null) {
                        androidx.compose.material3.Button(onClick = { vm.installUpdate(context) }) {
                            Text("Install update")
                        }
                    } else if (!busy) {
                        androidx.compose.material3.Button(onClick = { vm.downloadUpdate(context) }) {
                            Text("Download")
                        }
                    } else {
                        progress?.let { (done, total) ->
                            CircularProgressIndicator(
                                Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                if (total > 0) "${done / 1024}/${total / 1024} KB" else "${done / 1024} KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } ?: run {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Downloading…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (!busy) {
                        TextButton(onClick = { vm.skipUpdate() }) { Text("Later") }
                    }
                }
            }
        }
    }
}

private fun currentModelLabel(settings: SettingsRepository.UserSettings?, vm: AppViewModel): String =
    settings?.aiModel?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Forgeyn's default (route-optimized)"

private fun formatFc(value: Double): String =
    if (value % 1.0 == 0.0) "${value.toLong()}" else String.format("%.2f", value)

private fun formatResetAt(iso: String): String = try {
    val parsed = java.time.Instant.parse(iso)
    val lagos = java.time.ZoneId.of("Africa/Lagos")
    java.time.ZonedDateTime.ofInstant(parsed, lagos).format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm 'WAT'"))
} catch (e: Exception) {
    iso
}
