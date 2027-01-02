package com.jason.trace.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jason.trace.core.CardShapeStyle
import com.jason.trace.core.DisplayScaleMode
import com.jason.trace.core.HomeHeaderStyle
import com.jason.trace.core.ListDensity
import com.jason.trace.core.NavBarStyle
import com.jason.trace.core.SeedColorEngine
import com.jason.trace.core.SurfaceStyle
import com.jason.trace.core.WidgetThemeStyle
import com.jason.trace.data.TraceRepository
import com.jason.trace.widget.TraceActivityWidgetProvider
import com.jason.trace.widget.TraceCookieWidgetProvider
import com.jason.trace.widget.TraceInsightsWidgetProvider
import com.jason.trace.widget.TraceQuickWidgetProvider
import com.jason.trace.widget.TraceSparkWidgetProvider
import com.jason.trace.widget.TraceWidgetKind
import com.jason.trace.widget.TraceWidgetProvider
import com.jason.trace.widget.TraceWidgetRenderer
import com.jason.trace.widget.WidgetDataSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CustomAccentSheet(
    initialHex: String?,
    surfaceStyle: SurfaceStyle,
    onDismiss: () -> Unit,
    onSave: (String, SurfaceStyle) -> Unit
) {
    val startArgb = SeedColorEngine.parseHexColor(initialHex) ?: 0xFF2A6317.toInt()
    val (initHue, initSat, _) = SeedColorEngine.rgbToHsl(startArgb)
    var hue by remember { mutableFloatStateOf(initHue) }
    var sat by remember { mutableFloatStateOf(initSat.coerceIn(0.35f, 0.78f)) }
    var selectedSurface by remember { mutableStateOf(surfaceStyle) }

    val seedArgb = SeedColorEngine.hslToArgb(hue, sat, 0.44f)
    val hexString = SeedColorEngine.formatHex(seedArgb)
    val dark = LocalTraceDarkTheme.current
    val previewTokens = remember(seedArgb, dark, selectedSurface) {
        SeedColorEngine.buildTonalScheme(seedArgb, dark, selectedSurface == SurfaceStyle.OLED)
    }

    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Custom color & contrast",
        subtitle = "Pick any accent hue and choose Pixel tonal or pure OLED black."
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                color = Color(previewTokens.surfaceContainer),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Trace",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color(previewTokens.onSurface),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            ".",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color(previewTokens.primary),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Surface(
                        color = Color(previewTokens.primaryContainer),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            hexString,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(previewTokens.onPrimaryContainer),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel("Accent hue (${hue.toInt()}°)")
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(seedArgb),
                        activeTrackColor = Color(seedArgb)
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Vibrancy")
                val satPresets = listOf(0.36f to "Pastel", 0.56f to "Balanced", 0.76f to "Vivid")
                val activePreset = satPresets.minByOrNull { kotlin.math.abs(it.first - sat) } ?: satPresets[1]
                ExpressiveSegmentedRow(
                    options = satPresets,
                    selected = activePreset,
                    label = { it.second },
                    onSelect = { sat = it.first }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Surface style")
                ExpressiveSegmentedRow(
                    options = SurfaceStyle.entries,
                    selected = selectedSurface,
                    label = { it.label },
                    onSelect = { selectedSurface = it }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = { onSave(hexString, selectedSurface) },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Apply color") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LayoutAndIconStudioSheet(
    repository: TraceRepository,
    headerStyle: HomeHeaderStyle,
    listDensity: ListDensity,
    shapeStyle: CardShapeStyle,
    matchAppIcon: Boolean,
    activeIconKey: String,
    autoMatchedIconKey: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingIconConfirm by remember { mutableStateOf<Pair<AppIconVariant, Boolean>?>(null) }

    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Layout & app icon",
        subtitle = "Personalize Home cards, list spacing, and your launcher icon accent."
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Home budget card")
                HomeHeaderStyle.entries.forEach { option ->
                    val selected = option == headerStyle
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { scope.launch { repository.setHomeHeaderStyle(option.id) } }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    option.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                TraceVectorIcon(
                                    kind = TraceIconKind.CHECK,
                                    size = 24.dp,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Transaction row spacing")
                ExpressiveSegmentedRow(
                    options = ListDensity.entries,
                    selected = listDensity,
                    label = { it.label },
                    onSelect = { scope.launch { repository.setListDensity(it.id) } }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Card corners")
                ExpressiveSegmentedRow(
                    options = CardShapeStyle.entries,
                    selected = shapeStyle,
                    label = { it.label },
                    onSelect = { scope.launch { repository.setShapeStyle(it.id) } }
                )
            }

            val navConfig = LocalTraceLayout.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Display & font scale")
                ExpressiveSegmentedRow(
                    options = DisplayScaleMode.entries,
                    selected = navConfig.displayScaleMode,
                    label = { it.label },
                    onSelect = { scope.launch { repository.setDisplayScaleMode(it.id) } }
                )
                Text(
                    navConfig.displayScaleMode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Bottom navigation pill")
                ExpressiveSegmentedRow(
                    options = NavBarStyle.entries,
                    selected = navConfig.navBarStyle,
                    label = { it.label },
                    onSelect = { scope.launch { repository.setNavBarStyle(it.id) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Hide navigation pill on scroll",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Fades out while scrolling down and returns when you scroll up",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PixelSwitch(
                        checked = navConfig.navAutoHide,
                        onCheckedChange = { scope.launch { repository.setNavAutoHide(it) } }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Swipe between main screens",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Swipe left/right across Home, Summary, and Profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PixelSwitch(
                        checked = navConfig.swipeTabsEnabled,
                        onCheckedChange = { scope.launch { repository.setSwipeTabsEnabled(it) } }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Touch haptics",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Pixel vibration feedback on tabs, buttons, and switches",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PixelSwitch(
                        checked = navConfig.hapticsEnabled,
                        onCheckedChange = { scope.launch { repository.setHapticsEnabled(it) } }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        SectionLabel("Match app icon to theme")
                        Text(
                            "Changing the launcher icon briefly closes and reopens Trace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PixelSwitch(
                        checked = matchAppIcon,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val target = AppIconManager.variantForKey(autoMatchedIconKey)
                                if (target.key != activeIconKey) {
                                    pendingIconConfirm = target to true
                                } else {
                                    scope.launch { repository.setMatchAppIcon(true) }
                                }
                            } else {
                                scope.launch { repository.setMatchAppIcon(false) }
                            }
                        }
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AppIconManager.variants.chunked(4).forEach { rowVariants ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowVariants.forEach { iconVar ->
                                val selected = activeIconKey == iconVar.key
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            if (iconVar.key == activeIconKey) {
                                                scope.launch {
                                                    repository.setMatchAppIcon(false)
                                                    repository.setManualAppIcon(iconVar.key)
                                                }
                                            } else {
                                                pendingIconConfirm = iconVar to false
                                            }
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color(0xFF1B1B1F)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text(
                                                    "t",
                                                    color = Color(0xFFF4F3EF),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    style = MaterialTheme.typography.headlineSmall
                                                )
                                                Box(
                                                    Modifier
                                                        .padding(bottom = 4.dp, start = 4.dp)
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(iconVar.dotColor)
                                                )
                                            }
                                        }
                                        Text(
                                            iconVar.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    pendingIconConfirm?.let { (targetIcon, enableAutoMatch) ->
        AppIconChangeConfirmSheet(
            targetLabel = targetIcon.label,
            onDismiss = { pendingIconConfirm = null },
            onConfirm = {
                pendingIconConfirm = null
                scope.launch {
                    repository.setMatchAppIcon(enableAutoMatch)
                    if (!enableAutoMatch) {
                        repository.setManualAppIcon(targetIcon.key)
                    }
                    AppIconManager.applyIconKey(context, targetIcon.key)
                }
            }
        )
    }
}

@Composable
internal fun AppIconChangeConfirmSheet(
    targetLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Update home screen icon?",
        subtitle = "Android will briefly close and reopen Trace to switch your launcher icon to $targetLabel. All data stays safe."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            ExpressivePillButton(
                onClick = onConfirm,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
            ) { Text("Update icon") }
        }
    }
}

@Composable
internal fun WidgetStudioSheet(
    repository: TraceRepository,
    widgetTheme: WidgetThemeStyle,
    privacyHide: Boolean,
    paletteKey: String?,
    customHex: String?,
    surfaceStyle: SurfaceStyle,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var useLivePreviewData by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<WidgetDataSnapshot?>(null) }

    LaunchedEffect(widgetTheme, privacyHide, paletteKey, customHex, surfaceStyle, useLivePreviewData) {
        snapshot = withContext(Dispatchers.IO) {
            if (useLivePreviewData) TraceWidgetRenderer.loadSnapshot(context)
            else TraceWidgetRenderer.loadSamplePreviewSnapshot(context)
        }
    }

    fun pinWidget(kind: TraceWidgetKind) {
        val cls = when (kind) {
            TraceWidgetKind.PULSE -> TraceWidgetProvider::class.java
            TraceWidgetKind.LEDGER -> TraceActivityWidgetProvider::class.java
            TraceWidgetKind.INSIGHTS -> TraceInsightsWidgetProvider::class.java
            TraceWidgetKind.COOKIE -> TraceCookieWidgetProvider::class.java
            TraceWidgetKind.SPARK -> TraceSparkWidgetProvider::class.java
            TraceWidgetKind.QUICK -> TraceQuickWidgetProvider::class.java
        }
        val mgr = AppWidgetManager.getInstance(context)
        if (mgr.isRequestPinAppWidgetSupported) {
            val ok = runCatching {
                mgr.requestPinAppWidget(ComponentName(context, cls), null, null)
            }.getOrDefault(false)
            if (!ok) {
                Toast.makeText(context, "Long-press your Home Screen → Widgets → Trace", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(context, "Long-press your Home Screen → Widgets → Trace", Toast.LENGTH_LONG).show()
        }
    }

    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Home screen widgets",
        subtitle = "6 resizable 4K widgets. Long-press any widget on Home to resize."
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Widget card look")
                WidgetThemeStyle.entries.chunked(2).forEach { rowOptions ->
                    ExpressiveSegmentedRow(
                        options = rowOptions,
                        selected = widgetTheme,
                        label = { it.label },
                        onSelect = { scope.launch { repository.setWidgetTheme(it.id) } }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Hide ₹ amounts on Home Screen",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "Masks totals as ₹•••• so amounts stay private",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PixelSwitch(
                    checked = privacyHide,
                    onCheckedChange = { scope.launch { repository.setWidgetPrivacyHide(it) } }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Preview with my data",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "Off shows sample data · pinned widgets always show your ledger",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PixelSwitch(
                    checked = useLivePreviewData,
                    onCheckedChange = { useLivePreviewData = it }
                )
            }

            val snap = snapshot
            if (snap == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveMorphingLoader(size = 40.dp)
                }
            } else {
                TraceWidgetKind.entries.forEach { kind ->
                    val (previewW, previewH) = when (kind) {
                        TraceWidgetKind.PULSE -> 320f to 150f
                        TraceWidgetKind.LEDGER -> 320f to 190f
                        TraceWidgetKind.INSIGHTS -> 320f to 165f
                        TraceWidgetKind.COOKIE -> 168f to 168f
                        TraceWidgetKind.SPARK -> 320f to 165f
                        TraceWidgetKind.QUICK -> 320f to 165f
                    }
                    val previewBmp = remember(snap, kind) {
                        TraceWidgetRenderer.renderBitmap(context, kind, snap, previewW, previewH)
                            .asImageBitmap()
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(kind.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Resizable · ${kind.sizeHint}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ExpressiveTonalPillButton(
                                    onClick = { pinWidget(kind) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text("Pin widget")
                                }
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = previewBmp,
                                    contentDescription = kind.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = if (kind == TraceWidgetKind.COOKIE) {
                                        Modifier.size(168.dp)
                                    } else {
                                        Modifier.fillMaxWidth()
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
