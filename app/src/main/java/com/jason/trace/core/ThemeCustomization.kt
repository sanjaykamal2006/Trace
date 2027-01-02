package com.jason.trace.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin theming & layout configuration primitives for Trace.
 * Kept free of Android/Compose runtime dependencies so both app widgets
 * (Canvas/RemoteViews), Compose UI, and JVM unit tests share identical math.
 */

enum class SurfaceStyle(val id: String, val label: String) {
    TONAL("tonal", "Pixel Tonal"),
    OLED("oled", "Pure OLED");

    companion object {
        fun fromId(id: String?): SurfaceStyle =
            entries.firstOrNull { it.id == id } ?: TONAL
    }
}

enum class HomeHeaderStyle(val id: String, val label: String, val subtitle: String) {
    RING("ring", "Ring gauge", "Circular ring + safe/day"),
    SPEEDOMETER("speedometer", "Speedometer", "Semi-circular gauge arc"),
    BENTO("bento", "Bento split", "Spent & left side-by-side"),
    METER("meter", "Wavy meter", "Hero total + wavy bar"),
    COMPACT("compact", "Mini strip", "1-row glance bar");

    companion object {
        fun fromId(id: String?): HomeHeaderStyle = when (id) {
            "gauge", "ring" -> RING
            "speedometer" -> SPEEDOMETER
            "balance", "bento" -> BENTO
            "meter" -> METER
            "compact" -> COMPACT
            else -> RING
        }
    }
}

enum class RowBadgeStyle(val id: String, val label: String) {
    ICONS("icons", "Category icons"),
    INITIALS("initials", "Initials");

    companion object {
        fun fromId(id: String?): RowBadgeStyle =
            entries.firstOrNull { it.id == id } ?: ICONS
    }
}

enum class ListDensity(val id: String, val label: String) {
    COZY("cozy", "Cozy"),
    DENSE("dense", "Compact");

    companion object {
        fun fromId(id: String?): ListDensity =
            entries.firstOrNull { it.id == id } ?: COZY
    }
}

enum class CardShapeStyle(val id: String, val label: String, val outerRadiusDp: Int, val innerRadiusDp: Int) {
    PIXEL("pixel", "Pixel Pill", 24, 8),
    CRISP("crisp", "Crisp", 16, 4);

    companion object {
        fun fromId(id: String?): CardShapeStyle =
            entries.firstOrNull { it.id == id } ?: PIXEL
    }
}

enum class NavBarStyle(val id: String, val label: String) {
    COMPACT("compact", "Compact"),
    ROOMY("roomy", "Roomy"),
    LABELED("labeled", "Wide + labels");

    companion object {
        fun fromId(id: String?): NavBarStyle =
            entries.firstOrNull { it.id == id } ?: ROOMY
    }
}

enum class WidgetThemeStyle(val id: String, val label: String) {
    MATCH_APP("match", "Match app"),
    OLED("oled", "Obsidian OLED"),
    LIGHT("light", "Pixel Light"),
    ACCENT("accent", "Accent Glow");

    companion object {
        fun fromId(id: String?): WidgetThemeStyle =
            entries.firstOrNull { it.id == id } ?: MATCH_APP
    }
}

enum class DisplayScaleMode(val id: String, val label: String, val subtitle: String) {
    TINY("tiny", "Tiny", "Smallest UI & labels — fits maximum rows on screen"),
    SMALL("small", "Small", "Compact layout with crisp small labels"),
    COMPACT("compact", "Compact (Max)", "Highest zoom level — never scales larger than this even on big-font phones");

    companion object {
        fun fromId(id: String?): DisplayScaleMode = when (id) {
            "tiny" -> TINY
            "small" -> SMALL
            else -> COMPACT
        }
    }
}

data class ResponsiveScaleSpec(
    val density: Float,
    val fontScale: Float
)

/**
 * Enforces an upper zoom ceiling at COMPACT so oversized system Display/Font
 * settings never blow up cards or wrap chips, while honoring small user fonts
 * (down to 0.70x) and letting SMALL / TINY shrink even further.
 */
