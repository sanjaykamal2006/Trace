package com.jason.trace.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason.trace.R
import com.jason.trace.core.CardShapeStyle
import com.jason.trace.core.SeedColorEngine
import com.jason.trace.core.SurfaceStyle
import com.jason.trace.core.TonalSchemeArgb
import com.jason.trace.core.TraceLayoutConfig
import com.jason.trace.core.computeResponsiveScale

/**
 * Trace Android 16-18 Pixel Expressive theme.
 * Matches trace-pixel-preview.html 1:1 with borderless tonal surface hierarchy,
 * Material 3 Expressive MotionScheme, generous corner radii, and tabular numerals.
 */

val TraceLime = Color(0xFF9FE870)
val TraceForest = Color(0xFF163300)
val TraceAccentLight = TraceLime
val TraceAccentDark = TraceLime
val TracePositive = Color(0xFF15803D)
val TracePositiveBg = Color(0xFFDCFCE7)
val TracePositiveDark = Color(0xFF6EE7B7)
val TracePositiveBgDark = Color(0xFF113524)
val BudgetWarning = Color(0xFFB45309)
val BudgetWarningBg = Color(0xFFFEF3C7)
val BudgetWarningDark = Color(0xFFFBBF24)
val BudgetWarningBgDark = Color(0xFF3A2A0A)
val BudgetOver = Color(0xFFBA1A1A)
val BudgetOverDark = Color(0xFFFFB4AB)

val LocalTraceDarkTheme = staticCompositionLocalOf { false }
val LocalTraceLayout = staticCompositionLocalOf { TraceLayoutConfig() }
val LocalTraceBrandDotColor = staticCompositionLocalOf { TraceLime }

enum class TraceHapticKind { TICK, CONFIRM, TOGGLE_ON, TOGGLE_OFF, REJECT, TAB }

fun interface TraceHapticPerformer {
    fun perform(kind: TraceHapticKind)
}

val LocalTraceHaptics = staticCompositionLocalOf { TraceHapticPerformer {} }

enum class TracePalette(
    val id: String,
    val label: String,
    val lightSwatch: Color,
    val darkSwatch: Color,
    val seedArgb: Int
) {
    LIME("lime", "Lime", Color(0xFF2A6317), Color(0xFF9FE870), 0xFF2A6317.toInt()),
    OCEAN("ocean", "Ocean", Color(0xFF1A5699), Color(0xFFA8C7FA), 0xFF1A5699.toInt()),
    IRIS("iris", "Iris", Color(0xFF5E3F99), Color(0xFFCFBCFF), 0xFF5E3F99.toInt()),
    TERRACOTTA("terracotta", "Clay", Color(0xFF934824), Color(0xFFFFB596), 0xFF934824.toInt()),
    TEAL("teal", "Teal", Color(0xFF00685A), Color(0xFF7AD8C5), 0xFF00685A.toInt()),
    AMBER("amber", "Amber", Color(0xFF8A5300), Color(0xFFFFB951), 0xFFB87000.toInt()),
    ROSE("rose", "Rose", Color(0xFF9E2A5B), Color(0xFFFFB1C8), 0xFFC23B72.toInt()),
    SLATE("slate", "Slate", Color(0xFF3E4753), Color(0xFFC4CCD8), 0xFF536070.toInt());

    companion object {
        fun fromId(id: String?): TracePalette =
            entries.firstOrNull { it.id == id } ?: LIME
    }
}

