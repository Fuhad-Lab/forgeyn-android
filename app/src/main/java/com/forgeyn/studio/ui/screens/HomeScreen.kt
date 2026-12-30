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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.forgeyn.studio.data.ChatRepository
import com.forgeyn.studio.data.SuggestionsRepository
import com.forgeyn.studio.ui.AppViewModel
import com.forgeyn.studio.ui.components.MaterialIcon
import com.forgeyn.studio.ui.components.UserAvatar

/**
 * THE APP HOME — the platform's own /app surface: the greeting header,
 * the AI-powered suggestion rows (chat-ops suggestions lane), the
 * recents feed (db-ops list-sessions), and the bottom-docked composer
 * (the owner's explicit seat). "Build a mobile application, not a
 * website" — native components, the platform's design tokens.
 */
@Composable
fun HomeScreen(vm: AppViewModel) {
    val session by vm.session.collectAsState()
    val email = session?.email ?: ""

    var suggestions by remember { mutableStateOf<List<SuggestionsRepository.Suggestion>>(emptyList()) }
    var recents by remember { mutableStateOf<List<ChatRepository.ChatRow>>(emptyList()) }
    var loadingRecents by remember { mutableStateOf(true) }
    var prompt by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(false) }

    // THE AI SUGGESTION LANE (owner mandate: no hardcoded suggestions).
    LaunchedEffect(Unit) { suggestions = vm.container.suggestions.homeSuggestions() }
    LaunchedEffect(Unit) {
        recents = try {
            vm.container.chat.listSessions()
        } catch (e: Exception) {
            emptyList()
        }
        loadingRecents = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // ── the app header: the greeting + the account seat ─────────────────
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Hi, ${greetingName(email)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "What should we build today?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier.clickable { vm.navigate(AppViewModel.Screen.Settings) },
            ) {
                UserAvatar(email, sizeDp = 38)
            }
        }

        // ── the feed: suggestions + recents ─────────────────────────────────
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(suggestions) { s ->
                SuggestionRow(s) {
                    prompt = s.seed ?: s.text
                }
            }
            if (loadingRecents) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
            } else if (recents.isNotEmpty()) {
                item {
                    Text(
                        "Recent chats",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(recents) { row ->
                    RecentRow(row) {
                        vm.navigate(
                            AppViewModel.Screen.Chat(
                                projectId = row.projectId,
                                title = row.title,
                            ),
                        )
                    }
                }
            }
        }

        // ── THE BOTTOM-DOCKED COMPOSER (the owner's explicit seat) ─────────
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("Message Forgeyn") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(
                            if (prompt.isNotBlank()) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable(enabled = prompt.isNotBlank() && !starting) {
                            val text = prompt
                            prompt = ""
                            starting = true
                            vm.startChat(text) { projectId, title ->
                                starting = false
                                vm.navigate(AppViewModel.Screen.Chat(projectId, title))
                            }
                        },
                ) {
                    if (starting) {
                        CircularProgressIndicator(
                            Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    } else {
                        MaterialIcon(
                            "send",
                            size = 22,
                            tint = if (prompt.isNotBlank()) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The web's greeting derivation: the email's local part, first word, capitalized. */
fun greetingName(email: String): String {
    val local = email.substringBefore('@')
    val first = local.split('.').firstOrNull()?.takeIf { it.isNotEmpty() } ?: "there"
    return first.replaceFirstChar { it.uppercaseChar() }
}

@Composable
private fun SuggestionRow(s: SuggestionsRepository.Suggestion, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MaterialIcon(s.icon, size = 19, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    s.text,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                s.seed?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentRow(row: ChatRepository.ChatRow, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            MaterialIcon(
                "chat_bubble",
                size = 19,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                row.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (row.pinned) {
                MaterialIcon("keep", size = 15, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
