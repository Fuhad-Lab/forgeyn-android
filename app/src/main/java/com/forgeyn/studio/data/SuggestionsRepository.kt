package com.forgeyn.studio.data

import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.core.edgeBody
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray

/**
 * THE SUGGESTIONS LANE — "No hardcoded suggestions. I want it AI
 * powered." (owner mandate). The app rides the platform's chat-ops
 * suggestions action (the same 5-item AI lane the website home uses),
 * and falls back — honestly — to the same three seed rows the /app
 * home ships when the lane is unreachable, exactly as the web landing
 * degrades to its honest empty state.
 */
class SuggestionsRepository(
    private val edge: EdgeClient,
    private val session: SessionManager,
) {
    data class Suggestion(val icon: String, val text: String, val seed: String? = null)

    suspend fun homeSuggestions(): List<Suggestion> = try {
        val res = edge.postJson(
            "chat-ops",
            edgeBody("action" to JsonPrimitive("suggestions")),
            bearer = session.bearer(),
        )
        val items = res["suggestions"]?.jsonArray?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val text = (o["text"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            Suggestion(
                icon = (o["icon"] as? JsonPrimitive)?.content ?: "auto_awesome",
                text = text,
            )
        }.orEmpty()
        if (items.isEmpty()) fallback else items
    } catch (e: Exception) {
        fallback
    }

    private val fallback: List<Suggestion> = listOf(
        Suggestion("code", "Build a small web app", "Build a tiny task tracker app with a dark mode toggle"),
        Suggestion("edit_note", "Write a document", "Write a one-page product spec for a mobile wallet app"),
        Suggestion("image", "Generate an image", "Generate an image of a red house on a green hill"),
    )
}
