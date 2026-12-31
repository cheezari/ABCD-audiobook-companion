package com.cheezari.chaptercompanion

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

object ExpressiveMotion {
    val BouncyPressSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val SmoothSettleSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
}

fun Modifier.bouncyPress(
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = ExpressiveMotion.BouncyPressSpec,
        label = "bouncy_button_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

fun TextStyle.bookText(): TextStyle = copy(fontFamily = FontFamily.Serif)

fun buildAppTypography(baseFamily: FontFamily = FontFamily.SansSerif): Typography {
    return Typography(
        displaySmall = TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 32.sp,
            lineHeight = 38.sp
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
            lineHeight = 30.sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp
        ),
        titleMedium = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp
        ),
        titleSmall = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 21.sp
        ),
        bodySmall = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp
        ),
        labelLarge = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        labelMedium = TextStyle(
            fontFamily = baseFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    )
}

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

internal data class CoverColorSwatch(
    val argb: Int,
    val population: Int
)

internal fun rgbToHsl(argb: Int): FloatArray {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f

    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) / 2f

    if (delta == 0f) {
        return floatArrayOf(0f, 0f, l)
    }

    val s = delta / (1f - abs(2f * l - 1f))
    val hRaw = when (max) {
        r -> ((g - b) / delta) % 6f
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    }
    var h = hRaw * 60f
    if (h < 0f) h += 360f
    return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

internal fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)

    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
    val m = l - c / 2f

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
        blue = (b1 + m).coerceIn(0f, 1f)
    )
}

internal fun selectBestCoverSeedArgb(swatches: List<CoverColorSwatch>): Int? {
    val valid = swatches.filter { it.population > 0 }
    if (valid.isEmpty()) return null
    val totalPop = valid.sumOf { it.population.toLong() }.coerceAtLeast(1L).toFloat()

    val chromatic = valid.mapNotNull { swatch ->
        val hsl = rgbToHsl(swatch.argb)
        val s = hsl[1]
        val l = hsl[2]
        val chroma = (1f - abs(2f * l - 1f)) * s
        if (l in 0.10f..0.92f && s >= 0.22f && chroma >= 0.16f) {
            val area = swatch.population / totalPop
            val tinyPenalty = if (area < 0.03f) 0.35f else 1f
            val score = area * (0.45f + 0.55f * chroma) * tinyPenalty
            swatch.argb to score
        } else {
            null
        }
    }.maxByOrNull { it.second }
    if (chromatic != null) return chromatic.first

    val subtleTint = valid.mapNotNull { swatch ->
        val hsl = rgbToHsl(swatch.argb)
        val s = hsl[1]
        val l = hsl[2]
        if (s >= 0.08f && l in 0.12f..0.88f) {
            val area = swatch.population / totalPop
            val score = area * (0.30f + 0.70f * s)
            swatch.argb to score
        } else {
            null
        }
    }.maxByOrNull { it.second }
    if (subtleTint != null) return subtleTint.first

    return valid.maxByOrNull { it.population }?.argb
}

data class BookAccentSwatch(
    val label: String,
    val argb: Int
)

val BOOK_ACCENT_PRESET_SWATCHES: List<BookAccentSwatch> = listOf(
    BookAccentSwatch("Crimson", 0xFFC04848.toInt()),
    BookAccentSwatch("Terracotta", 0xFFC86D51.toInt()),
    BookAccentSwatch("Burnt Orange", 0xFFD9772B.toInt()),
    BookAccentSwatch("Warm Amber", 0xFFD49A2A.toInt()),
    BookAccentSwatch("Golden Yellow", 0xFFF4C430.toInt()),
    BookAccentSwatch("Olive Gold", 0xFF8C9A3A.toInt()),
    BookAccentSwatch("Forest Sage", 0xFF5A8F7B.toInt()),
    BookAccentSwatch("Emerald", 0xFF2F8F6B.toInt()),
    BookAccentSwatch("Ocean Teal", 0xFF2E8B99.toInt()),
    BookAccentSwatch("Sky Blue", 0xFF3E8EDE.toInt()),
    BookAccentSwatch("Nordic Slate", 0xFF5C7AEA.toInt()),
    BookAccentSwatch("Deep Indigo", 0xFF4F5BA8.toInt()),
    BookAccentSwatch("Quiet Plum", 0xFF8C6BB1.toInt()),
    BookAccentSwatch("Berry Rose", 0xFFB85C7A.toInt())
)