private fun tonalToLightColorScheme(t: TonalSchemeArgb): androidx.compose.material3.ColorScheme =
    lightColorScheme(
        primary = Color(t.primary),
        onPrimary = Color(t.onPrimary),
        primaryContainer = Color(t.primaryContainer),
        onPrimaryContainer = Color(t.onPrimaryContainer),
        secondary = Color(t.secondary),
        onSecondary = Color(t.onSecondary),
        secondaryContainer = Color(t.secondaryContainer),
        onSecondaryContainer = Color(t.onSecondaryContainer),
        tertiary = Color(t.primary),
        onTertiary = Color(t.onPrimary),
        tertiaryContainer = Color(t.primaryContainer),
        onTertiaryContainer = Color(t.onPrimaryContainer),
        background = Color(t.background),
        onBackground = Color(t.onBackground),
        surface = Color(t.surface),
        onSurface = Color(t.onSurface),
        surfaceVariant = Color(t.surfaceVariant),
        onSurfaceVariant = Color(t.onSurfaceVariant),
        surfaceContainerLowest = Color(t.surfaceContainerLowest),
        surfaceContainerLow = Color(t.surfaceContainerLow),
        surfaceContainer = Color(t.surfaceContainer),
        surfaceContainerHigh = Color(t.surfaceContainerHigh),
        surfaceContainerHighest = Color(t.surfaceContainerHighest),
        outline = Color(t.outline),
        outlineVariant = Color(t.outlineVariant),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        inverseSurface = Color(t.inverseSurface),
        inverseOnSurface = Color(t.inverseOnSurface),
        inversePrimary = Color(t.inversePrimary)
    )

private fun tonalToDarkColorScheme(t: TonalSchemeArgb): androidx.compose.material3.ColorScheme =
    darkColorScheme(
        primary = Color(t.primary),
        onPrimary = Color(t.onPrimary),
        primaryContainer = Color(t.primaryContainer),
        onPrimaryContainer = Color(t.onPrimaryContainer),
        secondary = Color(t.secondary),
        onSecondary = Color(t.onSecondary),
        secondaryContainer = Color(t.secondaryContainer),
        onSecondaryContainer = Color(t.onSecondaryContainer),
        tertiary = Color(t.primary),
        onTertiary = Color(t.onPrimary),
        tertiaryContainer = Color(t.primaryContainer),
        onTertiaryContainer = Color(t.onPrimaryContainer),
        background = Color(t.background),
        onBackground = Color(t.onBackground),
        surface = Color(t.surface),
        onSurface = Color(t.onSurface),
        surfaceVariant = Color(t.surfaceVariant),
        onSurfaceVariant = Color(t.onSurfaceVariant),
        surfaceContainerLowest = Color(t.surfaceContainerLowest),
        surfaceContainerLow = Color(t.surfaceContainerLow),
        surfaceContainer = Color(t.surfaceContainer),
        surfaceContainerHigh = Color(t.surfaceContainerHigh),
        surfaceContainerHighest = Color(t.surfaceContainerHighest),
        outline = Color(t.outline),
        outlineVariant = Color(t.outlineVariant),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF410002),
        errorContainer = Color(0xFF5C1414),
        onErrorContainer = Color(0xFFFFDAD6),
        inverseSurface = Color(t.inverseSurface),
        inverseOnSurface = Color(t.inverseOnSurface),
        inversePrimary = Color(t.inversePrimary)
    )

private val OceanLightColors = lightColorScheme(
    primary = Color(0xFF1A5699),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF42546A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E4F5),
    onSecondaryContainer = Color(0xFF112031),
    tertiary = Color(0xFF1A5699),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6E4FF),
    onTertiaryContainer = Color(0xFF001B3E),
    background = Color(0xFFF6F9FC),
    onBackground = Color(0xFF161B22),
    surface = Color(0xFFEBF0F7),
    onSurface = Color(0xFF161B22),
    surfaceVariant = Color(0xFFE3E9F2),
    onSurfaceVariant = Color(0xFF404854),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4FA),
    surfaceContainer = Color(0xFFEBF0F7),
    surfaceContainerHigh = Color(0xFFE3E9F2),
    surfaceContainerHighest = Color(0xFFDBE2EC),
    outline = Color(0xFF717A87),
    outlineVariant = Color(0xFFC2CBD8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF21262E),
    inverseOnSurface = Color(0xFFF0F4FA),
    inversePrimary = Color(0xFFA8C7FA)
)

