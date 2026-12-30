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
 * Expands single, multi-day, and recurring events (including INTERVAL, COUNT, and UNTIL)
 * into concrete day-scoped occurrences.
 */
object EventRecurrenceExpander {

    fun expandUnifiedForRange(
        events: List<UnifiedEvent>,
        calendarLookup: Map<String, UnifiedCalendar>,
        rangeStart: CalDate,
        rangeEnd: CalDate
    ): List<UnifiedOccurrence> {
        val result = mutableListOf<UnifiedOccurrence>()
        for (event in events) {
            val cal = calendarLookup[event.unifiedCalendarId]
            val calName = cal?.name ?: "Kalender"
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
                val hasExplicitCount = params.containsKey("COUNT")
                val explicitCount = params["COUNT"]?.toIntOrNull() ?: Int.MAX_VALUE
                val untilDate = params["UNTIL"]?.let { parseRRuleUntilDate(it) }

                val baseStartDate = CalDate.fromEpochMillis(event.startMillis)
                val durationMillis = (event.endMillis - event.startMillis).coerceAtLeast(0L)
                val durationDays = (durationMillis / 86_400_000L).toInt()
                var occurrenceStart = baseStartDate
                var countEmitted = 0

                // For infinite recurrences without COUNT, fast-forward occurrenceStart
                // close to rangeStart so historical events from years ago are not dropped
                if (!hasExplicitCount && occurrenceStart < rangeStart) {
                    when (freq) {
                        RecurrenceFrequency.DAILY -> {
                            val diffDays = occurrenceStart.daysUntil(rangeStart)
                            val step = interval
                            val skips = (diffDays / step).coerceAtLeast(0)
                            if (skips > 1) {
                                occurrenceStart = occurrenceStart.plusDays((skips - 1) * step)
                            }
                        }
                        RecurrenceFrequency.WEEKLY -> {
                            val diffDays = occurrenceStart.daysUntil(rangeStart)
                            val step = 7 * interval
                            val skips = (diffDays / step).coerceAtLeast(0)
                            if (skips > 1) {
                                occurrenceStart = occurrenceStart.plusDays((skips - 1) * step)
                            }
                        }
                        RecurrenceFrequency.MONTHLY -> {
                            val diffMonths = (rangeStart.year - occurrenceStart.year) * 12 +
                                (rangeStart.month - occurrenceStart.month)
                            val skips = (diffMonths / interval).coerceAtLeast(0)
                            if (skips > 1) {
                                occurrenceStart = occurrenceStart.plusMonths((skips - 1) * interval)
                            }
                        }
                        RecurrenceFrequency.YEARLY -> {
                            val diffYears = (rangeStart.year - occurrenceStart.year).coerceAtLeast(0)
                            val skips = (diffYears / interval).coerceAtLeast(0)
                            if (skips > 1) {
                                occurrenceStart = occurrenceStart.plusYears((skips - 1) * interval)
                            }
                        }
                        RecurrenceFrequency.NONE -> Unit
                    }
                }

                var safetyIterations = 0
                while (occurrenceStart <= rangeEnd && countEmitted < explicitCount && safetyIterations < 2000) {
                    safetyIterations++
                    if (untilDate != null && occurrenceStart > untilDate) break

                    val time = CalTime.fromEpochMillis(event.startMillis)
                    val occStartMillis = if (event.isAllDay) {
                        occurrenceStart.toEpochMillis(0, 0)
                    } else {
                        occurrenceStart.toEpochMillis(time.hour, time.minute)
                    }
                    val occEndMillis = occStartMillis + durationMillis
                    val occEndDay = if (event.isAllDay) {
                        occurrenceStart.plusDays(durationDays)
                    } else {
                        CalDate.fromEpochMillis((occEndMillis - 1L).coerceAtLeast(occStartMillis))
                            .let { if (it < occurrenceStart) occurrenceStart else it }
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

                    countEmitted++
                    occurrenceStart = when (freq) {
                        RecurrenceFrequency.DAILY -> occurrenceStart.plusDays(interval)
                        RecurrenceFrequency.WEEKLY -> occurrenceStart.plusDays(7 * interval)
                        RecurrenceFrequency.MONTHLY -> occurrenceStart.plusMonths(interval)
                        RecurrenceFrequency.YEARLY -> occurrenceStart.plusYears(interval)
                        RecurrenceFrequency.NONE -> break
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
                pendingSyncAction = ev.pendingSyncAction,
                source = CalendarSource.LOCAL,
                localEventId = ev.id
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
