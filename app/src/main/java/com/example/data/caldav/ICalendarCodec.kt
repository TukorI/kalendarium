package com.example.data.caldav

import com.example.data.local.EventEntity
import com.example.data.local.SyncAction
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.RecurrenceFrequency
import java.text.SimpleDateFormat
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class ParsedVEvent(
    val uid: String,
    val title: String,
    val location: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val recurrenceRule: String,
    val exDates: String = "",
    val reminderMinutes: Int? = null,
    val recurrenceId: String = ""
)

/**
 * Pure Kotlin RFC 5545 iCalendar (.ics) parser and serializer.
 */
object ICalendarCodec {

    fun parseVEvents(icsText: String): List<ParsedVEvent> {
        val unfolded = unfoldLines(icsText)
        val events = mutableListOf<ParsedVEvent>()
        var inEvent = false
        var subComponentDepth = 0
        var inValarm = false
        var parsedReminderMinutes: Int? = null
        val props = mutableListOf<Pair<String, String>>()

        for (line in unfolded) {
            val trimmed = line.trimEnd('\r', '\n')
            when {
                trimmed.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    subComponentDepth = 0
                    inValarm = false
                    parsedReminderMinutes = null
                    props.clear()
                }
                trimmed.equals("END:VEVENT", ignoreCase = true) -> {
                    if (inEvent) {
                        buildEvent(props, parsedReminderMinutes)?.let { events.add(it) }
                        inEvent = false
                        subComponentDepth = 0
                        inValarm = false
                        parsedReminderMinutes = null
                    }
                }
                inEvent && trimmed.equals("BEGIN:VALARM", ignoreCase = true) -> {
                    subComponentDepth++
                    inValarm = true
                }
                inEvent && trimmed.equals("END:VALARM", ignoreCase = true) -> {
                    if (subComponentDepth > 0) subComponentDepth--
                    inValarm = false
                }
                inEvent && trimmed.startsWith("BEGIN:", ignoreCase = true) -> {
                    subComponentDepth++
                }
                inEvent && trimmed.startsWith("END:", ignoreCase = true) -> {
                    if (subComponentDepth > 0) subComponentDepth--
                }
                inEvent && inValarm && subComponentDepth == 1 -> {
                    val colonIndex = trimmed.indexOf(':')
                    if (colonIndex > 0) {
                        val fullKey = trimmed.substring(0, colonIndex).trim()
                        val baseKey = fullKey.substringBefore(';').trim().uppercase(Locale.US)
                        if (baseKey == "TRIGGER" && parsedReminderMinutes == null) {
                            val related = extractParam(fullKey, "RELATED")
                            if (!related.equals("END", ignoreCase = true)) {
                                parseAlarmTriggerMinutes(trimmed.substring(colonIndex + 1).trim())?.let {
                                    parsedReminderMinutes = it
                                }
                            }
                        }
                    }
                }
                inEvent && subComponentDepth == 0 -> {
                    val colonIndex = trimmed.indexOf(':')
                    if (colonIndex > 0) {
                        val keyPart = trimmed.substring(0, colonIndex).trim()
                        val valuePart = trimmed.substring(colonIndex + 1)
                        props.add(keyPart to valuePart)
                    }
                }
            }
        }
        return events
    }

    fun serializeEvent(event: EventEntity): String {
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\n")
        sb.append("VERSION:2.0\r\n")
        sb.append("PRODID:-//Kalendarium FOSS//CalDAV Client//DE\r\n")
        appendVEvent(sb, event, System.currentTimeMillis())
        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    fun serializeCalendar(calendarName: String, events: List<EventEntity>): String {
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\n")
        sb.append("VERSION:2.0\r\n")
        sb.append("PRODID:-//Kalendarium FOSS//CalDAV Client//DE\r\n")
        sb.append("X-WR-CALNAME:").append(escapeText(calendarName)).append("\r\n")
        for (event in events) {
            if (event.pendingSyncAction == SyncAction.DELETE) continue
            appendVEvent(sb, event, event.updatedAt)
        }
        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    private fun appendVEvent(sb: StringBuilder, event: EventEntity, stampMillis: Long) {
        sb.append("BEGIN:VEVENT\r\n")
        val uid = event.uid.ifBlank { UUID.randomUUID().toString() }
        sb.append("UID:").append(uid).append("\r\n")
        sb.append("DTSTAMP:").append(formatUtcTimestamp(stampMillis)).append("\r\n")

        if (event.isAllDay) {
            val startDate = CalDate.fromEpochMillis(event.startMillis)
            val endDateExclusive = CalDate.fromEpochMillis(event.endMillis).let { endD ->
                if (endD <= startDate) startDate.plusDays(1) else endD.plusDays(1)
            }
            sb.append("DTSTART;VALUE=DATE:").append(formatDateOnly(startDate)).append("\r\n")
            sb.append("DTEND;VALUE=DATE:").append(formatDateOnly(endDateExclusive)).append("\r\n")
        } else {
            sb.append("DTSTART:").append(formatUtcTimestamp(event.startMillis)).append("\r\n")
            val safeEnd = if (event.endMillis > event.startMillis) event.endMillis else event.startMillis + 3_600_000L
            sb.append("DTEND:").append(formatUtcTimestamp(safeEnd)).append("\r\n")
        }

        val untitled = if (CalDate.isEnglishLocale()) "Untitled" else "Ohne Titel"
        sb.append("SUMMARY:").append(escapeText(event.title.ifBlank { untitled })).append("\r\n")
        if (event.location.isNotBlank()) {
            sb.append("LOCATION:").append(escapeText(event.location)).append("\r\n")
        }
        if (event.description.isNotBlank()) {
            sb.append("DESCRIPTION:").append(escapeText(event.description)).append("\r\n")
        }
        val cleanRule = event.recurrenceRule.trim()
        if (cleanRule.isNotEmpty() && RecurrenceFrequency.fromRRule(cleanRule) != RecurrenceFrequency.NONE) {
            sb.append("RRULE:").append(cleanRule).append("\r\n")
            val parsedExDates = parseExDateList(event.exDates)
            if (parsedExDates.isNotEmpty()) {
                if (event.isAllDay) {
                    sb.append("EXDATE;VALUE=DATE:")
                        .append(parsedExDates.joinToString(",") { formatDateOnly(it) })
                        .append("\r\n")
                } else {
                    val startWallTime = CalTime.fromEpochMillis(event.startMillis)
                    sb.append("EXDATE:")
                        .append(
                            parsedExDates.joinToString(",") { d ->
                                formatUtcTimestamp(d.toEpochMillis(startWallTime.hour, startWallTime.minute))
                            }
                        )
                        .append("\r\n")
                }
            }
        }
        val reminderMins = event.reminderMinutes
        if (reminderMins != null && reminderMins >= 0) {
            sb.append("BEGIN:VALARM\r\n")
            sb.append("ACTION:DISPLAY\r\n")
            val trigger = when {
                reminderMins == 0 -> "PT0S"
                reminderMins % 1440 == 0 -> "-P${reminderMins / 1440}D"
                reminderMins % 60 == 0 -> "-PT${reminderMins / 60}H"
                else -> "-PT${reminderMins}M"
            }
            sb.append("TRIGGER:").append(trigger).append("\r\n")
            sb.append("DESCRIPTION:").append(escapeText(event.title.ifBlank { "Reminder" })).append("\r\n")
            sb.append("END:VALARM\r\n")
        }
        sb.append("END:VEVENT\r\n")
    }

    private fun parseAlarmTriggerMinutes(raw: String): Int? {
        val upper = raw.trim().uppercase(Locale.US)
        if (upper == "PT0S" || upper == "PT0M" || upper == "-PT0S" || upper == "-PT0M") return 0
        // Positive TRIGGER durations mean AFTER event start per RFC 5545; Kalendarium only models pre-event/at-time alerts
        if (!upper.startsWith("-P")) return null
        val tIndex = upper.indexOf('T')
        val datePart = if (tIndex >= 0) upper.substring(0, tIndex) else upper
        val timePart = if (tIndex >= 0) upper.substring(tIndex + 1) else ""
        var totalMins = 0
        Regex("(\\d+)W").find(datePart)?.groupValues?.get(1)?.toIntOrNull()?.let { totalMins += it * 7 * 1440 }
        Regex("(\\d+)M").find(datePart)?.groupValues?.get(1)?.toIntOrNull()?.let { totalMins += it * 30 * 1440 }
        Regex("(\\d+)D").find(datePart)?.groupValues?.get(1)?.toIntOrNull()?.let { totalMins += it * 1440 }
        Regex("(\\d+)H").find(timePart)?.groupValues?.get(1)?.toIntOrNull()?.let { totalMins += it * 60 }
        Regex("(\\d+)M").find(timePart)?.groupValues?.get(1)?.toIntOrNull()?.let { totalMins += it }
        Regex("(\\d+)S").find(timePart)?.groupValues?.get(1)?.toIntOrNull()?.let { secs ->
            if (secs >= 30 && totalMins == 0) totalMins += 1
        }
        return totalMins.coerceAtLeast(0)
    }

    private fun buildEvent(props: List<Pair<String, String>>, reminderMinutes: Int?): ParsedVEvent? {
        var uid = ""
        var title = ""
        var location = ""
        var description = ""
        var rrule = ""
        var durationStr = ""
        var startPair: Pair<String, String>? = null
        var endPair: Pair<String, String>? = null
        var status = ""
        var recurrenceId = ""
        val exDatePairs = mutableListOf<Pair<String, String>>()

        for ((rawKey, rawVal) in props) {
            val baseKey = rawKey.substringBefore(';').uppercase(Locale.US)
            when (baseKey) {
                "UID" -> uid = rawVal.trim()
                "SUMMARY" -> title = unescapeText(rawVal)
                "LOCATION" -> location = unescapeText(rawVal)
                "DESCRIPTION" -> description = unescapeText(rawVal)
                "RRULE" -> rrule = rawVal.trim()
                "RECURRENCE-ID" -> recurrenceId = rawVal.trim()
                "EXDATE" -> exDatePairs.add(rawKey to rawVal.trim())
                "DURATION" -> durationStr = rawVal.trim()
                "DTSTART" -> startPair = rawKey to rawVal.trim()
                "DTEND" -> endPair = rawKey to rawVal.trim()
                "STATUS" -> status = rawVal.trim().uppercase(Locale.US)
            }
        }

        if (status == "CANCELLED") return null
        val (startKey, startVal) = startPair ?: return null
        val parsedStart = parseDateTime(startKey, startVal) ?: return null

        val parsedEnd = endPair?.let { (endKey, endVal) -> parseDateTime(endKey, endVal) }
        val startMillis = parsedStart.first
        val isAllDay = parsedStart.second

        val endMillis = if (parsedEnd != null) {
            if (isAllDay) {
                val endDate = CalDate.fromEpochMillis(parsedEnd.first).plusDays(-1)
                val startDate = CalDate.fromEpochMillis(startMillis)
                if (endDate < startDate) startDate.toEpochMillis(23, 59)
                else endDate.toEpochMillis(23, 59)
            } else {
                if (parsedEnd.first > startMillis) parsedEnd.first else startMillis + 3_600_000L
            }
        } else if (durationStr.isNotBlank()) {
            val durMs = parseDurationMillis(durationStr)
            if (isAllDay) {
                val startDate = CalDate.fromEpochMillis(startMillis)
                val days = (durMs / 86_400_000L).toInt().coerceAtLeast(1)
                startDate.plusDays(days - 1).toEpochMillis(23, 59)
            } else {
                startMillis + durMs
            }
        } else {
            if (isAllDay) CalDate.fromEpochMillis(startMillis).toEpochMillis(23, 59)
            else startMillis + 3_600_000L
        }

        val normalizedRule = if (RecurrenceFrequency.fromRRule(rrule) != RecurrenceFrequency.NONE) {
            rrule
        } else ""

        val parsedExDates = linkedSetOf<String>()
        for ((exKey, exRaw) in exDatePairs) {
            for (token in exRaw.split(',')) {
                val clean = token.trim()
                if (clean.isEmpty()) continue
                parseDateTime(exKey, clean)?.let { (ms, _) ->
                    parsedExDates.add(CalDate.fromEpochMillis(ms).toIsoString())
                }
            }
        }

        val untitled = if (CalDate.isEnglishLocale()) "Untitled" else "Ohne Titel"
        return ParsedVEvent(
            uid = uid.ifBlank { UUID.randomUUID().toString() },
            title = title.ifBlank { untitled },
            location = location,
            description = description,
            startMillis = startMillis,
            endMillis = endMillis,
            isAllDay = isAllDay,
            recurrenceRule = normalizedRule,
            exDates = parsedExDates.sorted().joinToString(","),
            reminderMinutes = reminderMinutes,
            recurrenceId = recurrenceId
        )
    }

    private fun parseExDateList(raw: String): List<CalDate> {
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { token ->
                val parts = token.trim().split('-')
                if (parts.size != 3) return@mapNotNull null
                val y = parts[0].toIntOrNull() ?: return@mapNotNull null
                val m = parts[1].toIntOrNull() ?: return@mapNotNull null
                val d = parts[2].toIntOrNull() ?: return@mapNotNull null
                if (m !in 1..12) return@mapNotNull null
                val maxD = CalDate(y, m, 1).daysInMonth()
                if (d !in 1..maxD) null else CalDate(y, m, d)
            }
            .distinct()
            .sorted()
    }

    private fun parseDurationMillis(duration: String): Long {
        val upper = duration.uppercase(Locale.US)
        val tIndex = upper.indexOf('T')
        val datePart = if (tIndex >= 0) upper.substring(0, tIndex) else upper
        val timePart = if (tIndex >= 0) upper.substring(tIndex + 1) else ""
        var total = 0L
        Regex("(\\d+)W").find(datePart)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 7 * 86_400_000L }
        Regex("(\\d+)M").find(datePart)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 30 * 86_400_000L }
        Regex("(\\d+)D").find(datePart)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 86_400_000L }
        Regex("(\\d+)H").find(timePart)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 3_600_000L }
        Regex("(\\d+)M").find(timePart)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 60_000L }
        Regex("(\\d+)S").find(timePart)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 1_000L }
        return if (total > 0L) total else 3_600_000L
    }

    private fun parseDateTime(keyWithParams: String, value: String): Pair<Long, Boolean>? {
        val cleanVal = value.trim()
        val isDateOnlyParam = keyWithParams.uppercase(Locale.US).contains("VALUE=DATE") &&
            !keyWithParams.uppercase(Locale.US).contains("VALUE=DATE-TIME")

        if (isDateOnlyParam || (cleanVal.length == 8 && cleanVal.all { it.isDigit() })) {
            if (cleanVal.length < 8) return null
            val year = cleanVal.substring(0, 4).toIntOrNull() ?: return null
            val month = cleanVal.substring(4, 6).toIntOrNull() ?: return null
            val day = cleanVal.substring(6, 8).toIntOrNull() ?: return null
            if (year !in 1900..2200 || month !in 1..12) return null
            val maxDay = CalDate(year, month, 1).daysInMonth()
            if (day !in 1..maxDay) return null
            return CalDate(year, month, day).toEpochMillis(0, 0) to true
        }

        val tzId = extractParam(keyWithParams, "TZID")
        val isUtc = cleanVal.endsWith("Z", ignoreCase = true)
        val digits = cleanVal.replace("T", "").replace("Z", "").replace("z", "")
        if (digits.length < 14) return null

        val year = digits.substring(0, 4).toIntOrNull() ?: return null
        val month = digits.substring(4, 6).toIntOrNull() ?: return null
        val day = digits.substring(6, 8).toIntOrNull() ?: return null
        val hour = digits.substring(8, 10).toIntOrNull() ?: return null
        val minute = digits.substring(10, 12).toIntOrNull() ?: return null
        val second = digits.substring(12, 14).toIntOrNull() ?: 0
        if (year !in 1900..2200 || month !in 1..12) return null
        val maxDay = CalDate(year, month, 1).daysInMonth()
        if (day !in 1..maxDay || hour !in 0..23 || minute !in 0..59 || second !in 0..60) return null

        val zone = when {
            isUtc -> TimeZone.getTimeZone("UTC")
            !tzId.isNullOrBlank() -> resolveTimeZone(tzId)
            else -> TimeZone.getDefault()
        }
        val cal = GregorianCalendar(zone).apply {
            set(year, month - 1, day, hour, minute, second.coerceAtMost(59))
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis to false
    }

    private fun resolveTimeZone(rawTzId: String): TimeZone {
        val available = TimeZone.getAvailableIDs().toSet()
        if (rawTzId in available) return TimeZone.getTimeZone(rawTzId)
        // Handle prefixes like "/freeassociation.sourceforge.net/Europe/Berlin"
        val clean = rawTzId.removePrefix("/")
        if (clean in available) return TimeZone.getTimeZone(clean)
        val parts = clean.split('/')
        if (parts.size >= 2) {
            val tailTwo = "${parts[parts.size - 2]}/${parts.last()}"
            if (tailTwo in available) return TimeZone.getTimeZone(tailTwo)
        }
        return TimeZone.getDefault()
    }

    private fun extractParam(keyWithParams: String, paramName: String): String? {
        val parts = keyWithParams.split(';')
        for (part in parts.drop(1)) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                val name = part.substring(0, eq).trim()
                if (name.equals(paramName, ignoreCase = true)) {
                    return part.substring(eq + 1).trim().trim('"')
                }
            }
        }
        return null
    }

    private fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val rawLines = normalized.split('\n')
        val out = mutableListOf<String>()
        for (line in rawLines) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + line.substring(1)
            } else if (line.isNotEmpty()) {
                out.add(line)
            }
        }
        return out
    }

    private fun escapeText(text: String): String =
        text.replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
            .replace(";", "\\;")
            .replace(",", "\\,")

    private fun unescapeText(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (val next = text[i + 1]) {
                    'n', 'N' -> out.append('\n')
                    ',' -> out.append(',')
                    ';' -> out.append(';')
                    '\\' -> out.append('\\')
                    else -> {
                        out.append('\\')
                        out.append(next)
                    }
                }
                i += 2
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }

    private fun formatUtcTimestamp(millis: Long): String {
        val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    private fun formatDateOnly(date: CalDate): String =
        String.format(Locale.US, "%04d%02d%02d", date.year, date.month, date.day)
}
