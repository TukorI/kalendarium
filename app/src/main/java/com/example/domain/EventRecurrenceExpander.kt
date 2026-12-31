package com.example.domain

import com.example.data.local.EventEntity
import java.util.Locale

data class EventOccurrence(
    val event: EventEntity,
    val occurrenceDate: CalDate,
    val startMillis: Long,
    val endMillis: Long,
    val calendarColorHex: Long,
    val calendarName: String
)

/**
 * Expands single, multi-day, and recurring events (including INTERVAL, BYDAY, COUNT, and UNTIL)
 * into concrete day-scoped occurrences.
 */
object EventRecurrenceExpander {

    private val BYDAY_TO_ISO = mapOf(
        "MO" to 1,
        "TU" to 2,
        "WE" to 3,
        "TH" to 4,
        "FR" to 5,
        "SA" to 6,
        "SU" to 7
    )

    fun expandUnifiedForRange(
        events: List<UnifiedEvent>,
        calendarLookup: Map<String, UnifiedCalendar>,
        rangeStart: CalDate,
        rangeEnd: CalDate
    ): List<UnifiedOccurrence> {
        val result = mutableListOf<UnifiedOccurrence>()
        for (event in events) {
            val cal = calendarLookup[event.unifiedCalendarId]
            val calName = cal?.name ?: if (CalDate.isEnglishLocale()) "Calendar" else "Kalender"
            val calColor = cal?.colorHex ?: 0xFF0A84FFL
            val freq = RecurrenceFrequency.fromRRule(event.recurrenceRule)

            if (freq == RecurrenceFrequency.NONE) {
                val eventStart = CalDate.fromEpochMillis(event.startMillis)
                val eventEnd = if (event.isAllDay) {
                    CalDate.fromEpochMillis(event.endMillis)
                } else {
                    CalDate.fromEpochMillis((event.endMillis - 1L).coerceAtLeast(event.startMillis))
                }.let {
                    if (it < eventStart) eventStart else it
                }
                val clampedStart = if (eventStart < rangeStart) rangeStart else eventStart
                val clampedEnd = if (eventEnd > rangeEnd) rangeEnd else eventEnd

                var cursor = clampedStart
                while (cursor <= clampedEnd) {
                    result.add(
                        UnifiedOccurrence(
                            event = event,
                            occurrenceDate = cursor,
                            startMillis = event.startMillis,
                            endMillis = event.endMillis,
                            calendarColorHex = calColor,
                            calendarName = calName
                        )
                    )
                    cursor = cursor.plusDays(1)
                }
            } else {
                val params = parseRRuleParams(event.recurrenceRule)
                val interval = (params["INTERVAL"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
                val parsedCount = params["COUNT"]?.toIntOrNull()
                val hasExplicitCount = parsedCount != null
                val explicitCount = parsedCount?.coerceAtLeast(0) ?: Int.MAX_VALUE
                val untilDate = params["UNTIL"]?.let { parseRRuleUntilDate(it) }
                val byDayIsoSet = parseByDayIso(params["BYDAY"])

                val baseStartDate = CalDate.fromEpochMillis(event.startMillis)
                val durationMillis = (event.endMillis - event.startMillis).coerceAtLeast(0L)
                val allDaySpanDays = if (event.isAllDay) {
                    baseStartDate.daysUntil(CalDate.fromEpochMillis(event.endMillis)).coerceAtLeast(0)
                } else {
                    0
                }
                val startTime = CalTime.fromEpochMillis(event.startMillis)
                val exDateSet = event.exDates
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()

                fun emitOccurrence(occurrenceStart: CalDate) {
                    if (occurrenceStart.toIsoString() in exDateSet) return
                    val occStartMillis = if (event.isAllDay) {
                        occurrenceStart.toEpochMillis(0, 0)
                    } else {
                        occurrenceStart.toEpochMillis(startTime.hour, startTime.minute)
                    }
                    val occEndDay = if (event.isAllDay) {
                        occurrenceStart.plusDays(allDaySpanDays)
                    } else {
                        val timedEnd = occStartMillis + durationMillis
                        CalDate.fromEpochMillis((timedEnd - 1L).coerceAtLeast(occStartMillis))
                            .let { if (it < occurrenceStart) occurrenceStart else it }
                    }
                    val occEndMillis = if (event.isAllDay) {
                        occEndDay.toEpochMillis(23, 59)
                    } else {
                        occStartMillis + durationMillis
                    }

                    if (occEndDay >= rangeStart && occurrenceStart <= rangeEnd) {
                        val clampedStart = if (occurrenceStart < rangeStart) rangeStart else occurrenceStart
                        val clampedEnd = if (occEndDay > rangeEnd) rangeEnd else occEndDay

                        var cursor = clampedStart
                        while (cursor <= clampedEnd) {
                            result.add(
                                UnifiedOccurrence(
                                    event = event,
                                    occurrenceDate = cursor,
                                    startMillis = occStartMillis,
                                    endMillis = occEndMillis,
                                    calendarColorHex = calColor,
                                    calendarName = calName
                                )
                            )
                            cursor = cursor.plusDays(1)
                        }
                    }
                }

                if (freq == RecurrenceFrequency.WEEKLY && byDayIsoSet.isNotEmpty()) {
                    // Week-by-week expansion supporting multi-weekday BYDAY (e.g., MO,TU,WE,TH,FR)
                    val sortedDays = byDayIsoSet.sorted()
                    val baseWeekMonday = baseStartDate.startOfWeek(firstDayMonday = true)
                    var weekIndex = 0
                    if (!hasExplicitCount && baseWeekMonday < rangeStart) {
                        val weeksToSkip = (baseWeekMonday.daysUntil(rangeStart) / (7 * interval)).coerceAtLeast(0)
                        if (weeksToSkip > 1) weekIndex = weeksToSkip - 1
                    }
                    var emittedTotal = 0
                    var safetyWeeks = 0
                    val maxWeeks = if (hasExplicitCount) {
                        maxOf(2000, (explicitCount / sortedDays.size.coerceAtLeast(1)) + 100).coerceAtMost(20_000)
                    } else 2000
                    outer@ while (emittedTotal < explicitCount && safetyWeeks < maxWeeks) {
                        safetyWeeks++
                        val weekMonday = baseWeekMonday.plusDays(weekIndex * 7 * interval)
                        if (weekMonday > rangeEnd) break
                        if (untilDate != null && weekMonday > untilDate) break

                        for (isoDay in sortedDays) {
                            val candidate = weekMonday.plusDays(isoDay - 1)
                            if (candidate < baseStartDate) continue
                            if (untilDate != null && candidate > untilDate) break@outer
                            if (candidate > rangeEnd) break@outer
                            emitOccurrence(candidate)
                            emittedTotal++
                            if (emittedTotal >= explicitCount) break@outer
                        }
                        weekIndex++
                    }
                } else {
                    fun dateForStep(step: Int): CalDate = when (freq) {
                        RecurrenceFrequency.DAILY -> baseStartDate.plusDays(step * interval)
                        RecurrenceFrequency.WEEKLY -> baseStartDate.plusDays(step * 7 * interval)
                        RecurrenceFrequency.MONTHLY -> baseStartDate.plusMonths(step * interval)
                        RecurrenceFrequency.YEARLY -> baseStartDate.plusYears(step * interval)
                        RecurrenceFrequency.NONE -> baseStartDate
                    }

                    // For infinite recurrences without COUNT, fast-forward stepIndex close to rangeStart
                    // so historical events from years ago are never dropped and day-of-month never drifts
                    val spanDays = if (event.isAllDay) {
                        allDaySpanDays
                    } else {
                        ((durationMillis - 1L).coerceAtLeast(0L) / 86_400_000L).toInt()
                    }
                    var stepIndex = 0
                    if (!hasExplicitCount && baseStartDate < rangeStart) {
                        val skips = when (freq) {
                            RecurrenceFrequency.DAILY -> (baseStartDate.daysUntil(rangeStart) / interval).coerceAtLeast(0)
                            RecurrenceFrequency.WEEKLY -> (baseStartDate.daysUntil(rangeStart) / (7 * interval)).coerceAtLeast(0)
                            RecurrenceFrequency.MONTHLY -> {
                                val diffMonths = (rangeStart.year - baseStartDate.year) * 12 +
                                    (rangeStart.month - baseStartDate.month)
                                (diffMonths / interval).coerceAtLeast(0)
                            }
                            RecurrenceFrequency.YEARLY -> ((rangeStart.year - baseStartDate.year) / interval).coerceAtLeast(0)
                            RecurrenceFrequency.NONE -> 0
                        }
                        val lookbackSteps = when (freq) {
                            RecurrenceFrequency.DAILY -> maxOf(1, (spanDays + interval - 1) / interval + 1)
                            RecurrenceFrequency.WEEKLY -> maxOf(1, (spanDays + (7 * interval) - 1) / (7 * interval) + 1)
                            RecurrenceFrequency.MONTHLY -> maxOf(1, (spanDays + (28 * interval) - 1) / (28 * interval) + 1)
                            RecurrenceFrequency.YEARLY -> maxOf(1, (spanDays + (365 * interval) - 1) / (365 * interval) + 1)
                            RecurrenceFrequency.NONE -> 1
                        }
                        if (skips > lookbackSteps) {
                            stepIndex = skips - lookbackSteps
                        }
                    }

                    var safetyIterations = 0
                    val maxIterations = if (hasExplicitCount) maxOf(2000, explicitCount + 100).coerceAtMost(20_000) else 2000
                    while (stepIndex < explicitCount && safetyIterations < maxIterations) {
                        safetyIterations++
                        val occurrenceStart = dateForStep(stepIndex)
                        if (occurrenceStart > rangeEnd) break
                        if (untilDate != null && occurrenceStart > untilDate) break
                        emitOccurrence(occurrenceStart)
                        stepIndex++
                    }
                }
            }
        }
        return result.sortedWith(
            compareBy<UnifiedOccurrence> { !it.event.isAllDay }
                .thenBy { it.startMillis }
                .thenBy { it.event.title.lowercase() }
        )
    }

    private fun parseByDayIso(raw: String?): Set<Int> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(',')
            .mapNotNull { token ->
                val clean = token.trim().uppercase(Locale.US).takeLast(2)
                BYDAY_TO_ISO[clean]
            }
            .toSet()
    }

    private fun parseRRuleParams(rrule: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (part in rrule.split(';')) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                map[part.substring(0, eq).trim().uppercase(Locale.US)] =
                    part.substring(eq + 1).trim()
            }
        }
        return map
    }

    private fun parseRRuleUntilDate(raw: String): CalDate? {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 8) return null
        val y = digits.substring(0, 4).toIntOrNull() ?: return null
        val m = digits.substring(4, 6).toIntOrNull() ?: return null
        val d = digits.substring(6, 8).toIntOrNull() ?: return null
        if (y !in 1900..2200 || m !in 1..12) return null
        val maxDay = CalDate(y, m, 1).daysInMonth()
        if (d !in 1..maxDay) return null
        return CalDate(y, m, d)
    }

    fun expandEventsForRange(
        events: List<EventEntity>,
        calendarLookup: Map<Long, Pair<String, Long>>,
        rangeStart: CalDate,
        rangeEnd: CalDate
    ): List<EventOccurrence> {
        val unifiedEvents = events.map { ev ->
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
                source = CalendarSource.LOCAL,
                localEventId = ev.id,
                reminderMinutes = ev.reminderMinutes
            )
        }
        val unifiedCals = calendarLookup.map { (id, pair) ->
            "room_$id" to UnifiedCalendar(
                id = "room_$id",
                name = pair.first,
                accountLabel = null,
                colorHex = pair.second,
                isVisible = true,
                isReadOnly = false,
                source = CalendarSource.LOCAL,
                localCalendarId = id
            )
        }.toMap()
        val eventMap = events.associateBy { "room_${it.id}" }

        return expandUnifiedForRange(unifiedEvents, unifiedCals, rangeStart, rangeEnd).map { occ ->
            EventOccurrence(
                event = eventMap.getValue(occ.event.id),
                occurrenceDate = occ.occurrenceDate,
                startMillis = occ.startMillis,
                endMillis = occ.endMillis,
                calendarColorHex = occ.calendarColorHex,
                calendarName = occ.calendarName
            )
        }
    }
}
