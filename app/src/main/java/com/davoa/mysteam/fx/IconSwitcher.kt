package com.davoa.mysteam.fx

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.davoa.mysteam.data.AppLog
import com.davoa.mysteam.ui.theme.AppThemeId

/** Switches the launcher icon by enabling one activity-alias and disabling the rest. */
object IconSwitcher {
    private val ALIASES = listOf("Default", "Terminal", "Synthwave", "Pixel", "Glass", "Comic", "Cyber", "Winter")

    fun aliasFor(theme: AppThemeId): String = when (theme) {
        AppThemeId.TERMINAL -> "Terminal"
        AppThemeId.SYNTHWAVE -> "Synthwave"
        AppThemeId.PIXEL -> "Pixel"
        AppThemeId.GLASS -> "Glass"
        AppThemeId.COMIC -> "Comic"
        AppThemeId.CYBER -> "Cyber"
        AppThemeId.WINTER -> "Winter"
        else -> "Default"
    }

    fun apply(context: Context, alias: String) {
        val pm = context.packageManager
        val pkg = context.packageName
        runCatching {
            val current = ALIASES.firstOrNull {
                pm.getComponentEnabledSetting(ComponentName(pkg, "$pkg.Launcher$it")).let { s ->
                    s == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                        (s == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && it == "Default")
                }
            }
            if (current == alias) return
            // Enable the new one first so the app never has zero launcher icons
            pm.setComponentEnabledSetting(
                ComponentName(pkg, "$pkg.Launcher$alias"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            ALIASES.filter { it != alias }.forEach {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, "$pkg.Launcher$it"),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }.onFailure { AppLog.error("IconSwitcher", it) }
    }
}
