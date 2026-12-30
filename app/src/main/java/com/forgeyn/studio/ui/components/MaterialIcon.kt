package com.forgeyn.studio.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import com.forgeyn.studio.R

/**
 * THE ONE ICON LAW — every icon is a Material Symbols Rounded ligature
 * (Rounded, wght 300, FILL 0; the active nav layer goes FILL 1), the
 * same font + settings the website loads. The icon names are plain
 * strings so the AI suggestions' own icon names (served by the
 * backend's suggestion lane) render without any mapping table.
 */
private val SymbolsOutline: FontFamily = FontFamily(
    Font(
        R.font.material_symbols_rounded,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("wght", 300f),
            FontVariation.Setting("FILL", 0f),
            FontVariation.Setting("GRAD", 0f),
            FontVariation.Setting("opsz", 24f),
        ),
    ),
)

private val SymbolsFilled: FontFamily = FontFamily(
    Font(
        R.font.material_symbols_rounded,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("wght", 300f),
            FontVariation.Setting("FILL", 1f),
            FontVariation.Setting("GRAD", 0f),
            FontVariation.Setting("opsz", 24f),
        ),
    ),
)

@Composable
fun MaterialIcon(
    name: String,
    size: Int = 20,
    filled: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    val style = remember(filled, size) {
        TextStyle(fontSize = size.sp, fontFamily = if (filled) SymbolsFilled else SymbolsOutline)
    }
    androidx.compose.material3.Text(
        text = name,
        style = style.copy(color = tint),
        modifier = modifier,
    )
}
