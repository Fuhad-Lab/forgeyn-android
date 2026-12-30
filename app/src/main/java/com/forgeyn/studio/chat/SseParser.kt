package com.forgeyn.studio.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * THE CHAT SSE PARSER — the platform's own frame contract, parsed
 * natively. The forgevi engine's chat stream rides
 * text/event-stream: frames are `event: <name>\ndata: <json>\n\n`,
 * keepalives are `: ping` comment lines, and the settled events are
 * done / error. This is a 1:1 port of the web's parseChatSSE frame
 * law (buffer on blank line, join multiple data: lines with \n, stop
 * on settle).
 */
object SseParser {
    /** The platform's event names. */
    const val META = "meta"
    const val DELTA = "delta"
    const val CITATIONS = "citations"
    const val RESEARCH = "research"
    const val MEDIA = "media"
    const val QUESTION = "question"
    const val DONE = "done"
    const val ERROR = "error"

    val settles: Set<String> = setOf(DONE, ERROR)

    /** One parsed SSE frame. */
    sealed class Frame {
        abstract val name: String

        data class Meta(
            val requestId: String,
            val route: String,
            val model: String,
            val automation: Boolean,
        ) : Frame() {
            override val name get() = META
        }

        data class Delta(val text: String) : Frame() {
            override val name get() = DELTA
        }

        data class Citations(val sources: List<Source>) : Frame() {
            override val name get() = CITATIONS
        }

        data class Research(val queries: List<ResearchQuery>, val round: Int) : Frame() {
            override val name get() = RESEARCH
        }

        data class Media(val kind: String, val url: String, val mediaId: String) : Frame() {
            override val name get() = MEDIA
        }

        data class Question(val question: String, val options: List<String>) : Frame() {
            override val name get() = QUESTION
        }

        data class Done(
            val messageId: String,
            val model: String,
            val inputTokens: Long,
            val completionTokens: Long,
            val durationMs: Long,
            val route: String,
        ) : Frame() {
            override val name get() = DONE
        }

        data class Error(val code: String, val message: String) : Frame() {
            override val name get() = ERROR
        }

        /** A keepalive or an unnamed frame the UI doesn't need. */
        data class Ignored(override val name: String) : Frame()
    }

    data class Source(val id: String, val document: String, val snippet: String)
    data class ResearchQuery(val tool: String, val query: String)

    /**
     * Feed one chunk of the stream; returns the complete frames plus the
     * remaining buffer (the caller carries it to the next chunk). The
     * parser is incremental and pure — unit-tested against the exact
     * frame shapes the engine emits.
     */
    fun feed(buffer: String, chunk: String): Pair<List<Frame>, String> {
        var text = buffer + chunk
        val frames = ArrayList<Frame>()
        while (true) {
            val boundary = text.indexOf("\n\n")
            if (boundary < 0) break
            val rawFrame = text.substring(0, boundary)
            text = text.substring(boundary + 2)
            val frame = parseFrame(rawFrame)
            if (frame != null) frames.add(frame)
        }
        return frames to text
    }

    /** Parse one complete frame block (lines separated by \n). */
    fun parseFrame(rawFrame: String): Frame? {
        var event = ""
        val dataLines = ArrayList<String>()
        for (line in rawFrame.split('\n')) {
            when {
                line.startsWith(":") -> return Frame.Ignored("keepalive") // `: ping`
                line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                line.startsWith("data:") -> dataLines.add(line.removePrefix("data:").trimStart())
                else -> { /* per the SSE spec: unknown fields are ignored */ }
            }
        }
        if (dataLines.isEmpty()) return Frame.Ignored(event)
        val data = dataLines.joinToString("\n")
        return dispatch(event, data)
    }

    private val lenientJson = Json { ignoreUnknownKeys = true }

    fun dispatch(event: String, data: String): Frame = try {
        val obj = lenientJson.parseToJsonElement(data).let { it as? JsonObject }
        when (event) {
            META -> Frame.Meta(
                requestId = obj?.str("requestId") ?: "",
                route = obj?.str("route") ?: "",
                model = obj?.str("model") ?: "",
                automation = obj?.get("automation")?.jsonPrimitive?.content == "true",
            )

            DELTA -> Frame.Delta(obj?.str("text") ?: "")

            CITATIONS -> Frame.Citations(
                sources = obj?.get("sources")?.jsonArray?.mapNotNull { el ->
                    val s = el as? JsonObject ?: return@mapNotNull null
                    Source(s.str("id") ?: "", s.str("document") ?: "", s.str("snippet") ?: "")
                } ?: emptyList(),
            )

            RESEARCH -> Frame.Research(
                queries = obj?.get("queries")?.jsonArray?.mapNotNull { el ->
                    val q = el as? JsonObject ?: return@mapNotNull null
                    ResearchQuery(q.str("tool") ?: "", q.str("query") ?: "")
                } ?: emptyList(),
                round = obj?.get("round")?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
            )

            MEDIA -> Frame.Media(
                kind = obj?.str("kind") ?: "",
                url = obj?.str("url") ?: "",
                mediaId = obj?.str("mediaId") ?: "",
            )

            QUESTION -> Frame.Question(
                question = obj?.str("question") ?: "",
                options = obj?.get("options")?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
            )

            DONE -> Frame.Done(
                messageId = obj?.str("messageId") ?: obj?.str("requestId") ?: "",
                model = obj?.str("model") ?: "",
                inputTokens = obj?.get("usage")?.jsonObject?.get("inputTokens")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                completionTokens = obj?.get("usage")?.jsonObject?.get("completionTokens")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                durationMs = obj?.get("durationMs")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                route = obj?.str("route") ?: "",
            )

            ERROR -> Frame.Error(
                code = obj?.str("code") ?: "",
                message = obj?.str("message") ?: "",
            )

            else -> Frame.Ignored(event)
        }
    } catch (e: Exception) {
        // A malformed frame never kills the stream — the web parser is
        // equally forgiving; the settle events still arrive.
        Frame.Ignored(event)
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.content
}
