package com.example.theme

import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.theme.CinetraThemeDefaults
import com.cinetra.shared.theme.CinetraThemeMode
import com.cinetra.shared.theme.buildCinetraColorScheme
import com.cinetra.shared.theme.buildCinetraPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThemePreferencesAndContrastTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun presetColors_matchExactSpecification() {
        val expectedHexes = listOf(
            "#FFFFFF",
            "#E50914",
            "#2196F3",
            "#9C27B0",
            "#00A878",
            "#FF8A00",
            "#E83E8C",
            "#00BCD4",
            "#D4AF37",
        )
        assertEquals(9, CinetraThemeDefaults.Presets.size)
        assertEquals(expectedHexes, CinetraThemeDefaults.Presets.map { it.hex })
        assertEquals(Color(0xFFFFFFFF), CinetraThemeDefaults.DefaultAccentColor)
        assertEquals("#FFFFFF", CinetraThemeDefaults.DefaultAccentHex)
        CinetraThemeDefaults.Presets.forEach { preset ->
            assertEquals(preset.hex, CinetraColorMath.formatColorHex(preset.color))
        }
    }

    @Test
    fun parseHexColorOrNull_acceptsValidHexAndRejectsInvalid() {
        assertEquals(Color(0xFFE50914), CinetraColorMath.parseHexColorOrNull("#E50914"))
        assertEquals(Color(0xFF2196F3), CinetraColorMath.parseHexColorOrNull("2196f3"))
        assertEquals(Color(0xFF00A878), CinetraColorMath.parseHexColorOrNull("  #00a878 "))
        assertEquals(Color(0xFFD4AF37), CinetraColorMath.parseHexColorOrNull("#80D4AF37"))

        assertNull(CinetraColorMath.parseHexColorOrNull(""))
        assertNull(CinetraColorMath.parseHexColorOrNull("#12345"))
        assertNull(CinetraColorMath.parseHexColorOrNull("#ZZZZZZ"))
        assertNull(CinetraColorMath.parseHexColorOrNull("1234567"))
    }

    @Test
    fun contrastingForeground_maintainsHighWcagContrast() {
        val accentsToCheck = listOf(
            Color(0xFFE50914), // Cinetra Red
            Color(0xFF9C27B0), // Purple
            Color(0xFF00BCD4), // Cyan
            Color(0xFFD4AF37), // Gold
            Color(0xFFFFEB3B), // Bright Yellow
            Color(0xFF0F172A), // Very dark navy
            Color(0xFFF8FAFC), // Near white
        )
        accentsToCheck.forEach { bg ->
            val fg = CinetraColorMath.contrastingForeground(bg)
            val ratio = CinetraColorMath.contrastRatio(fg, bg)
            assertTrue("Expected >= 4.5 contrast for $bg, got $ratio", ratio >= 4.5f)
        }
        assertEquals(Color.White, CinetraColorMath.contrastingForeground(Color(0xFF9C27B0)))
        assertEquals(Color(0xFF0A0A0E), CinetraColorMath.contrastingForeground(Color(0xFFFFEB3B)))
    }

    @Test
    fun hsvRoundTrip_preservesColorWithinTolerance() {
        val sample = Color(0xFF00A878)
        val hsv = CinetraColorMath.colorToHsv(sample)
        val restored = CinetraColorMath.hsvToColor(hsv[0], hsv[1], hsv[2])
        assertEquals(sample.red, restored.red, 0.02f)
        assertEquals(sample.green, restored.green, 0.02f)
        assertEquals(sample.blue, restored.blue, 0.02f)
    }

    @Test
    fun paletteAndColorScheme_adaptLightAndDarkModes() {
        val customAccent = Color(0xFF00BCD4)
        val darkPalette = buildCinetraPalette(isDark = true, accent = customAccent)
        val lightPalette = buildCinetraPalette(isDark = false, accent = customAccent)

        assertTrue(darkPalette.isDark)
        assertFalse(lightPalette.isDark)
        assertEquals(Color(0xFF08080A), darkPalette.background)
        assertEquals(Color(0xFFF7F7FA), lightPalette.background)
        assertEquals(customAccent, darkPalette.accent)
        assertEquals(customAccent, lightPalette.accent)
        assertTrue(
            CinetraColorMath.contrastRatio(lightPalette.accentBright, lightPalette.surface) >
                CinetraColorMath.contrastRatio(customAccent, lightPalette.surface)
        )

        val darkScheme = buildCinetraColorScheme(darkPalette)
        val lightScheme = buildCinetraColorScheme(lightPalette)
        assertEquals(customAccent, darkScheme.primary)
        assertEquals(customAccent, lightScheme.primary)
        assertEquals(darkPalette.onAccent, darkScheme.onPrimary)
        assertEquals(lightPalette.onAccent, lightScheme.onPrimary)
    }

    @Test
    fun themePreferencesStore_persistsChangesAndResetsToDefault(): Unit = runBlocking {
        val prefsFile = File(tempFolder.root, "cinetra_theme_prefs.preferences_pb")

        // Session 1: write custom mode & custom accent
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { prefsFile })
        val store1 = ThemePreferencesStore(dataStore = ds1)

        val initial = store1.themeState.first()
        assertEquals(CinetraThemeMode.DARK, initial.themeMode)
        assertEquals(CinetraThemeDefaults.DefaultAccentArgb, initial.accentColorArgb)

        val oceanBlue = Color(0xFF2196F3)
        store1.updateThemeMode(CinetraThemeMode.LIGHT)
        store1.updateAccentColor(oceanBlue, isCustom = false)

        val updated = store1.themeState.first()
        assertEquals(CinetraThemeMode.LIGHT, updated.themeMode)
        assertEquals("#2196F3", updated.accentHex)
        assertFalse(updated.isCustomAccent)
        assertEquals("Ocean Blue", updated.activePresetName)

        val customColor = CinetraColorMath.parseHexColorOrNull("#FF5722")
        assertNotNull(customColor)
        store1.updateThemeMode(CinetraThemeMode.SYSTEM)
        store1.updateAccentColor(customColor!!, isCustom = true)
        scope1.coroutineContext[Job]?.cancelAndJoin()

        // Session 2: reopen same DataStore file and verify persistence, then reset
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { prefsFile })
        val store2 = ThemePreferencesStore(dataStore = ds2)

        val persisted = store2.themeState.first()
        assertEquals(CinetraThemeMode.SYSTEM, persisted.themeMode)
        assertEquals("#FF5722", persisted.accentHex)
        assertTrue(persisted.isCustomAccent)
        assertEquals("Custom (#FF5722)", persisted.activePresetName)

        val reset = store2.resetToDefault()
        assertEquals(CinetraThemeMode.DARK, reset.themeMode)
        assertEquals(CinetraThemeDefaults.DefaultAccentColor, reset.accentColor)

        val afterReset = store2.themeState.first()
        assertEquals(CinetraThemeMode.DARK, afterReset.themeMode)
        assertEquals("#FFFFFF", afterReset.accentHex)
        assertEquals("Monochrome", afterReset.activePresetName)
        assertFalse(afterReset.isCustomAccent)

        scope2.coroutineContext[Job]?.cancelAndJoin()
    }

    @Test
    fun monochromeDefault_providesReadableContrastInDarkAndLightModes() {
        val darkMonochrome = buildCinetraPalette(isDark = true, accent = CinetraThemeDefaults.DefaultAccentColor)
        val lightMonochrome = buildCinetraPalette(isDark = false, accent = CinetraThemeDefaults.DefaultAccentColor)

        // Black ink on white button must pass WCAG AA strongly
        val buttonContrast = CinetraColorMath.contrastRatio(darkMonochrome.onAccent, darkMonochrome.accent)
        assertTrue("Expected >= 4.5 contrast for white button ink, got $buttonContrast", buttonContrast >= 4.5f)
        assertEquals(Color(0xFF0A0A0E), darkMonochrome.onAccent)

        // Light mode derived bright accent (for selected icons/text on white surfaces) must also be legible
        val lightAccentContrast = CinetraColorMath.contrastRatio(lightMonochrome.accentBright, lightMonochrome.surface)
        assertTrue("Expected >= 4.5 contrast for light monochrome accentBright, got $lightAccentContrast", lightAccentContrast >= 4.5f)

        // Solid primary CTA helper: white + black in dark mode, dark ink + white on light surfaces
        val darkSolidBg = CinetraColorMath.solidAccentContainer(darkMonochrome)
        val darkSolidFg = CinetraColorMath.solidAccentContent(darkMonochrome)
        assertEquals(Color(0xFFFFFFFF), darkSolidBg)
        assertEquals(Color(0xFF0A0A0E), darkSolidFg)
        assertTrue(CinetraColorMath.contrastRatio(darkSolidFg, darkSolidBg) >= 4.5f)

        val lightSolidBg = CinetraColorMath.solidAccentContainer(lightMonochrome)
        val lightSolidFg = CinetraColorMath.solidAccentContent(lightMonochrome)
        assertEquals(Color.White, lightSolidFg)
        assertTrue(CinetraColorMath.contrastRatio(lightSolidBg, lightMonochrome.surface) >= 4.5f)
        assertTrue(CinetraColorMath.contrastRatio(lightSolidFg, lightSolidBg) >= 4.5f)
    }
}
