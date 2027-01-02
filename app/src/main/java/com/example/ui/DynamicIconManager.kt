package com.example.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.domain.CalDate
import java.util.Locale

/**
 * Switches between the static Kalendarium logo alias and 31 dynamic day-of-month
 * adaptive icon aliases (1..31) using PackageManager.DONT_KILL_APP.
 *
 * Always enables the target alias BEFORE disabling previous aliases so the app
 * never disappears from the launcher even if the process is interrupted mid-switch.
 */
object DynamicIconManager {

    private const val ALIAS_PACKAGE = "com.example"
    const val DEFAULT_ALIAS_CLASS = "$ALIAS_PACKAGE.LauncherAliasDefault"

    fun dayAliasClass(dayOfMonth: Int): String {
        val clamped = dayOfMonth.coerceIn(1, 31)
        return String.format(Locale.US, "%s.LauncherAliasDay%02d", ALIAS_PACKAGE, clamped)
    }

    fun targetAliasClass(dynamicEnabled: Boolean, dayOfMonth: Int = CalDate.today().day): String {
        return if (dynamicEnabled) dayAliasClass(dayOfMonth) else DEFAULT_ALIAS_CLASS
    }

    fun allAliasClasses(): List<String> = buildList(32) {
        add(DEFAULT_ALIAS_CLASS)
        for (day in 1..31) {
            add(dayAliasClass(day))
        }
    }

    /**
     * Ensures exactly [targetAliasClass] is enabled in Android's PackageManager.
     * No-op when the desired alias is already the sole active launcher component.
     */
    fun syncIcon(
        context: Context,
        dynamicEnabled: Boolean,
        dayOfMonth: Int = CalDate.today().day
    ) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkgName = appContext.packageName
        val desiredClass = targetAliasClass(dynamicEnabled, dayOfMonth)
        val desiredComponent = ComponentName(pkgName, desiredClass)

        runCatching {
            val desiredState = pm.getComponentEnabledSetting(desiredComponent)
            val isDesiredAlreadyEnabled = when (desiredState) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> desiredClass == DEFAULT_ALIAS_CLASS
                else -> false
            }

            // 1. Enable desired alias first so the launcher icon never vanishes.
            if (!isDesiredAlreadyEnabled) {
                pm.setComponentEnabledSetting(
                    desiredComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }

            // 2. Disable any other currently-enabled alias.
            for (aliasClass in allAliasClasses()) {
                if (aliasClass == desiredClass) continue
                val comp = ComponentName(pkgName, aliasClass)
                val state = pm.getComponentEnabledSetting(comp)
                val isCurrentlyEnabled = when (state) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> aliasClass == DEFAULT_ALIAS_CLASS
                    else -> false
                }
                if (isCurrentlyEnabled) {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }
}