private val OceanDarkColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF18427D),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFFBFC8D6),
    onSecondary = Color(0xFF171D26),
    secondaryContainer = Color(0xFF2D3D52),
    onSecondaryContainer = Color(0xFFD9E4F5),
    tertiary = Color(0xFFA8C7FA),
    onTertiary = Color(0xFF062E6F),
    tertiaryContainer = Color(0xFF18427D),
    onTertiaryContainer = Color(0xFFD6E4FF),
    background = Color(0xFF0F141A),
    onBackground = Color(0xFFE3E8F0),
    surface = Color(0xFF1A2028),
    onSurface = Color(0xFFE3E8F0),
    surfaceVariant = Color(0xFF242B35),
    onSurfaceVariant = Color(0xFFBDC6D4),
    surfaceContainerLowest = Color(0xFF0A0E12),
    surfaceContainerLow = Color(0xFF161B22),
    surfaceContainer = Color(0xFF1A2028),
    surfaceContainerHigh = Color(0xFF242B35),
    surfaceContainerHighest = Color(0xFF2E3642),
    outline = Color(0xFF8A93A2),
    outlineVariant = Color(0xFF3E4754),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1414),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE3E8F0),
    inverseOnSurface = Color(0xFF161B22),
    inversePrimary = Color(0xFF1A5699)
)

private val IrisLightColors = lightColorScheme(
    primary = Color(0xFF5E3F99),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = Color(0xFF200A4B),
    secondary = Color(0xFF524966),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5DDF5),
    onSecondaryContainer = Color(0xFF1F1830),
    tertiary = Color(0xFF5E3F99),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE9DDFF),
    onTertiaryContainer = Color(0xFF200A4B),
    background = Color(0xFFFAF8FD),
    onBackground = Color(0xFF1B1822),
    surface = Color(0xFFF0ECF7),
    onSurface = Color(0xFF1B1822),
    surfaceVariant = Color(0xFFE9E4F2),
    onSurfaceVariant = Color(0xFF474252),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F1FA),
    surfaceContainer = Color(0xFFF0ECF7),
    surfaceContainerHigh = Color(0xFFE9E4F2),
    surfaceContainerHighest = Color(0xFFE1DCEB),
    outline = Color(0xFF797385),
    outlineVariant = Color(0xFFC9C3D4),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF26222E),
    inverseOnSurface = Color(0xFFF5F1FA),
    inversePrimary = Color(0xFFCFBCFF)
)

private val IrisDarkColors = darkColorScheme(
    primary = Color(0xFFCFBCFF),
    onPrimary = Color(0xFF341969),
    primaryContainer = Color(0xFF482D7F),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFC9C1D8),
    onSecondary = Color(0xFF1F1B29),
    secondaryContainer = Color(0xFF3B3250),
    onSecondaryContainer = Color(0xFFE5DDF5),
    tertiary = Color(0xFFCFBCFF),
    onTertiary = Color(0xFF341969),
    tertiaryContainer = Color(0xFF482D7F),
    onTertiaryContainer = Color(0xFFE9DDFF),
    background = Color(0xFF141118),
    onBackground = Color(0xFFEAE5F2),
    surface = Color(0xFF201C27),
    onSurface = Color(0xFFEAE5F2),
    surfaceVariant = Color(0xFF2A2533),
    onSurfaceVariant = Color(0xFFC6C0D2),
    surfaceContainerLowest = Color(0xFF0E0C12),
    surfaceContainerLow = Color(0xFF1B1721),
    surfaceContainer = Color(0xFF201C27),
    surfaceContainerHigh = Color(0xFF2A2533),
    surfaceContainerHighest = Color(0xFF352F40),
    outline = Color(0xFF918B9E),
    outlineVariant = Color(0xFF453F52),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1414),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFEAE5F2),
    inverseOnSurface = Color(0xFF1B1822),
    inversePrimary = Color(0xFF5E3F99)
)

private val TerracottaLightColors = lightColorScheme(
    primary = Color(0xFF934824),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBCC),
    onPrimaryContainer = Color(0xFF371000),
    secondary = Color(0xFF6B5349),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6E0D6),
    onSecondaryContainer = Color(0xFF2C1911),
    tertiary = Color(0xFF934824),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBCC),
    onTertiaryContainer = Color(0xFF371000),
    background = Color(0xFFFDF8F5),
    onBackground = Color(0xFF211A16),
    surface = Color(0xFFF5EDE9),
    onSurface = Color(0xFF211A16),
    surfaceVariant = Color(0xFFEFE5E0),
    onSurfaceVariant = Color(0xFF4F433D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9F2EE),
    surfaceContainer = Color(0xFFF5EDE9),
    surfaceContainerHigh = Color(0xFFEFE5E0),
    surfaceContainerHighest = Color(0xFFE7DCD6),
    outline = Color(0xFF81746D),
    outlineVariant = Color(0xFFD4C6BF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF2C231F),
    inverseOnSurface = Color(0xFFF9F2EE),
    inversePrimary = Color(0xFFFFB596)
)

