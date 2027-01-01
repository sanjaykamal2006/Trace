package com.jason.trace.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official Material 3 Expressive components & optical vector icons using
 * androidx.compose.material3:material3:1.5.0-alpha18.
 */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        content = content
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveOutlinedPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        border = border,
        contentPadding = contentPadding,
        content = content
    )
}

/**
 * Official M3 Expressive LinearWavyProgressIndicator with MotionScheme spring smoothing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveWavyProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 14.dp,
    animateWave: Boolean = true
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "wavyProgress"
    )
    LinearWavyProgressIndicator(
        progress = { animatedProgress },
        modifier = modifier.fillMaxWidth().height(height),
        color = color,
        trackColor = trackColor,
        waveSpeed = if (animateWave) {
            WavyProgressIndicatorDefaults.LinearIndeterminateWavelength
        } else {
            0.dp
        }
    )
}

/** Official M3 Expressive ContainedLoadingIndicator (morphing MaterialShapes). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMorphingLoader(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    ContainedLoadingIndicator(
        modifier = modifier.size(size),
        containerColor = containerColor,
        indicatorColor = contentColor
    )
}

/** Official MaterialShapes polygon badge for Onboarding, Lock & Empty states. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePolygonBadge(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    vertices: Int = 8,
    content: @Composable () -> Unit
) {
    val polygon = when {
        vertices <= 6 -> MaterialShapes.Cookie6Sided
        vertices <= 8 -> MaterialShapes.Clover4Leaf
        else -> MaterialShapes.Cookie9Sided
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(polygon.toShape())
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/** Official M3 Expressive connected button group using ToggleButton + connected shapes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveSegmentedRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onSelect(option) },
                shapes = when {
                    options.size == 1 -> ToggleButtonDefaults.shapes()
                    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton }
            ) {
                Text(
                    label(option),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveQuickActionTile(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    icon: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 22.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "tileCorner"
    )
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            icon()
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** Crisp, uniform-stroke Canvas icons so Trace stays icon-font-free and tiny. */
enum class TraceIconKind {
    HOME, SUMMARY, REVIEW, SPLITS, PROFILE, ADD, SEARCH, FILTER, EXPORT, BACK, LOCK, SHIELD, CHECK
}

@Composable
fun TraceVectorIcon(
    kind: TraceIconKind,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
    filled: Boolean = false
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.095f).coerceAtLeast(1.8.dp.toPx())
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            TraceIconKind.HOME -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.86f, h * 0.48f)
                    lineTo(w * 0.80f, h * 0.48f)
                    lineTo(w * 0.80f, h * 0.84f)
                    lineTo(w * 0.20f, h * 0.84f)
                    lineTo(w * 0.20f, h * 0.48f)
                    close()
                }
                if (filled) drawPath(p, tint.copy(alpha = 0.22f))
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.SUMMARY -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.16f, h * 0.52f),
                    size = Size(w * 0.16f, h * 0.32f),
                    cornerRadius = CornerRadius(sw, sw),
                    style = if (filled) Fill else stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.42f, h * 0.22f),
                    size = Size(w * 0.16f, h * 0.62f),
                    cornerRadius = CornerRadius(sw, sw),
                    style = if (filled) Fill else stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.68f, h * 0.38f),
                    size = Size(w * 0.16f, h * 0.46f),
                    cornerRadius = CornerRadius(sw, sw),
                    style = if (filled) Fill else stroke
                )
            }
            TraceIconKind.REVIEW -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.72f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                    style = stroke
                )
                val p = Path().apply {
                    moveTo(w * 0.18f, h * 0.30f)
                    lineTo(w * 0.50f, h * 0.54f)
                    lineTo(w * 0.82f, h * 0.30f)
                }
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.SPLITS -> {
                drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.35f, h * 0.34f), style = stroke)
                drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.68f, h * 0.36f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.80f)
                    quadraticTo(w * 0.35f, h * 0.56f, w * 0.56f, h * 0.80f)
                    moveTo(w * 0.56f, h * 0.78f)
                    quadraticTo(w * 0.70f, h * 0.58f, w * 0.86f, h * 0.78f)
                }
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.PROFILE -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.17f,
                    center = Offset(w * 0.50f, h * 0.34f),
                    style = if (filled) Fill else stroke
                )
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.82f)
                    quadraticTo(w * 0.50f, h * 0.56f, w * 0.80f, h * 0.82f)
                }
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.ADD -> {
                drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.20f, h * 0.50f), Offset(w * 0.80f, h * 0.50f), sw, StrokeCap.Round)
            }
            TraceIconKind.SEARCH -> {
                drawCircle(tint, radius = w * 0.26f, center = Offset(w * 0.44f, h * 0.44f), style = stroke)
                drawLine(tint, Offset(w * 0.64f, h * 0.64f), Offset(w * 0.84f, h * 0.84f), sw, StrokeCap.Round)
            }
            TraceIconKind.FILTER -> {
                drawLine(tint, Offset(w * 0.18f, h * 0.30f), Offset(w * 0.82f, h * 0.30f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.72f, h * 0.50f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.40f, h * 0.70f), Offset(w * 0.60f, h * 0.70f), sw, StrokeCap.Round)
            }
            TraceIconKind.EXPORT -> {
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.18f); lineTo(w * 0.50f, h * 0.64f)
                    moveTo(w * 0.34f, h * 0.34f); lineTo(w * 0.50f, h * 0.18f); lineTo(w * 0.66f, h * 0.34f)
                    moveTo(w * 0.22f, h * 0.62f); lineTo(w * 0.22f, h * 0.82f)
                    lineTo(w * 0.78f, h * 0.82f); lineTo(w * 0.78f, h * 0.62f)
                }
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.BACK -> {
                val p = Path().apply {
                    moveTo(w * 0.62f, h * 0.22f)
                    lineTo(w * 0.30f, h * 0.50f)
                    lineTo(w * 0.62f, h * 0.78f)
                }
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.LOCK -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.22f, h * 0.44f),
                    size = Size(w * 0.56f, h * 0.38f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    style = stroke
                )
                val arch = Path().apply {
                    moveTo(w * 0.34f, h * 0.44f)
                    lineTo(w * 0.34f, h * 0.30f)
                    quadraticTo(w * 0.50f, h * 0.14f, w * 0.66f, h * 0.30f)
                    lineTo(w * 0.66f, h * 0.44f)
                }
                drawPath(arch, tint, style = stroke)
            }
            TraceIconKind.SHIELD -> {
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.80f, h * 0.26f)
                    lineTo(w * 0.76f, h * 0.60f)
                    quadraticTo(w * 0.50f, h * 0.86f, w * 0.50f, h * 0.86f)
                    quadraticTo(w * 0.24f, h * 0.60f, w * 0.20f, h * 0.26f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            TraceIconKind.CHECK -> {
                val p = Path().apply {
                    moveTo(w * 0.22f, h * 0.52f)
                    lineTo(w * 0.42f, h * 0.72f)
                    lineTo(w * 0.78f, h * 0.30f)
                }
                drawPath(p, tint, style = stroke)
            }
        }
    }
}
