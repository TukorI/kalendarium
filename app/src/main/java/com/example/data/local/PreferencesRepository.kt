package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.CalDate
import com.example.domain.HolidayRegion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kalender_prefs")

enum class ThemePreference(val labelDe: String, val labelEn: String) {
    DARK("Immer Dunkel", "Always Dark"),
    SYSTEM("System", "System"),
    LIGHT("Hell", "Light");

    fun localizedLabel(): String = if (CalDate.isEnglishLocale()) labelEn else labelDe
}

data class UserPreferences(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val firstDayMonday: Boolean = true,
    val showWeekNumbers: Boolean = true,
    val defaultDurationMinutes: Int = 60,
    val defaultReminderMinutes: Int? = null,
    val monthSplitMode: Boolean = true,
    val hiddenSystemCalendarIds: Set<Long> = emptySet(),
    val holidayRegion: HolidayRegion = HolidayRegion.NONE,
    val holidaysVisible: Boolean = true,
    val calDavSyncIntervalHours: Int = 0,
    val dynamicAppIcon: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val FIRST_DAY_MONDAY = booleanPreferencesKey("first_day_monday")
        val SHOW_WEEK_NUMBERS = booleanPreferencesKey("show_week_numbers")
        val DEFAULT_DURATION = intPreferencesKey("default_duration_minutes")
        val DEFAULT_REMINDER = intPreferencesKey("default_reminder_minutes")
        val MONTH_SPLIT_MODE = booleanPreferencesKey("month_split_mode")
        val HIDDEN_SYS_CALS = stringSetPreferencesKey("hidden_system_calendar_ids")
        val HOLIDAY_REGION = stringPreferencesKey("holiday_region")
        val HOLIDAYS_VISIBLE = booleanPreferencesKey("holidays_visible")
        val CALDAV_SYNC_INTERVAL_HOURS = intPreferencesKey("caldav_sync_interval_hours")
        val DYNAMIC_APP_ICON = booleanPreferencesKey("dynamic_app_icon")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME]?.let { name ->
            ThemePreference.entries.firstOrNull { it.name == name }
        } ?: ThemePreference.DARK
        val hiddenIds = prefs[Keys.HIDDEN_SYS_CALS]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
        val holidayRegion = prefs[Keys.HOLIDAY_REGION]?.let { name ->
            HolidayRegion.entries.firstOrNull { it.name == name }
        } ?: HolidayRegion.NONE
        UserPreferences(
            themePreference = theme,
            firstDayMonday = prefs[Keys.FIRST_DAY_MONDAY] ?: true,
            showWeekNumbers = prefs[Keys.SHOW_WEEK_NUMBERS] ?: true,
            defaultDurationMinutes = prefs[Keys.DEFAULT_DURATION] ?: 60,
            defaultReminderMinutes = prefs[Keys.DEFAULT_REMINDER]?.takeIf { it >= 0 },
            monthSplitMode = prefs[Keys.MONTH_SPLIT_MODE] ?: true,
            hiddenSystemCalendarIds = hiddenIds,
            holidayRegion = holidayRegion,
            holidaysVisible = prefs[Keys.HOLIDAYS_VISIBLE] ?: true,
            calDavSyncIntervalHours = prefs[Keys.CALDAV_SYNC_INTERVAL_HOURS] ?: 0,
            dynamicAppIcon = prefs[Keys.DYNAMIC_APP_ICON] ?: true
        )
    }

    suspend fun getPreferencesOnce(): UserPreferences = preferences.first()

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setFirstDayMonday(monday: Boolean) {
        context.dataStore.edit { it[Keys.FIRST_DAY_MONDAY] = monday }
    }

    suspend fun setShowWeekNumbers(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_WEEK_NUMBERS] = show }
    }

    suspend fun setDefaultDurationMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_DURATION] = minutes }
    }

    suspend fun setDefaultReminderMinutes(minutes: Int?) {
        context.dataStore.edit { prefs ->
            if (minutes == null || minutes < 0) {
                prefs.remove(Keys.DEFAULT_REMINDER)
            } else {
                prefs[Keys.DEFAULT_REMINDER] = minutes
            }
        }
    }

    suspend fun setMonthSplitMode(split: Boolean) {
        context.dataStore.edit { it[Keys.MONTH_SPLIT_MODE] = split }
    }

    suspend fun setSystemCalendarVisibility(systemCalendarId: Long, visible: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_SYS_CALS].orEmpty().toMutableSet()
            val key = systemCalendarId.toString()
            if (visible) current.remove(key) else current.add(key)
            prefs[Keys.HIDDEN_SYS_CALS] = current
        }
    }

    suspend fun setHolidayRegion(region: HolidayRegion) {
        context.dataStore.edit {
            it[Keys.HOLIDAY_REGION] = region.name
            it[Keys.HOLIDAYS_VISIBLE] = true
        }
    }

    suspend fun setHolidaysVisible(visible: Boolean) {
        context.dataStore.edit { it[Keys.HOLIDAYS_VISIBLE] = visible }
    }

    suspend fun setCalDavSyncIntervalHours(hours: Int) {
        context.dataStore.edit { it[Keys.CALDAV_SYNC_INTERVAL_HOURS] = hours.coerceAtLeast(0) }
    }

    suspend fun setDynamicAppIcon(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_APP_ICON] = enabled }
    }

    suspend fun applyBackupPreferences(restored: UserPreferences) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME] = restored.themePreference.name
            prefs[Keys.FIRST_DAY_MONDAY] = restored.firstDayMonday
            prefs[Keys.SHOW_WEEK_NUMBERS] = restored.showWeekNumbers
            prefs[Keys.DEFAULT_DURATION] = restored.defaultDurationMinutes
            val rem = restored.defaultReminderMinutes
            if (rem == null || rem < 0) {
                prefs.remove(Keys.DEFAULT_REMINDER)
            } else {
                prefs[Keys.DEFAULT_REMINDER] = rem
            }
            prefs[Keys.MONTH_SPLIT_MODE] = restored.monthSplitMode
            prefs[Keys.HOLIDAY_REGION] = restored.holidayRegion.name
            prefs[Keys.HOLIDAYS_VISIBLE] = restored.holidaysVisible
            prefs[Keys.CALDAV_SYNC_INTERVAL_HOURS] = restored.calDavSyncIntervalHours.coerceAtLeast(0)
            prefs[Keys.DYNAMIC_APP_ICON] = restored.dynamicAppIcon
        }
    }
}