private val TerracottaDarkColors = darkColorScheme(
    primary = Color(0xFFFFB596),
    onPrimary = Color(0xFF572004),
    primaryContainer = Color(0xFF763313),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Color(0xFFD7C4BC),
    onSecondary = Color(0xFF271D18),
    secondaryContainer = Color(0xFF4B352B),
    onSecondaryContainer = Color(0xFFF6E0D6),
    tertiary = Color(0xFFFFB596),
    onTertiary = Color(0xFF572004),
    tertiaryContainer = Color(0xFF763313),
    onTertiaryContainer = Color(0xFFFFDBCC),
    background = Color(0xFF191210),
    onBackground = Color(0xFFEFE5E0),
    surface = Color(0xFF261E1B),
    onSurface = Color(0xFFEFE5E0),
    surfaceVariant = Color(0xFF302723),
    onSurfaceVariant = Color(0xFFCEC2BC),
    surfaceContainerLowest = Color(0xFF120D0B),
    surfaceContainerLow = Color(0xFF201916),
    surfaceContainer = Color(0xFF261E1B),
    surfaceContainerHigh = Color(0xFF302723),
    surfaceContainerHighest = Color(0xFF3B312C),
    outline = Color(0xFF998C86),
    outlineVariant = Color(0xFF4B3F3A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1414),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFEFE5E0),
    inverseOnSurface = Color(0xFF211A16),
    inversePrimary = Color(0xFF934824)
)

private val TealLightColors = lightColorScheme(
    primary = Color(0xFF00685A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA6F2E0),
    onPrimaryContainer = Color(0xFF00201B),
    secondary = Color(0xFF3E5953),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD1EAE4),
    onSecondaryContainer = Color(0xFF0B201C),
    tertiary = Color(0xFF00685A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA6F2E0),
    onTertiaryContainer = Color(0xFF00201B),
    background = Color(0xFFF4FAF8),
    onBackground = Color(0xFF141D1B),
    surface = Color(0xFFE8F2EF),
    onSurface = Color(0xFF141D1B),
    surfaceVariant = Color(0xFFE0ECE8),
    onSurfaceVariant = Color(0xFF3E4B48),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF6F4),
    surfaceContainer = Color(0xFFE8F2EF),
    surfaceContainerHigh = Color(0xFFE0ECE8),
    surfaceContainerHighest = Color(0xFFD8E5E1),
    outline = Color(0xFF6E7D79),
    outlineVariant = Color(0xFFBECDC9),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF1E2926),
    inverseOnSurface = Color(0xFFEFF6F4),
    inversePrimary = Color(0xFF7AD8C5)
)

private val TealDarkColors = darkColorScheme(
    primary = Color(0xFF7AD8C5),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005044),
    onPrimaryContainer = Color(0xFFA6F2E0),
    secondary = Color(0xFFB7CCC7),
    onSecondary = Color(0xFF16211E),
    secondaryContainer = Color(0xFF28423D),
    onSecondaryContainer = Color(0xFFD1EAE4),
    tertiary = Color(0xFF7AD8C5),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF005044),
    onTertiaryContainer = Color(0xFFA6F2E0),
    background = Color(0xFF0E1513),
    onBackground = Color(0xFFE1ECE9),
    surface = Color(0xFF192220),
    onSurface = Color(0xFFE1ECE9),
    surfaceVariant = Color(0xFF232C2A),
    onSurfaceVariant = Color(0xFFBBCAC6),
    surfaceContainerLowest = Color(0xFF090F0D),
    surfaceContainerLow = Color(0xFF151D1B),
    surfaceContainer = Color(0xFF192220),
    surfaceContainerHigh = Color(0xFF232C2A),
    surfaceContainerHighest = Color(0xFF2D3835),
    outline = Color(0xFF879692),
    outlineVariant = Color(0xFF3A4744),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1414),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE1ECE9),
    inverseOnSurface = Color(0xFF141D1B),
    inversePrimary = Color(0xFF00685A)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2A6317),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBDF295),
    onPrimaryContainer = Color(0xFF0B2002),
    secondary = Color(0xFF424D3A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E7CA),
    onSecondaryContainer = Color(0xFF13200D),
    tertiary = Color(0xFF2A6317),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBDF295),
    onTertiaryContainer = Color(0xFF0B2002),
    background = Color(0xFFF7F9F4),
    onBackground = Color(0xFF181C16),
    surface = Color(0xFFEBEFE6),
    onSurface = Color(0xFF181C16),
    surfaceVariant = Color(0xFFE4E9DF),
    onSurfaceVariant = Color(0xFF424A3E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4EC),
    surfaceContainer = Color(0xFFEBEFE6),
    surfaceContainerHigh = Color(0xFFE4E9DF),
    surfaceContainerHighest = Color(0xFFDDE3D7),
    outline = Color(0xFF73796D),
    outlineVariant = Color(0xFFC3C8BC),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF232721),
    inverseOnSurface = Color(0xFFF1F5EC),
    inversePrimary = TraceLime
)

