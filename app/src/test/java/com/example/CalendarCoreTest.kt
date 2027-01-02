package com.example

import com.example.data.CalendarRepository
import com.example.data.backup.BackupCalendar
import com.example.data.backup.BackupEvent
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupPreferences
import com.example.data.backup.OfflineBackupCodec
import com.example.data.caldav.CalDavClient
import com.example.data.caldav.CalDavException
import com.example.data.caldav.ICalendarCodec
import com.example.data.local.EventEntity
import com.example.data.local.ThemePreference
import com.example.data.local.UserPreferences
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.CalendarSource
import com.example.domain.EventRecurrenceExpander
import com.example.domain.EventTextExtractor
import com.example.domain.HolidayProvider
import com.example.domain.HolidayRegion
import com.example.domain.RRuleSpec
import com.example.domain.RecurrenceEndType
import com.example.domain.RecurrencePreset
import com.example.domain.ReminderOption
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.birthYear
import com.example.domain.formatDisplayTitle
import com.example.domain.isBirthday
import com.example.notifications.ReminderScheduler
import com.example.ui.CalendarViewModel
import com.example.ui.DynamicIconManager
import com.example.ui.components.AdaptiveWidthClass
import com.example.ui.components.adaptiveWidthClassFor
import com.example.ui.screens.buildAgendaSections
import com.example.ui.screens.computeWeekDragTarget
import com.example.ui.screens.layoutDayTimedOccurrences
import com.example.ui.sheets.isLikelyPhoneNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class CalendarCoreTest {

    @Test
    fun `ics roundtrip preserves timed event fields`() {
        val start = CalDate(2026, 12, 29).toEpochMillis(14, 30)
        val end = CalDate(2026, 12, 29).toEpochMillis(15, 45)
        val original = EventEntity(
            id = 1L,
            calendarId = 1L,
            uid = "uid-test-123",
            title = "Team Sync, Q1",
            location = "Berlin; Raum 4",
            description = "Agenda:\n- CalDAV\n- F-Droid",
            startMillis = start,
            endMillis = end,
            isAllDay = false,
            recurrenceRule = "FREQ=WEEKLY"
        )

        val ics = ICalendarCodec.serializeEvent(original)
        val parsed = ICalendarCodec.parseVEvents(ics)

        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("uid-test-123", item.uid)
        assertEquals("Team Sync, Q1", item.title)
        assertEquals("Berlin; Raum 4", item.location)
        assertEquals("Agenda:\n- CalDAV\n- F-Droid", item.description)
        assertFalse(item.isAllDay)
        assertEquals("FREQ=WEEKLY", item.recurrenceRule)
        assertEquals(start, item.startMillis)
        assertEquals(end, item.endMillis)
    }

    @Test
    fun `ics parses all day event with unfolded lines and duration`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:all-day-1
            DTSTART;VALUE=DATE:20261231
            DURATION:P2D
            SUMMARY:Silvester
             Feier
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics)
        assertEquals(1, parsed.size)
        val ev = parsed.first()
        assertTrue(ev.isAllDay)
        assertEquals("SilvesterFeier", ev.title)
        assertEquals(CalDate(2026, 12, 31), CalDate.fromEpochMillis(ev.startMillis))
        assertEquals(CalDate(2027, 1, 1), CalDate.fromEpochMillis(ev.endMillis))
    }

    @Test
    fun `ics parses thunderbird tzid prefix and preserves interval count rrule`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:tb-1
            DTSTART;TZID=/freeassociation.sourceforge.net/Europe/Berlin:20261201T090000
            DURATION:PT45M
            RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=3
            SUMMARY:Biweekly Sync
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics)
        assertEquals(1, parsed.size)
        val ev = parsed.first()
        assertEquals("FREQ=WEEKLY;INTERVAL=2;COUNT=3", ev.recurrenceRule)
        assertEquals(45 * 60_000L, ev.endMillis - ev.startMillis)
    }

    @Test
    fun `recurrence expander respects interval and count and until`() {
        val baseStart = CalDate(2026, 12, 1).toEpochMillis(10, 0)
        val baseEnd = CalDate(2026, 12, 1).toEpochMillis(11, 0)
        val event = EventEntity(
            id = 5L,
            calendarId = 2L,
            uid = "biweekly-1",
            title = "Biweekly",
            startMillis = baseStart,
            endMillis = baseEnd,
            recurrenceRule = "FREQ=WEEKLY;INTERVAL=2;COUNT=2"
        )
        val lookup = mapOf(2L to ("Arbeit" to 0xFFFF453AL))

        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(event),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 31)
        )

        assertEquals(2, occurrences.size)
        assertEquals(CalDate(2026, 12, 1), occurrences[0].occurrenceDate)
        assertEquals(CalDate(2026, 12, 15), occurrences[1].occurrenceDate)
    }

    @Test
    fun `overlapping and overnight timed events lay out cleanly without collisions`() {
        val dec29 = CalDate(2026, 12, 29)
        val dec30 = CalDate(2026, 12, 30)
        val cal = UnifiedCalendar(
            id = "sys_1",
            name = "DAVx5",
            accountLabel = "DAVx5",
            colorHex = 0xFF0A84FFL,
            isVisible = true,
            isReadOnly = false,
            source = CalendarSource.SYSTEM_DAVX5,
            systemCalendarId = 1L
        )
        val e1 = UnifiedEvent(
            id = "sys_10",
            unifiedCalendarId = "sys_1",
            uid = "u1",
            title = "Meeting A",
            location = "",
            description = "",
            startMillis = dec29.toEpochMillis(10, 0),
            endMillis = dec29.toEpochMillis(11, 0),
            isAllDay = false,
            recurrenceRule = "",
            pendingSyncAction = "SYNCED",
            source = CalendarSource.SYSTEM_DAVX5
        )
        val e2 = e1.copy(
            id = "sys_11",
            uid = "u2",
            title = "Meeting B",
            startMillis = dec29.toEpochMillis(10, 30),
            endMillis = dec29.toEpochMillis(11, 30)
        )
        val overnight = e1.copy(
            id = "sys_12",
            uid = "u3",
            title = "Nachtschicht",
            startMillis = dec29.toEpochMillis(22, 0),
            endMillis = dec30.toEpochMillis(2, 0)
        )

        val calMap = mapOf(cal.id to cal)
        val occDec29 = EventRecurrenceExpander.expandUnifiedForRange(
            listOf(e1, e2, overnight), calMap, dec29, dec29
        )
        val layoutDec29 = layoutDayTimedOccurrences(dec29, occDec29)
        assertEquals(3, layoutDec29.size)
        val aLayout = layoutDec29.first { it.occurrence.event.id == "sys_10" }
        val bLayout = layoutDec29.first { it.occurrence.event.id == "sys_11" }
        assertEquals(2, aLayout.columnCount)
        assertEquals(2, bLayout.columnCount)
        assertTrue(aLayout.columnIndex != bLayout.columnIndex)

        val occDec30 = EventRecurrenceExpander.expandUnifiedForRange(
            listOf(overnight), calMap, dec30, dec30
        )
        val layoutDec30 = layoutDayTimedOccurrences(dec30, occDec30)
        assertEquals(1, layoutDec30.size)
        assertEquals(0, layoutDec30.first().startMinutes)
        assertEquals(120, layoutDec30.first().durationMinutes)
    }

    @Test
    fun `calDate isoWeekNumber and month calculations are accurate`() {
        val dec29 = CalDate(2026, 12, 29)
        assertEquals(2, dec29.dayOfWeekIso())
        assertEquals(53, dec29.isoWeekNumber())
        assertEquals(31, dec29.daysInMonth())
    }

    @Test
    fun `eventTextExtractor parses german date time range and location`() {
        val ref = CalDate(2026, 12, 29)
        val draft = EventTextExtractor.extractFromText(
            rawText = "Projektmeeting am 14.01.2027 von 10:00 - 11:30 Uhr\nOrt: Büro 3",
            referenceDate = ref
        )
        assertFalse(draft.isAllDay)
        assertEquals("Projektmeeting am 14.01.2027 von 10:00 - 11:30 Uhr", draft.title)
        assertEquals("Büro 3", draft.location)
        assertEquals(CalDate(2027, 1, 14), CalDate.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(10, 0), CalTime.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(11, 30), CalTime.fromEpochMillis(draft.endMillis))
    }

    @Test
    fun `eventTextExtractor parses written german month and single dot time`() {
        val ref = CalDate(2026, 12, 29)
        val draft = EventTextExtractor.extractFromText(
            rawText = "Zahnarzt am 5. März um 14.30 Uhr",
            referenceDate = ref
        )
        assertFalse(draft.isAllDay)
        assertEquals(CalDate(2027, 3, 5), CalDate.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(14, 30), CalTime.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(15, 30), CalTime.fromEpochMillis(draft.endMillis))
    }

    @Test
    fun `eventTextExtractor handles date after dots without misreading date digits as time`() {
        val ref = CalDate(2026, 12, 29)
        val draft = EventTextExtractor.extractFromText(
            rawText = "Treffen am 14.01.2027 um 16:30 Uhr",
            referenceDate = ref
        )
        assertFalse(draft.isAllDay)
        assertEquals(CalDate(2027, 1, 14), CalDate.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(16, 30), CalTime.fromEpochMillis(draft.startMillis))
    }

    @Test
    fun `calDate daysUntil calculates accurate difference across leap years`() {
        val d2020 = CalDate(2020, 1, 1)
        val d2021 = CalDate(2021, 1, 1)
        val d2026 = CalDate(2026, 12, 29)
        assertEquals(366, d2020.daysUntil(d2021))
        assertTrue(d2020.daysUntil(d2026) > 2500)
    }

    @Test
    fun `recurrence expander fast forwards years-old daily recurring event without drop`() {
        // Event started 6 years ago in 2020 with FREQ=DAILY
        val start2020 = CalDate(2020, 1, 1).toEpochMillis(9, 0)
        val end2020 = CalDate(2020, 1, 1).toEpochMillis(10, 0)
        val dailyEvent = EventEntity(
            id = 99L,
            calendarId = 1L,
            uid = "daily-old",
            title = "Daily Standup",
            startMillis = start2020,
            endMillis = end2020,
            recurrenceRule = "FREQ=DAILY"
        )
        val lookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL))
        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(dailyEvent),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 31)
        )
        // Must contain all 31 days of December 2026 despite event starting in 2020
        assertEquals(31, occurrences.size)
        assertEquals(CalDate(2026, 12, 1), occurrences.first().occurrenceDate)
        assertEquals(CalDate(2026, 12, 31), occurrences.last().occurrenceDate)
    }

    @Test
    fun `recurrence expander expands multi-day recurring events across all spanned days`() {
        val startDec5 = CalDate(2026, 12, 5).toEpochMillis(10, 0)
        val endDec7 = CalDate(2026, 12, 7).toEpochMillis(18, 0) // spans Dec 5, 6, 7
        val multiDay = EventEntity(
            id = 100L,
            calendarId = 1L,
            uid = "weekend-course",
            title = "Weekend Course",
            startMillis = startDec5,
            endMillis = endDec7,
            recurrenceRule = "FREQ=WEEKLY;INTERVAL=2"
        )
        val lookup = mapOf(1L to ("Persönlich" to 0xFF30D158L))
        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(multiDay),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 10)
        )
        // Dec 5, 6, 7 must all be emitted
        val days = occurrences.map { it.occurrenceDate }
        assertTrue(days.contains(CalDate(2026, 12, 5)))
        assertTrue(days.contains(CalDate(2026, 12, 6)))
        assertTrue(days.contains(CalDate(2026, 12, 7)))
    }

    @Test
    fun `timed event ending at exact midnight does not spill onto next day`() {
        val dec10Start = CalDate(2026, 12, 10).toEpochMillis(22, 0)
        val dec11Midnight = CalDate(2026, 12, 11).toEpochMillis(0, 0)
        val event = EventEntity(
            id = 101L,
            calendarId = 1L,
            uid = "midnight-end",
            title = "Abendtermin",
            startMillis = dec10Start,
            endMillis = dec11Midnight
        )
        val lookup = mapOf(1L to ("Persönlich" to 0xFF0A84FFL))
        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(event),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 10),
            rangeEnd = CalDate(2026, 12, 12)
        )
        assertEquals(1, occurrences.size)
        assertEquals(CalDate(2026, 12, 10), occurrences.first().occurrenceDate)
    }

    @Test
    fun `yearly interval recurrence preserves phase when fast-forwarded across years`() {
        val start2020 = CalDate(2020, 6, 15).toEpochMillis(10, 0)
        val end2020 = CalDate(2020, 6, 15).toEpochMillis(11, 0)
        val biennial = EventEntity(
            id = 102L,
            calendarId = 1L,
            uid = "biennial-check",
            title = "TÜV",
            startMillis = start2020,
            endMillis = end2020,
            recurrenceRule = "FREQ=YEARLY;INTERVAL=2"
        )
        val lookup = mapOf(1L to ("Persönlich" to 0xFF0A84FFL))
        val occ2026 = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(biennial),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 6, 1),
            rangeEnd = CalDate(2026, 6, 30)
        )
        val occ2025 = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(biennial),
            calendarLookup = lookup,
            rangeStart = CalDate(2025, 6, 1),
            rangeEnd = CalDate(2025, 6, 30)
        )
        assertEquals(1, occ2026.size)
        assertEquals(CalDate(2026, 6, 15), occ2026.first().occurrenceDate)
        assertEquals(0, occ2025.size)
    }

    @Test
    fun `ics roundtrip preserves literal backslash followed by n`() {
        val start = CalDate(2026, 12, 29).toEpochMillis(10, 0)
        val end = CalDate(2026, 12, 29).toEpochMillis(11, 0)
        val original = EventEntity(
            id = 103L,
            calendarId = 1L,
            uid = "escape-test",
            title = """C:\new\notes""",
            location = "",
            description = "Line1\nLine2",
            startMillis = start,
            endMillis = end
        )
        val ics = ICalendarCodec.serializeEvent(original)
        val parsed = ICalendarCodec.parseVEvents(ics).first()
        assertEquals("""C:\new\notes""", parsed.title)
        assertEquals("Line1\nLine2", parsed.description)
    }

    @Test
    fun `caldav blocks unencrypted http for public hosts and embedded credentials`() {
        val client = CalDavClient()
        assertThrows(CalDavException::class.java) {
            client.validateAndNormalizeUrl("http://cloud.example.org/dav", allowInsecureHttp = false)
        }
        assertThrows(CalDavException::class.java) {
            client.validateAndNormalizeUrl("http://cloud.example.org/dav", allowInsecureHttp = true)
        }
        assertThrows(CalDavException::class.java) {
            client.validateAndNormalizeUrl("https://alice:secret@cloud.example.org/dav", allowInsecureHttp = false)
        }
        val valid = client.validateAndNormalizeUrl("cloud.example.org/remote.php/dav", allowInsecureHttp = false)
        assertTrue(valid.isHttps)
    }

    @Test
    fun `caldav blocks cross-origin redirects, embedded credentials, and https downgrade`() {
        val client = CalDavClient()
        val base = client.validateAndNormalizeUrl("https://cloud.example.org/remote.php/dav", allowInsecureHttp = false)

        val sameOrigin = client.resolveSameOriginUrl(base, "/remote.php/dav/calendars/alice/", allowInsecureHttp = false)
        assertEquals("https://cloud.example.org/remote.php/dav/calendars/alice/", sameOrigin.toString())

        assertThrows(CalDavException::class.java) {
            client.resolveSameOriginUrl(base, "https://attacker.example/steal", allowInsecureHttp = false)
        }
        assertThrows(CalDavException::class.java) {
            client.resolveSameOriginUrl(base, "http://cloud.example.org/remote.php/dav", allowInsecureHttp = false)
        }
        assertThrows(CalDavException::class.java) {
            client.resolveSameOriginUrl(base, "https://user:pass@cloud.example.org/remote.php/dav", allowInsecureHttp = false)
        }
    }

    @Test
    fun `caldav uid sanitizer neutralizes path traversal characters`() {
        val sanitized = CalendarRepository.sanitizeUidForHref("../../etc/passwd?token=1#frag")
        assertTrue(sanitized.isNotBlank())
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("?"))
        assertFalse(sanitized.contains("#"))
    }

    @Test
    fun `eventTextExtractor bounds oversized untrusted text safely`() {
        val ref = CalDate(2026, 12, 29)
        val hugeInput = "Termin am 14.01.2027 um 10:00 Uhr\n" + "A".repeat(50_000)
        val draft = EventTextExtractor.extractFromText(rawText = hugeInput, referenceDate = ref)
        assertTrue(draft.description.length <= 10_000)
        assertEquals(CalDate(2027, 1, 14), CalDate.fromEpochMillis(draft.startMillis))
    }

    @Test
    fun `ics ignores nested VALARM properties so VEVENT fields are not overwritten`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:valarm-test-1
            DTSTART:20261215T090000Z
            DURATION:PT1H
            SUMMARY:Wichtiges Meeting
            DESCRIPTION:Projektbesprechung
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:-PT15M
            DURATION:PT15M
            SUMMARY:Alarm Reminder
            DESCRIPTION:Erinnerung
            END:VALARM
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics)
        assertEquals(1, parsed.size)
        val ev = parsed.first()
        assertEquals("Wichtiges Meeting", ev.title)
        assertEquals("Projektbesprechung", ev.description)
        assertEquals(60 * 60_000L, ev.endMillis - ev.startMillis)
    }

    @Test
    fun `ics safely skips malformed out-of-range dates without crashing`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:bad-date-1
            DTSTART;VALUE=DATE:20260230
            SUMMARY:Ungültig
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics)
        assertTrue(parsed.isEmpty())
    }

    @Test
    fun `monthly recurrence starting on 31st does not drift to 28th after february`() {
        val jan31Start = CalDate(2026, 1, 31).toEpochMillis(10, 0)
        val jan31End = CalDate(2026, 1, 31).toEpochMillis(11, 0)
        val monthly = EventEntity(
            id = 201L,
            calendarId = 1L,
            uid = "month-end-31",
            title = "Monatsabschluss",
            startMillis = jan31Start,
            endMillis = jan31End,
            recurrenceRule = "FREQ=MONTHLY"
        )
        val lookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL))
        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(monthly),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 1, 1),
            rangeEnd = CalDate(2026, 4, 30)
        )
        val dates = occurrences.map { it.occurrenceDate }
        assertEquals(
            listOf(
                CalDate(2026, 1, 31),
                CalDate(2026, 2, 28),
                CalDate(2026, 3, 31),
                CalDate(2026, 4, 30)
            ),
            dates
        )
    }

    @Test
    fun `eventTextExtractor extracts colon time followed by sentence period`() {
        val ref = CalDate(2026, 12, 29)
        val draft = EventTextExtractor.extractFromText(
            rawText = "Treffen am 14.01.2027 um 10:30.",
            referenceDate = ref
        )
        assertFalse(draft.isAllDay)
        assertEquals(CalDate(2027, 1, 14), CalDate.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(10, 30), CalTime.fromEpochMillis(draft.startMillis))
    }

    @Test
    fun `caldav blocks cross-port same-host redirect`() {
        val client = CalDavClient()
        val base = client.validateAndNormalizeUrl("https://cloud.example.org/dav", allowInsecureHttp = false)
        assertThrows(CalDavException::class.java) {
            client.resolveSameOriginUrl(base, "https://cloud.example.org:8443/dav", allowInsecureHttp = false)
        }
    }

    @Test
    fun `holidayProvider computes accurate Easter and regional DACH holidays for 2026`() {
        // Easter Sunday 2026 is April 5, 2026
        assertEquals(CalDate(2026, 4, 5), HolidayProvider.easterSunday(2026))
        // Buß- und Bettag 2026 (Wed before Nov 23): Nov 18, 2026
        assertEquals(CalDate(2026, 11, 18), HolidayProvider.bussUndBettag(2026))

        val deAll = HolidayProvider.holidaysForYear(2026, HolidayRegion.DE_ALL).map { it.date }
        assertTrue(deAll.contains(CalDate(2026, 4, 3)))  // Good Friday
        assertTrue(deAll.contains(CalDate(2026, 5, 14))) // Ascension
        assertTrue(deAll.contains(CalDate(2026, 5, 25))) // Whit Monday
        assertTrue(deAll.contains(CalDate(2026, 10, 3))) // German Unity Day
        assertFalse(deAll.contains(CalDate(2026, 1, 6))) // Epiphany is regional only

        val deBy = HolidayProvider.holidaysForYear(2026, HolidayRegion.DE_BY).map { it.date }
        assertTrue(deBy.contains(CalDate(2026, 1, 6)))   // Epiphany
        assertTrue(deBy.contains(CalDate(2026, 6, 4)))   // Corpus Christi (Easter + 60)
        assertTrue(deBy.contains(CalDate(2026, 8, 15)))  // Assumption
        assertTrue(deBy.contains(CalDate(2026, 11, 1)))  // All Saints

        val deBe = HolidayProvider.holidaysForYear(2026, HolidayRegion.DE_BE).map { it.date }
        assertTrue(deBe.contains(CalDate(2026, 3, 8)))   // Women's Day

        val at = HolidayProvider.holidaysForYear(2026, HolidayRegion.AT).map { it.date }
        assertTrue(at.contains(CalDate(2026, 10, 26)))   // Austrian National Day

        val ch = HolidayProvider.holidaysForYear(2026, HolidayRegion.CH).map { it.date }
        assertTrue(ch.contains(CalDate(2026, 8, 1)))     // Swiss National Day

        assertTrue(HolidayProvider.holidaysForYear(2026, HolidayRegion.NONE).isEmpty())
    }

    @Test
    fun `recurrence expander supports BYDAY weekdays skipping weekends with COUNT and UNTIL`() {
        // 2026-12-07 is a Monday
        val startMon = CalDate(2026, 12, 7).toEpochMillis(9, 0)
        val endMon = CalDate(2026, 12, 7).toEpochMillis(9, 30)
        val weekdayStandup = EventEntity(
            id = 301L,
            calendarId = 1L,
            uid = "weekday-standup",
            title = "Standup",
            startMillis = startMon,
            endMillis = endMon,
            recurrenceRule = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;COUNT=7"
        )
        val lookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL))
        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(weekdayStandup),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 31)
        )
        assertEquals(7, occurrences.size)
        // Mon 7..Fri 11 (5 days), skips Sat 12 & Sun 13, then Mon 14, Tue 15
        assertEquals(
            listOf(
                CalDate(2026, 12, 7),
                CalDate(2026, 12, 8),
                CalDate(2026, 12, 9),
                CalDate(2026, 12, 10),
                CalDate(2026, 12, 11),
                CalDate(2026, 12, 14),
                CalDate(2026, 12, 15)
            ),
            occurrences.map { it.occurrenceDate }
        )
    }

    @Test
    fun `rruleSpec roundtrips presets count and until dates accurately`() {
        val weekdaysUntil = RRuleSpec(
            preset = RecurrencePreset.WEEKDAYS,
            endType = RecurrenceEndType.UNTIL_DATE,
            untilDate = CalDate(2027, 3, 15)
        )
        val encodedAllDay = weekdaysUntil.toRRuleString(isAllDay = true)
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;UNTIL=20270315", encodedAllDay)
        val parsedAllDay = RRuleSpec.parse(encodedAllDay)
        assertEquals(RecurrencePreset.WEEKDAYS, parsedAllDay.preset)
        assertEquals(RecurrenceEndType.UNTIL_DATE, parsedAllDay.endType)
        assertEquals(CalDate(2027, 3, 15), parsedAllDay.untilDate)

        val encodedTimed = weekdaysUntil.toRRuleString(isAllDay = false)
        assertTrue(encodedTimed.startsWith("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;UNTIL="))
        assertTrue(encodedTimed.endsWith("Z"))
        val parsedTimed = RRuleSpec.parse(encodedTimed)
        assertEquals(RecurrencePreset.WEEKDAYS, parsedTimed.preset)
        assertEquals(RecurrenceEndType.UNTIL_DATE, parsedTimed.endType)
        assertEquals(CalDate(2027, 3, 15), parsedTimed.untilDate)

        val biweeklyCount = RRuleSpec(
            preset = RecurrencePreset.BIWEEKLY,
            endType = RecurrenceEndType.COUNT,
            count = 12
        )
        val encoded2 = biweeklyCount.toRRuleString()
        assertEquals("FREQ=WEEKLY;INTERVAL=2;COUNT=12", encoded2)
        val parsed2 = RRuleSpec.parse(encoded2)
        assertEquals(RecurrencePreset.BIWEEKLY, parsed2.preset)
        assertEquals(RecurrenceEndType.COUNT, parsed2.endType)
        assertEquals(12, parsed2.count)
    }

    @Test
    fun `ics roundtrip preserves VALARM reminderMinutes without corrupting VEVENT`() {
        val start = CalDate(2026, 12, 29).toEpochMillis(14, 0)
        val end = CalDate(2026, 12, 29).toEpochMillis(15, 0)
        val with30m = EventEntity(
            id = 401L,
            calendarId = 1L,
            uid = "rem-30m",
            title = "Arzttermin",
            description = "Krankenkassenkarte mitnehmen",
            startMillis = start,
            endMillis = end,
            reminderMinutes = 30
        )
        val ics30 = ICalendarCodec.serializeEvent(with30m)
        assertTrue(ics30.contains("BEGIN:VALARM"))
        assertTrue(ics30.contains("TRIGGER:-PT30M"))
        val parsed30 = ICalendarCodec.parseVEvents(ics30).first()
        assertEquals("Arzttermin", parsed30.title)
        assertEquals("Krankenkassenkarte mitnehmen", parsed30.description)
        assertEquals(30, parsed30.reminderMinutes)

        val with1Day = with30m.copy(uid = "rem-1d", reminderMinutes = 1440)
        val ics1d = ICalendarCodec.serializeEvent(with1Day)
        assertTrue(ics1d.contains("TRIGGER:-P1D"))
        val parsed1d = ICalendarCodec.parseVEvents(ics1d).first()
        assertEquals(1440, parsed1d.reminderMinutes)

        val atTime = with30m.copy(uid = "rem-0", reminderMinutes = 0)
        val ics0 = ICalendarCodec.serializeEvent(atTime)
        assertTrue(ics0.contains("TRIGGER:PT0S"))
        val parsed0 = ICalendarCodec.parseVEvents(ics0).first()
        assertEquals(0, parsed0.reminderMinutes)
        assertEquals(ReminderOption.AT_TIME, ReminderOption.fromMinutes(parsed0.reminderMinutes))
    }

    @Test
    fun `ics omitting VALARM yields null reminderMinutes so cleared reminders sync`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:no-alarm-1
            DTSTART:20261229T100000Z
            DTEND:20261229T110000Z
            SUMMARY:Kein Alarm
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics).first()
        assertNull(parsed.reminderMinutes)
    }

    @Test
    fun `ics EXDATE roundtrip and recurrence expander skip excluded dates`() {
        val start = CalDate(2026, 12, 1).toEpochMillis(9, 0)
        val end = CalDate(2026, 12, 1).toEpochMillis(10, 0)
        val original = EventEntity(
            id = 501L,
            calendarId = 1L,
            uid = "exdate-series",
            title = "Daily Standup",
            startMillis = start,
            endMillis = end,
            recurrenceRule = "FREQ=DAILY;COUNT=4",
            exDates = "2026-12-02,2026-12-04"
        )
        val ics = ICalendarCodec.serializeEvent(original)
        assertTrue(ics.contains("EXDATE:"))
        val parsed = ICalendarCodec.parseVEvents(ics).first()
        assertEquals("2026-12-02,2026-12-04", parsed.exDates)

        val lookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL))
        val occurrences = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(original),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 10)
        )
        // Total 4 instances (Dec 1,2,3,4), with Dec 2 & 4 excluded -> Dec 1 & Dec 3 remain
        assertEquals(
            listOf(CalDate(2026, 12, 1), CalDate(2026, 12, 3)),
            occurrences.map { it.occurrenceDate }
        )
    }

    @Test
    fun `birthday heuristics reject party titles and room numbers while calculating real ages`() {
        val party = UnifiedEvent(
            id = "e1",
            unifiedCalendarId = "room_1",
            uid = "u-party",
            title = "Geburtstagsfeier bei Max",
            location = "Raum 2024",
            description = "Raum 2024 im Gebäude B",
            startMillis = CalDate(2026, 5, 10).toEpochMillis(19, 0),
            endMillis = CalDate(2026, 5, 10).toEpochMillis(23, 0),
            isAllDay = false,
            recurrenceRule = "",
            pendingSyncAction = "SYNCED",
            source = CalendarSource.LOCAL
        )
        assertFalse(party.isBirthday("Persönlich"))
        assertNull(party.birthYear())

        val birthday = UnifiedEvent(
            id = "e2",
            unifiedCalendarId = "room_1",
            uid = "u-bday",
            title = "Anna Geburtstag",
            location = "",
            description = "Geburtsjahr: 1995",
            startMillis = CalDate(2020, 5, 10).toEpochMillis(0, 0),
            endMillis = CalDate(2020, 5, 10).toEpochMillis(23, 59),
            isAllDay = true,
            recurrenceRule = "FREQ=YEARLY",
            pendingSyncAction = "SYNCED",
            source = CalendarSource.LOCAL
        )
        assertTrue(birthday.isBirthday("Persönlich"))
        assertEquals(1995, birthday.birthYear())

        val occ2026 = UnifiedOccurrence(
            event = birthday,
            occurrenceDate = CalDate(2026, 5, 10),
            startMillis = CalDate(2026, 5, 10).toEpochMillis(0, 0),
            endMillis = CalDate(2026, 5, 10).toEpochMillis(23, 59),
            calendarColorHex = 0xFFFF2D55L,
            calendarName = "Persönlich"
        )
        assertTrue(occ2026.formatDisplayTitle().contains("31"))
    }

    @Test
    fun `holidayProvider virtual calendar and exportable events cover region years`() {
        val vCal = HolidayProvider.virtualCalendar(HolidayRegion.DE_BY)
        assertTrue(vCal.isReadOnly)
        assertEquals(CalendarSource.HOLIDAY, vCal.source)

        val events2026 = HolidayProvider.eventsForYears(HolidayRegion.DE_BY, setOf(2026))
        assertTrue(events2026.any { it.uid.contains("2026") && it.isAllDay })
        assertTrue(events2026.all { it.unifiedCalendarId == vCal.id })
    }

    @Test
    fun `recurrence expander preserves local wall-clock hour across DST spring-forward`() {
        val prevTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
            // 2026-03-29 is Europe/Berlin spring-forward (CET -> CEST)
            val startMar28 = CalDate(2026, 3, 28).toEpochMillis(9, 0)
            val endMar28 = CalDate(2026, 3, 28).toEpochMillis(10, 0)
            val daily = EventEntity(
                id = 601L,
                calendarId = 1L,
                uid = "dst-test",
                title = "Morgenrunde",
                startMillis = startMar28,
                endMillis = endMar28,
                recurrenceRule = "FREQ=DAILY;COUNT=3"
            )
            val occurrences = EventRecurrenceExpander.expandEventsForRange(
                events = listOf(daily),
                calendarLookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL)),
                rangeStart = CalDate(2026, 3, 28),
                rangeEnd = CalDate(2026, 3, 30)
            )
            assertEquals(3, occurrences.size)
            occurrences.forEach { occ ->
                assertEquals(CalTime(9, 0), CalTime.fromEpochMillis(occ.startMillis))
                assertEquals(CalTime(10, 0), CalTime.fromEpochMillis(occ.endMillis))
            }
        } finally {
            TimeZone.setDefault(prevTz)
        }
    }

    @Test
    fun `ics ignores positive VALARM trigger duration after start`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:pos-alarm-1
            DTSTART:20261229T100000Z
            DTEND:20261229T110000Z
            SUMMARY:Nachlauf-Alarm
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:+PT15M
            END:VALARM
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics).first()
        assertNull(parsed.reminderMinutes)
    }

    @Test
    fun `holidayProvider virtualCalendar preserves explicit visibility state`() {
        val hidden = HolidayProvider.virtualCalendar(HolidayRegion.DE_ALL, isVisible = false)
        assertFalse(hidden.isVisible)
        assertTrue(hidden.isReadOnly)

        val visible = HolidayProvider.virtualCalendar(HolidayRegion.DE_ALL, isVisible = true)
        assertTrue(visible.isVisible)
    }

    @Test
    fun `recurrence expander preserves trailing multi-day daily occurrence when fast-forwarding`() {
        // Multi-day all-day event (3 days long) repeating every 5 days starting in 2024
        val start2024 = CalDate(2024, 1, 1).toEpochMillis(0, 0)
        val end2024 = CalDate(2024, 1, 3).toEpochMillis(23, 59)
        val multiDaily = EventEntity(
            id = 701L,
            calendarId = 1L,
            uid = "multi-daily-ff",
            title = "3-Tage-Sprint",
            startMillis = start2024,
            endMillis = end2024,
            isAllDay = true,
            recurrenceRule = "FREQ=DAILY;INTERVAL=5"
        )
        // Find an actual occurrence start after 2026-12-01 and probe starting on its 2nd day
        val probe = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(multiDaily),
            calendarLookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL)),
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 10)
        )
        val firstOccStart = probe.first().occurrenceDate
        val secondDay = firstOccStart.plusDays(1)
        val tailOnly = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(multiDaily),
            calendarLookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL)),
            rangeStart = secondDay,
            rangeEnd = secondDay
        )
        assertEquals(1, tailOnly.size)
        assertEquals(secondDay, tailOnly.first().occurrenceDate)
    }

    @Test
    fun `ics falls back to second VALARM when first trigger is positive`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:multi-alarm-1
            DTSTART:20261229T100000Z
            DTEND:20261229T110000Z
            SUMMARY:Doppel-Alarm
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:+PT10M
            END:VALARM
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:-PT15M
            END:VALARM
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics).first()
        assertEquals(15, parsed.reminderMinutes)
    }

    @Test
    fun `calDate toEpochMillis resolves nonexistent DST spring-forward hour without crashing`() {
        val berlin = TimeZone.getTimeZone("Europe/Berlin")
        // 2026-03-29 02:30 does not exist in Europe/Berlin (clocks jump 02:00 -> 03:00)
        val millis = CalDate(2026, 3, 29).toEpochMillis(2, 30, berlin)
        assertEquals(CalDate(2026, 3, 29), CalDate.fromEpochMillis(millis, berlin))
        assertEquals(CalTime(3, 30), CalTime.fromEpochMillis(millis, berlin))
    }

    @Test
    fun `eventTextExtractor extracts colon time range followed by sentence period`() {
        val ref = CalDate(2026, 12, 29)
        val draft = EventTextExtractor.extractFromText(
            rawText = "Meeting am 14.01.2027 von 10:00 - 11:30.",
            referenceDate = ref
        )
        assertFalse(draft.isAllDay)
        assertEquals(CalDate(2027, 1, 14), CalDate.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(10, 0), CalTime.fromEpochMillis(draft.startMillis))
        assertEquals(CalTime(11, 30), CalTime.fromEpochMillis(draft.endMillis))
    }

    @Test
    fun `reminderScheduler computeSnoozeTriggerMillis adds bounded minutes`() {
        val base = 1_700_000_000_000L
        assertEquals(base + 15 * 60_000L, ReminderScheduler.computeSnoozeTriggerMillis(base, 15))
        assertEquals(base + 60 * 60_000L, ReminderScheduler.computeSnoozeTriggerMillis(base, 60))
        // Clamps out-of-range inputs safely
        assertEquals(base + 1 * 60_000L, ReminderScheduler.computeSnoozeTriggerMillis(base, 0))
        assertEquals(base + 24 * 60 * 60_000L, ReminderScheduler.computeSnoozeTriggerMillis(base, 5000))
    }

    @Test
    fun `computeWeekDragTarget snaps 15m vertically clamps days and respects BYDAY lock`() {
        // Move +2 columns right and +45 min down (hourHeightPx = 100 -> 75px = 45m)
        val res = computeWeekDragTarget(
            originDayIndex = 1,
            originStartMinutes = 9 * 60,
            dragDeltaX = 195f,
            dragDeltaY = 75f,
            colWidthPx = 100f,
            hourHeightPx = 100f,
            allowDayShift = true
        )
        assertEquals(3, res.targetDayIndex)
        assertEquals(9 * 60 + 45, res.targetStartMinutes)

        // Clamps beyond week bounds and day bounds
        val clamped = computeWeekDragTarget(
            originDayIndex = 5,
            originStartMinutes = 23 * 60,
            dragDeltaX = 500f,
            dragDeltaY = 400f,
            colWidthPx = 100f,
            hourHeightPx = 100f,
            allowDayShift = true
        )
        assertEquals(6, clamped.targetDayIndex)
        assertEquals(23 * 60 + 45, clamped.targetStartMinutes)

        // BYDAY recurring events lock horizontal column shift while allowing vertical time drag
        val lockedDay = computeWeekDragTarget(
            originDayIndex = 2,
            originStartMinutes = 10 * 60,
            dragDeltaX = 300f,
            dragDeltaY = -50f,
            colWidthPx = 100f,
            hourHeightPx = 100f,
            allowDayShift = false
        )
        assertEquals(2, lockedDay.targetDayIndex)
        assertEquals(9 * 60 + 30, lockedDay.targetStartMinutes)
    }

    @Test
    fun `buildAgendaSections includes anchor day emits month banners and filters out of range`() {
        val anchor = CalDate(2026, 12, 30)
        val jan2 = CalDate(2027, 1, 2)
        val feb10 = CalDate(2027, 2, 10)
        val pastDay = CalDate(2026, 12, 20)

        fun makeOcc(id: String, date: CalDate): UnifiedOccurrence {
            val ev = UnifiedEvent(
                id = id,
                unifiedCalendarId = "room_1",
                uid = id,
                title = "Event $id",
                location = "",
                description = "",
                startMillis = date.toEpochMillis(10, 0),
                endMillis = date.toEpochMillis(11, 0),
                isAllDay = false,
                recurrenceRule = "",
                pendingSyncAction = "SYNCED",
                source = CalendarSource.LOCAL
            )
            return UnifiedOccurrence(
                event = ev,
                occurrenceDate = date,
                startMillis = ev.startMillis,
                endMillis = ev.endMillis,
                calendarColorHex = 0xFF0A84FFL,
                calendarName = "Persönlich"
            )
        }

        val sections = buildAgendaSections(
            anchorDate = anchor,
            daysAhead = 30,
            occurrences = listOf(
                makeOcc("past", pastDay),
                makeOcc("jan", jan2),
                makeOcc("too_far", feb10)
            )
        )

        // Anchor day (empty) + Jan 2 (inside 30d window); past and feb10 excluded
        assertEquals(listOf(anchor, jan2), sections.map { it.date })
        assertTrue(sections[0].occurrences.isEmpty())
        assertTrue(sections[0].showMonthBanner)
        assertEquals(1, sections[1].occurrences.size)
        assertTrue(sections[1].showMonthBanner)
    }

    @Test
    fun `offlineBackupCodec roundtrips calendars pre-1970 birthdays escapes and preferences`() {
        val prefs = UserPreferences(
            themePreference = ThemePreference.LIGHT,
            firstDayMonday = false,
            showWeekNumbers = false,
            defaultDurationMinutes = 45,
            defaultReminderMinutes = 30,
            monthSplitMode = false,
            hiddenSystemCalendarIds = setOf(42L),
            holidayRegion = HolidayRegion.DE_BY,
            holidaysVisible = true,
            calDavSyncIntervalHours = 6
        )
        val pre1970Start = CalDate(1965, 5, 10).toEpochMillis(0, 0)
        val pre1970End = CalDate(1965, 5, 10).toEpochMillis(23, 59)
        assertTrue(pre1970Start < 0L)

        val payload = BackupPayload(
            version = BackupPayload.CURRENT_VERSION,
            exportedAt = 1_798_700_000_000L,
            preferences = BackupPreferences.fromUserPreferences(prefs),
            calendars = listOf(
                BackupCalendar(
                    name = "Privat & \"Familie\"",
                    colorHex = 0xFF30D158L,
                    isVisible = true,
                    events = listOf(
                        BackupEvent(
                            uid = "uid-1",
                            title = "Oma Geburtstag 🎂",
                            location = "München\\Zentrum",
                            description = "Zeile 1\nZeile 2\tTab",
                            startMillis = pre1970Start,
                            endMillis = pre1970End,
                            isAllDay = true,
                            recurrenceRule = "FREQ=YEARLY",
                            exDates = "2025-05-10",
                            reminderMinutes = 1440
                        ),
                        BackupEvent(
                            uid = "uid-2",
                            title = "Kein Alarm",
                            location = "",
                            description = "",
                            startMillis = CalDate(2027, 1, 15).toEpochMillis(14, 0),
                            endMillis = CalDate(2027, 1, 15).toEpochMillis(15, 0),
                            isAllDay = false,
                            recurrenceRule = "",
                            exDates = "",
                            reminderMinutes = null
                        )
                    )
                )
            )
        )

        val encoded = OfflineBackupCodec.encode(payload)
        assertFalse(encoded.contains("password", ignoreCase = true))

        val decoded = OfflineBackupCodec.decode(encoded).getOrThrow()
        assertEquals(BackupPayload.CURRENT_VERSION, decoded.version)
        assertEquals(1, decoded.calendars.size)
        val cal = decoded.calendars.first()
        assertEquals("Privat & \"Familie\"", cal.name)
        assertEquals(0xFF30D158L, cal.colorHex)
        assertEquals(2, cal.events.size)

        val restoredBday = cal.events[0]
        assertEquals("Oma Geburtstag 🎂", restoredBday.title)
        assertEquals("München\\Zentrum", restoredBday.location)
        assertEquals("Zeile 1\nZeile 2\tTab", restoredBday.description)
        assertEquals(pre1970Start, restoredBday.startMillis)
        assertEquals(1440, restoredBday.reminderMinutes)
        assertEquals("2025-05-10", restoredBday.exDates)
        assertNull(cal.events[1].reminderMinutes)

        // Restoring preferences keeps device-local hiddenSystemCalendarIds intact
        val restoredPrefs = decoded.preferences.toUserPreferences(existingHiddenSystemIds = setOf(99L))
        assertEquals(ThemePreference.LIGHT, restoredPrefs.themePreference)
        assertFalse(restoredPrefs.firstDayMonday)
        assertEquals(45, restoredPrefs.defaultDurationMinutes)
        assertEquals(30, restoredPrefs.defaultReminderMinutes)
        assertEquals(HolidayRegion.DE_BY, restoredPrefs.holidayRegion)
        assertEquals(6, restoredPrefs.calDavSyncIntervalHours)
        assertEquals(setOf(99L), restoredPrefs.hiddenSystemCalendarIds)
    }

    @Test
    fun `offlineBackupCodec rejects foreign json unsupported version and trailing garbage`() {
        assertTrue(OfflineBackupCodec.decode("""{"app":"OtherApp","version":1,"calendars":[]}""").isFailure)
        assertTrue(OfflineBackupCodec.decode("""{"app":"Kalendarium","version":99,"calendars":[]}""").isFailure)
        assertTrue(OfflineBackupCodec.decode("""{"app":"Kalendarium","version":1,"calendars":[]} trailing""").isFailure)
        assertTrue(OfflineBackupCodec.decode("not json at all").isFailure)
    }

    @Test
    fun `shiftExDates shifts valid ISO dates across year boundary and leaves unchanged when delta is zero`() {
        assertEquals(
            "2027-01-02,2027-01-09",
            CalendarViewModel.shiftExDates("2026-12-30, 2027-01-06", 3)
        )
        assertEquals("2026-12-30", CalendarViewModel.shiftExDates("2026-12-30", 0))
        assertEquals("", CalendarViewModel.shiftExDates("", 2))
    }

    @Test
    fun `layoutDayTimedOccurrences handles late night 23-50 to 23-59 event without crashing`() {
        val date = CalDate(2026, 12, 31)
        val start = date.toEpochMillis(23, 50)
        val end = date.toEpochMillis(23, 59)
        val ev = UnifiedEvent(
            id = "late-1",
            unifiedCalendarId = "local:1",
            uid = "late-uid-1",
            title = "Später Termin",
            location = "",
            description = "",
            startMillis = start,
            endMillis = end,
            isAllDay = false,
            recurrenceRule = "",
            exDates = "",
            pendingSyncAction = "",
            source = CalendarSource.LOCAL,
            localEventId = 1L,
            isReadOnly = false
        )
        val occ = UnifiedOccurrence(
            event = ev,
            occurrenceDate = date,
            startMillis = start,
            endMillis = end,
            calendarColorHex = 0xFF0A84FFL,
            calendarName = "Lokal"
        )
        val layouts = layoutDayTimedOccurrences(date, listOf(occ))
        assertEquals(1, layouts.size)
        assertEquals(23 * 60 + 50, layouts[0].startMinutes)
        assertEquals(25, layouts[0].durationMinutes)
    }

    @Test
    fun `rruleSpec preserves custom interval and byDay when changing count or until`() {
        val parsed = RRuleSpec.parse("FREQ=WEEKLY;INTERVAL=3;BYDAY=MO,WE;COUNT=5")
        assertEquals(RecurrencePreset.WEEKLY, parsed.preset)
        assertEquals(3, parsed.customInterval)
        assertEquals("MO,WE", parsed.customByDay)
        assertEquals(5, parsed.count)

        val editedCount = parsed.copy(count = 8)
        assertEquals("FREQ=WEEKLY;INTERVAL=3;BYDAY=MO,WE;COUNT=8", editedCount.toRRuleString(isAllDay = true))

        val editedUntil = parsed.copy(
            endType = RecurrenceEndType.UNTIL_DATE,
            untilDate = CalDate(2027, 6, 30)
        )
        assertEquals("FREQ=WEEKLY;INTERVAL=3;BYDAY=MO,WE;UNTIL=20270630", editedUntil.toRRuleString(isAllDay = true))
    }

    @Test
    fun `timed birthday party is not misclassified as birthday`() {
        val date = CalDate(2026, 10, 12)
        val timedParty = UnifiedEvent(
            id = "party-1",
            unifiedCalendarId = "local:1",
            uid = "party-uid-1",
            title = "Geburtstagsfeier Max (geb. 1990)",
            location = "Kneipe",
            description = "Abends feiern",
            startMillis = date.toEpochMillis(19, 0),
            endMillis = date.toEpochMillis(23, 0),
            isAllDay = false,
            recurrenceRule = "",
            exDates = "",
            pendingSyncAction = "",
            source = CalendarSource.LOCAL,
            localEventId = 1L,
            isReadOnly = false
        )
        assertFalse(timedParty.isBirthday())

        val allDayBday = timedParty.copy(
            id = "bday-1",
            title = "Max Geburtstag (geb. 1990)",
            startMillis = date.toEpochMillis(0, 0),
            endMillis = date.toEpochMillis(23, 59),
            isAllDay = true
        )
        assertTrue(allDayBday.isBirthday())
    }

    @Test
    fun `eventTextExtractor does not treat decimal prices as times`() {
        val ref = CalDate(2026, 12, 29)
        val priceDraft = EventTextExtractor.extractFromText(
            rawText = "Kino am 14.01.2027 12.50 EUR",
            referenceDate = ref
        )
        assertTrue(priceDraft.isAllDay)

        val dotTimeDraft = EventTextExtractor.extractFromText(
            rawText = "Kino am 14.01.2027 14.30 Uhr",
            referenceDate = ref
        )
        assertFalse(dotTimeDraft.isAllDay)
        assertEquals(CalTime(14, 30), CalTime.fromEpochMillis(dotTimeDraft.startMillis))
    }

    @Test
    fun `ics parses recurrenceId skips RELATED=END alarm and distinguishes P1M from PT15M`() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:series-exc-1
            DTSTART:20261215T090000Z
            DURATION:PT1H
            SUMMARY:Master
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER;RELATED=END:-PT5M
            END:VALARM
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:-P1M
            END:VALARM
            END:VEVENT
            BEGIN:VEVENT
            UID:series-exc-1
            RECURRENCE-ID:20261222T090000Z
            DTSTART:20261222T110000Z
            DURATION:PT1H
            SUMMARY:Moved Exception
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = ICalendarCodec.parseVEvents(ics)
        assertEquals(2, parsed.size)
        val master = parsed.firstOrNull { it.recurrenceId.isBlank() }
        val exception = parsed.firstOrNull { it.recurrenceId.isNotBlank() }
        assertEquals("Master", master?.title)
        assertEquals("Moved Exception", exception?.title)
        assertEquals("20261222T090000Z", exception?.recurrenceId)
        // P1M = ~30 days (43200 min), NOT 15 minutes; RELATED=END alarm was skipped
        assertEquals(43200, master?.reminderMinutes)
    }

    @Test
    fun `recurrence expander supports multi-day weekly lookback high COUNT and invalid COUNT`() {
        val lookup = mapOf(1L to ("Arbeit" to 0xFF0A84FFL))
        // Multi-day weekly event starting Friday 2026-12-04 and ending Sunday 2026-12-06
        val weekendTrip = EventEntity(
            id = 601L,
            calendarId = 1L,
            uid = "weekend-weekly",
            title = "Wochenende",
            startMillis = CalDate(2026, 12, 4).toEpochMillis(0, 0),
            endMillis = CalDate(2026, 12, 6).toEpochMillis(23, 59),
            isAllDay = true,
            recurrenceRule = "FREQ=WEEKLY"
        )
        // Querying Sunday 2026-12-13 alone must still include the 2026-12-11..13 occurrence
        val singleDayOccs = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(weekendTrip),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 13),
            rangeEnd = CalDate(2026, 12, 13)
        )
        assertEquals(1, singleDayOccs.size)

        // Invalid COUNT=abc should still allow fast-forwarding far into the future
        val invalidCountDaily = EventEntity(
            id = 602L,
            calendarId = 1L,
            uid = "invalid-count",
            title = "Täglich",
            startMillis = CalDate(2015, 1, 1).toEpochMillis(9, 0),
            endMillis = CalDate(2015, 1, 1).toEpochMillis(10, 0),
            recurrenceRule = "FREQ=DAILY;COUNT=abc"
        )
        val futureOccs = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(invalidCountDaily),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 2)
        )
        assertEquals(2, futureOccs.size)

        // Explicit COUNT > 2000 must continue counting past 2000
        val highCountDaily = EventEntity(
            id = 603L,
            calendarId = 1L,
            uid = "high-count",
            title = "Lange Serie",
            startMillis = CalDate(2020, 1, 1).toEpochMillis(8, 0),
            endMillis = CalDate(2020, 1, 1).toEpochMillis(8, 30),
            recurrenceRule = "FREQ=DAILY;COUNT=2600"
        )
        val highCountOccs = EventRecurrenceExpander.expandEventsForRange(
            events = listOf(highCountDaily),
            calendarLookup = lookup,
            rangeStart = CalDate(2026, 12, 1),
            rangeEnd = CalDate(2026, 12, 3)
        )
        assertEquals(3, highCountOccs.size)
    }

    @Test
    fun `shiftRRuleUntil shifts date-only and UTC timestamp UNTIL values`() {
        assertEquals(
            "FREQ=WEEKLY;UNTIL=20270102",
            CalendarViewModel.shiftRRuleUntil("FREQ=WEEKLY;UNTIL=20261230", 3)
        )
        assertEquals(
            "FREQ=DAILY;UNTIL=20270102T235959Z;INTERVAL=2",
            CalendarViewModel.shiftRRuleUntil("FREQ=DAILY;UNTIL=20261230T235959Z;INTERVAL=2", 3)
        )
        assertEquals(
            "FREQ=WEEKLY;UNTIL=20261230",
            CalendarViewModel.shiftRRuleUntil("FREQ=WEEKLY;UNTIL=20261230", 0)
        )
    }

    @Test
    fun `isLikelyPhoneNumber rejects ISO dates while accepting real phone numbers`() {
        assertFalse(isLikelyPhoneNumber("2026-12-31"))
        assertFalse(isLikelyPhoneNumber("2026/12/31"))
        assertTrue(isLikelyPhoneNumber("+49 30 1234567"))
        assertTrue(isLikelyPhoneNumber("0170-1234567"))
    }

    @Test
    fun `offlineBackupCodec preserves updatedAt timestamp`() {
        val payload = BackupPayload(
            version = BackupPayload.CURRENT_VERSION,
            exportedAt = 1_700_000_000_000L,
            preferences = BackupPreferences(
                themePreference = ThemePreference.DARK.name,
                firstDayMonday = true,
                showWeekNumbers = false,
                defaultDurationMinutes = 60,
                defaultReminderMinutes = null,
                monthSplitMode = false,
                holidayRegion = HolidayRegion.NONE.name,
                holidaysVisible = false,
                calDavSyncIntervalHours = 0
            ),
            calendars = listOf(
                BackupCalendar(
                    name = "Test",
                    colorHex = 0xFF0A84FFL,
                    isVisible = true,
                    events = listOf(
                        BackupEvent(
                            uid = "u-1",
                            title = "A",
                            location = "",
                            description = "",
                            startMillis = CalDate(2026, 12, 1).toEpochMillis(10, 0),
                            endMillis = CalDate(2026, 12, 1).toEpochMillis(11, 0),
                            isAllDay = false,
                            recurrenceRule = "",
                            exDates = "",
                            reminderMinutes = null,
                            updatedAt = 1_765_000_000_123L
                        )
                    )
                )
            )
        )
        val decoded = OfflineBackupCodec.decode(OfflineBackupCodec.encode(payload)).getOrThrow()
        assertEquals(1_765_000_000_123L, decoded.calendars.first().events.first().updatedAt)
    }

    @Test
    fun `dynamicIconManager resolves static and clamped day aliases across all 32 entries`() {
        assertEquals("com.example.LauncherAliasDefault", DynamicIconManager.targetAliasClass(false, 15))
        assertEquals("com.example.LauncherAliasDay01", DynamicIconManager.targetAliasClass(true, 1))
        assertEquals("com.example.LauncherAliasDay09", DynamicIconManager.targetAliasClass(true, 9))
        assertEquals("com.example.LauncherAliasDay31", DynamicIconManager.targetAliasClass(true, 31))
        // Clamps out-of-range days safely
        assertEquals("com.example.LauncherAliasDay01", DynamicIconManager.dayAliasClass(0))
        assertEquals("com.example.LauncherAliasDay31", DynamicIconManager.dayAliasClass(42))

        val all = DynamicIconManager.allAliasClasses()
        assertEquals(32, all.size)
        assertEquals(32, all.toSet().size)
        assertEquals(DynamicIconManager.DEFAULT_ALIAS_CLASS, all.first())
    }

    @Test
    fun `offlineBackupCodec roundtrips dynamicAppIcon and defaults missing legacy key to true`() {
        val prefsOff = UserPreferences(dynamicAppIcon = false)
        val payload = BackupPayload(
            version = BackupPayload.CURRENT_VERSION,
            exportedAt = 1_700_000_000_000L,
            preferences = BackupPreferences.fromUserPreferences(prefsOff),
            calendars = emptyList()
        )
        val encoded = OfflineBackupCodec.encode(payload)
        val decoded = OfflineBackupCodec.decode(encoded).getOrThrow()
        assertFalse(decoded.preferences.dynamicAppIcon)
        assertFalse(decoded.preferences.toUserPreferences(existingHiddenSystemIds = emptySet()).dynamicAppIcon)

        // Legacy backup JSON without dynamicAppIcon field must default to true
        val legacyJson = encoded.replace(Regex(",\\s*\"dynamicAppIcon\":\\s*(true|false)"), "")
        assertFalse(legacyJson.contains("dynamicAppIcon"))
        val decodedLegacy = OfflineBackupCodec.decode(legacyJson).getOrThrow()
        assertTrue(decodedLegacy.preferences.dynamicAppIcon)
        assertTrue(decodedLegacy.preferences.toUserPreferences(existingHiddenSystemIds = emptySet()).dynamicAppIcon)
    }

    @Test
    fun `adaptiveWidthClassFor maps compact medium and expanded M3 breakpoints accurately`() {
        assertEquals(AdaptiveWidthClass.COMPACT, adaptiveWidthClassFor(360f))
        assertEquals(AdaptiveWidthClass.COMPACT, adaptiveWidthClassFor(599.9f))
        assertEquals(AdaptiveWidthClass.MEDIUM, adaptiveWidthClassFor(600f))
        assertEquals(AdaptiveWidthClass.MEDIUM, adaptiveWidthClassFor(839.9f))
        assertEquals(AdaptiveWidthClass.EXPANDED, adaptiveWidthClassFor(840f))
        assertEquals(AdaptiveWidthClass.EXPANDED, adaptiveWidthClassFor(1280f))
    }

    @Test
    fun `dynamicIconManager nextMidnightTriggerMillis targets 00 00 05 next day across year boundary`() {
        val berlin = TimeZone.getTimeZone("Europe/Berlin")
        val lateDec31 = CalDate(2026, 12, 31).toEpochMillis(23, 50, berlin)
        val trigger = DynamicIconManager.nextMidnightTriggerMillis(lateDec31, berlin)
        assertTrue(trigger > lateDec31)
        assertEquals(CalDate(2027, 1, 1), CalDate.fromEpochMillis(trigger, berlin))
        assertEquals(CalTime(0, 0), CalTime.fromEpochMillis(trigger, berlin))
    }
}