internal fun selectDistinctCoverSwatches(
    swatches: List<CoverColorSwatch>,
    maxCount: Int = 6
): List<Int> {
    if (maxCount <= 0) return emptyList()
    val valid = swatches.filter { it.population > 0 }
    if (valid.isEmpty()) return emptyList()
    val totalPop = valid.sumOf { it.population.toLong() }.coerceAtLeast(1L).toFloat()

    val scored = valid.map { swatch ->
        val hsl = rgbToHsl(swatch.argb)
        val s = hsl[1]
        val l = hsl[2]
        val chroma = (1f - abs(2f * l - 1f)) * s
        val area = swatch.population / totalPop
        val isChromatic = l in 0.10f..0.92f && s >= 0.18f && chroma >= 0.12f
        val score = if (isChromatic) {
            1f + area * (0.45f + 0.55f * chroma)
        } else {
            area * (0.30f + 0.70f * s)
        }
        Triple(swatch.argb, hsl, score)
    }.sortedByDescending { it.third }

    val picked = mutableListOf<Pair<Int, FloatArray>>()
    for ((argb, hsl, _) in scored) {
        if (picked.size >= maxCount) break
        val tooClose = picked.any { (_, existingHsl) ->
            val rawHueDiff = abs(hsl[0] - existingHsl[0])
            val hueDiff = minOf(rawHueDiff, 360f - rawHueDiff)
            val lightDiff = abs(hsl[2] - existingHsl[2])
            hueDiff < 22f && lightDiff < 0.18f
        }
        if (!tooClose) {
            picked.add(argb to hsl)
        }
    }
    return picked.map { it.first }
}

fun extractSeedColorFromCoverBytes(coverBytes: ByteArray?): Color? {
    if (coverBytes == null || coverBytes.isEmpty()) return null
    val bitmap = BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes.size) ?: return null
    val palette = try {
        // platform: clear Palette default filters so bright yellow covers are not discarded
        Palette.from(bitmap)
            .clearFilters()
            .maximumColorCount(16)
            .generate()
    } finally {
        bitmap.recycle()
    }
    val swatches = palette.swatches.map { CoverColorSwatch(argb = it.rgb, population = it.population) }
    val selectedArgb = selectBestCoverSeedArgb(swatches) ?: return null
    return Color(selectedArgb)
}

private val coverSeedCache = ConcurrentHashMap<String, Color>()
private val coverPaletteCache = ConcurrentHashMap<String, List<Int>>()

fun loadCachedCoverSeedColor(coverPath: String): Color? {
    if (coverPath.isBlank()) return null
    val file = File(coverPath)
    if (!file.isFile) return null
    val cacheKey = "$coverPath:${file.lastModified()}"
    coverSeedCache[cacheKey]?.let { cached ->
        return if (cached == Color.Transparent) null else cached
    }
    val extracted = runCatching { extractSeedColorFromCoverBytes(file.readBytes()) }.getOrNull()
    // perf: cache both hits and misses by path and mtime to avoid repeat Palette decoding
    coverSeedCache[cacheKey] = extracted ?: Color.Transparent
    return extracted
}

fun loadCachedCoverPaletteSwatches(coverPath: String): List<Color> {
    if (coverPath.isBlank()) return emptyList()
    val file = File(coverPath)
    if (!file.isFile) return emptyList()
    val cacheKey = "$coverPath:${file.lastModified()}"
    coverPaletteCache[cacheKey]?.let { cached ->
        return cached.map { Color(it) }
    }
    val extracted = runCatching {
        val bytes = file.readBytes()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching emptyList()
        val palette = try {
            Palette.from(bitmap)
                .clearFilters()
                .maximumColorCount(16)
                .generate()
        } finally {
            bitmap.recycle()
        }
        selectDistinctCoverSwatches(
            palette.swatches.map { CoverColorSwatch(argb = it.rgb, population = it.population) }
        )
    }.getOrDefault(emptyList())
    coverPaletteCache[cacheKey] = extracted
    return extracted.map { Color(it) }
}

