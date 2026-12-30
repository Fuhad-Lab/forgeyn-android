package com.forgeyn.studio.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.forgeyn.studio.R

/**
 * THE TYPOGRAPHY LAW — the platform's faces, bundled:
 *
 *  • Google Sans Flex (the "Gemini font law") — the UI face, the exact
 *    variable file the website self-hosts (wght 400–1000, opsz 1–144)
 *  • Space Grotesk — the brand wordmark face (weight 300 lockups)
 *  • Material Symbols Rounded — the icon face (see MaterialIcon.kt)
 *
 * The ladder mirrors the web's (15sp body, 13sp label, 12sp caption;
 * display/headline follow the Gemini-extracted steps).
 */
val GoogleSansFlex: FontFamily = FontFamily(
    Font(
        R.font.google_sans_flex,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("opsz", 18f),
        ),
    ),
)

val GoogleSansFlexMedium: FontFamily = FontFamily(
    Font(
        R.font.google_sans_flex,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("opsz", 18f),
        ),
    ),
)

val SpaceGroteskLight: FontFamily = FontFamily(
    Font(
        R.font.space_grotesk,
        variationSettings = FontVariation.Settings(FontVariation.weight(300)),
    ),
)

val AppTypography = Typography(
    displayMedium = TextStyle(fontFamily = GoogleSansFlex, fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Normal),
    headlineMedium = TextStyle(fontFamily = GoogleSansFlex, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.01).sp),
    headlineSmall = TextStyle(fontFamily = GoogleSansFlex, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).sp),
    titleLarge = TextStyle(fontFamily = GoogleSansFlex, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).sp),
    titleMedium = TextStyle(fontFamily = GoogleSansFlex, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontFamily = GoogleSansFlex, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = GoogleSansFlex, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = GoogleSansFlex, fontSize = 15.sp, lineHeight = 22.5.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = GoogleSansFlex, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = GoogleSansFlexMedium, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontFamily = GoogleSansFlexMedium, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = GoogleSansFlexMedium, fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
)
