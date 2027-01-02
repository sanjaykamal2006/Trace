package com.jason.trace

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.jason.trace.core.CardShapeStyle
import com.jason.trace.core.DisplayScaleMode
import com.jason.trace.core.HomeHeaderStyle
import com.jason.trace.core.ListDensity
import com.jason.trace.core.NavBarStyle
import com.jason.trace.core.RowBadgeStyle
import com.jason.trace.core.SurfaceStyle
import com.jason.trace.core.TraceLayoutConfig
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import com.jason.trace.ui.TraceApp
import com.jason.trace.ui.TracePalette
import com.jason.trace.ui.TraceTheme

class MainActivity : ComponentActivity() {
    private val pendingRoute = mutableStateOf<String?>(null)
    private val pendingCategory = mutableStateOf<String?>(null)
    private val pendingSharedImageUri = mutableStateOf<String?>(null)

    private fun consumeIntentExtras(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_PRESELECT_CATEGORY)?.let { pendingCategory.value = it }
        intent.getStringExtra(EXTRA_OPEN_ROUTE)?.let { pendingRoute.value = it }
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val streamUri = if (android.os.Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (streamUri != null) {
                pendingSharedImageUri.value = streamUri.toString()
                pendingRoute.value = ROUTE_SCAN_RECEIPT
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntentExtras(intent)
        val repository = TraceRepository(TraceDatabase.create(applicationContext).dao(), applicationContext)
        setContent {
            val themeMode by repository
                .observeSetting(TraceDatabase.KEY_THEME_MODE)
                .collectAsState(initial = null)
            val dynamicPref by repository
                .observeSetting(TraceDatabase.KEY_DYNAMIC_COLOR)
                .collectAsState(initial = null)
            val palettePref by repository
                .observeSetting(TraceDatabase.KEY_COLOR_PALETTE)
                .collectAsState(initial = null)
            val customAccentPref by repository
                .observeSetting(TraceDatabase.KEY_CUSTOM_ACCENT_HEX)
                .collectAsState(initial = null)
            val surfaceStylePref by repository
                .observeSetting(TraceDatabase.KEY_SURFACE_STYLE)
                .collectAsState(initial = null)
            val headerStylePref by repository
                .observeSetting(TraceDatabase.KEY_HOME_HEADER_STYLE)
                .collectAsState(initial = null)
            val densityPref by repository
                .observeSetting(TraceDatabase.KEY_LIST_DENSITY)
                .collectAsState(initial = null)
            val shapeStylePref by repository
                .observeSetting(TraceDatabase.KEY_SHAPE_STYLE)
                .collectAsState(initial = null)
            val navBarStylePref by repository
                .observeSetting(TraceDatabase.KEY_NAV_BAR_STYLE)
                .collectAsState(initial = null)
            val navAutoHidePref by repository
                .observeSetting(TraceDatabase.KEY_NAV_AUTO_HIDE)
                .collectAsState(initial = null)
            val swipeTabsPref by repository
                .observeSetting(TraceDatabase.KEY_SWIPE_TABS_ENABLED)
                .collectAsState(initial = null)
            val hapticsPref by repository
                .observeSetting(TraceDatabase.KEY_HAPTICS_ENABLED)
                .collectAsState(initial = null)
            val displayScalePref by repository
                .observeSetting(TraceDatabase.KEY_DISPLAY_SCALE_MODE)
                .collectAsState(initial = null)
            val rowBadgePref by repository
                .observeSetting(TraceDatabase.KEY_ROW_BADGE_STYLE)
                .collectAsState(initial = null)
            val appLock by repository
                .observeSetting(TraceDatabase.KEY_APP_LOCK)
                .collectAsState(initial = null)

            val dark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val dynamicColor = dynamicPref != "false"
            val useCustom = palettePref == "custom" && !customAccentPref.isNullOrBlank()
            val palette = TracePalette.fromId(palettePref)
            val surfaceStyle = SurfaceStyle.fromId(surfaceStylePref)
            val layoutConfig = TraceLayoutConfig(
                headerStyle = HomeHeaderStyle.fromId(headerStylePref),
                listDensity = ListDensity.fromId(densityPref),
                shapeStyle = CardShapeStyle.fromId(shapeStylePref),
                navBarStyle = NavBarStyle.fromId(navBarStylePref),
                navAutoHide = navAutoHidePref != "false",
                swipeTabsEnabled = swipeTabsPref != "false",
                hapticsEnabled = hapticsPref != "false",
                displayScaleMode = DisplayScaleMode.fromId(displayScalePref),
                rowBadgeStyle = RowBadgeStyle.fromId(rowBadgePref)
            )
            SideEffect {
                if (appLock == "true") {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                enableEdgeToEdge(
                    statusBarStyle = if (dark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
            }
            TraceTheme(
                darkTheme = dark,
                dynamicColor = dynamicColor && !useCustom,
                palette = palette,
                customSeedHex = if (useCustom) customAccentPref else null,
                surfaceStyle = surfaceStyle,
                layoutConfig = layoutConfig
            ) {
                TraceApp(
                    repository = repository,
                    externalRoute = pendingRoute.value,
                    externalCategory = pendingCategory.value,
                    externalImageUri = pendingSharedImageUri.value,
                    onConsumeExternalRoute = {
                        pendingRoute.value = null
                        pendingCategory.value = null
                        pendingSharedImageUri.value = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntentExtras(intent)
    }

    companion object {
        const val EXTRA_OPEN_ROUTE = "extra_open_route"
        const val EXTRA_PRESELECT_CATEGORY = "extra_preselect_category"
        const val ROUTE_ADD_EXPENSE = "add_expense"
        const val ROUTE_SCAN_RECEIPT = "scan_receipt"
        const val ROUTE_SUMMARY = "summary"
        const val ROUTE_SPLITS = "splits"
    }
}