fun resolveBookCoverSeedColor(book: SavedBookRecord, matchCoverAccent: Boolean): Color? {
    if (!matchCoverAccent) return null
    if (book.customAccentColor != null) return Color(book.customAccentColor)
    return loadCachedCoverSeedColor(book.coverFilePath)
}

// perf: keep cover file reads and Palette decoding off the main thread
@Composable
fun rememberCachedCoverSeedColor(coverPath: String, refreshKey: Long): Color? {
    val color by produceState<Color?>(initialValue = null, coverPath, refreshKey) {
        value = if (coverPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { loadCachedCoverSeedColor(coverPath) }
        }
    }
    return color
}

@Composable
fun rememberCachedCoverPaletteSwatches(coverPath: String, refreshKey: Long): List<Color> {
    val swatches by produceState<List<Color>>(initialValue = emptyList(), coverPath, refreshKey) {
        value = if (coverPath.isBlank()) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) { loadCachedCoverPaletteSwatches(coverPath) }
        }
    }
    return swatches
}

@Composable
fun rememberBookCoverSeedColor(book: SavedBookRecord?, matchCoverAccent: Boolean): Color? {
    if (book == null || !matchCoverAccent) return null
    if (book.customAccentColor != null) return Color(book.customAccentColor)
    return rememberCachedCoverSeedColor(book.coverFilePath, book.updatedAtMillis)
}

internal fun ensureReadableAccent(seed: Color, isDark: Boolean): Color {
    val r = (seed.red * 255f).roundToInt().coerceIn(0, 255)
    val g = (seed.green * 255f).roundToInt().coerceIn(0, 255)
    val b = (seed.blue * 255f).roundToInt().coerceIn(0, 255)
    val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    val hsl = rgbToHsl(argb)
    var h = hsl[0]
    var s = hsl[1]
    var l = hsl[2]

    if (isDark) {
        // ux: lift very dark cover accents in HSL so hue stays true on dark surfaces
        s = s.coerceAtMost(0.85f)
        if (l > 0.82f) {
            l = 0.82f
        }
        var candidate = hslToColor(h, s, l)
        if (seed.luminance() < 0.22f) {
            while (candidate.luminance() < 0.24f && l < 0.68f) {
                l = (l + 0.03f).coerceAtMost(0.68f)
                candidate = hslToColor(h, s, l)
            }
        }
        return candidate
    }

    // ux: deepen bright accents in HSL so yellow stays golden amber instead of muddy brown
    if (seed.luminance() > 0.42f) {
        val originalL = l
        s = s.coerceAtLeast(minOf(s * 1.05f, 0.85f))
        var candidate = hslToColor(h, s, l)
        while (candidate.luminance() > 0.38f && l > 0.28f) {
            l = (l - 0.02f).coerceAtLeast(0.28f)
            val dropRatio = ((originalL - l) / 0.30f).coerceIn(0f, 1f)
            val adjustedHue = if (h in 38f..68f) {
                (h - 8f * dropRatio).coerceAtLeast(40f)
            } else {
                h
            }
            candidate = hslToColor(adjustedHue, s, l)
        }
        return candidate
    }
    return seed
}

const val MIN_ACCENT_INTENSITY = 0.0f
const val DEFAULT_ACCENT_INTENSITY = 1.0f
const val MAX_ACCENT_INTENSITY = 2.0f

fun clampAccentIntensity(raw: Float): Float {
    if (!raw.isFinite()) return DEFAULT_ACCENT_INTENSITY
    return ((raw * 20f).roundToInt() / 20f).coerceIn(MIN_ACCENT_INTENSITY, MAX_ACCENT_INTENSITY)
}

