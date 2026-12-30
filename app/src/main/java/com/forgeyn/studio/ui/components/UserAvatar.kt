package com.forgeyn.studio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.absoluteValue

/**
 * THE ACCOUNT AVATAR — the web's UserAvatar, ported exactly: the
 * email's first letter on a deterministic per-email hue (light:
 * hsl(h 55% 90%) bg + hsl(h 50% 30%) ink; dark: 32%/22% + 55%/82%).
 */
@Composable
fun UserAvatar(email: String?, sizeDp: Int = 38, modifier: Modifier = Modifier) {
    val hue = hueFromEmail(email)
    val dark = isSystemInDarkTheme()
    val bg = if (dark) hsl(hue, 0.32f, 0.22f) else hsl(hue, 0.55f, 0.90f)
    val fg = if (dark) hsl(hue, 0.55f, 0.82f) else hsl(hue, 0.50f, 0.30f)
    val border = if (dark) hsl(hue, 0.28f, 0.32f) else hsl(hue, 0.40f, 0.78f)
    androidx.compose.foundation.layout.Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape),
    ) {
        Text(
            text = (email?.firstOrNull()?.uppercaseChar() ?: '?').toString(),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = (sizeDp * 0.4).sp,
                letterSpacing = 0.4.sp,
            ),
            color = fg,
        )
    }
}

/** The web's hueFromEmail: a stable hue per email (0–359). */
fun hueFromEmail(email: String?): Int {
    if (email.isNullOrBlank()) return 210
    var hash = 0
    for (c in email) hash = (hash * 31 + c.code) and 0x7fffffff
    return (hash % 360).absoluteValue
}

private fun hsl(h: Int, s: Float, l: Float): Color {
    val hFrac = (h % 360).toFloat() / 360f
    return Color(hslToInt(hFrac, s, l))
}

/** HSL (0..1 hue) → ARGB int. */
private fun hslToInt(h: Float, s: Float, l: Float): Int {
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val hp = h * 6f
    val x = c * (1f - kotlin.math.abs((hp % 2f) - 1f))
    val (r1, g1, b1) = when {
        hp < 1f -> Triple(c, x, 0f)
        hp < 2f -> Triple(x, c, 0f)
        hp < 3f -> Triple(0f, c, x)
        hp < 4f -> Triple(0f, x, c)
        hp < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - (r1 + g1 + b1) / 3f
    val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
