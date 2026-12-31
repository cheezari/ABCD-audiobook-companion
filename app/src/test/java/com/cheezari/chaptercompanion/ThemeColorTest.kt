package com.cheezari.chaptercompanion

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class ThemeColorTest {

    private fun colorToHsl(color: Color): FloatArray {
        val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
        val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
        val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
        val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        return rgbToHsl(argb)
    }

    @Test
    fun selectBestCoverSeedArgbPicksYellowOverTinyTerracottaBadge() {
        val yellow = 0xFFF4D03F.toInt()
        val navy = 0xFF1A2533.toInt()
        val terracotta = 0xFFC85A32.toInt()
        val swatches = listOf(
            CoverColorSwatch(argb = yellow, population = 6000),
            CoverColorSwatch(argb = navy, population = 3000),
            CoverColorSwatch(argb = terracotta, population = 350)
        )
        assertEquals(yellow, selectBestCoverSeedArgb(swatches))
    }

    @Test
    fun selectBestCoverSeedArgbPicksMediumYellowOverTinyRedIconOnWhiteCover() {
        val white = 0xFFFFFFFF.toInt()
        val brightYellow = 0xFFFFE042.toInt()
        val redIcon = 0xFFD94A38.toInt()
        val swatches = listOf(
            CoverColorSwatch(argb = white, population = 7000),
            CoverColorSwatch(argb = brightYellow, population = 2000),
            CoverColorSwatch(argb = redIcon, population = 150)
        )
        assertEquals(brightYellow, selectBestCoverSeedArgb(swatches))
    }

    @Test
    fun selectBestCoverSeedArgbHandlesMonochromeAndEmptyLists() {
        val white = 0xFFFFFFFF.toInt()
        val gray = 0xFF666666.toInt()
        assertNotNull(
            selectBestCoverSeedArgb(
                listOf(
                    CoverColorSwatch(argb = white, population = 5000),
                    CoverColorSwatch(argb = gray, population = 3000)
                )
            )
        )
        assertNull(selectBestCoverSeedArgb(emptyList()))
        assertNull(selectBestCoverSeedArgb(listOf(CoverColorSwatch(argb = white, population = 0))))
    }

    @Test
    fun ensureReadableAccentKeepsYellowGoldenInDarkAndLightMode() {
        val brightYellow = Color(0xFFFFD835)

        val darkAccent = ensureReadableAccent(brightYellow, isDark = true)
        val darkHsl = colorToHsl(darkAccent)
        assertTrue("Expected bright luminance in dark mode, got ${darkAccent.luminance()}", darkAccent.luminance() > 0.5f)
        assertTrue("Expected golden-yellow hue in dark mode, got ${darkHsl[0]}", darkHsl[0] in 40f..60f)

        val lightAccent = ensureReadableAccent(brightYellow, isDark = false)
        val lightHsl = colorToHsl(lightAccent)
        assertTrue("Expected legible luminance in light mode, got ${lightAccent.luminance()}", lightAccent.luminance() <= 0.42f)
        assertTrue("Expected warm amber/yellow hue in light mode, got ${lightHsl[0]}", lightHsl[0] in 35f..55f)
        assertTrue("Expected rich saturation in light mode, got ${lightHsl[1]}", lightHsl[1] >= 0.6f)
    }

    @Test
    fun ensureReadableAccentLiftsVeryDarkNavyInDarkMode() {
        val darkNavy = Color(0xFF0D1B3E)
        val lifted = ensureReadableAccent(darkNavy, isDark = true)
        val hsl = colorToHsl(lifted)
        assertTrue("Expected lifted luminance in dark mode, got ${lifted.luminance()}", lifted.luminance() >= 0.22f)
        assertTrue("Expected blue hue preserved, got ${hsl[0]}", hsl[0] in 205f..240f)
    }

    @Test
    fun selectDistinctCoverSwatchesDeduplicatesSimilarHuesAndCapsCount() {
        val yellowA = 0xFFF4D03F.toInt()
        val yellowB = 0xFFF2C938.toInt()
        val navy = 0xFF1E3A8A.toInt()
        val terracotta = 0xFFC85A32.toInt()
        val sage = 0xFF4A8B71.toInt()
        val swatches = listOf(
            CoverColorSwatch(yellowA, 5000),
            CoverColorSwatch(yellowB, 4200),
            CoverColorSwatch(navy, 3000),
            CoverColorSwatch(terracotta, 2000),
            CoverColorSwatch(sage, 1500)
        )

        val picked = selectDistinctCoverSwatches(swatches, maxCount = 3)
        assertEquals(3, picked.size)
        assertTrue(picked.contains(yellowA))
        assertTrue(!picked.contains(yellowB))
        assertEquals(emptyList<Int>(), selectDistinctCoverSwatches(emptyList()))
    }

    @Test
    fun clampAccentIntensitySnapsAndHandlesBoundsAndNonFinite() {
        assertEquals(DEFAULT_ACCENT_INTENSITY, clampAccentIntensity(Float.NaN), 0.0001f)
        assertEquals(DEFAULT_ACCENT_INTENSITY, clampAccentIntensity(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(MIN_ACCENT_INTENSITY, clampAccentIntensity(-0.5f), 0.0001f)
        assertEquals(MAX_ACCENT_INTENSITY, clampAccentIntensity(3.0f), 0.0001f)
        assertEquals(1.35f, clampAccentIntensity(1.34f), 0.0001f)
        assertEquals(1.0f, clampAccentIntensity(1.0f), 0.0001f)
    }

    @Test
    fun applyIntensityToAccentScalesSaturationRelativeToDefault() {
        val seed = Color(0xFF4F7CAC)
        val baseSat = colorToHsl(seed)[1]
        val softenedSat = colorToHsl(applyIntensityToAccent(seed, 0.0f))[1]
        val defaultColor = applyIntensityToAccent(seed, 1.0f)
        val boostedSat = colorToHsl(applyIntensityToAccent(seed, 2.0f))[1]

        assertTrue("Expected softened saturation < base, got $softenedSat vs $baseSat", softenedSat < baseSat)
        assertEquals(seed, defaultColor)
        assertTrue("Expected boosted saturation > base, got $boostedSat vs $baseSat", boostedSat > baseSat)
    }

    @Test
    fun resolveAppThemeSourcePrefersCoverThenDynamicThenTerracotta() {
        assertEquals(
            ResolvedAppThemeSource.CURRENT_BOOK_COVER,
            resolveAppThemeSource(hasCurrentBookCoverAccent = true, supportsDynamicColor = true)
        )
        assertEquals(
            ResolvedAppThemeSource.CURRENT_BOOK_COVER,
            resolveAppThemeSource(hasCurrentBookCoverAccent = true, supportsDynamicColor = false)
        )
        assertEquals(
            ResolvedAppThemeSource.DYNAMIC_COLOR,
            resolveAppThemeSource(hasCurrentBookCoverAccent = false, supportsDynamicColor = true)
        )
        assertEquals(
            ResolvedAppThemeSource.TERRACOTTA,
            resolveAppThemeSource(hasCurrentBookCoverAccent = false, supportsDynamicColor = false)
        )
    }
}