internal fun applyIntensityToAccent(seed: Color, intensity: Float): Color {
    val clamped = clampAccentIntensity(intensity)
    if (abs(clamped - 1f) < 0.001f) return seed
    val r = (seed.red * 255f).roundToInt().coerceIn(0, 255)
    val g = (seed.green * 255f).roundToInt().coerceIn(0, 255)
    val b = (seed.blue * 255f).roundToInt().coerceIn(0, 255)
    val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    val hsl = rgbToHsl(argb)
    val h = hsl[0]
    val s = hsl[1]
    val l = hsl[2]
    val newS = if (clamped < 1f) {
        s * (0.15f + 0.85f * clamped)
    } else {
        (s + (1f - s) * ((clamped - 1f) * 0.55f)).coerceAtMost(0.95f)
    }
    return hslToColor(h, newS, l)
}

private fun buildCalmLightScheme(
    rawSeed: Color,
    intensity: Float = DEFAULT_ACCENT_INTENSITY
): ColorScheme {
    val clampedIntensity = clampAccentIntensity(intensity)
    val seed = ensureReadableAccent(applyIntensityToAccent(rawSeed, clampedIntensity), isDark = false)
    val onSeed = if (seed.luminance() > 0.45f) Color(0xFF1A1916) else Color(0xFFFFFFFF)
    val blend = (0.16f * clampedIntensity).coerceIn(0.02f, 0.36f)
    val container = Color(
        red = seed.red * blend + 0.97f * (1f - blend),
        green = seed.green * blend + 0.96f * (1f - blend),
        blue = seed.blue * blend + 0.94f * (1f - blend)
    )
    return lightColorScheme(
        primary = seed,
        onPrimary = onSeed,
        primaryContainer = container,
        onPrimaryContainer = Color(0xFF1A1916),
        secondary = Color(0xFF4F5866),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE6E9EF),
        onSecondaryContainer = Color(0xFF1A1D22),
        tertiary = Color(0xFF6B5B7B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEEE8F4),
        onTertiaryContainer = Color(0xFF21182B),
        background = Color(0xFFF7F5F0),
        onBackground = Color(0xFF1B1A17),
        surface = Color(0xFFF7F5F0),
        onSurface = Color(0xFF1B1A17),
        surfaceVariant = Color(0xFFEDE9E0),
        onSurfaceVariant = Color(0xFF4A4740),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F1EA),
        surfaceContainer = Color(0xFFEEEAE1),
        surfaceContainerHigh = Color(0xFFE8E3D8),
        surfaceContainerHighest = Color(0xFFE1DCD0),
        outline = Color(0xFF837E74),
        outlineVariant = Color(0xFFD2CCC0)
    )
}

private fun buildCalmDarkScheme(
    rawSeed: Color,
    intensity: Float = DEFAULT_ACCENT_INTENSITY
): ColorScheme {
    val clampedIntensity = clampAccentIntensity(intensity)
    val seed = ensureReadableAccent(applyIntensityToAccent(rawSeed, clampedIntensity), isDark = true)
    val onSeed = if (seed.luminance() > 0.45f) Color(0xFF161513) else Color(0xFFFFFFFF)
    val blend = (0.24f * clampedIntensity).coerceIn(0.04f, 0.48f)
    val container = Color(
        red = seed.red * blend + 0.10f * (1f - blend),
        green = seed.green * blend + 0.11f * (1f - blend),
        blue = seed.blue * blend + 0.13f * (1f - blend)
    )
    return darkColorScheme(
        primary = seed,
        onPrimary = onSeed,
        primaryContainer = container,
        onPrimaryContainer = Color(0xFFF5F2EB),
        secondary = Color(0xFFA9B4C4),
        onSecondary = Color(0xFF161A20),
        secondaryContainer = Color(0xFF252932),
        onSecondaryContainer = Color(0xFFE4E7EC),
        tertiary = Color(0xFFC6B6D9),
        onTertiary = Color(0xFF2B2038),
        tertiaryContainer = Color(0xFF332840),
        onTertiaryContainer = Color(0xFFECE4F5),
        background = Color(0xFF121316),
        onBackground = Color(0xFFECE9E2),
        surface = Color(0xFF121316),
        onSurface = Color(0xFFECE9E2),
        surfaceVariant = Color(0xFF1E2025),
        onSurfaceVariant = Color(0xFFC2BEB4),
        surfaceContainerLowest = Color(0xFF0D0E10),
        surfaceContainerLow = Color(0xFF18191D),
        surfaceContainer = Color(0xFF1D1F24),
        surfaceContainerHigh = Color(0xFF25272E),
        surfaceContainerHighest = Color(0xFF2F323A),
        outline = Color(0xFF77736A),
        outlineVariant = Color(0xFF3D3B36)
    )
}

