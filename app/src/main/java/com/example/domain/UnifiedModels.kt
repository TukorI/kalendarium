package com.example.domain

enum class CalendarSource {
    LOCAL,
    CALDAV_DIRECT,
    SYSTEM_DAVX5,
    HOLIDAY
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
    val isReadOnly: Boolean = false,
    val reminderMinutes: Int? = null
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

fun UnifiedEvent.birthYear(): Int? {
    val explicitRegex = Regex("""(?i)(?:geburtsjahr|geboren|geb\.?|born)\s*[:.]?\s*(19\d{2}|20\d{2})\b""")
    explicitRegex.find(description)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
    explicitRegex.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
    val yearRegex = Regex("""\b(?:19\d{2}|20\d{2})\b""")
    return yearRegex.find(description)?.value?.toIntOrNull()
        ?: yearRegex.find(title)?.value?.toIntOrNull()
}

fun UnifiedOccurrence.formatDisplayTitle(): String {
    if (!event.isBirthday()) return event.title
    val year = event.birthYear()
    val en = CalDate.isEnglishLocale()
    val cleanName = event.title
        .replace(Regex("""\s*\(?\b(?:geburtstag|birthday)\b\)?\s*""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""\s*\(\s*geb\.?\s*\d{4}\s*\)""", RegexOption.IGNORE_CASE), " ")
        .trim()
        .ifBlank { if (en) "Birthday" else "Geburtstag" }
    val age = if (year != null) occurrenceDate.year - year else null
    return if (age != null && age in 1..130) {
        if (en) "🎂 $cleanName (${ordinalEn(age)} Birthday)"
        else "🎂 $cleanName ($age. Geburtstag)"
    } else {
        "🎂 $cleanName"
    }
}

private fun ordinalEn(n: Int): String {
    val mod100 = n % 100
    if (mod100 in 11..13) return "${n}th"
    return when (n % 10) {
        1 -> "${n}st"
        2 -> "${n}nd"
        3 -> "${n}rd"
        else -> "${n}th"
    }
}
