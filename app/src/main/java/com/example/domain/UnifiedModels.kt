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
    val exDates: String = "",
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

private val EXPLICIT_BIRTH_YEAR_REGEX =
    Regex("""(?i)(?:geburtsjahr|geboren|geb\.?|born)\s*[:.]?\s*(19\d{2}|20\d{2})\b""")
private val PARTY_OR_EVENT_WORD_REGEX =
    Regex("""(?i)\b(?:feier|party|fete|essen|dinner|brunch|kaffee|kuchen|grillen|geschenk\w*|einladung|besuch|torte|umtrunk|gutschein)\b""")
private val EXPLICIT_BIRTHDAY_KEYWORD_REGEX =
    Regex("""(?i)\b(?:geburtstag|birthday|bday)\b""")

fun UnifiedEvent.isBirthday(calendarName: String? = null): Boolean {
    if (!isAllDay) return false
    if (EXPLICIT_BIRTH_YEAR_REGEX.containsMatchIn(description) ||
        EXPLICIT_BIRTH_YEAR_REGEX.containsMatchIn(title)
    ) {
        return true
    }
    val calIsBirthday = calendarName != null && (
        calendarName.contains("geburtstag", ignoreCase = true) ||
            calendarName.contains("birthday", ignoreCase = true)
        )
    if (calIsBirthday) return true

    // Standalone all-day birthday entry (exclude timed parties, dinners, gift shopping, etc.)
    return EXPLICIT_BIRTHDAY_KEYWORD_REGEX.containsMatchIn(title) &&
        !PARTY_OR_EVENT_WORD_REGEX.containsMatchIn(title)
}

fun UnifiedEvent.birthYear(): Int? {
    EXPLICIT_BIRTH_YEAR_REGEX.find(description)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
    EXPLICIT_BIRTH_YEAR_REGEX.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
    return null
}

fun UnifiedOccurrence.formatDisplayTitle(): String {
    if (!event.isBirthday(calendarName)) return event.title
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
