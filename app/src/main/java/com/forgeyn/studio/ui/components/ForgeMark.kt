package com.forgeyn.studio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forgeyn.studio.ui.theme.SpaceGroteskLight

/**
 * THE FORGE MARK — the platform's official logo, the Velocity-Slice F,
 * rendered from the verbatim polygon geometry of the design tokens
 * (forge/tokens.ts → forge-favicon-dark.svg): three sheared
 * parallelograms (stem / top arm / mid arm) in a 128×128 box, stem
 * leaning 14°, arms cut at 45°, 6-unit gaps.
 */
object ForgeMarkGeometry {
    const val VIEW_BOX = 128f

    /** Polygon points, EXACTLY the design tokens' own values. */
    val STEM = listOf(
        Offset(24f, 110f), Offset(50f, 110f), Offset(72.9f, 18f), Offset(46.9f, 18f),
    )
    val TOP = listOf(
        Offset(73.5f, 40f), Offset(101.5f, 40f), Offset(121.5f, 20f), Offset(78.4f, 20f),
    )
    val MID = listOf(
        Offset(64.5f, 76f), Offset(90.5f, 76f), Offset(110.5f, 56f), Offset(69.5f, 56f),
    )

    fun polygon(points: List<Offset>, scale: Float): Path = Path().apply {
        val first = points.first()
        moveTo(first.x * scale, first.y * scale)
        for (i in 1 until points.size) lineTo(points[i].x * scale, points[i].y * scale)
        close()
    }
}

/**
 * The mark, drawn natively. `markColor` follows the platform's
 * brandMarkFill law: light surfaces carry the dark-ink mark (#0A0A0A),
 * dark surfaces the Forge blue (#3B82F6) — never a letter glyph.
 */
@Composable
fun ForgeMark(
    sizeDp: Int,
    markColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(sizeDp.dp)) {
        val s = this.size.width / ForgeMarkGeometry.VIEW_BOX
        drawPath(ForgeMarkGeometry.polygon(ForgeMarkGeometry.STEM, s), markColor)
        drawPath(ForgeMarkGeometry.polygon(ForgeMarkGeometry.TOP, s), markColor)
        drawPath(ForgeMarkGeometry.polygon(ForgeMarkGeometry.MID, s), markColor)
    }
}

/** The wordmark lockup: the mark + "Forgeyn Studio" in Space Grotesk 300 (the web's brand law). */
@Composable
fun ForgeWordmark(
    markColor: Color,
    textColor: Color,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        ForgeMark(sizeDp = if (compact) 22 else 28, markColor = markColor)
        Text(
            text = "Forgeyn Studio",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = SpaceGroteskLight,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.2.sp,
            ),
            color = textColor,
        )
    }
}
