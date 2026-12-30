package com.forgeyn.studio.core

/**
 * THE ENDPOINT CONTRACT — everything the app dials, from the build
 * environment (never hardcoded: the Gradle build injects these from
 * FORGEYN_EDGE_BASE_URL / FORGEYN_SITE_URL, which live only on the
 * build machine — see gradle.properties.example).
 *
 * THE NETWORK LAW (owner security mandate): the app's ONLY data plane
 * is the Supabase edge functions — the same surface the website's
 * browser uses. The app never dials the backend, the engine, or any
 * database directly; edge functions are the sole carrier between
 * frontend and backend.
 */
open class AppBuildConfig {
    /** The edge functions base (…supabase.co/functions/v1) — empty on a debug build without env; the UI shows an honest configuration error. */
    open val edgeBaseUrl: String = com.forgeyn.studio.BuildConfig.EDGE_BASE_URL.trim().trimEnd('/')
        .takeIf { it.startsWith("https://") } ?: ""

    /** The site origin (https://forgeyn.com) — the OTA manifest + web lanes. */
    open val siteUrl: String = com.forgeyn.studio.BuildConfig.SITE_URL.trim().trimEnd('/')
        .takeIf { it.startsWith("https://") } ?: ""

    /** The OTA manifest endpoint on the site's own origin. */
    val otaManifestUrl: String get() = "$siteUrl${com.forgeyn.studio.BuildConfig.OTA_MANIFEST_PATH}"

    /** The APK download endpoint on the site's own origin. */
    val appDownloadUrl: String get() = "$siteUrl${com.forgeyn.studio.BuildConfig.APP_DOWNLOAD_PATH}"

    /** The app's registered OAuth deep link (matches the manifest intent filter + the platform allow-lists). */
    val authDeepLink: String = com.forgeyn.studio.BuildConfig.AUTH_DEEP_LINK

    /** The app's own version (OTA compares against the manifest). */
    val appVersion: String get() = com.forgeyn.studio.BuildConfig.VERSION_NAME

    val configured: Boolean get() = edgeBaseUrl.isNotEmpty() && siteUrl.isNotEmpty()
}
