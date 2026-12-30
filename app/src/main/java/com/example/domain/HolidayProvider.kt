package com.example.domain

import com.example.data.local.SyncAction

enum class HolidayRegion(
    val labelDe: String,
    val labelEn: String
) {
    NONE("Aus", "Off"),
    DE_ALL("Deutschland (Bundesweit)", "Germany (Nationwide)"),
    DE_BW("Deutschland – Baden-Württemberg", "Germany – Baden-Württemberg"),
    DE_BY("Deutschland – Bayern", "Germany – Bavaria"),
    DE_BE("Deutschland – Berlin", "Germany – Berlin"),
    DE_BB("Deutschland – Brandenburg", "Germany – Brandenburg"),
    DE_HB("Deutschland – Bremen", "Germany – Bremen"),
    DE_HH("Deutschland – Hamburg", "Germany – Hamburg"),
    DE_HE("Deutschland – Hessen", "Germany – Hesse"),
    DE_MV("Deutschland – Mecklenburg-Vorpommern", "Germany – Mecklenburg-Vorpommern"),
    DE_NI("Deutschland – Niedersachsen", "Germany – Lower Saxony"),
    DE_NW("Deutschland – Nordrhein-Westfalen", "Germany – North Rhine-Westphalia"),
    DE_RP("Deutschland – Rheinland-Pfalz", "Germany – Rhineland-Palatinate"),
    DE_SL("Deutschland – Saarland", "Germany – Saarland"),
    DE_SN("Deutschland – Sachsen", "Germany – Saxony"),
    DE_ST("Deutschland – Sachsen-Anhalt", "Germany – Saxony-Anhalt"),
    DE_SH("Deutschland – Schleswig-Holstein", "Germany – Schleswig-Holstein"),
    DE_TH("Deutschland – Thüringen", "Germany – Thuringia"),
    AT("Österreich", "Austria"),
    CH("Schweiz (Bundesweit)", "Switzerland (National)");

    fun displayLabel(): String = if (CalDate.isEnglishLocale()) labelEn else labelDe
}

/**
 * 100% offline public holiday calculator for Germany (including all 16 federal states),
 * Austria, and Switzerland using the Anonymous Gregorian Easter algorithm.
 */
object HolidayProvider {

    const val HOLIDAY_CALENDAR_ID = "offline_holidays"
    const val HOLIDAY_COLOR_HEX = 0xFF64D2FFL

    data class PublicHoliday(
        val date: CalDate,
        val titleDe: String,
        val titleEn: String
    ) {
        fun localizedTitle(): String = if (CalDate.isEnglishLocale()) titleEn else titleDe
    }

