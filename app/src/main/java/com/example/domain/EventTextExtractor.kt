package com.example.domain

import java.util.Locale

data class SuggestedEventDraft(
    val title: String,
    val location: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val recurrenceRule: String = "",
    val reminderMinutes: Int? = null,
    val hasExplicitReminder: Boolean = false,
    val badgeText: String = "Terminvorschlag erkannt"
)

/**
 * 100% offline, tracker-free German & ISO date/time/location extractor for Android
 * PROCESS_TEXT (selected text in browser/mail), SEND (Share Sheet), and INSERT intents.
 */
object EventTextExtractor {

    private val MONTH_MAP = mapOf(
        "januar" to 1, "jan" to 1,
        "februar" to 2, "feb" to 2,
        "märz" to 3, "maerz" to 3, "mär" to 3, "mrz" to 3,
        "april" to 4, "apr" to 4,
        "mai" to 5,
        "juni" to 6, "jun" to 6,
        "juli" to 7, "jul" to 7,
        "august" to 8, "aug" to 8,
        "september" to 9, "sept" to 9, "sep" to 9,
        "oktober" to 10, "okt" to 10,
        "november" to 11, "nov" to 11,
        "dezember" to 12, "dez" to 12
    )

    private val ISO_DATE_REGEX = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val DE_FULL_DATE_REGEX = Regex("""\b(\d{1,2})\.(\d{1,2})\.(\d{2,4})\b""")
    private val DE_SHORT_DATE_REGEX = Regex("""\b(\d{1,2})\.(\d{1,2})\.(?!\d)""")
    private val DE_WRITTEN_DATE_REGEX = Regex(
        """\b(\d{1,2})\.\s*(januar|jan|februar|feb|märz|maerz|mär|mrz|april|apr|mai|juni|jun|juli|jul|august|aug|september|sept|sep|oktober|okt|november|nov|dezember|dez)\.?(?:\s+(\d{4}))?\b""",
        RegexOption.IGNORE_CASE
    )

