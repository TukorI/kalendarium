package com.example.domain

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin / GregorianCalendar date & time primitives compatible with API 24+
 * without requiring core library desugaring.
 */
data class CalDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<CalDate> {

    override fun compareTo(other: CalDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toCalendar(hour: Int = 0, minute: Int = 0, timeZone: TimeZone = TimeZone.getDefault()): Calendar {
        return GregorianCalendar(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun toEpochMillis(hour: Int = 0, minute: Int = 0, timeZone: TimeZone = TimeZone.getDefault()): Long =
        toCalendar(hour, minute, timeZone).timeInMillis

    fun plusDays(days: Int): CalDate {
        val cal = GregorianCalendar().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            add(Calendar.DAY_OF_MONTH, days)
        }
        return CalDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun plusMonths(months: Int): CalDate {
        val cal = GregorianCalendar().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, months)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return CalDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            day.coerceAtMost(maxDay)
        )
    }

    fun plusYears(years: Int): CalDate = plusMonths(years * 12)

    /** Number of calendar days between this date and other date (positive if other > this) */
    fun daysUntil(other: CalDate): Int =
        ((other.toEpochMillis(12, 0, TimeZone.getTimeZone("UTC")) -
            toEpochMillis(12, 0, TimeZone.getTimeZone("UTC"))) / 86_400_000L).toInt()

    /** ISO-8601 day of week: 1 = Monday .. 7 = Sunday */
    fun dayOfWeekIso(): Int {
        val cal = toCalendar()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return if (dow == Calendar.SUNDAY) 7 else dow - 1
    }

    /** ISO-8601 week number */
    fun isoWeekNumber(): Int {
        val cal = toCalendar().apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
        }
        return cal.get(Calendar.WEEK_OF_YEAR)
    }

