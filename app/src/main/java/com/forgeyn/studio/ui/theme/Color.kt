package com.forgeyn.studio.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * THE DESIGN SYSTEM — the arcforge repo's own tokens (globals.css +
 * theme.ts GoogleTokens), transcribed 1:1. THE THREE-COLOR LAW: white
 * canvas + ink ladder + Google Blue; THE ONE-SHADE LAW (dark): warm
 * charcoal #161514, never pure black.
 */
object ForgePalette {
    // ── light (the pure-white canvas) ─────────────────────────────────────────
    val lightPrimary = Color(0xFF1A73E8) // Google Blue — the action color
    val lightOnPrimary = Color(0xFFFFFFFF)
    val lightPrimaryContainer = Color(0xFFD3E3FD)
    val lightOnPrimaryContainer = Color(0xFF041E49)
    val lightCanvas = Color(0xFFFFFFFF)
    val lightContainer = Color(0xFFFFFFFF)
    val lightContainerHigh = Color(0xFFF1F3F4)
    val lightContainerHighest = Color(0xFFE8EAED)
    val lightInk = Color(0xFF191C20) // the 3-step ink ladder
    val lightInkSoft = Color(0xFF44474E)
    val lightInkMuted = Color(0xFF6F737A)
    val lightHairline = Color(0xFFE1E5EA)
    val lightLine = Color(0xFFE5E7EB)
    val lightDestructive = Color(0xFFD93025)

    // ── dark (the warm charcoal canvas) ──────────────────────────────────────
    val darkPrimary = Color(0xFF8AB4F8) // desaturated Google blue
    val darkOnPrimary = Color(0xFF062E6F)
    val darkPrimaryContainer = Color(0xFF1E3A5F)
    val darkOnPrimaryContainer = Color(0xFFD3E3FD)
    val darkCanvas = Color(0xFF161514) // the landing's warm charcoal — NEVER #000000
    val darkContainer = Color(0xFF1E1F20) // elevated surfaces
    val darkContainerHigh = Color(0xFF2B2C2F)
    val darkContainerHighest = Color(0xFF333537)
    val darkInk = Color(0xFFE3E3E3)
    val darkInkSoft = Color(0xFFC4C7C5)
    val darkInkMuted = Color(0xFF9AA0A6)
    val darkHairline = Color(0xFF3C4043)
    val darkDestructive = Color(0xFFF28B82)

    // ── the identity kit (the official mark) ─────────────────────────────────
    const val FORGE_BLUE = 0xFF3B82F6 // the app-icon mark's blue
    const val APP_ICON_CANVAS = 0xFF161514
}
