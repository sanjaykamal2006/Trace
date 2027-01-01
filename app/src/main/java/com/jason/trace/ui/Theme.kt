package com.jason.trace.ui

import android.os.Build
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason.trace.R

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
        fontSize = 42.sp,
        lineHeight = 48.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 30.sp,
        lineHeight = 37.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 25.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium
    ),
    titleLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    titleSmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelSmall = TextStyle(
        fontFamily = TraceFontFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    )
)

private val TraceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalTraceDarkTheme provides darkTheme) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = TraceTypography,
            shapes = TraceShapes,
            content = content
        )
    }
}