fun computeResponsiveScale(
    screenWidthDp: Float,
    systemDensity: Float,
    systemFontScale: Float,
    mode: DisplayScaleMode
): ResponsiveScaleSpec {
    if (systemDensity <= 0f || systemFontScale <= 0f) {
        return ResponsiveScaleSpec(systemDensity.coerceAtLeast(1f), systemFontScale.coerceIn(0.75f, 1.0f))
    }
    val userFont = systemFontScale.coerceAtLeast(0.70f)
    return when (mode) {
        DisplayScaleMode.TINY -> {
            val widthFactor = (screenWidthDp / 440f).coerceIn(0.76f, 0.86f)
            ResponsiveScaleSpec(
                density = systemDensity * widthFactor,
                fontScale = minOf(userFont, 0.90f)
            )
        }
        DisplayScaleMode.SMALL -> {
            val widthFactor = (screenWidthDp / 412f).coerceIn(0.82f, 0.92f)
            ResponsiveScaleSpec(
                density = systemDensity * widthFactor,
                fontScale = minOf(userFont, 0.96f)
            )
        }
        DisplayScaleMode.COMPACT -> {
            val widthFactor = if (screenWidthDp < 392f) {
                (screenWidthDp / 392f).coerceIn(0.82f, 0.96f)
            } else 0.95f
            ResponsiveScaleSpec(
                density = systemDensity * widthFactor,
                fontScale = minOf(userFont, 1.00f)
            )
        }
    }
}

data class TraceLayoutConfig(
    val headerStyle: HomeHeaderStyle = HomeHeaderStyle.RING,
    val listDensity: ListDensity = ListDensity.COZY,
    val shapeStyle: CardShapeStyle = CardShapeStyle.PIXEL,
    val navBarStyle: NavBarStyle = NavBarStyle.ROOMY,
    val navAutoHide: Boolean = true,
    val swipeTabsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val displayScaleMode: DisplayScaleMode = DisplayScaleMode.COMPACT,
    val rowBadgeStyle: RowBadgeStyle = RowBadgeStyle.ICONS
)

data class TonalSchemeArgb(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val background: Int,
    val onBackground: Int,
    val surface: Int,
    val onSurface: Int,
    val surfaceVariant: Int,
    val onSurfaceVariant: Int,
    val surfaceContainerLowest: Int,
    val surfaceContainerLow: Int,
    val surfaceContainer: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val outline: Int,
    val outlineVariant: Int,
    val inverseSurface: Int,
    val inverseOnSurface: Int,
    val inversePrimary: Int,
    val dotHighlight: Int
)

object SeedColorEngine {

    fun parseHexColor(hex: String?): Int? {
        val clean = hex?.trim()?.removePrefix("#").orEmpty()
        if (clean.length != 6) return null
        val rgb = clean.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }

    fun formatHex(argb: Int): String =
        String.format("#%06X", argb and 0xFFFFFF)