@Composable
private fun animateAbcdColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 350)
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "onTertiaryContainer")
    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer
    )
}

internal enum class ResolvedAppThemeSource {
    CURRENT_BOOK_COVER,
    DYNAMIC_COLOR,
    TERRACOTTA
}

internal fun resolveAppThemeSource(
    hasCurrentBookCoverAccent: Boolean,
    supportsDynamicColor: Boolean
): ResolvedAppThemeSource = when {
    hasCurrentBookCoverAccent -> ResolvedAppThemeSource.CURRENT_BOOK_COVER
    supportsDynamicColor -> ResolvedAppThemeSource.DYNAMIC_COLOR
    else -> ResolvedAppThemeSource.TERRACOTTA
}

@Composable
fun AbcdTheme(
    themeMode: ThemeModeOption = ThemeModeOption.SYSTEM,
    coverAccentColor: Color? = null,
    coverAccentIntensity: Float = DEFAULT_ACCENT_INTENSITY,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeModeOption.SYSTEM -> isSystemInDarkTheme()
        ThemeModeOption.LIGHT -> false
        ThemeModeOption.DARK -> true
    }

    val themeSource = resolveAppThemeSource(
        hasCurrentBookCoverAccent = coverAccentColor != null,
        supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    )
    val colorScheme = when (themeSource) {
        ResolvedAppThemeSource.CURRENT_BOOK_COVER -> {
            val seed = coverAccentColor!!
            if (useDark) buildCalmDarkScheme(seed, coverAccentIntensity) else buildCalmLightScheme(seed, coverAccentIntensity)
        }
        ResolvedAppThemeSource.DYNAMIC_COLOR -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val context = LocalContext.current
                if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                val fallback = Color(AccentPreset.TERRACOTTA.hexColor)
                if (useDark) buildCalmDarkScheme(fallback) else buildCalmLightScheme(fallback)
            }
        }
        ResolvedAppThemeSource.TERRACOTTA -> {
            val seed = Color(AccentPreset.TERRACOTTA.hexColor)
            if (useDark) buildCalmDarkScheme(seed) else buildCalmLightScheme(seed)
        }
    }

    MaterialTheme(
        colorScheme = animateAbcdColorScheme(colorScheme),
        typography = buildAppTypography(baseFamily = FontFamily.SansSerif),
        shapes = ExpressiveShapes,
        content = content
    )
}

// ux: scope cover accents to book cards and BookScreen so app chrome keeps the user palette
@Composable
fun CoverTheme(
    coverAccentColor: Color?,
    enabled: Boolean,
    intensity: Float = DEFAULT_ACCENT_INTENSITY,
    content: @Composable () -> Unit
) {
    val currentScheme = MaterialTheme.colorScheme
    val isDark = currentScheme.surface.luminance() < 0.5f
    val targetScheme = if (enabled && coverAccentColor != null) {
        if (isDark) buildCalmDarkScheme(coverAccentColor, intensity) else buildCalmLightScheme(coverAccentColor, intensity)
    } else {
        currentScheme
    }
    MaterialTheme(
        colorScheme = animateAbcdColorScheme(targetScheme),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content
    )
}
