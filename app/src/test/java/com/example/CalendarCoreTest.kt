package com.example

import com.example.data.CalendarRepository
import com.example.data.caldav.CalDavClient
import com.example.data.caldav.CalDavException
import com.example.data.caldav.ICalendarCodec
import com.example.data.local.EventEntity
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.CalendarSource
import com.example.domain.EventRecurrenceExpander
import com.example.domain.EventTextExtractor
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.ui.screens.layoutDayTimedOccurrences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
