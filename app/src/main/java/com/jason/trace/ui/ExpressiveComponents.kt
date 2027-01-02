package com.jason.trace.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pixel Expressive components matching trace-pixel-preview.html:
 * - Material Symbols Rounded monochrome SVG paths
 * - Smooth Bezier-lobed MaterialShapes badges
 * - Borderless tonal buttons & filled tonal inputs
 * - Real M3 wavy progress indicator, checkmark Switch & ModalBottomSheet
 */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
    content: @Composable RowScope.() -> Unit
) {
    val haptics = LocalTraceHaptics.current
    Button(
        onClick = {
            haptics.perform(TraceHapticKind.CONFIRM)
            onClick()
        },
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
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val haptics = LocalTraceHaptics.current
    Button(
        onClick = {
            haptics.perform(TraceHapticKind.TICK)
            onClick()
        },
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors ?: ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = contentPadding,
        content = content
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveTonalPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val haptics = LocalTraceHaptics.current
    Button(
        onClick = {
            haptics.perform(TraceHapticKind.TICK)
            onClick()
        },
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        contentPadding = contentPadding,
        content = content
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveDangerTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val haptics = LocalTraceHaptics.current
    Button(
        onClick = {
            haptics.perform(TraceHapticKind.REJECT)
            onClick()
        },
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        contentPadding = contentPadding,
        content = content
    )
}

/**
 * Official M3 Expressive LinearWavyProgressIndicator with optional flat/wavy mode.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveWavyProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 16.dp,
    wavy: Boolean = true,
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
        amplitude = { p ->
            if (!wavy || p <= 0.01f) 0f else 1f
        },
        waveSpeed = if (wavy && animateWave) {
            WavyProgressIndicatorDefaults.LinearIndeterminateWavelength
        } else {
            0.dp
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMorphingLoader(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    ContainedLoadingIndicator(
        modifier = modifier.size(size),
        containerColor = containerColor,
        indicatorColor = contentColor
    )
}

/** Smooth Bezier-lobed scalloped Material shape matching trace-pixel-preview.html. */
private class SmoothCookieShape(private val lobes: Int) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val steps = lobes * 2
        val dt = PI / lobes
        val h = dt / 3.0
        val rBase = 0.43f
        val amp = 0.048f
        val pts = ArrayList<DoubleArray>(steps)
        for (k in 0 until steps) {
            val t = k * dt
            val r = rBase + amp * cos(lobes * t)
            val dr = -amp * lobes * sin(lobes * t)
            val x = 0.5 + r * cos(t)
            val y = 0.5 + r * sin(t)
            val dx = dr * cos(t) - r * sin(t)
            val dy = dr * sin(t) + r * cos(t)
            pts.add(doubleArrayOf(x, y, dx, dy))
        }
        val path = Path().apply {
            val sx = (pts[0][0] * size.width).toFloat()
            val sy = (pts[0][1] * size.height).toFloat()
            moveTo(sx, sy)
            for (k in 0 until steps) {
                val p0 = pts[k]
                val p1 = pts[(k + 1) % steps]
                cubicTo(
                    ((p0[0] + h * p0[2]) * size.width).toFloat(),
                    ((p0[1] + h * p0[3]) * size.height).toFloat(),
                    ((p1[0] - h * p1[2]) * size.width).toFloat(),
                    ((p1[1] - h * p1[3]) * size.height).toFloat(),
                    (p1[0] * size.width).toFloat(),
                    (p1[1] * size.height).toFloat()
                )
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun ExpressivePolygonBadge(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    vertices: Int = 8,
    content: @Composable () -> Unit
) {
    val shape = remember(vertices) { SmoothCookieShape(vertices.coerceIn(6, 12)) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveSegmentedRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalTraceHaptics.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            ToggleButton(
                checked = isSelected,
                onCheckedChange = {
                    haptics.perform(TraceHapticKind.TICK)
                    onSelect(option)
                },
                shapes = when {
                    options.size == 1 -> ToggleButtonDefaults.shapes()
                    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton }
            ) {
                Text(
                    label(option),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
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
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    icon: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else 24.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "tileCorner"
    )
    val haptics = LocalTraceHaptics.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .clickable(interactionSource = interactionSource, indication = null) {
                haptics.perform(TraceHapticKind.TICK)
                onClick()
            },
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon()
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PixelTonalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = minLines,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = modifier
    )
}

@Composable
fun PixelSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalTraceHaptics.current
    Switch(
        checked = checked,
        onCheckedChange = { next ->
            haptics.perform(if (next) TraceHapticKind.TOGGLE_ON else TraceHapticKind.TOGGLE_OFF)
            onCheckedChange(next)
        },
        modifier = modifier,
        colors = SwitchDefaults.colors(
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedBorderColor = Color.Transparent
        ),
        thumbContent = if (checked) {
            {
                TraceVectorIcon(
                    kind = TraceIconKind.CHECK,
                    size = SwitchDefaults.IconSize,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        } else null
    )
}

@Composable
fun segmentedShape(index: Int, count: Int): RoundedCornerShape {
    val style = LocalTraceLayout.current.shapeStyle
    val outer = style.outerRadiusDp.dp
    val inner = style.innerRadiusDp.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(
            topStart = outer, topEnd = outer,
            bottomStart = inner, bottomEnd = inner
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = inner, topEnd = inner,
            bottomStart = outer, bottomEnd = outer
        )
        else -> RoundedCornerShape(inner)
    }
}

@Composable
fun PixelPrefRow(
    icon: TraceIconKind,
    title: String,
    subtitle: String? = null,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (danger) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            contentAlignment = Alignment.Center
        ) {
            TraceVectorIcon(
                kind = icon,
                size = 24.dp,
                tint = if (danger) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (danger) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelBottomSheet(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp, bottom = 16.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

/** Genuine Material Symbols Rounded paths matching trace-pixel-preview.html. */
enum class TraceIconKind {
    HOME, SUMMARY, REVIEW, SPLITS, PROFILE,
    ADD, SEARCH, FILTER, EXPORT, BACK, LOCK, SHIELD, CHECK,
    SMS, WARNING, OPEN_IN_NEW, DELETE, SPLIT, PHOTO_CAMERA, EDIT,
    PALETTE, NOTIFICATIONS, DOWNLOAD, UPLOAD_FILE, BACKUP, RESTORE,
    FINGERPRINT, CHEVRON_RIGHT, CHEVRON_DOWN, CLOSE, MAIL, RECEIPT,
    QR_CODE, AUTO_RENEW,
    CAT_FOOD, CAT_GROCERIES, CAT_TRAVEL, CAT_SHOPPING, CAT_BILLS,
    CAT_ENTERTAINMENT, CAT_HEALTH, CAT_EDUCATION, CAT_TRANSFERS, CAT_OTHER,
    HELP_UNKNOWN, ACCOUNT_BALANCE, WALLET
}

fun categoryIconKind(category: String): TraceIconKind = when (category.trim().lowercase()) {
    "food", "dining", "cafe", "coffee" -> TraceIconKind.CAT_FOOD
    "groceries", "grocery" -> TraceIconKind.CAT_GROCERIES
    "travel", "transport", "fuel", "cab" -> TraceIconKind.CAT_TRAVEL
    "shopping", "retail" -> TraceIconKind.CAT_SHOPPING
    "recharge & bills", "bills", "utilities", "recharge" -> TraceIconKind.CAT_BILLS
    "entertainment", "media", "ott" -> TraceIconKind.CAT_ENTERTAINMENT
    "health", "medical", "pharmacy" -> TraceIconKind.CAT_HEALTH
    "education", "learning" -> TraceIconKind.CAT_EDUCATION
    "transfers", "transfer", "self-transfer" -> TraceIconKind.CAT_TRANSFERS
    else -> TraceIconKind.CAT_OTHER
}

private fun pathStringFor(kind: TraceIconKind, filled: Boolean): String = when (kind) {
    TraceIconKind.HOME -> if (filled) {
        "M4 19v-9q0-.475.213-.9t.587-.7l6-4.5q.525-.4 1.2-.4t1.2.4l6 4.5q.375.275.588.7T20 10v9q0 .825-.587 1.413T18 21h-3q-.425 0-.712-.288T14 20v-5q0-.425-.288-.712T13 14h-2q-.425 0-.712.288T10 15v5q0 .425-.288.713T9 21H6q-.825 0-1.412-.587T4 19"
    } else {
        "M6 19h3v-5q0-.425.288-.712T10 13h4q.425 0 .713.288T15 14v5h3v-9l-6-4.5L6 10zm-2 0v-9q0-.475.213-.9t.587-.7l6-4.5q.525-.4 1.2-.4t1.2.4l6 4.5q.375.275.588.7T20 10v9q0 .825-.587 1.413T18 21h-4q-.425 0-.712-.288T13 20v-5h-2v5q0 .425-.288.713T10 21H6q-.825 0-1.412-.587T4 19"
    }
    TraceIconKind.SUMMARY -> if (filled) {
        "M4 19v-6q0-.425.288-.712T5 12h2q.425 0 .713.288T8 13v6q0 .425-.288.713T7 20H5q-.425 0-.712-.288T4 19m6 0V5q0-.425.288-.712T11 4h2q.425 0 .713.288T14 5v14q0 .425-.288.713T13 20h-2q-.425 0-.712-.288T10 19m6 0v-9q0-.425.288-.712T17 9h2q.425 0 .713.288T20 10v9q0 .425-.288.713T19 20h-2q-.425 0-.712-.288T16 19"
    } else {
        "M5 20q-.425 0-.712-.288T4 19v-6q0-.425.288-.712T5 12h2q.425 0 .713.288T8 13v6q0 .425-.288.713T7 20zm6 0q-.425 0-.712-.288T10 19V5q0-.425.288-.712T11 4h2q.425 0 .713.288T14 5v14q0 .425-.288.713T13 20zm6 0q-.425 0-.712-.288T16 19v-9q0-.425.288-.712T17 9h2q.425 0 .713.288T20 10v9q0 .425-.288.713T19 20z"
    }
    TraceIconKind.REVIEW -> if (filled) {
        "M5 21q-.825 0-1.412-.587T3 19V5q0-.825.588-1.412T5 3h14q.825 0 1.413.588T21 5v14q0 .825-.587 1.413T19 21zm7-5q.95 0 1.725-.55T14.8 14H19V5H5v9h4.2q.3.9 1.075 1.45T12 16"
    } else {
        "M5 21q-.825 0-1.412-.587T3 19V5q0-.825.588-1.412T5 3h14q.825 0 1.413.588T21 5v14q0 .825-.587 1.413T19 21zm0-2h14v-3h-3q-.75.95-1.787 1.475T12 18t-2.212-.525T8 16H5zm7-3q.95 0 1.725-.55T14.8 14H19V5H5v9h4.2q.3.9 1.075 1.45T12 16"
    }
    TraceIconKind.SPLITS -> if (filled) {
        "M1 20v-2.2q0-.85.438-1.562T2.6 15.1q1.55-.775 3.15-1.162T9 13.55t3.25.388 3.15 1.162q.725.375 1.163 1.088T17 17.8V20zm18 0v-2.2q0-1.15-.612-2.087t-1.663-1.563q1.35.175 2.55.575t2.25 1.025q.675.4 1.075 1.038T23 18.4V20zM9 12q-1.65 0-2.825-1.175T5 8t1.175-2.825T9 4t2.825 1.175T13 8t-1.175 2.825T9 12m10-4q0 1.65-1.175 2.825T15 12q-.35 0-.687-.062T13.65 11.7q.65-.775 1-1.725T15 8t-.35-1.975-1-1.725q.325-.175.663-.237T15 4q1.65 0 2.825 1.175T19 8"
    } else {
        "M1 20v-2.2q0-.85.438-1.562T2.6 15.1q1.55-.775 3.15-1.162T9 13.55t3.25.388 3.15 1.162q.725.375 1.163 1.088T17 17.8V20zm18 0v-2.2q0-1.15-.612-2.087t-1.663-1.563q1.35.175 2.55.575t2.25 1.025q.675.4 1.075 1.038T23 18.4V20zM9 12q-1.65 0-2.825-1.175T5 8t1.175-2.825T9 4t2.825 1.175T13 8t-1.175 2.825T9 12m10-4q0 1.65-1.175 2.825T15 12q-.35 0-.687-.062T13.65 11.7q.65-.775 1-1.725T15 8t-.35-1.975-1-1.725q.325-.175.663-.237T15 4q1.65 0 2.825 1.175T19 8M3 18h12v-.2q0-.325-.162-.587t-.438-.413q-1.35-.675-2.725-.962T9 15.55t-2.675.288T3.6 16.8q-.275.15-.437.413T3 17.8z"
    }
    TraceIconKind.PROFILE -> if (filled) {
        "M12 12q-1.65 0-2.825-1.175T8 8t1.175-2.825T12 4t2.825 1.175T16 8t-1.175 2.825T12 12m-8 6v-.8q0-.85.438-1.562T5.6 14.55q1.55-.775 3.15-1.162T12 13t3.25.388 3.15 1.162q.725.375 1.163 1.088T20 17.2v.8q0 .825-.587 1.413T18 20H6q-.825 0-1.412-.587T4 18"
    } else {
        "M12 12q-1.65 0-2.825-1.175T8 8t1.175-2.825T12 4t2.825 1.175T16 8t-1.175 2.825T12 12m-8 6v-.8q0-.85.438-1.562T5.6 14.55q1.55-.775 3.15-1.162T12 13t3.25.388 3.15 1.162q.725.375 1.163 1.088T20 17.2v.8q0 .825-.587 1.413T18 20H6q-.825 0-1.412-.587T4 18m2 0h12v-.8q0-.275-.137-.5t-.363-.35q-1.35-.675-2.725-1.012T12 15t-2.775.338T6.5 16.35q-.225.125-.363.35T6 17.2z"
    }
    TraceIconKind.ADD -> "M11 13H6q-.425 0-.712-.288T5 12t.288-.712T6 11h5V6q0-.425.288-.712T12 5t.713.288T13 6v5h5q.425 0 .713.288T19 12t-.288.713T18 13h-5v5q0 .425-.288.713T12 19t-.712-.288T11 18z"
    TraceIconKind.SEARCH -> "M9.5 16q-2.725 0-4.612-1.888T3 9.5t1.888-4.612T9.5 3t4.613 1.888T16 9.5q0 1.1-.35 2.075T14.7 13.3l5.6 5.6q.275.275.275.7t-.275.7-.7.275-.7-.275l-5.6-5.6q-.75.6-1.725.95T9.5 16m0-2q1.875 0 3.188-1.312T14 9.5t-1.312-3.187T9.5 5 6.313 6.313 5 9.5t1.313 3.188T9.5 14"
    TraceIconKind.FILTER -> "M11 21q-.425 0-.712-.288T10 20v-4q0-.425.288-.712T11 15t.713.288T12 16v1h8q.425 0 .713.288T21 18t-.288.713T20 19h-8v1q0 .425-.288.713T11 21m-7-2q-.425 0-.712-.288T3 18t.288-.712T4 17h3q.425 0 .713.288T8 18t-.288.713T7 19zm3-4q-.425 0-.712-.288T6 14v-1H4q-.425 0-.712-.288T3 12t.288-.712T4 11h2v-1q0-.425.288-.712T7 9t.713.288T8 10v4q0 .425-.288.713T7 15m5-2q-.425 0-.712-.288T11 12t.288-.712T12 11h8q.425 0 .713.288T21 12t-.288.713T20 13zm3-4q-.425 0-.712-.288T14 8V4q0-.425.288-.712T15 3t.713.288T16 4v1h4q.425 0 .713.288T21 6t-.288.713T20 7h-4v1q0 .425-.288.713T15 9M4 7q-.425 0-.712-.288T3 6t.288-.712T4 5h7q.425 0 .713.288T12 6t-.288.713T11 7z"
    TraceIconKind.EXPORT -> "M6 23q-.825 0-1.412-.587T4 21V10q0-.825.588-1.412T6 8h2q.425 0 .713.288T9 9t-.288.713T8 10H6v11h12V10h-2q-.425 0-.712-.288T15 9t.288-.712T16 8h2q.825 0 1.413.588T20 10v11q0 .825-.587 1.413T18 23zm5-17.15L9.1 7.7q-.275.275-.7.275t-.7-.275q-.275-.275-.275-.7t.275-.7l3.6-3.6q.3-.3.7-.3t.7.3l3.6 3.6q.275.275.275.7t-.275.7q-.275.275-.7.275t-.7-.275L13 5.85V15q0 .425-.288.713T12 16t-.712-.288T11 15z"
    TraceIconKind.BACK -> "m7.825 13 4.9 4.9q.3.3.288.7t-.313.7q-.3.275-.7.288t-.7-.288l-6.6-6.6q-.15-.15-.213-.325T4.426 12t.063-.375.212-.325l6.6-6.6q.275-.275.688-.275t.712.275q.3.3.3.713t-.3.712L7.825 11H19q.425 0 .713.288T20 12t-.288.713T19 13z"
    TraceIconKind.LOCK -> "M6 22q-.825 0-1.412-.587T4 20V10q0-.825.588-1.412T6 8h1V6q0-2.075 1.463-3.537T12 1t3.538 1.463T17 6v2h1q.825 0 1.413.588T20 10v10q0 .825-.587 1.413T18 22zm6-5q.825 0 1.413-.587T14 15t-.587-1.412T12 13t-1.412.588T10 15t.588 1.413T12 17M9 8h6V6q0-1.25-.875-2.125T12 3t-2.125.875T9 6z"
    TraceIconKind.SHIELD -> "M12 21.9q-.175 0-.325-.025t-.3-.075Q8 20.675 6 17.638T4 11.1V6.375q0-.625.363-1.125t.937-.725l6-2.25q.35-.125.7-.125t.7.125l6 2.25q.575.225.938.725T20 6.375V11.1q0 3.5-2 6.538T12.625 21.8q-.15.05-.3.075T12 21.9"
    TraceIconKind.CHECK -> "m9.55 15.15 8.475-8.475q.3-.3.7-.3t.7.3.3.713-.3.712l-9.175 9.2q-.3.3-.7.3t-.7-.3L4.55 13q-.3-.3-.288-.712t.313-.713q.3-.3.713-.3t.712.3z"
    TraceIconKind.SMS -> "M6 14h8q.425 0 .713-.288T15 13t-.288-.712T14 12H6q-.425 0-.712.288T5 13t.288.713T6 14m0-3h12q.425 0 .713-.288T19 10t-.288-.712T18 9H6q-.425 0-.712.288T5 10t.288.713T6 11m0-3h12q.425 0 .713-.288T19 7t-.288-.712T18 6H6q-.425 0-.712.288T5 7t.288.713T6 8M2 22V4q0-.825.588-1.412T4 2h16q.825 0 1.413.588T22 4v12q0 .825-.587 1.413T20 18H6z"
    TraceIconKind.WARNING -> "M2.725 21q-.475 0-.762-.312T1.8 19.9q0-.125.038-.25t.112-.25l9.25-16q.15-.25.388-.375T12 2.9t.413.125.387.375l9.25 16q.075.125.113.25T22.2 19.9q0 .475-.287.788T21.15 21zM12 18q.425 0 .713-.288T13 17t-.288-.712T12 16t-.712.288T11 17t.288.713T12 18m0-3q.425 0 .713-.288T13 14v-3q0-.425-.288-.712T12 10t-.712.288T11 11v3q0 .425.288.713T12 15"
    TraceIconKind.OPEN_IN_NEW -> "M5 21q-.825 0-1.412-.587T3 19V5q0-.825.588-1.412T5 3h6q.425 0 .713.288T12 4t-.288.713T11 5H5v14h14v-6q0-.425.288-.712T20 12t.713.288T21 13v6q0 .825-.587 1.413T19 21zm14-12.6L10.4 17q-.275.275-.7.275t-.7-.275q-.275-.275-.275-.7t.275-.7L17.6 7H15q-.425 0-.712-.288T14 6t.288-.712T15 5h5q.425 0 .713.288T21 6v5q0 .425-.288.713T20 12t-.712-.288T19 11z"
    TraceIconKind.DELETE -> "M7 21q-.825 0-1.412-.587T5 19V6q-.425 0-.712-.288T4 5t.288-.712T5 4h4q0-.425.288-.712T10 3h4q.425 0 .713.288T15 4h4q.425 0 .713.288T20 5t-.288.713T19 6v13q0 .825-.587 1.413T17 21zm3-4q.425 0 .713-.288T11 16V9q0-.425-.288-.712T10 8t-.712.288T9 9v7q0 .425.288.713T10 17m4 0q.425 0 .713-.288T15 16V9q0-.425-.288-.712T14 8t-.712.288T13 9v7q0 .425.288.713T14 17"
    TraceIconKind.SPLIT -> "M11 20v-7.55L5.7 7.15q-.275.325-.712.288T4.3 7.1q-.3-.3-.3-.712t.3-.713l4.125-4.125q.3-.3.7-.3t.7.3l2.9 2.9q.275.275.275.7t-.275.7-.7.275-.7-.275L10.3 4.825l3.15 3.15q.525.525.813 1.2T14.55 10.6V20q0 .425-.288.713T13.55 21h-1.85q-.425 0-.7-.287M16.55 9.15q-.3-.3-.3-.712t.3-.713L18.675 5.6H17q-.425 0-.712-.288T16 4.6t.288-.712T17 3.6h3q.425 0 .713.288T21 4.6v3q0 .425-.288.713T20 8.6t-.712-.288T19 7.6V5.925l-2.125 2.125q-.3.3-.712.3t-.713-.3"
    TraceIconKind.PHOTO_CAMERA -> "M12 17.5q1.875 0 3.188-1.312T16.5 13t-1.312-3.187T12 8.5 8.813 9.813 7.5 13t1.313 3.188T12 17.5M4 21q-.825 0-1.412-.587T2 19V7q0-.825.588-1.412T4 5h3.15l1.25-1.35q.275-.3.65-.475T9.85 3h4.3q.425 0 .8.175t.65.475L16.85 5H20q.825 0 1.413.588T22 7v12q0 .825-.587 1.413T20 21z"
    TraceIconKind.EDIT -> "M5 19h1.425L16.2 9.225 14.775 7.8 5 17.575zm-1 2q-.425 0-.712-.288T3 20v-2.425q0-.4.15-.763t.425-.637L16.2 3.575q.3-.275.663-.425t.762-.15.775.15.65.45L20.425 5q.3.275.438.65T21 6.4q0 .4-.137.763t-.438.662L7.825 20.425q-.275.275-.637.425t-.763.15z"
    TraceIconKind.PALETTE -> "M12 22q-2.05 0-3.875-.788t-3.187-2.15-2.15-3.187T2 12q0-2.075.813-3.9t2.2-3.175T8.25 2.788 12.2 2q2 0 3.775.688t3.113 1.9 2.125 2.875T22 11.05q0 2.875-1.75 4.413T16 17h-1.85q-.225 0-.312.125t-.088.275q0 .3.375.863T14.5 19.6q0 1.25-.687 1.825T12 22m-5.5-9q.65 0 1.075-.425T8 11.5t-.425-1.075T6.5 10t-1.075.425T5 11.5t.425 1.075T6.5 13m3-4q.65 0 1.075-.425T11 7.5t-.425-1.075T9.5 6t-1.075.425T8 7.5t.425 1.075T9.5 9m5 0q.65 0 1.075-.425T16 7.5t-.425-1.075T14.5 6t-1.075.425T13 7.5t.425 1.075T14.5 9m3 4q.65 0 1.075-.425T19 11.5t-.425-1.075T17.5 10t-1.075.425T16 11.5t.425 1.075T17.5 13"
    TraceIconKind.NOTIFICATIONS -> "M5 19q-.425 0-.712-.288T4 18t.288-.712T5 17h1v-7q0-2.075 1.25-3.687T10.5 4.2v-.7q0-.625.438-1.062T12 2t1.063.438T13.5 3.5v.7q2 .5 3.25 2.113T18 10v7h1q.425 0 .713.288T20 18t-.288.713T19 19zm7 3q-.825 0-1.412-.587T10 20h4q0 .825-.587 1.413T12 22"
    TraceIconKind.DOWNLOAD -> "M12 15.575q-.2 0-.375-.062T11.3 15.3l-3.6-3.6q-.3-.3-.288-.7t.288-.7q.3-.3.713-.312t.712.287L11 12.15V5q0-.425.288-.712T12 4t.713.288T13 5v7.15l1.875-1.875q.3-.3.713-.288t.712.313q.275.3.288.7t-.288.7l-3.6 3.6q-.15.15-.325.213t-.375.062M6 20q-.825 0-1.412-.587T4 18v-2q0-.425.288-.712T5 15t.713.288T6 16v2h12v-2q0-.425.288-.712T19 15t.713.288T20 16v2q0 .825-.587 1.413T18 20z"
    TraceIconKind.UPLOAD_FILE -> "M6 22q-.825 0-1.412-.587T4 20V4q0-.825.588-1.412T6 2h7.175q.4 0 .763.15t.637.425l4.85 4.85q.275.275.425.638t.15.762V20q0 .825-.587 1.413T18 22zm6-13h5l-4-4v3q0 .425.288.713T14 9zm-1 8v-3.15l-.875.875q-.3.3-.712.288t-.713-.313q-.275-.3-.275-.7t.275-.7l2.6-2.6q.3-.3.7-.3t.7.3l2.6 2.6q.275.275.275.7t-.275.7q-.3.3-.712.313t-.713-.288L13 13.85V17q0 .425-.288.713T12 18t-.712-.288T11 17"
    TraceIconKind.BACKUP -> "M11 15.85V19q0 .425.288.713T12 20t.713-.288T13 19v-3.15l.875.875q.3.3.713.288t.712-.313q.275-.3.275-.7t-.275-.7l-2.6-2.6q-.3-.3-.7-.3t-.7.3l-2.6 2.6q-.275.275-.275.7t.275.7q.3.3.713.313t.712-.288zM6.5 20q-2.275 0-3.887-1.575T1 14.575q0-1.95 1.175-3.475T5.25 9.15q.625-2.3 2.5-3.725T12 4q2.925 0 4.963 2.038T19 11q1.725.2 2.863 1.488T23 15.5q0 1.875-1.312 3.188T18.5 20z"
    TraceIconKind.RESTORE -> "M13 21q-2.825 0-4.962-1.762T5.3 14.8q-.1-.425.175-.762T6.2 13.7t.675.238.35.612q.475 2.025 2.075 3.238T13 19q2.5 0 4.25-1.75T19 13t-1.75-4.25T13 7q-1.55 0-2.9.725T7.85 9.7H10q.425 0 .713.288T11 10.7t-.288.713T10 11.7H5.5q-.425 0-.712-.288T4.5 10.7V6.2q0-.425.288-.712T5.5 5.2t.713.288T6.5 6.2v2.05q1.125-1.5 2.788-2.375T13 5q1.65 0 3.113.638t2.55 1.725 1.725 2.55T21 13t-.638 3.113-1.725 2.55-2.55 1.725T13 21m-1-5.15V12.5q0-.425.288-.712T13 11.5t.713.288T14 12.5v2.75l1.95 1.95q.275.275.275.7t-.275.7q-.3.3-.712.3t-.713-.3l-2.225-2.225q-.15-.15-.225-.337T12 15.85"
    TraceIconKind.FINGERPRINT -> "M12 22q-.425 0-.712-.288T11 21t.288-.712T12 20q1.625 0 2.863-.95T16.6 16.5q.15-.4.525-.612t.775-.088q.4.125.6.5t.05.775q-.725 2.25-2.55 3.6T12 22m-3.6-.825q-.325-.275-.325-.712t.325-.713q1.3-1.15 2-2.612T11.1 14q0-.425.288-.712T12.1 13t.713.288T13.1 14q0 1.95-.825 3.763t-2.425 3.387q-.3.275-.725.288t-.725-.263M5.15 19.3q-.325-.275-.338-.7t.288-.7q1.025-1.1 1.563-2.412T7.2 12.7q0-1.975 1.4-3.362T12 7.95q2.025 0 3.413 1.388T16.8 12.7q0 .425-.288.713t-.712.287-.712-.288-.288-.712q0-1.175-.812-1.988T12 9.9t-1.988.813T9.2 12.7q0 1.8-.65 3.438T6.6 19.25q-.3.3-.725.313t-.725-.263M3.7 15.85q-.275-.325-.212-.75t.412-.675q.4-.325.6-.788t.2-.987q0-3.025 2.138-5.137T12 5.4q3.05 0 5.175 2.113T19.3 12.65q0 1.15-.337 2.213t-.963 1.987q-.225.325-.637.413t-.763-.163q-.35-.25-.412-.662t.162-.763q.475-.7.713-1.462t.237-1.563q0-2.2-1.537-3.725T12 7.4q-2.225 0-3.762 1.525T6.7 12.65q0 .975-.387 1.788t-1.088 1.387q-.325.275-.75.263T3.7 15.85M4.55 9.1q-.35-.225-.437-.625t.137-.75Q5.7 5.45 7.988 4.188T12.8 2.925q2.475 0 4.713 1.25T21.1 7.6q.225.35.125.75t-.45.625q-.35.225-.75.125t-.625-.45q-1.225-1.925-3.162-2.975T12.8 4.625q-2.25 0-4.175 1.075T5.575 8.7q-.225.35-.625.475t-.4-.075"
    TraceIconKind.CHEVRON_RIGHT -> "M12.6 12 8.7 8.1q-.275-.275-.275-.7t.275-.7.7-.275.7.275l4.6 4.6q.15.15.213.325t.062.375-.062.375-.213.325l-4.6 4.6q-.275.275-.7.275t-.7-.275-.275-.7.275-.7z"
    TraceIconKind.CHEVRON_DOWN -> "M12 14.975q-.2 0-.375-.062T11.3 14.7l-4.6-4.6q-.275-.275-.275-.7t.275-.7q.275-.275.7-.275t.7.275l3.9 3.9 3.9-3.9q.275-.275.7-.275t.7.275q.275.275.275.7t-.275.7l-4.6 4.6q-.15.15-.325.213t-.375.062"
    TraceIconKind.CLOSE -> "m12 13.4-4.9 4.9q-.275.275-.7.275t-.7-.275q-.275-.275-.275-.7t.275-.7l4.9-4.9-4.9-4.9q-.275-.275-.275-.7t.275-.7q.275-.275.7-.275t.7.275l4.9 4.9 4.9-4.9q.275-.275.7-.275t.7.275q.275.275.275.7t-.275.7L13.4 12l4.9 4.9q.275.275.275.7t-.275.7q-.275.275-.7.275t-.7-.275z"
    TraceIconKind.MAIL -> "M4 20q-.825 0-1.412-.587T2 18V6q0-.825.588-1.412T4 4h16q.825 0 1.413.588T22 6v12q0 .825-.587 1.413T20 20zm8-7L4 8v10h16V8zm0-2 8-5H4zM4 8V6v12z"
    TraceIconKind.RECEIPT -> "M5 21q-.425 0-.712-.288T4 20V4q0-.425.288-.712T5 3t.713.288L7 4.5l1.3-1.25q.3-.3.7-.3t.7.3L11 4.5l1.3-1.25q.3-.3.7-.3t.7.3L15 4.5l1.3-1.25q.3-.3.7-.3t.7.3L19 4.5l.288-.287Q19.575 4 20 4t.713.288T21 5v15q0 .425-.288.713T20 21l-1.3-1.25q-.3-.3-.7-.3t-.7.3L16 21l-1.3-1.25q-.3-.3-.7-.3t-.7.3L12 21l-1.3-1.25q-.3-.3-.7-.3t-.7.3L8 21l-1.3-1.25q-.3-.3-.7-.3t-.7.3zm3-5h8q.425 0 .713-.288T17 15t-.288-.712T16 14H8q-.425 0-.712.288T7 15t.288.713T8 16m0-3h8q.425 0 .713-.288T17 12t-.288-.712T16 11H8q-.425 0-.712.288T7 12t.288.713T8 13m0-3h8q.425 0 .713-.288T17 9t-.288-.712T16 8H8q-.425 0-.712.288T7 9t.288.713T8 10"
    TraceIconKind.QR_CODE -> "M3 11V3h8v8zm2-2h4V5H5zm-2 12v-8h8v8zm2-2h4v-4H5zm8-8V3h8v8zm2-2h4V5h-4zm4 12v-2h2v2zm-6-6v-2h2v2zm2 2v-2h2v2zm-2 2v-2h2v2zm2 2v-2h2v2zm2-2v-2h2v2zm0-4v-2h2v2zm2 2v-2h2v2z"
    TraceIconKind.AUTO_RENEW -> "M12 20q-3.35 0-5.675-2.325T4 12q0-1.15.313-2.212T5.2 7.8q.25-.4.688-.475t.812.175q.35.25.438.675t-.163.8q-.475.775-.725 1.475T6 12q0 2.5 1.75 4.25T12 18q.7 0 1.4-.15t1.35-.45l-1.15-1.15q-.275-.275-.275-.7t.275-.7q.275-.275.7-.275t.7.275l2.6 2.6q.3.3.3.7t-.3.7l-2.6 2.6q-.275.275-.7.275t-.7-.275q-.275-.275-.275-.7t.275-.7l1.025-1.025q-.75.3-1.562.45T12 20m6.8-3.8q-.25.4-.687.475t-.813-.175q-.35-.25-.437-.675t.162-.8q.475-.775.725-1.475T18 12q0-2.5-1.75-4.25T12 6q-.7 0-1.4.15t-1.35.45l1.15 1.15q.275.275.275.7t-.275.7q-.275.275-.7.275t-.7-.275l-2.6-2.6q-.3-.3-.3-.7t.3-.7l2.6-2.6q.275-.275.7-.275t.7.275q.275.275.275.7t-.275.7L9.375 5.875q.75-.3 1.563-.45T12 5q3.35 0 5.675 2.325T20 12q0 1.15-.312 2.213T18.8 16.2"
    TraceIconKind.CAT_FOOD -> "M11 9H9V2H7v7H5V2H3v7c0 2.12 1.66 3.84 3.75 3.97V22h2.5v-9.03C11.34 12.84 13 11.12 13 9V2h-2zm5-3v8h2.5v8H21V2c-2.76 0-5 2.24-5 4"
    TraceIconKind.CAT_GROCERIES -> "M17.21 9 12.83 2.44A1 1 0 0 0 12 2a1 1 0 0 0-.83.44L6.79 9H2c-.55 0-1 .45-1 1 0 .09.01.18.04.27l2.54 9.27c.23.84 1 1.46 1.92 1.46h13c.92 0 1.69-.62 1.93-1.46l2.54-9.27L23 10c0-.55-.45-1-1-1zM9 9l3-4.4L15 9zm3 8c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2"
    TraceIconKind.CAT_TRAVEL -> "M18.92 6.01C18.72 5.42 18.16 5 17.5 5h-11c-.66 0-1.21.42-1.42 1.01L3 12v8c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-1h12v1c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-8zM6.5 16c-.83 0-1.5-.67-1.5-1.5S5.67 13 6.5 13s1.5.67 1.5 1.5S7.33 16 6.5 16m11 0c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5M5 11l1.5-4.5h11L19 11z"
    TraceIconKind.CAT_SHOPPING -> "M18 6h-2c0-2.21-1.79-4-4-4S8 3.79 8 6H6c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2m-6-2c1.1 0 2 .9 2 2h-4c0-1.1.9-2 2-2m6 16H6V8h2v2c0 .55.45 1 1 1s1-.45 1-1V8h4v2c0 .55.45 1 1 1s1-.45 1-1V8h2z"
    TraceIconKind.CAT_BILLS -> "M11 21h-1l1-7H7.5c-.58 0-.57-.32-.38-.66.19-.34.05-.08.07-.12C8.48 10.94 10.42 7.54 13 3h1l-1 7h3.5c.49 0 .56.33.47.51l-.07.15C12.96 17.55 11 21 11 21"
    TraceIconKind.CAT_ENTERTAINMENT -> "M18 4l2 4h-3l-2-4h-2l2 4h-3l-2-4H8l2 4H7L5 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4z"
    TraceIconKind.CAT_HEALTH -> "M19 3H5c-1.1 0-1.99.9-1.99 2L3 19c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2m-1 11h-4v4h-4v-4H6v-4h4V6h4v4h4z"
    TraceIconKind.CAT_EDUCATION -> "M5 13.18v4L12 21l7-3.82v-4L12 17zM12 3 1 9l11 6 9-4.91V17h2V9z"
    TraceIconKind.CAT_TRANSFERS -> "M6.99 11 3 15l3.99 4v-3H14v-2H6.99zM21 9l-3.99-4v3H10v2h7.01v3z"
    TraceIconKind.CAT_OTHER -> "M12 2 6.5 11h11zm5.5 11c-2.49 0-4.5 2.01-4.5 4.5s2.01 4.5 4.5 4.5 4.5-2.01 4.5-4.5-2.01-4.5-4.5-4.5M3 21.5h8v-8H3z"
    TraceIconKind.HELP_UNKNOWN -> "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2m1 17h-2v-2h2zm2.07-7.75-.9.92C13.45 12.9 13 13.5 13 15h-2v-.5c0-1.1.45-2.1 1.17-2.83l1.24-1.26c.37-.36.59-.86.59-1.41 0-1.1-.9-2-2-2s-2 .9-2 2H8c0-2.21 1.79-4 4-4s4 1.79 4 4c0 .88-.36 1.68-.93 2.25"
    TraceIconKind.ACCOUNT_BALANCE -> "M4 10v7h3v-7zm6 0v7h3v-7zM2 22h19v-3H2zm14-12v7h3v-7zm-4.5-9L2 6v2h19V6z"
    TraceIconKind.WALLET -> "M21 18v1c0 1.1-.9 2-2 2H5c-1.11 0-2-.9-2-2V5c0-1.1.89-2 2-2h14c1.1 0 2 .9 2 2v1h-9c-1.11 0-2 .9-2 2v8c0 1.1.89 2 2 2zm-9-2h10V8H12zm4-2.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5"
}

@Composable
fun TraceVectorIcon(
    kind: TraceIconKind,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    filled: Boolean = false
) {
    val path = remember(kind, filled) {
        PathParser().parsePathString(pathStringFor(kind, filled)).toPath()
    }
    Canvas(modifier = modifier.size(size)) {
        scale(scaleX = this.size.width / 24f, scaleY = this.size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path = path, color = tint)
        }
    }
}
