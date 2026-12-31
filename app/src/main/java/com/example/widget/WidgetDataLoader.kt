package com.example.widget

import android.content.Context
import com.example.data.CalendarRepository
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.system.SystemCalendarDataSource
import com.example.domain.CalDate
import com.example.domain.CalendarSource
import com.example.domain.EventRecurrenceExpander
import com.example.domain.HolidayProvider
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object WidgetDataLoader {

    suspend fun loadUpcomingOccurrences(context: Context, daysAhead: Int = 14): List<UnifiedOccurrence> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val prefs = PreferencesRepository(appContext).getPreferencesOnce()
            val repo = CalendarRepository(AppDatabase.getInstance(appContext).calendarDao())
            val sysSource = SystemCalendarDataSource(appContext)

            val today = CalDate.today()
            val rangeEnd = today.plusDays(daysAhead)

            val roomCals = repo.getAllCalendarsOnce()
            val roomCalLookup = roomCals.associate { cal ->
                "room_${cal.id}" to UnifiedCalendar(
                    id = "room_${cal.id}",
                    name = cal.name,
                    accountLabel = null,
                    colorHex = cal.colorHex,
                    isVisible = cal.isVisible,
                    isReadOnly = cal.isReadOnly,
                    source = if (cal.accountId != null) CalendarSource.CALDAV_DIRECT else CalendarSource.LOCAL,
                    localCalendarId = cal.id
                )
            }
            val roomEvents = repo.getVisibleEventsOnce().map { ev ->
                UnifiedEvent(
                    id = "room_${ev.id}",
                    unifiedCalendarId = "room_${ev.calendarId}",
                    uid = ev.uid,
                    title = ev.title,
                    location = ev.location,
                    description = ev.description,
                    startMillis = ev.startMillis,
                    endMillis = ev.endMillis,
                    isAllDay = ev.isAllDay,
                    recurrenceRule = ev.recurrenceRule,
                    exDates = ev.exDates,
                    pendingSyncAction = ev.pendingSyncAction,
                    source = roomCalLookup["room_${ev.calendarId}"]?.source ?: CalendarSource.LOCAL,
                    localEventId = ev.id,
                    isReadOnly = roomCalLookup["room_${ev.calendarId}"]?.isReadOnly ?: false,
                    reminderMinutes = ev.reminderMinutes
                )
            }
            val roomOccs = EventRecurrenceExpander.expandUnifiedForRange(
                events = roomEvents,
                calendarLookup = roomCalLookup,
                rangeStart = today,
                rangeEnd = rangeEnd
            )

            val sysOccs = runCatching {
                val sysCals = sysSource.getSystemCalendars(prefs.hiddenSystemCalendarIds)
                val sysEvents = sysSource.getSystemEvents(sysCals).associateBy { it.systemEventId ?: -1L }
                sysSource.getSystemOccurrencesForRange(sysCals, sysEvents, today, rangeEnd)
            }.getOrDefault(emptyList())

            val holidayOccs = if (prefs.holidaysVisible) {
                HolidayProvider.occurrencesForRange(
                    region = prefs.holidayRegion,
                    rangeStart = today,
                    rangeEnd = rangeEnd
                )
            } else {
                emptyList()
            }

            val now = System.currentTimeMillis()
            (roomOccs + sysOccs + holidayOccs)
                .filter { occ ->
                    occ.occurrenceDate > today || occ.event.isAllDay || occ.endMillis >= now
                }
                .sortedWith(
                    compareBy<UnifiedOccurrence> { it.occurrenceDate }
                        .thenBy { !it.event.isAllDay }
                        .thenBy { it.startMillis }
                        .thenBy { it.event.title.lowercase() }
                )
        }
}
