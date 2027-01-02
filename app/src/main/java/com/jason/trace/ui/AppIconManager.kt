package com.jason.trace.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import com.jason.trace.R
import com.jason.trace.core.SeedColorEngine

data class AppIconVariant(
    val key: String,
    val label: String,
    val aliasClassName: String,
    val iconResId: Int,
    val dotColor: Color
)

object AppIconManager {

    val variants: List<AppIconVariant> = listOf(
        AppIconVariant("lime", "Lime", "com.jason.trace.LauncherLime", R.mipmap.ic_launcher_lime, Color(0xFF9FE870)),
        AppIconVariant("ocean", "Ocean", "com.jason.trace.LauncherOcean", R.mipmap.ic_launcher_ocean, Color(0xFFA8C7FA)),
        AppIconVariant("iris", "Iris", "com.jason.trace.LauncherIris", R.mipmap.ic_launcher_iris, Color(0xFFCFBCFF)),
        AppIconVariant("terracotta", "Clay", "com.jason.trace.LauncherClay", R.mipmap.ic_launcher_clay, Color(0xFFFFB596)),
        AppIconVariant("teal", "Teal", "com.jason.trace.LauncherTeal", R.mipmap.ic_launcher_teal, Color(0xFF7AD8C5)),
        AppIconVariant("amber", "Amber", "com.jason.trace.LauncherAmber", R.mipmap.ic_launcher_amber, Color(0xFFFFB951)),
        AppIconVariant("rose", "Rose", "com.jason.trace.LauncherRose", R.mipmap.ic_launcher_rose, Color(0xFFFFB1C8)),
        AppIconVariant("slate", "Slate", "com.jason.trace.LauncherSlate", R.mipmap.ic_launcher_slate, Color(0xFFC4CCD8))
    )

    fun variantForKey(key: String?): AppIconVariant =
        variants.firstOrNull { it.key == key } ?: variants.first()

    /**
     * Resolves which launcher icon alias should be active given the user's
     * auto-match preference, active palette, and optional custom seed hex.
     */
    fun resolveKey(
        matchTheme: Boolean,
        manualKey: String?,
        paletteId: String?,
        customHex: String?,
        dynamicColorEnabled: Boolean
    ): String {
        if (!matchTheme) return variantForKey(manualKey).key
        if (paletteId == "custom" && !customHex.isNullOrBlank()) {
            return SeedColorEngine.closestLauncherKey(customHex)
        }
        if (dynamicColorEnabled) {
            return variantForKey(manualKey).key
        }
        return variantForKey(paletteId).key
    }

    fun applyIconKey(context: Context, key: String): Boolean {
        val target = variantForKey(key)
        val pm = context.packageManager
        val pkg = context.packageName
        val targetComp = ComponentName(pkg, target.aliasClassName)
        if (pm.getComponentEnabledSetting(targetComp) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            val allOthersDisabled = variants.filter { it.key != target.key }.all { other ->
                pm.getComponentEnabledSetting(ComponentName(pkg, other.aliasClassName)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (allOthersDisabled) return false
        }
        // Enable target BEFORE disabling current alias so the launcher entry never disappears.
        pm.setComponentEnabledSetting(
            targetComp,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        for (other in variants) {
            if (other.key == target.key) continue
            pm.setComponentEnabledSetting(
                ComponentName(pkg, other.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        return true
    }
}