    fun daysInMonth(): Int {
        val cal = GregorianCalendar(year, month - 1, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun startOfMonth(): CalDate = CalDate(year, month, 1)

    fun startOfWeek(firstDayMonday: Boolean): CalDate {
        val iso = dayOfWeekIso() // 1=Mon..7=Sun
        val offset = if (firstDayMonday) {
            iso - 1
        } else {
            if (iso == 7) 0 else iso
        }
        return plusDays(-offset)
    }

    fun formatGermanShort(): String {
        return if (isEnglishLocale()) {
            "${ENGLISH_MONTHS_SHORT[month - 1]} $day"
        } else {
            "$day. ${GERMAN_MONTHS_SHORT[month - 1]}"
        }
    }

    fun formatGermanFull(): String {
        return if (isEnglishLocale()) {
            val weekday = ENGLISH_WEEKDAYS_FULL[dayOfWeekIso() - 1]
            val monthFull = ENGLISH_MONTHS_FULL[month - 1]
            "$weekday, $monthFull $day, $year"
        } else {
            val weekday = GERMAN_WEEKDAYS_FULL[dayOfWeekIso() - 1]
            val monthFull = GERMAN_MONTHS_FULL[month - 1]
            "$weekday, $day. $monthFull $year"
        }
    }

    fun formatMonthYear(): String = "${monthNameFull()} $year"

    fun monthNameFull(): String =
        if (isEnglishLocale()) ENGLISH_MONTHS_FULL[month - 1] else GERMAN_MONTHS_FULL[month - 1]

    fun monthNameShort(): String =
        if (isEnglishLocale()) ENGLISH_MONTHS_SHORT[month - 1] else GERMAN_MONTHS_SHORT[month - 1]

    fun weekdayShort(): String =
        if (isEnglishLocale()) ENGLISH_WEEKDAYS_SHORT[dayOfWeekIso() - 1] else GERMAN_WEEKDAYS_SHORT[dayOfWeekIso() - 1]

    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    companion object {
        val GERMAN_MONTHS_FULL = listOf(
            "Januar", "Februar", "März", "April", "Mai", "Juni",
            "Juli", "August", "September", "Oktober", "November", "Dezember"
        )
        val GERMAN_MONTHS_SHORT = listOf(
            "Jan", "Feb", "Mär", "Apr", "Mai", "Jun",
            "Jul", "Aug", "Sep", "Okt", "Nov", "Dez"
        )
        val GERMAN_WEEKDAYS_FULL = listOf(
            "Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag"
        )
        val GERMAN_WEEKDAYS_SHORT = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
        val GERMAN_WEEKDAYS_INITIAL = listOf("M", "D", "M", "D", "F", "S", "S")

        val ENGLISH_MONTHS_FULL = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val ENGLISH_MONTHS_SHORT = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        val ENGLISH_WEEKDAYS_FULL = listOf(
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
        )
        val ENGLISH_WEEKDAYS_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val ENGLISH_WEEKDAYS_INITIAL = listOf("M", "T", "W", "T", "F", "S", "S")

        fun isEnglishLocale(): Boolean =
            Locale.getDefault().language.equals("en", ignoreCase = true)

        fun weekdaysShortLocalized(): List<String> =
            if (isEnglishLocale()) ENGLISH_WEEKDAYS_SHORT else GERMAN_WEEKDAYS_SHORT

        fun weekdaysInitialLocalized(): List<String> =
            if (isEnglishLocale()) ENGLISH_WEEKDAYS_INITIAL else GERMAN_WEEKDAYS_INITIAL

        fun weekPrefixLocalized(): String =
            if (isEnglishLocale()) "W" else "KW"

        fun today(): CalDate = fromEpochMillis(System.currentTimeMillis())

        fun fromEpochMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): CalDate {
            val cal = GregorianCalendar(timeZone).apply { timeInMillis = millis }
            return CalDate(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
}

data class CalTime(val hour: Int, val minute: Int) : Comparable<CalTime> {
    override fun compareTo(other: CalTime): Int {
        if (hour != other.hour) return hour.compareTo(other.hour)
        return minute.compareTo(other.minute)
    }

    fun format24h(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    companion object {
        fun fromEpochMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): CalTime {
            val cal = GregorianCalendar(timeZone).apply { timeInMillis = millis }
            return CalTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        }
    }
}

enum class RecurrenceFrequency(val rruleValue: String, val labelDe: String, val labelEn: String) {
    NONE("", "Nie", "Never"),
    DAILY("DAILY", "Täglich", "Daily"),
    WEEKLY("WEEKLY", "Wöchentlich", "Weekly"),
    MONTHLY("MONTHLY", "Monatlich", "Monthly"),
    YEARLY("YEARLY", "Jährlich", "Yearly");

    fun localizedLabel(): String = if (CalDate.isEnglishLocale()) labelEn else labelDe

    companion object {
        fun fromRRule(value: String?): RecurrenceFrequency {
            if (value.isNullOrBlank()) return NONE
            val upper = value.uppercase(Locale.US)
            return entries.firstOrNull { it != NONE && upper.contains("FREQ=${it.rruleValue}") }
                ?: entries.firstOrNull { it != NONE && upper == it.rruleValue }
                ?: NONE
        }
    }
}

enum class RecurrencePreset(val labelDe: String, val labelEn: String) {
    NONE("Nie", "Never"),
    DAILY("Täglich", "Daily"),
    WEEKDAYS("Werktags (Mo–Fr)", "Weekdays (Mon–Fri)"),
    WEEKLY("Wöchentlich", "Weekly"),
    BIWEEKLY("Alle 2 Wochen", "Every 2 weeks"),
    MONTHLY("Monatlich", "Monthly"),
    YEARLY("Jährlich", "Yearly");

    fun localizedLabel(): String = if (CalDate.isEnglishLocale()) labelEn else labelDe
}

enum class RecurrenceEndType(val labelDe: String, val labelEn: String) {
    NEVER("Unbegrenzt", "Forever"),
    UNTIL_DATE("Bis Datum", "Until date"),
    COUNT("Anzahl", "After N times");

    fun localizedLabel(): String = if (CalDate.isEnglishLocale()) labelEn else labelDe
}

data class RRuleSpec(
    val preset: RecurrencePreset = RecurrencePreset.NONE,
    val endType: RecurrenceEndType = RecurrenceEndType.NEVER,
    val untilDate: CalDate? = null,
    val count: Int = 10,
    val customInterval: Int? = null,
    val customByDay: String? = null
) {
    fun toRRuleString(isAllDay: Boolean = false): String {
        val base = when (preset) {
            RecurrencePreset.NONE -> return ""
            RecurrencePreset.DAILY -> "FREQ=DAILY"
            RecurrencePreset.WEEKDAYS -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
            RecurrencePreset.WEEKLY -> "FREQ=WEEKLY"
            RecurrencePreset.BIWEEKLY -> "FREQ=WEEKLY;INTERVAL=2"
            RecurrencePreset.MONTHLY -> "FREQ=MONTHLY"
            RecurrencePreset.YEARLY -> "FREQ=YEARLY"
        }
        val withExtras = buildString {
            append(base)
            if (customInterval != null && customInterval > 1 && !base.contains("INTERVAL=")) {
                append(";INTERVAL=").append(customInterval)
            }
            if (!customByDay.isNullOrBlank() && !base.contains("BYDAY=")) {
                append(";BYDAY=").append(customByDay)
            }
        }
        return when (endType) {
            RecurrenceEndType.NEVER -> withExtras
            RecurrenceEndType.COUNT -> "$withExtras;COUNT=${count.coerceIn(1, 999)}"
            RecurrenceEndType.UNTIL_DATE -> {
                val u = untilDate ?: return withExtras
                if (isAllDay) {
                    val dateStamp = String.format(Locale.US, "%04d%02d%02d", u.year, u.month, u.day)
                    "$withExtras;UNTIL=$dateStamp"
                } else {
                    val endCal = u.toCalendar(23, 59).apply {
                        set(java.util.Calendar.SECOND, 59)
                    }
                    val utcCal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = endCal.timeInMillis
                    }
                    val stamp = String.format(
                        Locale.US,
                        "%04d%02d%02dT%02d%02d%02dZ",
                        utcCal.get(java.util.Calendar.YEAR),
                        utcCal.get(java.util.Calendar.MONTH) + 1,
                        utcCal.get(java.util.Calendar.DAY_OF_MONTH),
                        utcCal.get(java.util.Calendar.HOUR_OF_DAY),
                        utcCal.get(java.util.Calendar.MINUTE),
                        utcCal.get(java.util.Calendar.SECOND)
                    )
                    "$withExtras;UNTIL=$stamp"
                }
            }
        }
    }

    fun formatHumanReadable(): String {
        if (preset == RecurrencePreset.NONE) return preset.localizedLabel()
        val base = preset.localizedLabel()
        val en = CalDate.isEnglishLocale()
        return when (endType) {
            RecurrenceEndType.NEVER -> base
            RecurrenceEndType.COUNT -> if (en) "$base · $count times" else "$base · ${count}×"
            RecurrenceEndType.UNTIL_DATE -> {
                val u = untilDate
                if (u != null) {
                    if (en) "$base · until ${u.formatGermanShort()} ${u.year}"
                    else "$base · bis ${u.formatGermanShort()} ${u.year}"
                } else base
            }
        }
    }

    companion object {
        fun parse(rrule: String?): RRuleSpec {
            if (rrule.isNullOrBlank()) return RRuleSpec()
            val params = mutableMapOf<String, String>()
            for (part in rrule.split(';')) {
                val eq = part.indexOf('=')
                if (eq > 0) {
                    params[part.substring(0, eq).trim().uppercase(Locale.US)] =
                        part.substring(eq + 1).trim().uppercase(Locale.US)
                }
            }
            val freq = RecurrenceFrequency.fromRRule(rrule)
            val interval = params["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val rawByDay = params["BYDAY"]?.trim()?.takeIf { it.isNotEmpty() }
            val byDaySet = rawByDay?.split(',')?.map { it.trim() }?.toSet().orEmpty()
            val preset = when (freq) {
                RecurrenceFrequency.NONE -> RecurrencePreset.NONE
                RecurrenceFrequency.DAILY -> RecurrencePreset.DAILY
                RecurrenceFrequency.WEEKLY -> when {
                    byDaySet == setOf("MO", "TU", "WE", "TH", "FR") && interval == 1 -> RecurrencePreset.WEEKDAYS
                    interval == 2 && rawByDay == null -> RecurrencePreset.BIWEEKLY
                    else -> RecurrencePreset.WEEKLY
                }
                RecurrenceFrequency.MONTHLY -> RecurrencePreset.MONTHLY
                RecurrenceFrequency.YEARLY -> RecurrencePreset.YEARLY
            }
            val preservedInterval = when {
                preset == RecurrencePreset.BIWEEKLY -> null
                interval > 1 -> interval
                else -> null
            }
            val preservedByDay = if (preset == RecurrencePreset.WEEKDAYS) null else rawByDay
            val countVal = params["COUNT"]?.toIntOrNull()
            val untilRaw = params["UNTIL"]
            val untilParsed = untilRaw?.let { raw ->
                val d = raw.filter { it.isDigit() }
                if (d.length >= 14 && raw.endsWith("Z", ignoreCase = true)) {
                    val y = d.substring(0, 4).toIntOrNull()
                    val m = d.substring(4, 6).toIntOrNull()
                    val day = d.substring(6, 8).toIntOrNull()
                    val hh = d.substring(8, 10).toIntOrNull()
                    val mm = d.substring(10, 12).toIntOrNull()
                    val ss = d.substring(12, 14).toIntOrNull()
                    if (y != null && m != null && day != null && hh != null && mm != null && ss != null && m in 1..12) {
                        val maxD = CalDate(y, m, 1).daysInMonth()
                        if (day in 1..maxD && hh in 0..23 && mm in 0..59 && ss in 0..59) {
                            val utcCal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
                                set(y, m - 1, day, hh, mm, ss)
                                set(java.util.Calendar.MILLISECOND, 0)
                            }
                            CalDate.fromEpochMillis(utcCal.timeInMillis)
                        } else null
                    } else null
                } else if (d.length >= 8) {
                    val y = d.substring(0, 4).toIntOrNull()
                    val m = d.substring(4, 6).toIntOrNull()
                    val day = d.substring(6, 8).toIntOrNull()
                    if (y != null && m != null && day != null && m in 1..12) {
                        val maxD = CalDate(y, m, 1).daysInMonth()
                        if (day in 1..maxD) CalDate(y, m, day) else null
                    } else null
                } else null
            }
            val endType = when {
                countVal != null && countVal > 0 -> RecurrenceEndType.COUNT
                untilParsed != null -> RecurrenceEndType.UNTIL_DATE
                else -> RecurrenceEndType.NEVER
            }
            return RRuleSpec(
                preset = preset,
                endType = endType,
                untilDate = untilParsed,
                count = (countVal ?: 10).coerceIn(1, 999),
                customInterval = preservedInterval,
                customByDay = preservedByDay
            )
        }
    }
}

enum class ReminderOption(val minutesBefore: Int?, val labelDe: String, val labelEn: String) {
    NONE(null, "Keine", "None"),
    AT_TIME(0, "Zum Zeitpunkt", "At time of event"),
    TEN_MINUTES(10, "10 Min. vorher", "10 min before"),
    THIRTY_MINUTES(30, "30 Min. vorher", "30 min before"),
    ONE_HOUR(60, "1 Std. vorher", "1 hour before"),
    ONE_DAY(1440, "1 Tag vorher", "1 day before");

    fun localizedLabel(): String = if (CalDate.isEnglishLocale()) labelEn else labelDe

    companion object {
        fun fromMinutes(minutes: Int?): ReminderOption = when {
            minutes == null -> NONE
            minutes <= 0 -> AT_TIME
            minutes <= 15 -> TEN_MINUTES
            minutes <= 45 -> THIRTY_MINUTES
            minutes <= 180 -> ONE_HOUR
            else -> ONE_DAY
        }

        fun formatMinutes(minutes: Int?): String {
            if (minutes == null) return NONE.localizedLabel()
            val en = CalDate.isEnglishLocale()
            return when {
                minutes <= 0 -> if (en) "At time of event" else "Zum Zeitpunkt"
                minutes < 60 -> if (en) "$minutes min before" else "$minutes Min. vorher"
                minutes % 1440 == 0 -> {
                    val days = minutes / 1440
                    if (en) {
                        if (days == 1) "1 day before" else "$days days before"
                    } else {
                        if (days == 1) "1 Tag vorher" else "$days Tage vorher"
                    }
                }
                minutes % 60 == 0 -> {
                    val hours = minutes / 60
                    if (en) {
                        if (hours == 1) "1 hour before" else "$hours hours before"
                    } else {
                        if (hours == 1) "1 Std. vorher" else "$hours Std. vorher"
                    }
                }
                else -> if (en) "$minutes min before" else "$minutes Min. vorher"
            }
        }
    }
}