    /**
     * Anonymous Gregorian algorithm (Meeus/Jones/Butcher) for Easter Sunday.
     */
    fun easterSunday(year: Int): CalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return CalDate(year, month, day)
    }

    /**
     * Buß- und Bettag (Saxony): Wednesday before November 23.
     */
    fun bussUndBettag(year: Int): CalDate {
        val nov23 = CalDate(year, 11, 23)
        // ISO: Mon=1, Tue=2, Wed=3, Thu=4, Fri=5, Sat=6, Sun=7
        val dow = nov23.dayOfWeekIso()
        val backDays = when {
            dow > 3 -> dow - 3
            else -> dow + 4
        }
        return nov23.plusDays(-backDays)
    }

    fun holidaysForYear(year: Int, region: HolidayRegion): List<PublicHoliday> {
        if (region == HolidayRegion.NONE) return emptyList()
        val easter = easterSunday(year)
        val list = mutableListOf<PublicHoliday>()

        fun add(date: CalDate, de: String, en: String) {
            list.add(PublicHoliday(date, de, en))
        }

        when (region) {
            HolidayRegion.NONE -> Unit
            HolidayRegion.AT -> {
                add(CalDate(year, 1, 1), "Neujahr", "New Year's Day")
                add(CalDate(year, 1, 6), "Heilige Drei Könige", "Epiphany")
                add(easter.plusDays(1), "Ostermontag", "Easter Monday")
                add(CalDate(year, 5, 1), "Staatsfeiertag", "National Holiday")
                add(easter.plusDays(39), "Christi Himmelfahrt", "Ascension Day")
                add(easter.plusDays(50), "Pfingstmontag", "Whit Monday")
                add(easter.plusDays(60), "Fronleichnam", "Corpus Christi")
                add(CalDate(year, 8, 15), "Mariä Himmelfahrt", "Assumption Day")
                add(CalDate(year, 10, 26), "Nationalfeiertag", "Austrian National Day")
                add(CalDate(year, 11, 1), "Allerheiligen", "All Saints' Day")
                add(CalDate(year, 12, 8), "Mariä Empfängnis", "Immaculate Conception")
                add(CalDate(year, 12, 25), "Christtag", "Christmas Day")
                add(CalDate(year, 12, 26), "Stefanitag", "St. Stephen's Day")
            }
            HolidayRegion.CH -> {
                add(CalDate(year, 1, 1), "Neujahrstag", "New Year's Day")
                add(easter.plusDays(-2), "Karfreitag", "Good Friday")
                add(easter.plusDays(1), "Ostermontag", "Easter Monday")
                add(easter.plusDays(39), "Auffahrt", "Ascension Day")
                add(easter.plusDays(50), "Pfingstmontag", "Whit Monday")
                add(CalDate(year, 8, 1), "Bundesfeiertag", "Swiss National Day")
                add(CalDate(year, 12, 25), "Weihnachten", "Christmas Day")
                add(CalDate(year, 12, 26), "Stephanstag", "St. Stephen's Day")
            }
            else -> {
                // Germany nationwide holidays
                add(CalDate(year, 1, 1), "Neujahr", "New Year's Day")
                add(easter.plusDays(-2), "Karfreitag", "Good Friday")
                add(easter.plusDays(1), "Ostermontag", "Easter Monday")
                add(CalDate(year, 5, 1), "Tag der Arbeit", "Labour Day")
                add(easter.plusDays(39), "Christi Himmelfahrt", "Ascension Day")
                add(easter.plusDays(50), "Pfingstmontag", "Whit Monday")
                add(CalDate(year, 10, 3), "Tag der Deutschen Einheit", "German Unity Day")
                add(CalDate(year, 12, 25), "1. Weihnachtstag", "Christmas Day")
                add(CalDate(year, 12, 26), "2. Weihnachtstag", "Second Day of Christmas")

                // Regional German holidays
                if (region in setOf(HolidayRegion.DE_BW, HolidayRegion.DE_BY, HolidayRegion.DE_ST)) {
                    add(CalDate(year, 1, 6), "Heilige Drei Könige", "Epiphany")
                }
                if (region in setOf(HolidayRegion.DE_BE, HolidayRegion.DE_MV)) {
                    add(CalDate(year, 3, 8), "Internationaler Frauentag", "International Women's Day")
                }
                if (region == HolidayRegion.DE_BB) {
                    add(easter, "Ostersonntag", "Easter Sunday")
                    add(easter.plusDays(49), "Pfingstsonntag", "Whit Sunday")
                }
                if (region in setOf(
                        HolidayRegion.DE_BW, HolidayRegion.DE_BY, HolidayRegion.DE_HE,
                        HolidayRegion.DE_NW, HolidayRegion.DE_RP, HolidayRegion.DE_SL
                    )
                ) {
                    add(easter.plusDays(60), "Fronleichnam", "Corpus Christi")
                }
                if (region in setOf(HolidayRegion.DE_BY, HolidayRegion.DE_SL)) {
                    add(CalDate(year, 8, 15), "Mariä Himmelfahrt", "Assumption Day")
                }
                if (region == HolidayRegion.DE_TH) {
                    add(CalDate(year, 9, 20), "Weltkindertag", "World Children's Day")
                }
                if (region in setOf(
                        HolidayRegion.DE_BB, HolidayRegion.DE_HB, HolidayRegion.DE_HH,
                        HolidayRegion.DE_MV, HolidayRegion.DE_NI, HolidayRegion.DE_SN,
                        HolidayRegion.DE_ST, HolidayRegion.DE_SH, HolidayRegion.DE_TH
                    )
                ) {
                    add(CalDate(year, 10, 31), "Reformationstag", "Reformation Day")
                }
                if (region in setOf(
                        HolidayRegion.DE_BW, HolidayRegion.DE_BY, HolidayRegion.DE_NW,
                        HolidayRegion.DE_RP, HolidayRegion.DE_SL
                    )
                ) {
                    add(CalDate(year, 11, 1), "Allerheiligen", "All Saints' Day")
                }
                if (region == HolidayRegion.DE_SN) {
                    add(bussUndBettag(year), "Buß- und Bettag", "Day of Repentance and Prayer")
                }
            }
        }
        return list.sortedBy { it.date }
    }

    fun virtualCalendar(region: HolidayRegion, isVisible: Boolean = true): UnifiedCalendar {
        val en = CalDate.isEnglishLocale()
        return UnifiedCalendar(
            id = HOLIDAY_CALENDAR_ID,
            name = if (en) "Public Holidays" else "Feiertage",
            accountLabel = region.displayLabel(),
            colorHex = HOLIDAY_COLOR_HEX,
            isVisible = isVisible,
            isReadOnly = true,
            source = CalendarSource.HOLIDAY
        )
    }

    fun eventsForYears(region: HolidayRegion, years: Iterable<Int>): List<UnifiedEvent> {
        if (region == HolidayRegion.NONE) return emptyList()
        val out = mutableListOf<UnifiedEvent>()
        for (y in years.distinct().sorted()) {
            for (h in holidaysForYear(y, region)) {
                out.add(toUnifiedEvent(region, h))
            }
        }
        return out
    }

    private fun toUnifiedEvent(region: HolidayRegion, holiday: PublicHoliday): UnifiedEvent {
        val startMs = holiday.date.toEpochMillis(0, 0)
        val endMs = holiday.date.toEpochMillis(23, 59)
        return UnifiedEvent(
            id = "holiday_${region.name}_${holiday.date.toIsoString()}",
            unifiedCalendarId = HOLIDAY_CALENDAR_ID,
            uid = "holiday-${region.name}-${holiday.date.toIsoString()}",
            title = holiday.localizedTitle(),
            location = region.displayLabel(),
            description = if (CalDate.isEnglishLocale()) {
                "Offline public holiday (${region.labelEn})"
            } else {
                "Gesetzlicher Feiertag – lokal berechnet (${region.labelDe})"
            },
            startMillis = startMs,
            endMillis = endMs,
            isAllDay = true,
            recurrenceRule = "",
            pendingSyncAction = SyncAction.SYNCED,
            source = CalendarSource.HOLIDAY,
            isReadOnly = true
        )
    }

    fun occurrencesForRange(
        region: HolidayRegion,
        rangeStart: CalDate,
        rangeEnd: CalDate
    ): List<UnifiedOccurrence> {
        if (region == HolidayRegion.NONE) return emptyList()
        val calName = if (CalDate.isEnglishLocale()) "Public Holidays" else "Feiertage"
        val out = mutableListOf<UnifiedOccurrence>()
        for (y in rangeStart.year..rangeEnd.year) {
            for (h in holidaysForYear(y, region)) {
                if (h.date in rangeStart..rangeEnd) {
                    val event = toUnifiedEvent(region, h)
                    out.add(
                        UnifiedOccurrence(
                            event = event,
                            occurrenceDate = h.date,
                            startMillis = event.startMillis,
                            endMillis = event.endMillis,
                            calendarColorHex = HOLIDAY_COLOR_HEX,
                            calendarName = calName
                        )
                    )
                }
            }
        }
        return out
    }
}
