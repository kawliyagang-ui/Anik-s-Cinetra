package com.cinetra.shared.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Legacy static dark/red constants kept intact for backwards compatibility (including :admin).
 * Main app screens should consume [CinetraTheme.palette] and [MaterialTheme.colorScheme].
 */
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

enum class CinetraThemeMode(
    val storageKey: String,
    val label: String,
    val subtitle: String,
) {
    DARK("dark", "Dark Mode", "Cinematic deep obsidian surfaces"),
    LIGHT("light", "Light Mode", "Crisp bright daylight surfaces"),
    SYSTEM("system", "System Default", "Follow device appearance automatically");

    companion object {
        fun fromStorageKey(key: String?): CinetraThemeMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: DARK
    }
}

@Immutable
data class CinetraAccentPreset(
    val id: String,
    val name: String,
    val color: Color,
    val hex: String,
)

object CinetraThemeDefaults {
    val DefaultMode = CinetraThemeMode.DARK
    val DefaultAccentColor = Color(0xFFFFFFFF)
    const val DefaultAccentHex = "#FFFFFF"
    val DefaultAccentArgb: Long = 0xFFFFFFFFL

    val Presets: List<CinetraAccentPreset> = listOf(
        CinetraAccentPreset("monochrome", "Monochrome", Color(0xFFFFFFFF), "#FFFFFF"),
        CinetraAccentPreset("cinetra_red", "Cinetra Red", Color(0xFFE50914), "#E50914"),
        CinetraAccentPreset("ocean_blue", "Ocean Blue", Color(0xFF2196F3), "#2196F3"),
        CinetraAccentPreset("purple", "Purple", Color(0xFF9C27B0), "#9C27B0"),
        CinetraAccentPreset("emerald_green", "Emerald Green", Color(0xFF00A878), "#00A878"),
        CinetraAccentPreset("orange", "Orange", Color(0xFFFF8A00), "#FF8A00"),
        CinetraAccentPreset("pink", "Pink", Color(0xFFE83E8C), "#E83E8C"),
        CinetraAccentPreset("cyan", "Cyan", Color(0xFF00BCD4), "#00BCD4"),
        CinetraAccentPreset("gold", "Gold", Color(0xFFD4AF37), "#D4AF37"),
    )
}

@Immutable
data class CinetraPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val glassSurface: Color,
    val glassElevated: Color,
    val glassBorder: Color,
    val accent: Color,
    val accentBright: Color,
    val accentDeep: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val navBarContainer: Color,
    val navIndicator: Color,
    val glassGlow: Color,
    val glassBorderAccent: Color,
    val goldStar: Color,
    val emerald: Color,
    val amber: Color,
    val roseError: Color,
    val trackBackground: Color,
)

object CinetraColorMath {

    fun contrastRatio(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05f) / (dark + 0.05f)
    }

    /**
     * Picks pure white or deep ink foreground depending on which has stronger WCAG contrast
     * against [backgroundColor].
     */
    fun contrastingForeground(backgroundColor: Color): Color {
        val darkInk = Color(0xFF0A0A0E)
        val lightInk = Color.White
        val whiteContrast = contrastRatio(lightInk, backgroundColor)
        val darkContrast = contrastRatio(darkInk, backgroundColor)
        return if (whiteContrast >= darkContrast) lightInk else darkInk
    }

    /**
     * Resolves container color for solid primary CTAs & badges so a high-luminance white accent
     * switches to deep ink (#1F1F1F) in Light Mode rather than blending into white surfaces.
     */
    fun solidAccentContainer(palette: CinetraPalette): Color =
        if (!palette.isDark && palette.accent.luminance() > 0.85f) palette.accentBright else palette.accent

    fun solidAccentContent(palette: CinetraPalette): Color =
        contrastingForeground(solidAccentContainer(palette))

    fun deriveBrightAccent(accent: Color, isDark: Boolean): Color {
        val hsv = colorToHsv(accent)
        return if (isDark) {
            // Ensure dark-surface accent labels/icons are crisp and clearly readable
            val s = (hsv[1] * 0.92f).coerceIn(0f, 1f)
            val v = max(hsv[2], 0.92f).coerceIn(0f, 1f)
            hsvToColor(hsv[0], s, v)
        } else {
            // In light mode, darken bright/light accents (including Monochrome White) so text/icons stay crisp
            val lum = accent.luminance()
            if (hsv[1] < 0.15f && lum > 0.70f) {
                hsvToColor(hsv[0], hsv[1], 0.12f)
            } else {
                val v = if (lum > 0.35f) (hsv[2] * 0.68f).coerceIn(0.32f, 0.78f) else min(hsv[2], 0.85f)
                val s = min(1f, hsv[1] * 1.05f)
                hsvToColor(hsv[0], s, v)
            }
        }
    }

    fun deriveDeepAccent(accent: Color): Color {
        val hsv = colorToHsv(accent)
        return hsvToColor(hsv[0], min(1f, hsv[1] * 1.05f), (hsv[2] * 0.56f).coerceIn(0.18f, 0.65f))
    }

    fun parseHexColorOrNull(raw: String): Color? {
        val cleaned = raw.trim().removePrefix("#").uppercase(Locale.US)
        if (cleaned.length != 6 && cleaned.length != 8) return null
        if (!cleaned.all { it in '0'..'9' || it in 'A'..'F' }) return null
        val value = cleaned.toLongOrNull(16) ?: return null
        val argb = if (cleaned.length == 6) (0xFF000000L or value) else (value or 0xFF000000L)
        return Color(argb.toInt())
    }

    fun formatColorHex(color: Color): String {
        val rgb = color.toArgb() and 0xFFFFFF
        return String.format(Locale.US, "#%06X", rgb)
    }

    fun colorFromArgbLong(argb: Long): Color {
        return Color((argb or 0xFF000000L).toInt())
    }

    fun argbLongFromColor(color: Color): Long {
        return color.toArgb().toLong() and 0xFFFFFFFFL
    }

    fun colorToHsv(color: Color): FloatArray {
        val r = color.red
        val g = color.green
        val b = color.blue
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val h = when {
            delta < 1e-5f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val s = if (maxC <= 1e-5f) 0f else delta / maxC
        return floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), maxC.coerceIn(0f, 1f))
    }

    fun hsvToColor(hue: Float, saturation: Float, value: Float): Color {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }
}

