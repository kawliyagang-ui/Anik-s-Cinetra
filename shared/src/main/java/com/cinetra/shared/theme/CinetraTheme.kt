package com.cinetra.shared.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.R

object CinetraColors {
    val Obsidian = Color(0xFF08080A)
    val Charcoal = Color(0xFF121216)
    val GlassSurface = Color(0xCC18181F)
    val GlassElevated = Color(0xE621212B)
    val GlassBorder = Color(0x26FFFFFF)
    val Crimson = Color(0xFFE50914)
    val CrimsonBright = Color(0xFFFF2A38)
    val CrimsonDeep = Color(0xFF8C060D)
    val Chalk = Color(0xFFF5F5F7)
    val Ash = Color(0xFF9E9EA8)
    val Slate = Color(0xFF63636E)
    val GoldStar = Color(0xFFF5C518)
    val Emerald = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val RoseError = Color(0xFFEF4444)
}

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

private val CinetraDarkColorScheme = darkColorScheme(
    primary = CinetraColors.Crimson,
    onPrimary = Color.White,
    primaryContainer = CinetraColors.CrimsonDeep,
    onPrimaryContainer = CinetraColors.Chalk,
    secondary = CinetraColors.CrimsonBright,
    onSecondary = Color.White,
    secondaryContainer = CinetraColors.GlassElevated,
    onSecondaryContainer = CinetraColors.Chalk,
    tertiary = CinetraColors.GoldStar,
    onTertiary = Color.Black,
    background = CinetraColors.Obsidian,
    onBackground = CinetraColors.Chalk,
    surface = CinetraColors.Charcoal,
    onSurface = CinetraColors.Chalk,
    surfaceVariant = CinetraColors.GlassSurface,
    onSurfaceVariant = CinetraColors.Ash,
    outline = CinetraColors.GlassBorder,
    outlineVariant = Color(0x14FFFFFF),
    error = CinetraColors.RoseError,
    onError = Color.White,
)

val CinetraTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
)

val CinetraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CinetraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CinetraDarkColorScheme,
        typography = CinetraTypography,
        shapes = CinetraShapes,
        content = content,
    )
}