private val DarkColors = darkColorScheme(
    primary = TraceLime,
    onPrimary = Color(0xFF112806),
    primaryContainer = Color(0xFF234B12),
    onPrimaryContainer = Color(0xFFBDF295),
    secondary = Color(0xFFC5C9BE),
    onSecondary = Color(0xFF181A15),
    secondaryContainer = Color(0xFF35472C),
    onSecondaryContainer = Color(0xFFD7E7CA),
    tertiary = TraceLime,
    onTertiary = Color(0xFF112806),
    tertiaryContainer = Color(0xFF234B12),
    onTertiaryContainer = Color(0xFFBDF295),
    background = Color(0xFF11140F),
    onBackground = Color(0xFFE6EAE1),
    surface = Color(0xFF1D211B),
    onSurface = Color(0xFFE6EAE1),
    surfaceVariant = Color(0xFF272B24),
    onSurfaceVariant = Color(0xFFC2CABD),
    surfaceContainerLowest = Color(0xFF0C0E0A),
    surfaceContainerLow = Color(0xFF191D17),
    surfaceContainer = Color(0xFF1D211B),
    surfaceContainerHigh = Color(0xFF272B24),
    surfaceContainerHighest = Color(0xFF32372F),
    outline = Color(0xFF8D9386),
    outlineVariant = Color(0xFF43493E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1414),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE6EAE1),
    inverseOnSurface = Color(0xFF181C16),
    inversePrimary = Color(0xFF2A6317)
)

/**
 * Distinct colour per category matching trace-pixel-preview.html.
 * Used for the merchant-initial avatar, filter chips and summary bars.
 */
object CategoryColors {
    private val builtIn: Map<String, Color> = mapOf(
        "Food" to Color(0xFFE97451),
        "Travel" to Color(0xFF3B82F6),
        "Shopping" to Color(0xFFA855F7),
        "Recharge & Bills" to Color(0xFF06B6D4),
        "Groceries" to Color(0xFF22C55E),
        "Entertainment" to Color(0xFFEC4899),
        "Health" to Color(0xFFEF4444),
        "Education" to Color(0xFF6366F1),
        "Transfers" to Color(0xFF64748B),
        "Transfer" to Color(0xFF64748B),
        "Other" to Color(0xFF78716C),
        "Uncategorised" to Color(0xFF9CA3AF)
    )

    private val spare: List<Color> = listOf(
        Color(0xFF10B981), Color(0xFF7F6A93), Color(0xFFB5654D),
        Color(0xFF4D7EA8), Color(0xFFA8577E), Color(0xFF8C7A3C)
    )

    fun forCategory(category: String): Color =
        builtIn[category]
            ?: spare[kotlin.math.abs(category.hashCode()) % spare.size]
}

@OptIn(ExperimentalTextApi::class)
val TraceFontFamily = FontFamily(
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800))
    )
)

private val TraceTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium
    ),
    titleLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    titleSmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelSmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold
    )
)

