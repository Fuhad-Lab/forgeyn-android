package com.forgeyn.studio.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * THE EDGE CLIENT — the app's ONLY network surface.
 *
 * The browser's law: "the frontend only talks to the edge functions".
 * This client is that law, native: every call is a POST of
 * { action, … } JSON to `${EDGE_BASE_URL}/${function}` with the
 * session Bearer attached exactly as the website's same-origin proxy
 * attaches it server-side (the native app holds no browser cookie jar
 * — the Keystore-encrypted store is the "secured cookie" equivalent —
 * so it attaches the Bearer itself, to the same functions, the same
 * way).
 *
 * Never hardcoded: the base URL comes from the build environment
 * (AppBuildConfig). No Supabase anon key is bundled — none is needed;
 * the deployed functions are --no-verify-jwt and authenticate via the
 * Bearer they forward to the backend.
 */
class EdgeClient(private val config: AppBuildConfig) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = false
    }

    /** Long-lived calls: chat streams can run minutes (the web's proxy sets no timeout by design). */
    val streamClient: OkHttpClient = baseClientBuilder()
        // No read timeout on purpose: SSE streams with 15s keepalives.
        .connectTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Ordinary JSON calls: 90s like the web's AbortSignal.timeout(90_000). */
    val jsonClient: OkHttpClient = baseClientBuilder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun baseClientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
        // No cookies jar, no cache, no retries of non-idempotent calls:
        // every byte of session state lives in the encrypted store, and
        // every call is explicit.
        .retryOnConnectionFailure(true)

    // ── exceptions ────────────────────────────────────────────────────────────

    /** An edge call's non-2xx answer — carries the platform's own error law ({error} or {message}). */
    class EdgeHttpException(
        val function: String,
        val status: Int,
        val bodyText: String,
        val errorMessage: String,
    ) : IOException("Edge function $function failed ($status): $errorMessage") {
        val isAuthError: Boolean get() = status == 401
        val isRateLimited: Boolean get() = status == 429
    }

    class NotConfiguredException : IOException(
        "The app is not configured — the edge endpoint is missing from this build. Rebuild with FORGEYN_EDGE_BASE_URL set."
    )

    // ── the JSON lane ─────────────────────────────────────────────────────────

    /**
     * POST an {action,…} body to an edge function. The Bearer is attached
     * by the caller-supplied token (or absent for the public lanes —
     * exactly the web's callEdgePublicJson vs callEdgeJson split).
     */
    suspend fun postJson(
        function: String,
        body: JsonObject,
        bearer: String? = null,
    ): JsonObject = withContext(Dispatchers.IO) {
        if (config.edgeBaseUrl.isEmpty()) throw NotConfiguredException()
        val payload = body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder()
            .url("${config.edgeBaseUrl}/$function")
            .header("Content-Type", "application/json")
            // The native app sends NO Origin header — the edge CORS law
            // falls through to the default reflected origin, unchanged.
        if (!bearer.isNullOrBlank()) builder.header("Authorization", "Bearer $bearer")
        val response = jsonClient.newCall(builder.post(payload).build()).await()
        response.use { res ->
            val text = res.body?.string() ?: ""
            if (!res.isSuccessful) throw parseError(function, res.code, text)
            if (text.isBlank()) buildJsonObject { }
            else text.parseJsonObject()
        }
    }

    /** GET an edge function (health checks etc.). */
    suspend fun getJson(
        function: String,
        query: Map<String, String> = emptyMap(),
        bearer: String? = null,
    ): JsonObject = withContext(Dispatchers.IO) {
        if (config.edgeBaseUrl.isEmpty()) throw NotConfiguredException()
        val url = StringBuilder("${config.edgeBaseUrl}/$function")
        if (query.isNotEmpty()) {
            url.append('?')
            url.append(query.entries.joinToString("&") { "${it.key}=${encode(it.value)}" })
        }
        val builder = Request.Builder().url(url.toString())
        if (!bearer.isNullOrBlank()) builder.header("Authorization", "Bearer $bearer")
        val response = jsonClient.newCall(builder.get().build()).await()
        response.use { res ->
            val text = res.body?.string() ?: ""
            if (!res.isSuccessful) throw parseError(function, res.code, text)
            if (text.isBlank()) buildJsonObject { } else text.parseJsonObject()
        }
    }

    /**
     * THE STREAM LANE — POST and return the RAW streaming response for
     * SSE parsing (the caller owns the body; never buffered here).
     */
    suspend fun postStream(
        function: String,
        body: JsonObject,
        bearer: String?,
    ): Response = withContext(Dispatchers.IO) {
        if (config.edgeBaseUrl.isEmpty()) throw NotConfiguredException()
        val payload = body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder()
            .url("${config.edgeBaseUrl}/$function")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
        if (!bearer.isNullOrBlank()) builder.header("Authorization", "Bearer $bearer")
        val response = streamClient.newCall(builder.post(payload).build()).await()
        if (!response.isSuccessful) {
            response.use { res ->
                val text = res.body?.string() ?: ""
                throw parseError(function, res.code, text)
            }
        }
        response
    }

    /** Plain GET returning raw body bytes (the OTA APK download), with progress. */
    suspend fun getBytes(url: String, onProgress: (Long, Long) -> Unit = { _, _ -> }): ByteArray =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).get().build()
            jsonClient.newCall(request).await().use { res ->
                if (!res.isSuccessful) throw IOException("Download failed (${res.code})")
                val total = res.body?.contentLength() ?: -1L
                val source = res.body!!.byteStream()
                val sink = java.io.ByteArrayOutputStream(maxOf(total.toInt(), 1 shl 20))
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val read = source.read(buf)
                    if (read < 0) break
                    sink.write(buf, 0, read)
                    done += read
                    onProgress(done, total)
                }
                sink.toByteArray()
            }
        }

    private fun parseError(function: String, status: Int, text: String): EdgeHttpException {
        val message = try {
            val obj = text.parseJsonObject()
            (obj["error"]?.let { e -> e as? kotlinx.serialization.json.JsonPrimitive }?.content)
                ?: (obj["message"]?.let { e -> e as? kotlinx.serialization.json.JsonPrimitive }?.content)
                ?: "Edge function $function failed ($status)"
        } catch (_: Exception) {
            if (text.isNotBlank()) text.take(200) else "Edge function $function failed ($status)"
        }
        return EdgeHttpException(function, status, text, message)
    }

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")
}

// ── okhttp await bridge ────────────────────────────────────────────────────

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response)
        }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}

fun String.parseJsonObject(): JsonObject =
    kotlinx.serialization.json.Json.parseToJsonElement(this).let { el ->
        (el as? JsonObject) ?: throw IOException("Expected a JSON object")
    }

/** Convenience: build a JsonObject from string keys to loosely-typed values. */
fun edgeBody(vararg pairs: Pair<String, JsonElement?>): JsonObject {
    val map = LinkedHashMap<String, JsonElement>()
    for ((k, v) in pairs) if (v != null) map[k] = v
    return JsonObject(map)
}
