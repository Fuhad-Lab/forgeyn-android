package com.forgeyn.studio.data

import com.forgeyn.studio.chat.SseParser
import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.core.edgeBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * THE CHAT REPOSITORY — the same chat lane the website rides:
 *
 *   db-ops    {action:"list-sessions"} → the recents feed
 *   db-ops    {action:"create-project", name, logoUrl, platforms:["web"],
 *              sessionId, description, mode:"chat"} → a project mint
 *   chat-ops  {action:"send", projectId, message} → SSE stream
 *   chat-ops  {action:"history", projectId, limit} → prior turns
 *   chat-ops  {action:"title", text} → an AI title for a prompt
 *
 * Every call carries the Bearer exactly like the site's proxy does;
 * the stream is read frame-by-frame and emitted as typed events.
 */
class ChatRepository(
    private val edge: EdgeClient,
    private val session: SessionManager,
) {
    /** A chat session row from list-sessions (the recents feed). */
    data class ChatRow(
        val id: String,
        val title: String,
        val projectId: String,
        val mode: String,
        val updatedAt: String,
        val pinned: Boolean,
    )

    suspend fun listSessions(): List<ChatRow> {
        val res = edge.postJson("db-ops", edgeBody("action" to s("list-sessions")), bearer = session.bearer())
        val rows = res["sessions"]?.jsonArray ?: return emptyList()
        return rows.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            ChatRow(
                id = o.str("id") ?: return@mapNotNull null,
                title = o.str("title") ?: "New chat",
                projectId = o.str("projectId") ?: return@mapNotNull null,
                mode = o.str("mode") ?: "chat",
                updatedAt = o.str("updatedAt") ?: "",
                pinned = o.optBool("pinned"),
            )
        }
    }

    /** Create a chat project (the web's startChatFlow mint, byte-for-byte the same action). */
    suspend fun createChatProject(prompt: String): String {
        val sessionId = java.util.UUID.randomUUID().toString()
        val title = deriveChatTitle(prompt)
        val res = edge.postJson(
            "db-ops",
            edgeBody(
                "action" to s("create-project"),
                "name" to s(title),
                "logoUrl" to kotlinx.serialization.json.JsonNull,
                "platforms" to kotlinx.serialization.json.buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("web")) },
                "sessionId" to s(sessionId),
                "description" to s(prompt),
                "mode" to s("chat"),
            ),
            bearer = session.bearer(),
        )
        val project = res["project"]?.jsonObject
        return project?.str("id")
            ?: throw EdgeClient.EdgeHttpException("db-ops", 502, "", "The chat could not be created. Please try again.")
    }

    /**
     * Send one message — a Flow of typed frames. The HTTP response body
     * is consumed as it arrives; the channel closes when done/error
     * settles or the caller cancels (the request is aborted with the
     * flow, mirroring the web's AbortController).
     */
    fun send(projectId: String, message: String): Flow<SseParser.Frame> = channelFlow {
        val bearer = session.bearer()
        val response = edge.postStream(
            "chat-ops",
            edgeBody(
                "action" to s("send"),
                "projectId" to s(projectId),
                "message" to s(message),
            ),
            bearer,
        )
        val reader = response.body?.byteStream()?.buffered()
        if (reader == null) {
            response.close()
            close(java.io.IOException("The chat stream could not be opened."))
            return@channelFlow
        }
        val job = launch(Dispatchers.IO) {
            try {
                var buffer = ""
                val buf = ByteArray(16 * 1024)
                while (isActive) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    if (n > 0) {
                        val chunk = String(buf, 0, n, Charsets.UTF_8)
                        val (frames, rest) = SseParser.feed(buffer, chunk)
                        buffer = rest
                        for (frame in frames) {
                            send(frame)
                            if (frame.name in SseParser.settles) {
                                reader.close()
                                response.close()
                                close()
                                return@launch
                            }
                        }
                    }
                }
                reader.close()
                response.close()
                close()
            } catch (e: Exception) {
                runCatching { reader.close() }
                runCatching { response.close() }
                close(e)
            }
        }
        awaitClose {
            job.cancel()
            runCatching { response.close() }
        }
    }

    /** A stored turn from history (the engine's StoredTurn shape). */
    data class HistoryTurn(
        val role: String,
        val content: String,
        val ts: Long,
        val model: String?,
    )

    suspend fun history(projectId: String, limit: Int = 100): List<HistoryTurn> {
        val res = edge.postJson(
            "chat-ops",
            edgeBody("action" to s("history"), "projectId" to s(projectId), "limit" to kotlinx.serialization.json.JsonPrimitive(limit)),
            bearer = session.bearer(),
        )
        val turns = res["turns"]?.jsonArray ?: return emptyList()
        return turns.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val role = o.str("role") ?: return@mapNotNull null
            if (role != "user" && role != "assistant") return@mapNotNull null
            HistoryTurn(
                role = role,
                content = o.str("content") ?: "",
                ts = o.get("ts")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                model = o.str("model"),
            )
        }
    }

    suspend fun aiTitle(text: String): String? = try {
        val res = edge.postJson(
            "chat-ops",
            edgeBody("action" to s("title"), "text" to s(text.take(4000))),
            bearer = session.bearer(),
        )
        res.str("title")?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    companion object {
        /**
         * THE TITLE LAW — the web's deriveChatTitle, ported exactly:
         * first 6 words, capitalized, trailing punctuation stripped,
         * capped at 48 chars, "New Chat" when empty.
         */
        fun deriveChatTitle(prompt: String): String {
            val words = prompt.trim()
                .replace(Regex("[\\r\\n]+"), " ")
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(6)
            if (words.isEmpty()) return "New Chat"
            var title = words.joinToString(" ") { w ->
                if (w.isEmpty()) w else w[0].uppercaseChar() + w.substring(1)
            }
            title = title.replace(Regex("[.,;:!?]+$"), "")
            return if (title.length > 48) title.take(48).trimEnd() else title
        }
    }

    private fun s(v: String) = kotlinx.serialization.json.JsonPrimitive(v)

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content

    private fun JsonObject.optBool(key: String): Boolean =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
}
