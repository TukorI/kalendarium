package com.example.ui

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.domain.CalDate
import com.example.notifications.EventReminderReceiver
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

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
    const val ACTION_MIDNIGHT_REFRESH = "de.kalendarium.app.ACTION_MIDNIGHT_REFRESH"
    private const val MIDNIGHT_REQUEST_CODE = 0x4B414C01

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
     * Computes the epoch timestamp for 00:00:05 local time on the next calendar day.
     */
    fun nextMidnightTriggerMillis(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = GregorianCalendar(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Schedules an inexact Doze-friendly midnight alarm (no SCHEDULE_EXACT_ALARM needed)
     * so both the dynamic launcher icon and home-screen widgets refresh on day rollover
     * even when OEM battery savers delay ACTION_DATE_CHANGED.
     */
    fun scheduleMidnightRefresh(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, EventReminderReceiver::class.java).apply {
            action = ACTION_MIDNIGHT_REFRESH
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            MIDNIGHT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = nextMidnightTriggerMillis(System.currentTimeMillis())
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi)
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

        val desiredEnabledOk = runCatching {
            val desiredState = pm.getComponentEnabledSetting(desiredComponent)
            val isDesiredAlreadyEnabled = when (desiredState) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> desiredClass == DEFAULT_ALIAS_CLASS
                else -> false
            }
            if (!isDesiredAlreadyEnabled) {
                pm.setComponentEnabledSetting(
                    desiredComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            true
        }.getOrDefault(false)

        if (!desiredEnabledOk) return

        // 2. Disable any other currently-enabled alias.
        for (aliasClass in allAliasClasses()) {
            if (aliasClass == desiredClass) continue
            runCatching {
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
