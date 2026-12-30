package com.forgeyn.studio.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.forgeyn.studio.data.TiersRepository
import com.forgeyn.studio.ui.AppViewModel
import com.forgeyn.studio.ui.components.MaterialIcon
import kotlinx.coroutines.launch

/**
 * THE MODEL CATALOG SHEET — the platform's tier-ops models lane with
 * the access law made visible: unlocked models pick instantly
 * (persisted users.ai_model, the web's pick law); locked models show
 * their plan ("On the Basic plan") and open the upgrade lane (Paystack
 * checkout in a Custom Tab — the same authorization_url the website's
 * upgrade modal opens).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSheet(
    vm: AppViewModel,
    currentModelId: String?,
    myTier: String?,
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<TiersRepository.Catalog?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    var upgrading by remember { mutableStateOf<String?>(null) } // the tier being upgraded

    LaunchedEffect(Unit) {
        try {
            catalog = vm.container.tiers.catalog()
        } catch (e: Exception) {
            error = e.message ?: "The model catalog could not be loaded. Please try again."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                "Models",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            myTier?.let {
                Text(
                    "Your plan: ${it.replaceFirstChar { c -> c.uppercaseChar() }} — models unlock by plan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            Spacer(Modifier.height(8.dp))

            val c = catalog
            when {
                error != null -> {
                    Text(
                        error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp),
                    )
                }

                c == null -> {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    }
                }

                else -> {
                    val groups = listOf("lite" to "Lite", "medium" to "Medium", "max" to "Max")
                    LazyColumn(modifier = Modifier.height(480.dp)) {
                        for ((gid, glabel) in groups) {
                            val models = c.models.filter { it.group == gid }
                            if (models.isEmpty()) continue
                            item(key = "group-$gid") {
                                Text(
                                    glabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                                )
                            }
                            items(models, key = { it.id }) { model ->
                                ModelRow(
                                    model = model,
                                    selected = currentModelId == model.id,
                                    busy = picking == model.id,
                                    onPick = {
                                        picking = model.id
                                        scope.launch {
                                            try {
                                                vm.container.settings.updateModel(model.id)
                                                onPicked(model.id)
                                            } catch (e: Exception) {
                                                vm.announce(e.message ?: "The model could not be set.")
                                            } finally {
                                                picking = null
                                            }
                                        }
                                    },
                                    onLocked = { upgrading = model.minTier },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // The upgrade lane (checkout in a Custom Tab — the platform's own Paystack flow).
    upgrading?.let { tier ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { upgrading = null },
            title = { Text("Upgrade to ${tier.replaceFirstChar { it.uppercaseChar() }}?") },
            text = {
                Text(
                    "This model is on the ${tier.replaceFirstChar { it.uppercaseChar() }} plan. " +
                        "Checkout opens securely — your plan activates immediately after payment.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = tier
                    upgrading = null
                    scope.launch {
                        try {
                            val checkout = vm.container.tiers.checkoutInit(target)
                            val tab = androidx.browser.customtabs.CustomTabsIntent.Builder().build()
                            tab.launchUrl(context, android.net.Uri.parse(checkout.authorizationUrl))
                        } catch (e: Exception) {
                            vm.announce(e.message ?: "Checkout could not be started.")
                        }
                    }
                }) { Text("Continue to checkout") }
            },
            dismissButton = { TextButton(onClick = { upgrading = null }) { Text("Not now") } },
        )
    }
}

@Composable
private fun ModelRow(
    model: TiersRepository.ModelEntry,
    selected: Boolean,
    busy: Boolean,
    onPick: () -> Unit,
    onLocked: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { if (model.unlocked) onPick() else onLocked() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                MaterialIcon(
                    if (model.unlocked) (if (selected) "check_circle" else "circle") else "lock",
                    size = 20,
                    tint = if (model.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                model.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                model.tagline,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!model.unlocked) {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(
                    "${model.minTier.replaceFirstChar { it.uppercaseChar() }} plan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}
