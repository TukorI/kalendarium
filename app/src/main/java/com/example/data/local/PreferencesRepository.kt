package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kalender_prefs")

enum class ThemePreference(val labelDe: String) {
    DARK("Immer Dunkel"),
    SYSTEM("System"),
    LIGHT("Hell")
}

data class UserPreferences(
    val themePreference: ThemePreference = ThemePreference.DARK,
    val firstDayMonday: Boolean = true,
    val showWeekNumbers: Boolean = true,
    val defaultDurationMinutes: Int = 60,
    val monthSplitMode: Boolean = true,
    val hiddenSystemCalendarIds: Set<Long> = emptySet()
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val FIRST_DAY_MONDAY = booleanPreferencesKey("first_day_monday")
        val SHOW_WEEK_NUMBERS = booleanPreferencesKey("show_week_numbers")
        val DEFAULT_DURATION = intPreferencesKey("default_duration_minutes")
        val MONTH_SPLIT_MODE = booleanPreferencesKey("month_split_mode")
        val HIDDEN_SYS_CALS = stringSetPreferencesKey("hidden_system_calendar_ids")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME]?.let { name ->
            ThemePreference.entries.firstOrNull { it.name == name }
        } ?: ThemePreference.DARK
        val hiddenIds = prefs[Keys.HIDDEN_SYS_CALS]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
        UserPreferences(
            themePreference = theme,
            firstDayMonday = prefs[Keys.FIRST_DAY_MONDAY] ?: true,
            showWeekNumbers = prefs[Keys.SHOW_WEEK_NUMBERS] ?: true,
            defaultDurationMinutes = prefs[Keys.DEFAULT_DURATION] ?: 60,
            monthSplitMode = prefs[Keys.MONTH_SPLIT_MODE] ?: true,
            hiddenSystemCalendarIds = hiddenIds
        )
    }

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
}
