package com.forgeyn.studio.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * THE OTA INSTALLER — hands the downloaded, platform-signed APK to the
 * system package installer (ACTION_VIEW + the FileProvider content
 * URI). The user sees Android's own install confirmation — the app
 * NEVER installs silently (REQUEST_INSTALL_PACKAGES only opens the
 * sanctioned per-app "install unknown apps" lane).
 */
object OtaInstaller {

    /** Launch the system installer for a downloaded APK. */
    fun install(context: Context, apk: File): Boolean {
        if (!apk.exists() || apk.length() <= 0) return false
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Clean old downloads (anything not the current target version). */
    fun prune(dir: File, keepVersion: String) {
        val otaDir = File(dir, "ota")
        val files = otaDir.listFiles() ?: return
        for (f in files) {
            if (!f.name.endsWith("-$keepVersion.apk")) f.delete()
        }
    }
}
