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

fun UnifiedEvent.isBirthday(): Boolean =
    title.contains("geburtstag", ignoreCase = true) ||
    title.contains("birthday", ignoreCase = true) ||
    description.contains("geburtsjahr", ignoreCase = true) ||
    description.contains("geboren", ignoreCase = true) ||
    unifiedCalendarId.contains("geburtstag", ignoreCase = true)

fun UnifiedEvent.birthYear(): Int? =
    Regex("""\b(?:19\d{2}|20\d{2})\b""").find(description)?.value?.toIntOrNull()
        ?: Regex("""\b(?:19\d{2}|20\d{2})\b""").find(title)?.value?.toIntOrNull()

fun UnifiedOccurrence.formatDisplayTitle(): String {
    if (!event.isBirthday()) return event.title
    val year = event.birthYear()
    val cleanName = event.title
        .replace(Regex("""\s*\(?\b(?:geburtstag|birthday)\b\)?\s*""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""\s*\(\s*geb\.?\s*\d{4}\s*\)""", RegexOption.IGNORE_CASE), " ")
        .trim()
        .ifBlank { "Geburtstag" }
    return if (year != null && occurrenceDate.year >= year) {
        val age = occurrenceDate.year - year
        "🎂 $cleanName ($age. Geburtstag)"
    } else {
        "🎂 $cleanName"
    }
}