private fun shapesFor(style: CardShapeStyle): Shapes = when (style) {
    CardShapeStyle.CRISP -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(24.dp)
    )
    CardShapeStyle.PIXEL -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(16.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(24.dp)
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    palette: TracePalette = TracePalette.LIME,
    customSeedHex: String? = null,
    surfaceStyle: SurfaceStyle = SurfaceStyle.TONAL,
    layoutConfig: TraceLayoutConfig = TraceLayoutConfig(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val customSeedArgb = SeedColorEngine.parseHexColor(customSeedHex)
    val useOled = surfaceStyle == SurfaceStyle.OLED
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        customSeedArgb != null -> {
            val tokens = SeedColorEngine.buildTonalScheme(customSeedArgb, darkTheme, useOled)
            if (darkTheme) tonalToDarkColorScheme(tokens) else tonalToLightColorScheme(tokens)
        }
        palette == TracePalette.AMBER || palette == TracePalette.ROSE || palette == TracePalette.SLATE -> {
            val tokens = SeedColorEngine.buildTonalScheme(palette.seedArgb, darkTheme, useOled)
            if (darkTheme) tonalToDarkColorScheme(tokens) else tonalToLightColorScheme(tokens)
        }
        palette == TracePalette.OCEAN -> if (darkTheme) OceanDarkColors else OceanLightColors
        palette == TracePalette.IRIS -> if (darkTheme) IrisDarkColors else IrisLightColors
        palette == TracePalette.TERRACOTTA -> if (darkTheme) TerracottaDarkColors else TerracottaLightColors
        palette == TracePalette.TEAL -> if (darkTheme) TealDarkColors else TealLightColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    val colorScheme = if (useOled && darkTheme && customSeedArgb == null &&
        palette !in setOf(TracePalette.AMBER, TracePalette.ROSE, TracePalette.SLATE)
    ) {
        baseScheme.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF101211),
            surfaceVariant = Color(0xFF181B19),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0B0D0C),
            surfaceContainer = Color(0xFF121513),
            surfaceContainerHigh = Color(0xFF1B1F1C),
            surfaceContainerHighest = Color(0xFF252A27)
        )
    } else if (useOled && !darkTheme && customSeedArgb == null &&
        palette !in setOf(TracePalette.AMBER, TracePalette.ROSE, TracePalette.SLATE)
    ) {
        baseScheme.copy(
            background = Color(0xFFFFFFFF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF6F8FA)
        )
    } else {
        baseScheme
    }
    val brandDotColor = colorScheme.primary
    val view = LocalView.current
    val hapticsEnabled = layoutConfig.hapticsEnabled
    val hapticPerformer = remember(view, hapticsEnabled) {
        TraceHapticPerformer { kind ->
            if (!hapticsEnabled) return@TraceHapticPerformer
            val constant = when (kind) {
                TraceHapticKind.CONFIRM -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
                else HapticFeedbackConstants.KEYBOARD_TAP
                TraceHapticKind.REJECT -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT
                else HapticFeedbackConstants.LONG_PRESS
                TraceHapticKind.TOGGLE_ON -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_ON
                else HapticFeedbackConstants.CLOCK_TICK
                TraceHapticKind.TOGGLE_OFF -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_OFF
                else HapticFeedbackConstants.CLOCK_TICK
                TraceHapticKind.TAB -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
                else HapticFeedbackConstants.CLOCK_TICK
                TraceHapticKind.TICK -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                else HapticFeedbackConstants.CLOCK_TICK
            }
            view.performHapticFeedback(constant)
        }
    }
    val currentDensity = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val scaleSpec = remember(
        screenWidthDp,
        currentDensity.density,
        currentDensity.fontScale,
        layoutConfig.displayScaleMode
    ) {
        computeResponsiveScale(
            screenWidthDp = screenWidthDp,
            systemDensity = currentDensity.density,
            systemFontScale = currentDensity.fontScale,
            mode = layoutConfig.displayScaleMode
        )
    }
    val effectiveDensity = remember(scaleSpec) {
        Density(density = scaleSpec.density, fontScale = scaleSpec.fontScale)
    }

    CompositionLocalProvider(
        LocalDensity provides effectiveDensity,
        LocalTraceDarkTheme provides darkTheme,
        LocalTraceLayout provides layoutConfig,
        LocalTraceBrandDotColor provides brandDotColor,
        LocalTraceHaptics provides hapticPerformer
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = TraceTypography,
            shapes = shapesFor(layoutConfig.shapeStyle),
            content = content
        )
    }
}
