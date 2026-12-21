package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

object ObsidianColors {
    val Canvas = Color(0xFF090807)
    val Surface = Color(0xFF11100E)
    val SurfaceElevated = Color(0xFF171511)
    val SurfaceInset = Color(0xFF0B0A08)
    val RowHover = Color(0xFF191611)
    val ActiveTabBg = Color(0xFF262118)
    val Hairline = Color(0xFF272219)
    val HairlineStrong = Color(0xFF3D3424)
    val Ivory = Color(0xFFF4EFE4)
    val IvorySoft = Color(0xFFE8E1D3)
    val Sand = Color(0xFFA89F8D)
    val SandSoft = Color(0xFFB8B09E)
    val Muted = Color(0xFF8F8776)
    val Subtle = Color(0xFF7A7161)
    val Brass = Color(0xFFC8A252)
    val BrassBright = Color(0xFFE2C275)
    val Jade = Color(0xFF3D9A73)
    val JadeBright = Color(0xFF55B88E)
    val Crimson = Color(0xFFC74A4A)
    val CrimsonBright = Color(0xFFDF6767)
    val CrimsonBg = Color(0xFF2A1414)
    val CrimsonText = Color(0xFFF0A4A4)
    val Amber = Color(0xFFD4963A)
    val AmberBright = Color(0xFFE0A951)
    val TealLevel = Color(0xFF7DA8A0)
    val ConsumedLine = Color(0xFF4B4232)
    val GridLine = Color(0xFF201C15)
}

val DisplayFontFamily = FontFamily(
    Font(R.font.cormorant_garamond, FontWeight.Medium),
    Font(R.font.cormorant_garamond, FontWeight.SemiBold),
    Font(R.font.cormorant_garamond, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val MonoFontFamily = FontFamily(
    Font(R.font.ibm_plex_mono, FontWeight.Normal),
    Font(R.font.ibm_plex_mono, FontWeight.Medium),
    Font(R.font.ibm_plex_mono, FontWeight.SemiBold)
)

private val ObsidianDarkColorScheme = darkColorScheme(
    primary = ObsidianColors.Brass,
    onPrimary = ObsidianColors.Canvas,
    primaryContainer = ObsidianColors.ActiveTabBg,
    onPrimaryContainer = ObsidianColors.BrassBright,
    secondary = ObsidianColors.Jade,
    onSecondary = ObsidianColors.Ivory,
    tertiary = ObsidianColors.Amber,
    background = ObsidianColors.Canvas,
    onBackground = ObsidianColors.Ivory,
    surface = ObsidianColors.Surface,
    onSurface = ObsidianColors.Ivory,
    surfaceVariant = ObsidianColors.SurfaceElevated,
    onSurfaceVariant = ObsidianColors.Sand,
    outline = ObsidianColors.Hairline,
    outlineVariant = ObsidianColors.HairlineStrong,
    error = ObsidianColors.Crimson,
    onError = ObsidianColors.Ivory
)

private val HLSweepTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        color = ObsidianColors.Ivory
    ),
    displaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        color = ObsidianColors.Ivory
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        color = ObsidianColors.Ivory
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        color = ObsidianColors.Ivory
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = ObsidianColors.Ivory
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = ObsidianColors.IvorySoft
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = ObsidianColors.Sand
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = ObsidianColors.Sand
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = ObsidianColors.Subtle
    )
)

@Composable
fun HLSweepTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ObsidianDarkColorScheme,
        typography = HLSweepTypography,
        content = content
    )
}
