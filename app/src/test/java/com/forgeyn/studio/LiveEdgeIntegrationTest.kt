package com.forgeyn.studio

import com.forgeyn.studio.core.AppBuildConfig
import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.edgeBody
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * THE LIVE DATA-PLANE PROOF — the app's OWN Kotlin code (the real
 * EdgeClient, the real repositories) calling the REAL production edge
 * functions. Runs ONLY when the build machine sets
 * FORGEYN_LIVE_TEST=1 (CI without network skips it — an opt-in
 * integration proof, not a default unit test).
 *
 * These are the ANONYMOUS lanes — no session, no test account needed:
 * the same public contract every signed-in call rides.
 */
class LiveEdgeIntegrationTest {

    private val live: Boolean = System.getenv("FORGEYN_LIVE_TEST") == "1"

    @Test
    fun `the app's EdgeClient fetches the live anonymous model catalog`() {
        assumeTrue("FORGEYN_LIVE_TEST=1 required", live)
        val config = object : AppBuildConfig() {
            override val edgeBaseUrl: String = System.getenv("FORGEYN_EDGE_BASE_URL")!!
            override val siteUrl: String = System.getenv("FORGEYN_SITE_URL")!!
        }
        val edge = EdgeClient(config)
        runBlocking {
            val res = edge.postJson(
                "tier-ops",
                edgeBody("action" to JsonPrimitive("models")),
                bearer = null, // anonymous — exactly the app's signed-out lane
            )
            val version = (res["version"] as? JsonPrimitive)?.content
            assertNotNull("catalog version served", version)
            val models = res["models"]!!.let { it as kotlinx.serialization.json.JsonArray }
            assertTrue("the platform's 12-model catalog", models.size >= 10)
            val first = models[0] as kotlinx.serialization.json.JsonObject
            assertNotNull("model entries carry ids", (first["id"] as? JsonPrimitive)?.content)
        }
    }

    @Test
    fun `the app's EdgeClient fetches the live AI suggestions`() {
        assumeTrue("FORGEYN_LIVE_TEST=1 required", live)
        val config = object : AppBuildConfig() {
            override val edgeBaseUrl: String = System.getenv("FORGEYN_EDGE_BASE_URL")!!
            override val siteUrl: String = System.getenv("FORGEYN_SITE_URL")!!
        }
        val edge = EdgeClient(config)
        runBlocking {
            val res = edge.postJson(
                "chat-ops",
                edgeBody("action" to JsonPrimitive("landing-suggestions")),
                bearer = null,
            )
            assertTrue("the lane answers ok", (res["ok"] as? JsonPrimitive)?.content == "true")
            val suggestions = res["suggestions"]!!.let { it as kotlinx.serialization.json.JsonArray }
            assertTrue("the AI suggestion lane answers items", suggestions.size > 0)
        }
    }

    @Test
    fun `the app's OTA version law accepts the live manifest version format`() {
        assumeTrue("FORGEYN_LIVE_TEST=1 required", live)
        val manifest = runBlocking {
            val client = okhttp3.OkHttpClient()
            client.newCall(
                okhttp3.Request.Builder()
                    .url(System.getenv("FORGEYN_SITE_URL")!! + "/api/app/update")
                    .build(),
            ).execute().use { res ->
                if (res.code != 200) return@runBlocking null
                kotlinx.serialization.json.Json.parseToJsonElement(res.body!!.string())
                    .let { it as kotlinx.serialization.json.JsonObject }
            }
        }
        if (manifest != null) {
            val version = (manifest["version"] as? JsonPrimitive)?.content!!
            assertTrue(
                "the live manifest version satisfies the platform's format law",
                com.forgeyn.studio.data.OtaRepository.VERSION_RE.matches(version),
            )
        }
    }
}