    /**
     * Generates a complete, high-contrast Material 3 tonal palette
     * from any ARGB seed color, supporting both Pixel Tonal and Pure OLED dark modes.
     */
    fun buildTonalScheme(seedArgb: Int, darkTheme: Boolean, oledBlack: Boolean): TonalSchemeArgb {
        val (h, s, _) = rgbToHsl(seedArgb)
        val tintSat = if (s < 0.08f) 0.06f else s.coerceIn(0.28f, 0.78f)
        val neutralSat = if (s < 0.08f) 0.04f else (s * 0.14f).coerceIn(0.03f, 0.10f)
        val secondarySat = if (s < 0.08f) 0.08f else (s * 0.36f).coerceIn(0.14f, 0.34f)

        return if (!darkTheme) {
            val primary = hslToArgb(h, tintSat.coerceAtLeast(0.32f), 0.33f)
            val primaryContainer = hslToArgb(h, (tintSat * 0.92f).coerceAtLeast(0.24f), 0.84f)
            val onPrimaryContainer = hslToArgb(h, tintSat.coerceAtLeast(0.32f), 0.11f)
            val secondary = hslToArgb(h, secondarySat, 0.36f)
            val secondaryContainer = hslToArgb(h, secondarySat, 0.87f)
            val onSecondaryContainer = hslToArgb(h, secondarySat, 0.13f)
            val dotHighlight = hslToArgb(h, tintSat.coerceAtLeast(0.45f), 0.38f)

            if (oledBlack) {
                TonalSchemeArgb(
                    primary = primary,
                    onPrimary = 0xFFFFFFFF.toInt(),
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = onPrimaryContainer,
                    secondary = secondary,
                    onSecondary = 0xFFFFFFFF.toInt(),
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = onSecondaryContainer,
                    background = 0xFFFFFFFF.toInt(),
                    onBackground = 0xFF111315.toInt(),
                    surface = 0xFFF5F6F7.toInt(),
                    onSurface = 0xFF111315.toInt(),
                    surfaceVariant = 0xFFECEEF0.toInt(),
                    onSurfaceVariant = 0xFF42464B.toInt(),
                    surfaceContainerLowest = 0xFFFFFFFF.toInt(),
                    surfaceContainerLow = 0xFFF7F8FA.toInt(),
                    surfaceContainer = 0xFFF0F2F4.toInt(),
                    surfaceContainerHigh = 0xFFE8EBEE.toInt(),
                    surfaceContainerHighest = 0xFFDFE3E7.toInt(),
                    outline = 0xFF72777E.toInt(),
                    outlineVariant = 0xFFC5CAD1.toInt(),
                    inverseSurface = 0xFF1D2024.toInt(),
                    inverseOnSurface = 0xFFF2F4F7.toInt(),
                    inversePrimary = hslToArgb(h, (tintSat * 0.95f), 0.76f),
                    dotHighlight = dotHighlight
                )
            } else {
                TonalSchemeArgb(
                    primary = primary,
                    onPrimary = 0xFFFFFFFF.toInt(),
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = onPrimaryContainer,
                    secondary = secondary,
                    onSecondary = 0xFFFFFFFF.toInt(),
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = onSecondaryContainer,
                    background = hslToArgb(h, neutralSat, 0.968f),
                    onBackground = hslToArgb(h, neutralSat, 0.105f),
                    surface = hslToArgb(h, neutralSat, 0.925f),
                    onSurface = hslToArgb(h, neutralSat, 0.105f),
                    surfaceVariant = hslToArgb(h, neutralSat, 0.895f),
                    onSurfaceVariant = hslToArgb(h, neutralSat, 0.28f),
                    surfaceContainerLowest = 0xFFFFFFFF.toInt(),
                    surfaceContainerLow = hslToArgb(h, neutralSat, 0.945f),
                    surfaceContainer = hslToArgb(h, neutralSat, 0.925f),
                    surfaceContainerHigh = hslToArgb(h, neutralSat, 0.895f),
                    surfaceContainerHighest = hslToArgb(h, neutralSat, 0.865f),
                    outline = hslToArgb(h, neutralSat, 0.45f),
                    outlineVariant = hslToArgb(h, neutralSat, 0.78f),
                    inverseSurface = hslToArgb(h, neutralSat, 0.15f),
                    inverseOnSurface = hslToArgb(h, neutralSat, 0.95f),
                    inversePrimary = hslToArgb(h, (tintSat * 0.95f), 0.76f),
                    dotHighlight = dotHighlight
                )
            }
        } else {
            val primary = hslToArgb(h, tintSat.coerceAtLeast(0.28f), 0.76f)
            val onPrimary = hslToArgb(h, tintSat.coerceAtLeast(0.32f), 0.13f)
            val primaryContainer = hslToArgb(h, (tintSat * 0.85f).coerceAtLeast(0.22f), 0.24f)
            val onPrimaryContainer = hslToArgb(h, (tintSat * 0.90f), 0.88f)
            val secondary = hslToArgb(h, secondarySat, 0.76f)
            val onSecondary = hslToArgb(h, secondarySat, 0.14f)
            val secondaryContainer = hslToArgb(h, secondarySat, 0.24f)
            val onSecondaryContainer = hslToArgb(h, secondarySat, 0.88f)
            val dotHighlight = primary

            if (oledBlack) {
                TonalSchemeArgb(
                    primary = primary,
                    onPrimary = onPrimary,
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = onPrimaryContainer,
                    secondary = secondary,
                    onSecondary = onSecondary,
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = onSecondaryContainer,
                    background = 0xFF000000.toInt(),
                    onBackground = 0xFFECEEEB.toInt(),
                    surface = 0xFF101211.toInt(),
                    onSurface = 0xFFECEEEB.toInt(),
                    surfaceVariant = 0xFF181B19.toInt(),
                    onSurfaceVariant = 0xFFC0C6BE.toInt(),
                    surfaceContainerLowest = 0xFF000000.toInt(),
                    surfaceContainerLow = 0xFF0B0D0C.toInt(),
                    surfaceContainer = 0xFF121513.toInt(),
                    surfaceContainerHigh = 0xFF1B1F1C.toInt(),
                    surfaceContainerHighest = 0xFF252A27.toInt(),
                    outline = 0xFF8A9188.toInt(),
                    outlineVariant = 0xFF393E38.toInt(),
                    inverseSurface = 0xFFECEEEB.toInt(),
                    inverseOnSurface = 0xFF121513.toInt(),
                    inversePrimary = hslToArgb(h, tintSat.coerceAtLeast(0.32f), 0.34f),
                    dotHighlight = dotHighlight
                )
            } else {
                TonalSchemeArgb(
                    primary = primary,
                    onPrimary = onPrimary,
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = onPrimaryContainer,
                    secondary = secondary,
                    onSecondary = onSecondary,
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = onSecondaryContainer,
                    background = hslToArgb(h, neutralSat, 0.075f),
                    onBackground = hslToArgb(h, neutralSat, 0.90f),
                    surface = hslToArgb(h, neutralSat, 0.125f),
                    onSurface = hslToArgb(h, neutralSat, 0.90f),
                    surfaceVariant = hslToArgb(h, neutralSat, 0.165f),
                    onSurfaceVariant = hslToArgb(h, neutralSat, 0.76f),
                    surfaceContainerLowest = hslToArgb(h, neutralSat, 0.052f),
                    surfaceContainerLow = hslToArgb(h, neutralSat, 0.105f),
                    surfaceContainer = hslToArgb(h, neutralSat, 0.125f),
                    surfaceContainerHigh = hslToArgb(h, neutralSat, 0.165f),
                    surfaceContainerHighest = hslToArgb(h, neutralSat, 0.21f),
                    outline = hslToArgb(h, neutralSat, 0.54f),
                    outlineVariant = hslToArgb(h, neutralSat, 0.27f),
                    inverseSurface = hslToArgb(h, neutralSat, 0.90f),
                    inverseOnSurface = hslToArgb(h, neutralSat, 0.105f),
                    inversePrimary = hslToArgb(h, tintSat.coerceAtLeast(0.32f), 0.34f),
                    dotHighlight = dotHighlight
                )
            }
        }
    }

