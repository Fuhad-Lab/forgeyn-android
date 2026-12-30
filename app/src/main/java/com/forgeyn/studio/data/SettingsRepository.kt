package com.forgeyn.studio.data

import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.core.edgeBody
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** db-ops settings lane: get-settings / update-settings (displayName, aiModel). */
class SettingsRepository(
    private val edge: EdgeClient,
    private val session: SessionManager,
) {
    data class UserSettings(
        val displayName: String,
        val aiModel: String,
        val theme: String?,
        val githubConnected: Boolean,
    )

    suspend fun get(): UserSettings {
        val res = edge.postJson("db-ops", edgeBody("action" to s("get-settings")), bearer = session.bearer())
        val o = res["settings"]?.jsonObject ?: return UserSettings("", "", null, false)
        return UserSettings(
            displayName = o.str("displayName") ?: "",
            aiModel = o.str("aiModel") ?: "",
            theme = o.str("theme"),
            githubConnected = (o["githubConnected"] as? JsonPrimitive)?.content == "true",
        )
    }

    suspend fun updateDisplayName(name: String) {
        edge.postJson(
            "db-ops",
            edgeBody(
                "action" to s("update-settings"),
                "settings" to buildJsonObject { put("displayName", name) },
            ),
            bearer = session.bearer(),
        )
    }

    /** THE MODEL PICK LAW: the picked model persists users.ai_model (the same field the web writes). */
    suspend fun updateModel(modelId: String?) {
        edge.postJson(
            "db-ops",
            edgeBody(
                "action" to s("update-settings"),
                "settings" to buildJsonObject { put("aiModel", modelId ?: "") },
            ),
            bearer = session.bearer(),
        )
    }

    private fun s(v: String) = JsonPrimitive(v)

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.content
}
