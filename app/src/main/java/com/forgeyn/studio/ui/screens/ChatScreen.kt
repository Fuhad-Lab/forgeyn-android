package com.forgeyn.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.forgeyn.studio.chat.SseParser
import com.forgeyn.studio.data.ChatRepository
import com.forgeyn.studio.ui.AppViewModel
import com.forgeyn.studio.ui.components.ForgeMark
import com.forgeyn.studio.ui.components.MaterialIcon
import com.forgeyn.studio.ui.theme.ForgePalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * THE CHAT CONSOLE — the full platform chat lane, native: history
 * (chat-ops history), streaming sends (chat-ops send → SSE with
 * meta/delta/media/question/done/error frames), right-aligned user
 * bubbles (the web's CHATGPT-LOOK law), the routed-model badge, the
 * usage caption, and inline error cards.
 */
@Composable
fun ChatScreen(vm: AppViewModel, projectId: String, title: String, seedPrompt: String?) {
    val listState = rememberLazyListState()
    var turns by remember { mutableStateOf<List<RenderTurn>>(emptyList()) }
    var streaming by remember { mutableStateOf<String?>(null) } // the in-flight assistant text
    var streamModel by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var prompt by remember { mutableStateOf("") }
    var seedConsumed by remember { mutableStateOf(false) }
    var sendJob by remember { mutableStateOf<Job?>(null) }
    var lastDone by remember { mutableStateOf<SseParser.Frame.Done?>(null) }
    var mediaFrames by remember { mutableStateOf<List<SseParser.Frame.Media>>(emptyList()) }
    val scope = rememberCoroutineScope()

    fun send(text: String) {
        val message = text.trim()
        if (message.isEmpty() || busy) return
        error = null
        busy = true
        lastDone = null
        mediaFrames = emptyList()
        turns = turns + RenderTurn("user", message, null)
        streaming = ""
        sendJob = scope.launch {
            try {
                vm.container.chat.send(projectId, message).collect { frame ->
                    when (frame) {
                        is SseParser.Frame.Meta -> streamModel = frame.model
                        is SseParser.Frame.Delta -> {
                            streaming = (streaming ?: "") + frame.text
                        }
                        is SseParser.Frame.Media -> {
                            // Generated media rides the assistant turn inline.
                            if (frame.kind == "image" || frame.kind == "video") {
                                mediaFrames = mediaFrames + frame
                            }
                        }
                        is SseParser.Frame.Question -> {
                            if (streaming != null && streaming!!.isNotBlank()) {
                                turns = turns + RenderTurn("assistant", streaming!!, streamModel)
                                streaming = null
                            }
                            turns = turns + RenderTurn("question", frame.question, null, frame.options)
                        }
                        is SseParser.Frame.Done -> lastDone = frame
                        is SseParser.Frame.Error -> {
                            error = frame.message
                        }
                        else -> {}
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "The message could not be sent. Please try again."
            } finally {
                val finalText = streaming
                if (!finalText.isNullOrBlank()) {
                    turns = turns + RenderTurn("assistant", finalText, streamModel, media = mediaFrames)
                } else if (mediaFrames.isNotEmpty()) {
                    turns = turns + RenderTurn("assistant", "", streamModel, media = mediaFrames)
                }
                streaming = null
                busy = false
            }
        }
    }

    // History (a reopen from recents) + the seeded first prompt (a fresh mint from home).
    LaunchedEffect(projectId) {
        if (projectId.isBlank()) return@LaunchedEffect
        val history = try {
            vm.container.chat.history(projectId)
        } catch (e: Exception) {
            emptyList()
        }
        if (history.isNotEmpty()) {
            turns = history.map { RenderTurn(it.role, it.content, it.model) }
        }
    }
    LaunchedEffect(projectId, seedPrompt) {
        if (!seedConsumed && !seedPrompt.isNullOrBlank() && projectId.isNotBlank()) {
            seedConsumed = true
            send(seedPrompt)
        }
    }
    // Autoscroll while streaming.
    LaunchedEffect(streaming) {
        if (streaming != null && turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.size)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // ── the top bar ─────────────────────────────────────────────────────
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { if (vm.goBack()) sendJob?.cancel() },
                ) {
                    MaterialIcon("arrow_back", size = 22, tint = MaterialTheme.colorScheme.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { ChatRepository.deriveChatTitle(seedPrompt ?: "") },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = streamModel ?: "Forgeyn Chat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        // ── the turns ────────────────────────────────────────────────────────
        val autoScroll by remember { derivedStateOf { listState.firstVisibleItemIndex } }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(turns) { turn ->
                when (turn.role) {
                    "user" -> UserBubble(turn.content)
                    "assistant" -> AssistantBlock(turn.content, turn.model, media = turn.media)
                    "question" -> QuestionCard(turn.content, turn.options) { answer ->
                        send(answer)
                    }
                }
            }
            if (streaming != null) {
                item {
                    AssistantBlock(streaming ?: "", streamModel, streaming = true)
                }
            }
            if (error != null) {
                item { ErrorCard(error ?: "") }
            }
            if (lastDone != null) {
                item {
                    Text(
                        text = "${lastDone!!.model} · ${(lastDone!!.inputTokens + lastDone!!.completionTokens).let { if (it > 0) "$it tokens" else "" }}".trimEnd('·').trim(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 42.dp),
                    )
                }
            }
        }

        // ── the composer ────────────────────────────────────────────────────
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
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
                        .clip(CircleShape)
                        .background(
                            if (prompt.isNotBlank()) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable(enabled = prompt.isNotBlank() && !busy) {
                            val text = prompt
                            prompt = ""
                            send(text)
                        },
                ) {
                    if (busy && streaming != null) {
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

/** A renderable turn (chat + question cards + generated media). */
private data class RenderTurn(
    val role: String, // user | assistant | question
    val content: String,
    val model: String?,
    val options: List<String> = emptyList(),
    val media: List<SseParser.Frame.Media> = emptyList(),
)

@Composable
private fun UserBubble(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 48.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantBlock(text: String, model: String?, streaming: Boolean = false, media: List<SseParser.Frame.Media> = emptyList()) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // The assistant seat: the official mark (tiny) while producing.
        if (streaming) {
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                ForgeMark(sizeDp = 22, markColor = ForgePalette.darkPrimary)
            }
        } else {
            Spacer(Modifier.width(26.dp))
        }
        Column(Modifier.weight(1f)) {
            if (text.isNotBlank()) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            for (m in media) {
                if (m.kind == "image") {
                    AsyncImage(
                        model = m.url,
                        contentDescription = "Generated image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                } else if (m.kind == "video") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                    ) {
                        Text(
                            "Video generated — open on forgeyn.com to watch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionCard(question: String, options: List<String>, onAnswer: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                question,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            options.forEach { option ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onAnswer(option) },
                ) {
                    Text(
                        option,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            MaterialIcon("error", size = 20, tint = MaterialTheme.colorScheme.error)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}
