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
            isLenient = false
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
        val monthShort = GERMAN_MONTHS_SHORT[month - 1]
        return "$day. $monthShort"
    }

    fun formatGermanFull(): String {
        val weekday = GERMAN_WEEKDAYS_FULL[dayOfWeekIso() - 1]
        val monthFull = GERMAN_MONTHS_FULL[month - 1]
        return "$weekday, $day. $monthFull $year"
    }

    fun formatMonthYear(): String = "${GERMAN_MONTHS_FULL[month - 1]} $year"

    fun monthNameFull(): String = GERMAN_MONTHS_FULL[month - 1]

    fun monthNameShort(): String = GERMAN_MONTHS_SHORT[month - 1]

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

    fun format24h(): String = String.format(Locale.GERMANY, "%02d:%02d", hour, minute)

    companion object {
        fun fromEpochMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): CalTime {
            val cal = GregorianCalendar(timeZone).apply { timeInMillis = millis }
            return CalTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        }
    }
}

enum class RecurrenceFrequency(val rruleValue: String, val labelDe: String) {
    NONE("", "Nie"),
    DAILY("DAILY", "Täglich"),
    WEEKLY("WEEKLY", "Wöchentlich"),
    MONTHLY("MONTHLY", "Monatlich"),
    YEARLY("YEARLY", "Jährlich");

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
