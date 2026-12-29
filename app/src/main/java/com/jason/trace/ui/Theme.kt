package com.jason.trace.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
 * Trace's look (2026-12-29 second rebuild, after Jason rejected the
 * Wise-lime version on his phone: "looks like crap").
 *
 * Studied real fintech apps — Revolut, Monzo, Jupiter, CRED — and
 * took their shared grammar instead of a colour costume:
 *
 * - Neutral base: warm white in light, near-black in dark. NOT
 *   tinted green everywhere; that was the mistake.
 * - One accent (lime) used sparingly: primary CTA in dark, selected
 *   nav indicator, budget progress, positive money. In light the
 *   primary button is ink-black with white text (Revolut/CRED style).
 * - Flat transaction feed grouped by day, hairline dividers, no
 *   card-per-row. Filled surfaces, no outlined pills everywhere.
 * - Amber = budget warning (80%+), red = over budget (100%+).
 *
 * Dark mode follows system or the About picker. No emoji icons;
 * category colour + merchant initial carry the visual identity.
 */

val TraceLime = Color(0xFF9FE870) // accent only, never a surface wash
val TraceForest = Color(0xFF163300)
val TraceAccentLight = TraceLime
val TraceAccentDark = TraceLime
val BudgetWarning = Color(0xFFD97706)
val BudgetWarningDark = Color(0xFFF5A623)
val BudgetOver = Color(0xFFC0392B)
val BudgetOverDark = Color(0xFFFF6B5E)

private val LightColors = lightColorScheme(
    primary = Color(0xFF111111), // ink button, white text
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8F5DC),
    onPrimaryContainer = Color(0xFF1E3A08),
    secondary = Color(0xFF444444),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF0F0EC),
    onSecondaryContainer = Color(0xFF111111),
    background = Color(0xFFFAFAF8),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFF0F0EC),
    onSurfaceVariant = Color(0xFF6B6B66),
    outline = Color(0xFFC9C9C2),
    outlineVariant = Color(0xFFE6E6E0),
    error = BudgetOver,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9E3DF),
    onErrorContainer = Color(0xFF6E1A10),
    inverseSurface = Color(0xFF111111),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = TraceLime
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF), // white button, black text (Revolut dark)
    onPrimary = Color(0xFF0A0A0A),
    primaryContainer = Color(0xFF24381A),
    onPrimaryContainer = Color(0xFFD8F3C3),
    secondary = Color(0xFFCCCCCC),
    onSecondary = Color(0xFF0A0A0A),
    secondaryContainer = Color(0xFF222222),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF0A0A0A), // neutral near-black, not green
    onBackground = Color(0xFFF5F5F2),
    surface = Color(0xFF171717),
    onSurface = Color(0xFFF5F5F2),
    surfaceVariant = Color(0xFF222222),
    onSurfaceVariant = Color(0xFF9A9A94),
    outline = Color(0xFF3A3A36),
    outlineVariant = Color(0xFF262624),
    error = BudgetOverDark,
    onError = Color(0xFF3D0A06),
    errorContainer = Color(0xFF5C1F18),
    onErrorContainer = Color(0xFFFFD9D3),
    inverseSurface = Color(0xFFF5F5F2),
    inverseOnSurface = Color(0xFF111111),
    inversePrimary = Color(0xFF2E7D32)
)

/**
 * Distinct, muted colour per category. Used for the merchant-initial
 * avatar, filter chips and the summary bars — the same colour for the
 * same category everywhere, so Food is always burnt orange.
 * Custom categories pick from the spare palette by name hash, so a
 * given custom category always gets the same colour too.
 */
object CategoryColors {
    private val builtIn: Map<String, Color> = mapOf(
        "Food" to Color(0xFFD96C33), // burnt orange
        "Travel" to Color(0xFF3E7CB1), // steel blue
        "Shopping" to Color(0xFF9B5DE5), // violet
        "Recharge & Bills" to Color(0xFFD9A441), // mustard
        "Groceries" to Color(0xFF4C956C), // leaf green
        "Entertainment" to Color(0xFFC7517A), // rose
        "Health" to Color(0xFFD64550), // soft red
        "Education" to Color(0xFF2A9D8F), // teal
        "Transfer" to Color(0xFF6C7A89), // slate
        "Other" to Color(0xFF8A7B68), // taupe
        "Uncategorised" to Color(0xFF9A958C) // warm grey
    )

    private val spare: List<Color> = listOf(
        Color(0xFF7F6A93), Color(0xFFB5654D), Color(0xFF5B8C5A),
        Color(0xFF4D7EA8), Color(0xFFA8577E), Color(0xFF8C7A3C)
    )

    fun forCategory(category: String): Color =
        builtIn[category]
            ?: spare[kotlin.math.abs(category.hashCode()) % spare.size]
}

/** Large, confident type for money; quiet labels around it. */
private val TraceTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 46.sp, lineHeight = 50.sp,
        fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp
    ),
    displayMedium = TextStyle(
        fontSize = 34.sp, lineHeight = 38.sp,
        fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
    )
)

private val TraceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TraceTypography,
        shapes = TraceShapes,
        content = content
    )
}
