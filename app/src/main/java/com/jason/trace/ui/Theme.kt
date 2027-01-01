package com.jason.trace.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Trace Material 3 Expressive theme.
 *
 * Preserves Trace's warm neutral + lime fintech grammar while adopting
 * Material 3 Expressive tonal surface hierarchy, spring MotionScheme,
 * generous corner radii, and tabular display typography.
 */

val TraceLime = Color(0xFF9FE870)
val TraceForest = Color(0xFF163300)
val TraceAccentLight = TraceLime
val TraceAccentDark = TraceLime
val TracePositive = Color(0xFF238642)
val TracePositiveDark = Color(0xFF5AD67D)
val BudgetWarning = Color(0xFFD97706)
val BudgetWarningDark = Color(0xFFF5A623)
val BudgetOver = Color(0xFFC0392B)
val BudgetOverDark = Color(0xFFFF6B5E)

private val LightColors = lightColorScheme(
    primary = Color(0xFF141612),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3F5D3),
    onPrimaryContainer = Color(0xFF173306),
    secondary = Color(0xFF42493D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEAECE5),
    onSecondaryContainer = Color(0xFF181C15),
    tertiary = Color(0xFF2B6B16),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFF4B3),
    onTertiaryContainer = Color(0xFF102A04),
    background = Color(0xFFF7F7F4),
    onBackground = Color(0xFF121310),
    surface = Color(0xFFF7F7F4),
    onSurface = Color(0xFF121310),
    surfaceVariant = Color(0xFFEAEAE3),
    onSurfaceVariant = Color(0xFF63645D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF1F1EC),
    surfaceContainerHigh = Color(0xFFE9EAE3),
    surfaceContainerHighest = Color(0xFFE0E1D9),
    outline = Color(0xFFC3C4BC),
    outlineVariant = Color(0xFFE3E4DC),
    error = BudgetOver,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE4E0),
    onErrorContainer = Color(0xFF69180F),
    inverseSurface = Color(0xFF141612),
    inverseOnSurface = Color(0xFFF7F7F4),
    inversePrimary = TraceLime
)

private val DarkColors = darkColorScheme(
    primary = TraceLime,
    onPrimary = Color(0xFF0E2004),
    primaryContainer = Color(0xFF233A16),
    onPrimaryContainer = Color(0xFFD6F5BE),
    secondary = Color(0xFFC5C9BE),
    onSecondary = Color(0xFF181A15),
    secondaryContainer = Color(0xFF272A24),
    onSecondaryContainer = Color(0xFFE6E9E0),
    tertiary = Color(0xFFB3EE8A),
    onTertiary = Color(0xFF0E2403),
    tertiaryContainer = Color(0xFF264415),
    onTertiaryContainer = Color(0xFFD4F5BD),
    background = Color(0xFF0B0C0A),
    onBackground = Color(0xFFF4F4F0),
    surface = Color(0xFF0B0C0A),
    onSurface = Color(0xFFF4F4F0),
    surfaceVariant = Color(0xFF222420),
    onSurfaceVariant = Color(0xFF9E9F97),
    surfaceContainerLowest = Color(0xFF070806),
    surfaceContainerLow = Color(0xFF141512),
    surfaceContainer = Color(0xFF1B1C18),
    surfaceContainerHigh = Color(0xFF242621),
    surfaceContainerHighest = Color(0xFF2E302B),
    outline = Color(0xFF3E403A),
    outlineVariant = Color(0xFF272924),
    error = BudgetOverDark,
    onError = Color(0xFF3D0A06),
    errorContainer = Color(0xFF5A1D16),
    onErrorContainer = Color(0xFFFFDAD4),
    inverseSurface = Color(0xFFF4F4F0),
    inverseOnSurface = Color(0xFF121310),
    inversePrimary = Color(0xFF2A6B15)
)

/**
 * Distinct, muted colour per category. Used for the merchant-initial
 * avatar, filter chips and the summary bars — the same colour for the
 * same category everywhere, so Food is always burnt orange.
 */
object CategoryColors {
    private val builtIn: Map<String, Color> = mapOf(
        "Food" to Color(0xFFD96C33),
        "Travel" to Color(0xFF3E7CB1),
        "Shopping" to Color(0xFF9B5DE5),
        "Recharge & Bills" to Color(0xFFD9A441),
        "Groceries" to Color(0xFF4C956C),
        "Entertainment" to Color(0xFFC7517A),
        "Health" to Color(0xFFD64550),
        "Education" to Color(0xFF2A9D8F),
        "Transfer" to Color(0xFF6C7A89),
        "Other" to Color(0xFF8A7B68),
        "Uncategorised" to Color(0xFF9A958C)
    )

    private val spare: List<Color> = listOf(
        Color(0xFF7F6A93), Color(0xFFB5654D), Color(0xFF5B8C5A),
        Color(0xFF4D7EA8), Color(0xFFA8577E), Color(0xFF8C7A3C)
    )

    fun forCategory(category: String): Color =
        builtIn[category]
            ?: spare[kotlin.math.abs(category.hashCode()) % spare.size]
}

/** Expressive scale: confident display figures with tabular numerals. */
private val TraceTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 48.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-1.6).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontSize = 34.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-1.0).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Bold
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontFeatureSettings = "tnum"),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp
    )
)

private val TraceShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialExpressiveTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TraceTypography,
        shapes = TraceShapes,
        content = content
    )
}