fun buildCinetraPalette(isDark: Boolean, accent: Color): CinetraPalette {
    val opaqueAccent = accent.copy(alpha = 1f)
    val accentBright = CinetraColorMath.deriveBrightAccent(opaqueAccent, isDark)
    val accentDeep = CinetraColorMath.deriveDeepAccent(opaqueAccent)
    val onAccent = CinetraColorMath.contrastingForeground(opaqueAccent)
    val isHighLumAccent = opaqueAccent.luminance() > 0.85f

    return if (isDark) {
        CinetraPalette(
            isDark = true,
            background = Color(0xFF08080A),
            surface = Color(0xF2121215),
            surfaceVariant = Color(0xE61B1B20),
            glassSurface = Color(0x5218181D),
            glassElevated = Color(0x70222228),
            glassBorder = Color(0x33FFFFFF),
            accent = opaqueAccent,
            accentBright = accentBright,
            accentDeep = accentDeep,
            onAccent = onAccent,
            textPrimary = Color(0xFFF7F7FA),
            textSecondary = Color(0xFFB0B0BA),
            textMuted = Color(0xFF787884),
            navBarContainer = Color(0xEB101014),
            navIndicator = if (isHighLumAccent) Color(0x26FFFFFF) else opaqueAccent.copy(alpha = 0.35f),
            glassGlow = opaqueAccent.copy(alpha = if (isHighLumAccent) 0.16f else 0.28f),
            glassBorderAccent = opaqueAccent.copy(alpha = if (isHighLumAccent) 0.45f else 0.50f),
            goldStar = Color(0xFFF5C518),
            emerald = Color(0xFF22C55E),
            amber = Color(0xFFF59E0B),
            roseError = Color(0xFFEF4444),
            trackBackground = Color(0xFF101014),
        )
    } else {
        CinetraPalette(
            isDark = false,
            background = Color(0xFFF7F7FA),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFEEEEF4),
            glassSurface = Color(0xD9FFFFFF),
            glassElevated = Color(0xF2FFFFFF),
            glassBorder = Color(0x2212121A),
            accent = opaqueAccent,
            accentBright = accentBright,
            accentDeep = accentDeep,
            onAccent = onAccent,
            textPrimary = Color(0xFF111116),
            textSecondary = Color(0xFF525260),
            textMuted = Color(0xFF7B7B8A),
            navBarContainer = Color(0xF0FFFFFF),
            navIndicator = if (isHighLumAccent) Color(0x1E18181B) else opaqueAccent.copy(alpha = 0.18f),
            glassGlow = if (isHighLumAccent) Color(0x1418181B) else opaqueAccent.copy(alpha = 0.12f),
            glassBorderAccent = if (isHighLumAccent) Color(0x5518181B) else opaqueAccent.copy(alpha = 0.35f),
            goldStar = Color(0xFFD99A00),
            emerald = Color(0xFF159947),
            amber = Color(0xFFD97706),
            roseError = Color(0xFFDC2626),
            trackBackground = Color(0xFFDCDCE6),
        )
    }
}

fun buildCinetraColorScheme(palette: CinetraPalette): ColorScheme {
    return if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentDeep,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentBright,
            onSecondary = CinetraColorMath.contrastingForeground(palette.accentBright),
            secondaryContainer = palette.glassElevated,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.goldStar,
            onTertiary = Color.Black,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            outlineVariant = Color(0x14FFFFFF),
            error = palette.roseError,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accent.copy(alpha = 0.14f),
            onPrimaryContainer = palette.accentBright,
            secondary = palette.accentBright,
            onSecondary = CinetraColorMath.contrastingForeground(palette.accentBright),
            secondaryContainer = palette.surfaceVariant,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.goldStar,
            onTertiary = Color.Black,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.glassBorder,
            outlineVariant = Color(0x14000000),
            error = palette.roseError,
            onError = Color.White,
        )
    }
}

val LocalCinetraPalette = staticCompositionLocalOf {
    buildCinetraPalette(isDark = true, accent = CinetraThemeDefaults.DefaultAccentColor)
}

object CinetraTheme {
    val palette: CinetraPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalCinetraPalette.current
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
fun CinetraTheme(
    themeMode: CinetraThemeMode = CinetraThemeMode.DARK,
    accentColor: Color = CinetraThemeDefaults.DefaultAccentColor,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        CinetraThemeMode.DARK -> true
        CinetraThemeMode.LIGHT -> false
        CinetraThemeMode.SYSTEM -> systemDark
    }
    val palette = remember(isDark, accentColor) {
        buildCinetraPalette(isDark = isDark, accent = accentColor)
    }
    val colorScheme = remember(palette) {
        buildCinetraColorScheme(palette)
    }
    CompositionLocalProvider(LocalCinetraPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CinetraTypography,
            shapes = CinetraShapes,
            content = content,
        )
    }
}