    private val TIME_RANGE_REGEX = Regex(
        """\b(\d{1,2})[:.](\d{2})\s*(?:[-–—]|bis)\s*(\d{1,2})[:.](\d{2})\s*(?:uhr)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val SINGLE_TIME_REGEX = Regex(
        """\b(?:um\s+)?(\d{1,2})[:.](\d{2})\s*(?:uhr)?\b|\bum\s+(\d{1,2})\s*uhr\b|\b(\d{1,2})\s*uhr\b""",
        RegexOption.IGNORE_CASE
    )

    private val LOCATION_LINE_REGEX = Regex(
        """(?im)^\s*(?:ort|wo|treffpunkt|raum|adresse|location)\s*:\s*(.+)$"""
    )
    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    fun extractFromText(
        rawText: String,
        subjectHint: String? = null,
        referenceDate: CalDate = CalDate.today(),
        defaultDurationMinutes: Int = 60
    ): SuggestedEventDraft {
        val text = rawText.trim().take(10_000)
        val extractedDate = findDate(text, referenceDate)
        val date = extractedDate ?: referenceDate

        val timeRange = findTimeRange(text)
        val singleTime = if (timeRange == null) findSingleTime(text) else null

        val isAllDay: Boolean
        val startMillis: Long
        val endMillis: Long

        when {
            timeRange != null -> {
                isAllDay = false
                val (sTime, eTime) = timeRange
                startMillis = date.toEpochMillis(sTime.hour, sTime.minute)
                val endDate = if (eTime <= sTime) date.plusDays(1) else date
                endMillis = endDate.toEpochMillis(eTime.hour, eTime.minute)
            }
            singleTime != null -> {
                isAllDay = false
                startMillis = date.toEpochMillis(singleTime.hour, singleTime.minute)
                endMillis = startMillis + defaultDurationMinutes * 60_000L
            }
            extractedDate != null -> {
                isAllDay = true
                startMillis = date.toEpochMillis(0, 0)
                endMillis = date.toEpochMillis(23, 59)
            }
            else -> {
                isAllDay = false
                startMillis = date.toEpochMillis(9, 0)
                endMillis = startMillis + defaultDurationMinutes * 60_000L
            }
        }

        val location = extractLocation(text)
        val title = extractTitle(text, subjectHint)

        val en = CalDate.isEnglishLocale()
        val badge = when {
            extractedDate != null && (timeRange != null || singleTime != null) ->
                if (en) "Date & time detected" else "Datum & Uhrzeit erkannt"
            extractedDate != null ->
                if (en) "Date detected" else "Datum erkannt"
            timeRange != null || singleTime != null ->
                if (en) "Time detected" else "Uhrzeit erkannt"
            else ->
                if (en) "Text imported" else "Text übernommen"
        }

        return SuggestedEventDraft(
            title = title,
            location = location,
            description = text,
            startMillis = startMillis,
            endMillis = endMillis,
            isAllDay = isAllDay,
            badgeText = badge
        )
    }

    private fun findDate(text: String, ref: CalDate): CalDate? {
        ISO_DATE_REGEX.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            safeDate(y, mo, d)?.let { return it }
        }

        DE_FULL_DATE_REGEX.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val rawY = m.groupValues[3].toIntOrNull()
            val y = if (rawY != null && rawY < 100) 2000 + rawY else rawY
            safeDate(y, mo, d)?.let { return it }
        }

        DE_WRITTEN_DATE_REGEX.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val monthToken = m.groupValues[2].lowercase(Locale.GERMAN)
            val mo = MONTH_MAP[monthToken]
            val explicitYear = m.groupValues[3].toIntOrNull()
            if (d != null && mo != null) {
                val y = explicitYear ?: inferNextYear(ref, mo, d)
                safeDate(y, mo, d)?.let { return it }
            }
        }

        DE_SHORT_DATE_REGEX.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            if (d != null && mo != null) {
                val y = inferNextYear(ref, mo, d)
                safeDate(y, mo, d)?.let { return it }
            }
        }

        val lower = text.lowercase(Locale.GERMAN)
        return when {
            Regex("""\bübermorgen\b""").containsMatchIn(lower) -> ref.plusDays(2)
            Regex("""\b(?:morgen|tomorrow)\b""").containsMatchIn(lower) -> ref.plusDays(1)
            Regex("""\b(?:heute|today)\b""").containsMatchIn(lower) -> ref
            else -> null
        }
    }

    private fun inferNextYear(ref: CalDate, month: Int, day: Int): Int {
        val thisYear = safeDate(ref.year, month, day)
        return if (thisYear != null && thisYear < ref) ref.year + 1 else ref.year
    }

    private fun safeDate(year: Int?, month: Int?, day: Int?): CalDate? {
        if (year == null || month == null || day == null) return null
        if (year !in 1970..2100 || month !in 1..12 || day !in 1..31) return null
        val maxDay = CalDate(year, month, 1).daysInMonth()
        if (day > maxDay) return null
        return CalDate(year, month, day)
    }

    private fun findTimeRange(text: String): Pair<CalTime, CalTime>? {
        for (m in TIME_RANGE_REGEX.findAll(text)) {
            val matchEnd = m.range.last + 1
            val usesDotSeparator = m.value.contains('.')
            if (usesDotSeparator && matchEnd < text.length && text[matchEnd] == '.') continue
            val sh = m.groupValues[1].toIntOrNull() ?: continue
            val sm = m.groupValues[2].toIntOrNull() ?: continue
            val eh = m.groupValues[3].toIntOrNull() ?: continue
            val em = m.groupValues[4].toIntOrNull() ?: continue
            if (sh in 0..23 && sm in 0..59 && eh in 0..23 && em in 0..59) {
                return CalTime(sh, sm) to CalTime(eh, em)
            }
        }
        return null
    }

    private fun findSingleTime(text: String): CalTime? {
        for (m in SINGLE_TIME_REGEX.findAll(text)) {
            val hStr = m.groupValues[1].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
            val mStr = m.groupValues[2].ifEmpty { "0" }
            val h = hStr.toIntOrNull() ?: continue
            val min = mStr.toIntOrNull() ?: 0
            if (h !in 0..23 || min !in 0..59) continue
            // Avoid misreading dot-separated dates like "14.01.2027" or "14.01." as 14:01,
            // while still allowing colon-separated times at end of sentence like "10:30."
            val matchEnd = m.range.last + 1
            val matchStart = m.range.first
            val usesDotSeparator = m.groupValues[1].isNotEmpty() && m.value.contains('.')
            if (usesDotSeparator && matchEnd < text.length && text[matchEnd] == '.') {
                continue
            }
            if (matchStart > 0 && text[matchStart - 1] == '.') {
                continue
            }
            return CalTime(h, min)
        }
        return null
    }

    private fun extractLocation(text: String): String {
        LOCATION_LINE_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { return it }
        URL_REGEX.find(text)?.value?.let { return it }
        return ""
    }

    private fun extractTitle(text: String, subjectHint: String?): String {
        if (!subjectHint.isNullOrBlank()) {
            return subjectHint.trim().take(80)
        }
        val firstLine = text.lines()
            .map { it.trim() }
            .firstOrNull { line ->
                line.isNotEmpty() &&
                    !line.startsWith("http://", ignoreCase = true) &&
                    !line.startsWith("https://", ignoreCase = true) &&
                    !LOCATION_LINE_REGEX.matches(line)
            }
        val fallback = if (CalDate.isEnglishLocale()) "New Event" else "Neuer Termin"
        return (firstLine ?: fallback).take(80)
    }
}
