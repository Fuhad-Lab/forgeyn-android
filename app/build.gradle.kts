import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // AGP 9's BUILT-IN KOTLIN (KGP 2.2.10 rides with AGP 9.4) compiles the
    // Kotlin sources — org.jetbrains.kotlin.android is intentionally NOT
    // applied (applying it on AGP 9+ fails with a duplicate `kotlin`
    // extension).
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * THE NO-HARDCODED-ENDPOINTS LAW (owner security mandate): the edge
 * function base URL and the site origin are NEVER hardcoded in source.
 * They enter the build from the BUILD ENVIRONMENT (a Gradle property or
 * an environment variable of the machine running the build — never
 * committed to this repo, never in any third-party-readable format):
 *
 *   FORGEYN_EDGE_BASE_URL   the Supabase edge functions base
 *   FORGEYN_SITE_URL        the site origin (OTA manifest + web links)
 *
 * A release build missing either value FAILS LOUDLY (fail-closed, the
 * same law as every other credential in this platform).
 */
fun buildEnvValue(name: String): String? =
    (project.findProperty(name) as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }

val edgeBaseUrl = buildEnvValue("FORGEYN_EDGE_BASE_URL")
val siteUrl = buildEnvValue("FORGEYN_SITE_URL")

android {
    namespace = "com.forgeyn.studio"
    // compileSdk 37.2 (the Compose 2026.12 BOM requires 37.1+; minor via compileSdkMinor)
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.forgeyn.studio"
        minSdk = 30
        targetSdk = 35
        // v2.0.0 — THE NATIVE REWRITE (Kotlin + Compose; replaces the
        // Capacitor shell lineage that ended at 1.1.0 / versionCode 2).
        // The SAME keystore signs it → upgrades in place over 1.1.0.
        versionCode = 3
        versionName = "2.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        if (edgeBaseUrl == null || siteUrl == null) {
            if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
                throw GradleException(
                    "Release build is missing FORGEYN_EDGE_BASE_URL / FORGEYN_SITE_URL — " +
                        "pass them as Gradle properties or environment variables. " +
                        "Endpoints are never hardcoded in source.",
                )
            }
        }
        // Debug convenience: the release-critical gate above still forces
        // the values for release builds; debug builds get a harmless empty
        // default so IDE sync works without them (the app shows an honest
        // configuration error screen at runtime instead of dialing anything).
        buildConfigField("String", "EDGE_BASE_URL", "\"${edgeBaseUrl ?: ""}\"")
        buildConfigField("String", "SITE_URL", "\"${siteUrl ?: ""}\"")
        buildConfigField("String", "OTA_MANIFEST_PATH", "\"/api/app/update\"")
        buildConfigField("String", "APP_DOWNLOAD_PATH", "\"/api/app/download\"")
        // The app's registered OAuth deep link (must match the intent
        // filter + the platform's registered allow-lists exactly).
        buildConfigField("String", "AUTH_DEEP_LINK", "\"forgeyn://auth-callback\"")
    }

    // The release keystore lives OUTSIDE the repo (never committed);
    // keystore.properties (gitignored, next to settings.gradle.kts)
    // carries the credentials — the permanent signing identity of the
    // Forgeyn Studio app (RSA 4096, in place since v1.0.0).
    val ksProps = Properties()
    val ksFile = rootProject.file("keystore.properties")
    if (ksFile.exists()) {
        ksFile.inputStream().use { ksProps.load(it) }
    }

    signingConfigs {
        if (ksFile.exists()) {
            create("release") {
                storeFile = file(ksProps.getProperty("storeFile"))
                storePassword = ksProps.getProperty("storePassword")
                keyAlias = ksProps.getProperty("keyAlias")
                keyPassword = ksProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // Built-in Kotlin: jvmTarget defaults to targetCompatibility (17).
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.tooling.preview)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
