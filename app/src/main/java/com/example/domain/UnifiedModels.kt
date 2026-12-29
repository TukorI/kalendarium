package com.example.domain

enum class CalendarSource {
    LOCAL,
    CALDAV_DIRECT,
    SYSTEM_DAVX5
}

data class UnifiedCalendar(
    val id: String,
    val name: String,
    val accountLabel: String?,
    val colorHex: Long,
    val isVisible: Boolean,
    val isReadOnly: Boolean,
    val source: CalendarSource,
    val localCalendarId: Long? = null,
    val calDavAccountId: Long? = null,
    val systemCalendarId: Long? = null
)

data class UnifiedEvent(
    val id: String,
    val unifiedCalendarId: String,
    val uid: String,
    val title: String,
    val location: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val recurrenceRule: String,
    val pendingSyncAction: String,
    val source: CalendarSource,
    val localEventId: Long? = null,
    val systemEventId: Long? = null,
    val isReadOnly: Boolean = false
)

data class UnifiedOccurrence(
    val event: UnifiedEvent,
    val occurrenceDate: CalDate,
    val startMillis: Long,
    val endMillis: Long,
    val calendarColorHex: Long,
    val calendarName: String
)
