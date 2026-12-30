package com.forgeyn.studio.data

import com.forgeyn.studio.core.AppBuildConfig
import com.forgeyn.studio.core.EdgeClient
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.io.File

/**
 * THE OTA LANE — a fully native app's honest update channel.
 *
 * The platform's manifest contract (the /api/app/update protocol this
 * app resurrected on the website): {version, url, breaking?, message?}
 * read from the app-releases storage, or HTTP 204 = "no update". The
 * app checks on launch + on demand in Settings, compares versions
 * (numeric, 1–4 segments — the platform's own format), and installs
 * the signed APK through the system installer (the user confirms the
 * install — never silent).
 */
class OtaRepository(
    private val config: AppBuildConfig,
    private val edge: EdgeClient,
) {
    data class UpdateManifest(
        val version: String,
        val url: String,
        val breaking: Boolean,
        val message: String?,
    )

    /** Fetch + validate the manifest; null when there is no well-formed update. */
    suspend fun check(): UpdateManifest? {
        val client = OkHttpClient.Builder().build()
        val request = okhttp3.Request.Builder().url(config.otaManifestUrl).get()
            .header("Accept", "application/json").build()
        return try {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return null // 204 or anything else = no update
                val text = res.body?.string() ?: return null
                if (text.isBlank()) return null
                val obj = kotlinx.serialization.json.Json.parseToJsonElement(text).jsonObject
                val version = obj.str("version") ?: return null
                val url = obj.str("url") ?: return null
                if (!VERSION_RE.matches(version) || !url.startsWith("https://")) return null
                UpdateManifest(
                    version = version,
                    url = url,
                    breaking = (obj["breaking"] as? JsonPrimitive)?.content == "true",
                    message = obj.str("message"),
                )
            }
        } catch (e: Exception) {
            null
        } finally {
            client.dispatcher.executorService.shutdown()
        }
    }

    /** The update's manifest url wins; the site's own download lane is the fallback. */
    fun downloadUrl(manifest: UpdateManifest): String =
        if (manifest.url.startsWith("https://")) manifest.url else config.appDownloadUrl

    /** Download the APK into the app's private ota dir (overwrites any prior download). */
    suspend fun downloadApk(
        manifest: UpdateManifest,
        targetDir: File,
        onProgress: (Long, Long) -> Unit,
    ): File {
        val dir = File(targetDir, "ota").apply { mkdirs() }
        val file = File(dir, "forgeyn-studio-${manifest.version}.apk")
        val bytes = edge.getBytes(downloadUrl(manifest)) { done, total -> onProgress(done, total) }
        file.writeBytes(bytes)
        return file
    }

    companion object {
        /** The platform's version format (same regex the website's manifest endpoint enforces). */
        val VERSION_RE = Regex("^\\d+(\\.\\d+){0,3}$")

        /**
         * THE VERSION LAW — numeric segment compare ("2.0.0" < "2.0.1" <
         * "2.1" < "3"). Malformed input answers false (an unparseable
         * version is never "newer" — fail-safe, not fail-open).
         */
        fun isNewer(candidate: String, current: String): Boolean {
            if (!VERSION_RE.matches(candidate) || !VERSION_RE.matches(current)) return false
            val c = candidate.split('.').map { it.toInt() }
            val u = current.split('.').map { it.toInt() }
            for (i in 0 until maxOf(c.size, u.size)) {
                val a = c.getOrElse(i) { 0 }
                val b = u.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            return false
        }
    }

    private fun kotlinx.serialization.json.JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotEmpty() }
}
