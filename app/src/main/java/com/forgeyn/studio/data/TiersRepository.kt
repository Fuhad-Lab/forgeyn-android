package com.forgeyn.studio.data

import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.core.edgeBody
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * THE TIERS REPOSITORY — the model catalog + usage + checkout lanes,
 * byte-for-byte the platform's tier-ops contract:
 *
 *   {action:"models"}    → {version, models[{id,name,group,minTier,
 *                            tagline,unlocked}], defaultModelId, myTier}
 *   {action:"usage"}     → tier + credits wallet + today's tokens
 *   {action:"checkout-init", tier} → {authorization_url, price}
 *   {action:"pricing"} / {action:"tiers-meta"} → the public plan cards
 */
class TiersRepository(
    private val edge: EdgeClient,
    private val session: SessionManager,
) {
    data class ModelEntry(
        val id: String,
        val name: String,
        val group: String, // lite | medium | max
        val minTier: String, // free | basic | core | elite
        val tagline: String,
        val unlocked: Boolean,
    )

    data class Catalog(
        val version: String,
        val models: List<ModelEntry>,
        val defaultModelId: String?,
        val myTier: String?,
    )

    suspend fun catalog(): Catalog {
        // THE SESSION-CATALOG LAW (the 2026-12-30 production fix): a
        // signed-in user's catalog is per-user data — it rides the
        // authenticated lane (Bearer attached) so the tier flags are
        // the caller's own, never the anonymous set.
        val bearer = session.bearer()
        val res = edge.postJson("tier-ops", edgeBody("action" to s("models")), bearer = bearer)
        val models = res["models"]?.jsonArray?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            ModelEntry(
                id = o.str("id") ?: return@mapNotNull null,
                name = o.str("name") ?: "",
                group = o.str("group") ?: "lite",
                minTier = o.str("minTier") ?: "free",
                tagline = o.str("tagline") ?: "",
                unlocked = (o["unlocked"] as? JsonPrimitive)?.content == "true",
            )
        } ?: emptyList()
        return Catalog(
            version = res.str("version") ?: "",
            models = models,
            defaultModelId = res.str("defaultModelId")?.takeIf { it.isNotEmpty() },
            myTier = res.str("myTier")?.takeIf { it.isNotEmpty() },
        )
    }

    /** The usage snapshot (tier + wallet + today) — the settings usage panel. */
    data class Usage(
        val tier: String,
        val availableFc: Double,
        val grantFc: Double,
        val chargedFc: Double,
        val walletResetAt: String?,
        val todayResetAt: String?,
        val todayRemainingInput: Long?,
        val todayRemainingOutput: Long?,
        val circuitBroken: Boolean,
        val warnings: List<String>,
    )

    suspend fun usage(): Usage {
        val res = edge.postJson("tier-ops", edgeBody("action" to s("usage")), bearer = session.bearer())
        val credits = res["credits"]?.jsonObject
        val wallet = credits?.get("wallet")?.jsonObject
        val today = res["today"]?.jsonObject
        val warnings = credits?.get("warnings")?.jsonArray?.mapNotNull { w ->
            (w as? JsonObject)?.str("message")
        } ?: emptyList()
        fun d(key: String): Double = wallet?.get(key)?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
        return Usage(
            tier = res.str("tier") ?: "free",
            availableFc = d("available_fc"),
            grantFc = d("grant_fc"),
            chargedFc = d("charged_fc"),
            walletResetAt = wallet?.str("reset_at"),
            todayResetAt = today?.str("reset_at"),
            todayRemainingInput = today?.get("remaining_input")?.jsonPrimitive?.content?.toLongOrNull(),
            todayRemainingOutput = today?.get("remaining_output")?.jsonPrimitive?.content?.toLongOrNull(),
            circuitBroken = wallet?.let { (it["circuit_broken"] as? JsonPrimitive)?.content == "true" } ?: false,
            warnings = warnings,
        )
    }

    /** The upgrade lane: Paystack checkout → the app opens the authorization_url in a Custom Tab. */
    data class Checkout(val authorizationUrl: String, val priceNote: String)

    suspend fun checkoutInit(tier: String): Checkout {
        val res = edge.postJson(
            "tier-ops",
            edgeBody("action" to s("checkout-init"), "tier" to s(tier)),
            bearer = session.bearer(),
        )
        val url = res.str("authorization_url")
            ?: throw EdgeClient.EdgeHttpException("tier-ops", 502, "", "Checkout could not be started. Please try again.")
        val price = res["price"]?.jsonObject
        val display = price?.get("display")?.jsonObject
        val note = buildString {
            val amount = display?.str("amount")
            val currency = display?.str("currency")
            if (amount != null && currency != null) append("$amount $currency")
            val name = price?.str("tier")
            if (!name.isNullOrEmpty()) append(" · ").append(name.replaceFirstChar { it.uppercaseChar() })
        }
        return Checkout(url, note)
    }

    private fun s(v: String) = JsonPrimitive(v)

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.content
}
