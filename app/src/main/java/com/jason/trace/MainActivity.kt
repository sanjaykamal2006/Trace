package com.jason.trace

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
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import com.jason.trace.ui.TraceApp
import com.jason.trace.ui.TracePalette
import com.jason.trace.ui.TraceTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = TraceRepository(TraceDatabase.create(applicationContext).dao(), applicationContext)
        setContent {
            // Theme choice from About: system (default) / light / dark + 5 color palettes.
            val themeMode by repository
                .observeSetting(TraceDatabase.KEY_THEME_MODE)
                .collectAsState(initial = null)
            val dynamicPref by repository
                .observeSetting(TraceDatabase.KEY_DYNAMIC_COLOR)
                .collectAsState(initial = null)
            val palettePref by repository
                .observeSetting(TraceDatabase.KEY_COLOR_PALETTE)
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
            val palette = TracePalette.fromId(palettePref)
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
            TraceTheme(darkTheme = dark, dynamicColor = dynamicColor, palette = palette) {
                TraceApp(repository)
            }
        }
    }
}