    /** Relative WCAG luminance [0..1]. */
    fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val srgb = (c and 0xFF) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else Math.pow((srgb + 0.055) / 1.055, 2.4)
        }
        val r = channel(argb shr 16)
        val g = channel(argb shr 8)
        val b = channel(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(a: Int, b: Int): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    fun hslToArgb(hueDeg: Float, sat: Float, light: Float): Int {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val s = sat.coerceIn(0f, 1f)
        val l = light.coerceIn(0f, 1f)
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
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun rgbToHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val l = (maxC + minC) / 2f
        val d = maxC - minC
        if (d < 1e-5f) return Triple(0f, 0f, l)
        val s = d / (1f - abs(2f * l - 1f))
        val h = when (maxC) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        return Triple((h + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    /** Preset launcher icon alias suffix closest to an arbitrary custom seed hue. */
    fun closestLauncherKey(customHex: String?): String {
        val argb = parseHexColor(customHex) ?: return "lime"
        val (h, s, _) = rgbToHsl(argb)
        if (s < 0.14f) return "slate"
        return when {
            h < 22f -> "terracotta"
            h < 54f -> "amber"
            h < 150f -> "lime"
            h < 192f -> "teal"
            h < 248f -> "ocean"
            h < 305f -> "iris"
            else -> "rose"
        }
    }
}
