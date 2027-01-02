package com.example.data.system

import android.Manifest
import android.accounts.Account
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.example.data.local.SyncAction
import com.example.domain.CalDate
import com.example.domain.CalendarSource
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.TimeZone

/**
 * Reads and writes Android CalendarProvider (CalendarContract) calendars, events, and expanded
 * instances, providing full native compatibility with DAVx5 (including RRULE, EXDATE, RDATE,
 * and exception overrides).
 */
class SystemCalendarDataSource(private val context: Context) {

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        if (hasReadPermission()) {
            context.contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI,
                true,
                observer
            )
            context.contentResolver.registerContentObserver(
                CalendarContract.Calendars.CONTENT_URI,
                true,
                observer
            )
        }
        trySend(Unit)
        awaitClose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    suspend fun getSystemCalendars(hiddenSystemCalendarIds: Set<Long>): List<UnifiedCalendar> =
        withContext(Dispatchers.IO) {
            if (!hasReadPermission()) return@withContext emptyList()
            val canWrite = hasWritePermission()
            val result = mutableListOf<UnifiedCalendar>()
            val projection = arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.ACCOUNT_TYPE,
                CalendarContract.Calendars.CALENDAR_COLOR,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
            )
            runCatching {
                context.contentResolver.query(
                    CalendarContract.Calendars.CONTENT_URI,
                    projection,
                    "${CalendarContract.Calendars.DELETED} != 1",
                    null,
                    "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                    val accNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                    val accTypeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                    val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                    val accessIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)

                    while (cursor.moveToNext()) {
                        val sysId = cursor.getLong(idIdx)
                        val rawName = cursor.getString(nameIdx)
                        val en = CalDate.isEnglishLocale()
                        val name = when (rawName?.trim()) {
                            "calendar_displayname_local" -> if (en) "Device Calendar" else "Gerätekalender"
                            null, "" -> if (en) "System Calendar" else "Systemkalender"
                            else -> rawName
                        }
                        val accName = cursor.getString(accNameIdx)
                        val accType = cursor.getString(accTypeIdx) ?: ""
                        val rawColor = cursor.getInt(colorIdx)
                        val access = cursor.getInt(accessIdx)
                        val isReadOnly = !canWrite || access < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                        val label = when {
                            accType.contains("davdroid", ignoreCase = true) ||
                                accType.contains("bitfire", ignoreCase = true) ->
                                "DAVx⁵ · ${accName ?: "CalDAV"}"
                            accName.isNullOrBlank() || accName == "account_name_local" ->
                                if (en) "Local (Device)" else "Lokal (Gerät)"
                            else -> accName
                        }
                        val argbHex = (0xFF000000L or (rawColor.toLong() and 0x00FFFFFFL))
                        result.add(
                            UnifiedCalendar(
                                id = "sys_$sysId",
                                name = name,
                                accountLabel = label,
                                colorHex = if (rawColor == 0) 0xFF0A84FFL else argbHex,
                                isVisible = sysId !in hiddenSystemCalendarIds,
                                isReadOnly = isReadOnly,
                                source = CalendarSource.SYSTEM_DAVX5,
                                systemCalendarId = sysId
                            )
                        )
                    }
                }
            }
            result
        }

    suspend fun getSystemEvents(calendars: List<UnifiedCalendar>): List<UnifiedEvent> =
        withContext(Dispatchers.IO) {
            if (!hasReadPermission()) return@withContext emptyList()
            val visibleCalMap = calendars
                .filter { it.isVisible && it.systemCalendarId != null }
                .associateBy { it.systemCalendarId!! }
            if (visibleCalMap.isEmpty()) return@withContext emptyList()

            val result = mutableListOf<UnifiedEvent>()
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.DURATION,
                CalendarContract.Events.ALL_DAY,
                CalendarContract.Events.RRULE,
                CalendarContract.Events.EXDATE,
                CalendarContract.Events.UID_2445
            )
            val reminderByEventId = loadReminderMinutesMap()
            val selection = "${CalendarContract.Events.DELETED} != 1 AND " +
                "${CalendarContract.Events.ORIGINAL_ID} IS NULL AND " +
                "(${CalendarContract.Events.STATUS} IS NULL OR ${CalendarContract.Events.STATUS} != ${CalendarContract.Events.STATUS_CANCELED})"

            runCatching {
                context.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    projection,
                    selection,
                    null,
                    "${CalendarContract.Events.DTSTART} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
                    val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.CALENDAR_ID)
                    val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                    val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
                    val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
                    val startIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                    val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
                    val durIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DURATION)
                    val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
                    val rruleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.RRULE)
                    val exDateIdx = cursor.getColumnIndex(CalendarContract.Events.EXDATE)
                    val uidIdx = cursor.getColumnIndex(CalendarContract.Events.UID_2445)

                    while (cursor.moveToNext()) {
                        val sysCalId = cursor.getLong(calIdIdx)
                        val cal = visibleCalMap[sysCalId] ?: continue
                        val sysEventId = cursor.getLong(idIdx)
                        if (cursor.isNull(startIdx)) continue
                        val rawStart = cursor.getLong(startIdx)

                        val isAllDay = cursor.getInt(allDayIdx) == 1
                        val rawEnd = if (!cursor.isNull(endIdx)) cursor.getLong(endIdx) else 0L
                        val durationStr = cursor.getString(durIdx)

                        val (startMillis, endMillis) = normalizeStartEnd(
                            rawStart = rawStart,
                            rawEnd = rawEnd,
                            durationStr = durationStr,
                            isAllDay = isAllDay
                        )

                        val rrule = cursor.getString(rruleIdx).orEmpty().trim()
                        val rawExDate = if (exDateIdx >= 0) cursor.getString(exDateIdx).orEmpty() else ""
                        val normalizedExDates = parseSystemExDatesToIso(rawExDate)
                        val uid = if (uidIdx >= 0) cursor.getString(uidIdx).orEmpty() else ""

                        val untitled = if (CalDate.isEnglishLocale()) "Untitled" else "Ohne Titel"
                        result.add(
                            UnifiedEvent(
                                id = "sys_$sysEventId",
                                unifiedCalendarId = cal.id,
                                uid = uid.ifBlank { "sys-$sysEventId" },
                                title = cursor.getString(titleIdx)?.takeIf { it.isNotBlank() } ?: untitled,
                                location = cursor.getString(locIdx).orEmpty(),
                                description = cursor.getString(descIdx).orEmpty(),
                                startMillis = startMillis,
                                endMillis = endMillis,
                                isAllDay = isAllDay,
                                recurrenceRule = rrule,
                                exDates = normalizedExDates,
                                pendingSyncAction = SyncAction.SYNCED,
                                source = CalendarSource.SYSTEM_DAVX5,
                                systemEventId = sysEventId,
                                isReadOnly = cal.isReadOnly,
                                reminderMinutes = reminderByEventId[sysEventId]
                            )
                        )
                    }
                }
            }
            result
        }

    private fun loadReminderMinutesMap(): Map<Long, Int> {
        val map = mutableMapOf<Long, Int>()
        runCatching {
            val projection = arrayOf(
                CalendarContract.Reminders.EVENT_ID,
                CalendarContract.Reminders.MINUTES
            )
            context.contentResolver.query(
                CalendarContract.Reminders.CONTENT_URI,
                projection,
                null,
                null,
                "${CalendarContract.Reminders.MINUTES} ASC"
            )?.use { cursor ->
                val evIdx = cursor.getColumnIndexOrThrow(CalendarContract.Reminders.EVENT_ID)
                val minIdx = cursor.getColumnIndexOrThrow(CalendarContract.Reminders.MINUTES)
                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(evIdx)
                    val mins = cursor.getInt(minIdx)
                    if (mins >= 0 && !map.containsKey(eventId)) {
                        map[eventId] = mins
                    }
                }
            }
        }
        return map
    }

    /**
     * Queries Android's CalendarContract.Instances for exact DAVx5 / System Calendar occurrences,
     * faithfully handling RRULE (INTERVAL, BYDAY, COUNT, UNTIL), EXDATE, RDATE, and moved exceptions.
     */
    suspend fun getSystemOccurrencesForRange(
        calendars: List<UnifiedCalendar>,
        masterEventsById: Map<Long, UnifiedEvent>,
        rangeStart: CalDate,
        rangeEnd: CalDate
    ): List<UnifiedOccurrence> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        val visibleCalMap = calendars
            .filter { it.isVisible && it.systemCalendarId != null }
            .associateBy { it.systemCalendarId!! }
        if (visibleCalMap.isEmpty()) return@withContext emptyList()

        // Pad query bounds by 1 day on each side so UTC all-day boundaries are always included
        val queryStartMillis = rangeStart.plusDays(-1).toEpochMillis(0, 0)
        val queryEndMillis = rangeEnd.plusDays(2).toEpochMillis(0, 0)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.RRULE,
            CalendarContract.Instances.STATUS
        )

        val out = mutableListOf<UnifiedOccurrence>()
        runCatching {
            CalendarContract.Instances.query(
                context.contentResolver,
                projection,
                queryStartMillis,
                queryEndMillis
            )?.use { cursor ->
                val eventIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val rruleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.RRULE)
                val statusIdx = cursor.getColumnIndex(CalendarContract.Instances.STATUS)

                while (cursor.moveToNext()) {
                    if (statusIdx >= 0 && !cursor.isNull(statusIdx) &&
                        cursor.getInt(statusIdx) == CalendarContract.Events.STATUS_CANCELED
                    ) {
                        continue
                    }
                    val sysCalId = cursor.getLong(calIdIdx)
                    val cal = visibleCalMap[sysCalId] ?: continue
                    val sysEventId = cursor.getLong(eventIdIdx)
                    val rawBegin = cursor.getLong(beginIdx)
                    val rawEnd = cursor.getLong(endIdx)
                    val isAllDay = cursor.getInt(allDayIdx) == 1

                    val (startMillis, endMillis) = if (isAllDay) {
                        val utc = TimeZone.getTimeZone("UTC")
                        val startDate = CalDate.fromEpochMillis(rawBegin, utc)
                        val endDate = if (rawEnd > rawBegin) {
                            val incl = CalDate.fromEpochMillis(rawEnd, utc).plusDays(-1)
                            if (incl < startDate) startDate else incl
                        } else startDate
                        startDate.toEpochMillis(0, 0) to endDate.toEpochMillis(23, 59)
                    } else {
                        rawBegin to (if (rawEnd > rawBegin) rawEnd else rawBegin + 3_600_000L)
                    }

                    val occStartDate = CalDate.fromEpochMillis(startMillis)
                    val occEndDate = if (isAllDay) {
                        CalDate.fromEpochMillis(endMillis)
                    } else {
                        CalDate.fromEpochMillis((endMillis - 1L).coerceAtLeast(startMillis))
                    }.let {
                        if (it < occStartDate) occStartDate else it
                    }
                    val instanceTitle = cursor.getString(titleIdx)?.takeIf { it.isNotBlank() }
                    val instanceLoc = cursor.getString(locIdx)
                    val instanceDesc = cursor.getString(descIdx)
                    val existingMaster = masterEventsById[sysEventId]
                    val masterEvent = if (existingMaster != null) {
                        existingMaster.copy(
                            title = instanceTitle ?: existingMaster.title,
                            location = instanceLoc ?: existingMaster.location,
                            description = instanceDesc ?: existingMaster.description
                        )
                    } else {
                        UnifiedEvent(
                            id = "sys_$sysEventId",
                            unifiedCalendarId = cal.id,
                            uid = "sys-$sysEventId",
                            title = instanceTitle
                                ?: if (CalDate.isEnglishLocale()) "Untitled" else "Ohne Titel",
                            location = instanceLoc.orEmpty(),
                            description = instanceDesc.orEmpty(),
                            startMillis = startMillis,
                            endMillis = endMillis,
                            isAllDay = isAllDay,
                            recurrenceRule = cursor.getString(rruleIdx).orEmpty().trim(),
                            pendingSyncAction = SyncAction.SYNCED,
                            source = CalendarSource.SYSTEM_DAVX5,
                            systemEventId = sysEventId,
                            isReadOnly = cal.isReadOnly
                        )
                    }

                    val clampedStart = if (occStartDate < rangeStart) rangeStart else occStartDate
                    val clampedEnd = if (occEndDate > rangeEnd) rangeEnd else occEndDate
                    var dayCursor = clampedStart
                    while (dayCursor <= clampedEnd) {
                        out.add(
                            UnifiedOccurrence(
                                event = masterEvent,
                                occurrenceDate = dayCursor,
                                startMillis = startMillis,
                                endMillis = endMillis,
                                calendarColorHex = cal.colorHex,
                                calendarName = cal.name
                            )
                        )
                        dayCursor = dayCursor.plusDays(1)
                    }
                }
            }
        }
        out
    }

    suspend fun insertOrUpdateSystemEvent(
        existingSystemEventId: Long?,
        systemCalendarId: Long,
        title: String,
        location: String,
        description: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        recurrenceRule: String,
        reminderMinutes: Int? = null,
        exDates: String? = null,
        previousReminderMinutes: Int? = null,
        hasPreviousReminderSnapshot: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val en = CalDate.isEnglishLocale()
            if (!hasWritePermission()) {
                throw SecurityException(if (en) "Missing calendar write permission." else "Kalender-Schreibberechtigung fehlt.")
            }
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, systemCalendarId)
                put(CalendarContract.Events.TITLE, title.trim().ifBlank { if (en) "New Event" else "Neuer Termin" })
                put(CalendarContract.Events.EVENT_LOCATION, location.trim())
                put(CalendarContract.Events.DESCRIPTION, description.trim())
                put(CalendarContract.Events.ALL_DAY, if (isAllDay) 1 else 0)
                if (isAllDay) {
                    val utc = TimeZone.getTimeZone("UTC")
                    val startDate = CalDate.fromEpochMillis(startMillis)
                    val endDate = CalDate.fromEpochMillis(endMillis).let {
                        if (it < startDate) startDate else it
                    }
                    put(CalendarContract.Events.DTSTART, startDate.toEpochMillis(0, 0, utc))
                    put(CalendarContract.Events.DTEND, endDate.plusDays(1).toEpochMillis(0, 0, utc))
                    put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                } else {
                    put(CalendarContract.Events.DTSTART, startMillis)
                    put(CalendarContract.Events.DTEND, if (endMillis > startMillis) endMillis else startMillis + 3_600_000L)
                    put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                }
                if (recurrenceRule.isNotBlank()) {
                    put(CalendarContract.Events.RRULE, recurrenceRule)
                    // CalendarContract requires DURATION instead of DTEND for recurring events in some sync adapters
                    if (isAllDay) {
                        val startDate = CalDate.fromEpochMillis(startMillis)
                        val endDate = CalDate.fromEpochMillis(endMillis).let {
                            if (it < startDate) startDate else it
                        }
                        var days = 1
                        var cursor = startDate
                        while (cursor < endDate && days < 365) {
                            cursor = cursor.plusDays(1)
                            days++
                        }
                        put(CalendarContract.Events.DURATION, "P${days}D")
                        putNull(CalendarContract.Events.DTEND)
                    } else {
                        val mins = (((if (endMillis > startMillis) endMillis else startMillis + 3_600_000L) - startMillis) / 60_000L).coerceAtLeast(1L)
                        put(CalendarContract.Events.DURATION, "PT${mins}M")
                        putNull(CalendarContract.Events.DTEND)
                    }
                    if (exDates != null) {
                        val formattedExDates = formatSystemExDates(exDates, startMillis, isAllDay)
                        if (formattedExDates.isNotEmpty()) {
                            put(CalendarContract.Events.EXDATE, formattedExDates)
                        } else {
                            putNull(CalendarContract.Events.EXDATE)
                        }
                    }
                } else {
                    putNull(CalendarContract.Events.RRULE)
                    putNull(CalendarContract.Events.DURATION)
                    putNull(CalendarContract.Events.EXDATE)
                }
            }
            val savedEventId = if (existingSystemEventId == null) {
                val insertedUri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                    ?: throw IllegalStateException(
                        if (en) "Could not write event to system calendar."
                        else "Termin konnte nicht in den Systemkalender geschrieben werden."
                    )
                ContentUris.parseId(insertedUri)
            } else {
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingSystemEventId)
                val updatedRows = context.contentResolver.update(uri, values, null, null)
                if (updatedRows <= 0) {
                    throw IllegalStateException(
                        if (en) "Event was no longer found in system calendar."
                        else "Termin wurde im Systemkalender nicht mehr gefunden."
                    )
                }
                existingSystemEventId
            }

            // Only rewrite CalendarContract.Reminders if creating a new event or the reminder actually changed,
            // so multiple reminders or METHOD_EMAIL alarms from DAVx5/Nextcloud are never silently wiped.
            val reminderChanged = existingSystemEventId == null ||
                !hasPreviousReminderSnapshot ||
                reminderMinutes != previousReminderMinutes
            if (reminderChanged) {
                runCatching {
                    context.contentResolver.delete(
                        CalendarContract.Reminders.CONTENT_URI,
                        "${CalendarContract.Reminders.EVENT_ID} = ?",
                        arrayOf(savedEventId.toString())
                    )
                    if (reminderMinutes != null && reminderMinutes >= 0) {
                        val remValues = ContentValues().apply {
                            put(CalendarContract.Reminders.EVENT_ID, savedEventId)
                            put(CalendarContract.Reminders.MINUTES, reminderMinutes)
                            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                        }
                        context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, remValues)
                    }
                }
            }
            Unit
        }
    }

    suspend fun deleteSystemEvent(systemEventId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val en = CalDate.isEnglishLocale()
            if (!hasWritePermission()) {
                throw SecurityException(if (en) "Missing calendar write permission." else "Kalender-Schreibberechtigung fehlt.")
            }
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, systemEventId)
            val deletedRows = context.contentResolver.delete(uri, null, null)
            if (deletedRows <= 0 && systemEventStillExists(systemEventId)) {
                throw IllegalStateException(
                    if (en) "This calendar event cannot be deleted (read-only or managed externally)."
                    else "Dieser Termin kann im Systemkalender nicht gelöscht werden (schreibgeschützt oder extern verwaltet)."
                )
            }
            Unit
        }
    }

    suspend fun excludeSystemOccurrenceDate(
        systemEventId: Long,
        occurrenceStartMillis: Long,
        occurrenceDate: CalDate,
        isAllDay: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val en = CalDate.isEnglishLocale()
            if (!hasWritePermission()) {
                throw SecurityException(if (en) "Missing calendar write permission." else "Kalender-Schreibberechtigung fehlt.")
            }
            val eventMeta = querySystemEventMeta(systemEventId)
            val effectiveAllDay = eventMeta?.isAllDay ?: isAllDay

            // If this row is already a recurrence exception (ORIGINAL_ID != null), cancel it directly
            // instead of inserting a nested exception under CONTENT_EXCEPTION_URI.
            if (eventMeta != null && eventMeta.originalId != null) {
                val rowUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, systemEventId)
                val cancelValues = ContentValues().apply {
                    put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED)
                }
                val updated = context.contentResolver.update(rowUri, cancelValues, null, null)
                if (updated <= 0) {
                    context.contentResolver.delete(rowUri, null, null)
                }
                return@runCatching
            }

            val originalInstanceTime = if (effectiveAllDay) {
                occurrenceDate.toEpochMillis(0, 0, TimeZone.getTimeZone("UTC"))
            } else {
                occurrenceStartMillis
            }

            // Android's CalendarProvider2 automatically copies ORIGINAL_ALL_DAY, ORIGINAL_ID,
            // ORIGINAL_SYNC_ID, and CALENDAR_ID from the master event and throws
            // IllegalArgumentException("Exceptions can't overwrite originalAllDay") if supplied.
            val exceptionUri = ContentUris.withAppendedId(
                CalendarContract.Events.CONTENT_EXCEPTION_URI,
                systemEventId
            )
            val exceptionValues = ContentValues().apply {
                put(CalendarContract.Events.ORIGINAL_INSTANCE_TIME, originalInstanceTime)
                put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED)
            }

            val insertedViaException = runCatching {
                context.contentResolver.insert(exceptionUri, exceptionValues) != null
            }.getOrDefault(false)

            if (!insertedViaException) {
                // Fallback for local/OEM calendar providers that reject CONTENT_EXCEPTION_URI:
                // append the occurrence date directly to the master event's EXDATE list.
                val mergedIsoExDates = mergeIsoExDates(
                    existingRawExDates = eventMeta?.rawExDate.orEmpty(),
                    newDate = occurrenceDate
                )
                val formattedExDates = formatSystemExDates(
                    exDatesIso = mergedIsoExDates,
                    startMillis = eventMeta?.dtStart?.takeIf { it > 0L } ?: occurrenceStartMillis,
                    isAllDay = effectiveAllDay
                )
                val masterUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, systemEventId)
                val exDateValues = ContentValues().apply {
                    put(CalendarContract.Events.EXDATE, formattedExDates)
                }
                val updated = context.contentResolver.update(masterUri, exDateValues, null, null)
                if (updated <= 0) {
                    throw IllegalStateException(
                        if (en) "Could not remove this occurrence from the system calendar."
                        else "Einzeltermin konnte im Systemkalender nicht entfernt werden."
                    )
                }
            }
            Unit
        }
    }

    private data class SystemEventMeta(
        val originalId: Long?,
        val isAllDay: Boolean,
        val dtStart: Long,
        val rawExDate: String
    )

    private fun querySystemEventMeta(systemEventId: Long): SystemEventMeta? {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, systemEventId)
        val projection = arrayOf(
            CalendarContract.Events.ORIGINAL_ID,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.EXDATE
        )
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val origIdx = cursor.getColumnIndex(CalendarContract.Events.ORIGINAL_ID)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
                val dtStartIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val exDateIdx = cursor.getColumnIndex(CalendarContract.Events.EXDATE)
                SystemEventMeta(
                    originalId = if (origIdx >= 0 && !cursor.isNull(origIdx)) cursor.getLong(origIdx) else null,
                    isAllDay = allDayIdx >= 0 && cursor.getInt(allDayIdx) == 1,
                    dtStart = if (dtStartIdx >= 0 && !cursor.isNull(dtStartIdx)) cursor.getLong(dtStartIdx) else 0L,
                    rawExDate = if (exDateIdx >= 0) cursor.getString(exDateIdx).orEmpty() else ""
                )
            }
        }.getOrNull()
    }

    private fun systemEventStillExists(systemEventId: Long): Boolean {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, systemEventId)
        val projection = arrayOf(CalendarContract.Events._ID, CalendarContract.Events.DELETED)
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use false
                val delIdx = cursor.getColumnIndex(CalendarContract.Events.DELETED)
                val isDeleted = delIdx >= 0 && !cursor.isNull(delIdx) && cursor.getInt(delIdx) == 1
                !isDeleted
            } ?: false
        }.getOrDefault(false)
    }

    internal fun mergeIsoExDates(existingRawExDates: String, newDate: CalDate): String {
        val existingIso = parseSystemExDatesToIso(existingRawExDates)
        val combined = linkedSetOf<String>()
        if (existingIso.isNotBlank()) {
            existingIso.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { combined.add(it) }
        }
        combined.add(newDate.toIsoString())
        return combined.sorted().joinToString(",")
    }

    suspend fun requestSystemCalendarSync() = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext
        val projection = arrayOf(
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE
        )
        val accountsSeen = mutableSetOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.DELETED} != 1",
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val typeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)
                    val type = cursor.getString(typeIdx)
                    if (!name.isNullOrBlank() && !type.isNullOrBlank()) {
                        accountsSeen.add(name to type)
                    }
                }
            }
            for ((name, type) in accountsSeen) {
                val extras = Bundle().apply {
                    putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                    putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
                }
                ContentResolver.requestSync(Account(name, type), CalendarContract.AUTHORITY, extras)
            }
        }
    }

    private fun normalizeStartEnd(
        rawStart: Long,
        rawEnd: Long,
        durationStr: String?,
        isAllDay: Boolean
    ): Pair<Long, Long> {
        return if (isAllDay) {
            val utc = TimeZone.getTimeZone("UTC")
            val startDate = CalDate.fromEpochMillis(rawStart, utc)
            val endDate = when {
                rawEnd > rawStart -> {
                    val incl = CalDate.fromEpochMillis(rawEnd, utc).plusDays(-1)
                    if (incl < startDate) startDate else incl
                }
                !durationStr.isNullOrBlank() -> {
                    val days = (parseIsoDurationMillis(durationStr) / 86_400_000L).toInt().coerceAtLeast(1)
                    startDate.plusDays(days - 1)
                }
                else -> startDate
            }
            startDate.toEpochMillis(0, 0) to endDate.toEpochMillis(23, 59)
        } else {
            val computedEnd = when {
                rawEnd > rawStart -> rawEnd
                !durationStr.isNullOrBlank() -> rawStart + parseIsoDurationMillis(durationStr)
                else -> rawStart + 3_600_000L
            }
            rawStart to computedEnd
        }
    }

    private fun parseIsoDurationMillis(duration: String): Long {
        val upper = duration.uppercase()
        var total = 0L
        Regex("(\\d+)W").find(upper)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 7 * 86_400_000L }
        Regex("(\\d+)D").find(upper)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 86_400_000L }
        Regex("(\\d+)H").find(upper)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 3_600_000L }
        Regex("(\\d+)M").find(upper)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 60_000L }
        Regex("(\\d+)S").find(upper)?.groupValues?.get(1)?.toLongOrNull()?.let { total += it * 1_000L }
        return if (total > 0L) total else 3_600_000L
    }

    private fun formatSystemExDates(exDatesIso: String, startMillis: Long, isAllDay: Boolean): String {
        val dates = exDatesIso.split(',')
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
        if (dates.isEmpty()) return ""
        val fmt = java.text.SimpleDateFormat(
            if (isAllDay) "yyyyMMdd" else "yyyyMMdd'T'HHmmss'Z'",
            java.util.Locale.US
        ).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val wallTime = com.example.domain.CalTime.fromEpochMillis(startMillis)
        return dates.joinToString(",") { d ->
            val ms = if (isAllDay) {
                d.toEpochMillis(0, 0, TimeZone.getTimeZone("UTC"))
            } else {
                d.toEpochMillis(wallTime.hour, wallTime.minute)
            }
            fmt.format(java.util.Date(ms))
        }
    }

    private fun parseSystemExDatesToIso(raw: String): String {
        if (raw.isBlank()) return ""
        val out = linkedSetOf<String>()
        for (line in raw.split('\n', ';')) {
            val payload = line.substringAfter(':', line).trim()
            for (token in payload.split(',')) {
                val clean = token.trim()
                if (clean.length < 8) continue
                val y = clean.substring(0, 4).toIntOrNull() ?: continue
                val m = clean.substring(4, 6).toIntOrNull() ?: continue
                val d = clean.substring(6, 8).toIntOrNull() ?: continue
                if (m !in 1..12) continue
                val maxD = CalDate(y, m, 1).daysInMonth()
                if (d !in 1..maxD) continue
                if (clean.contains('T', ignoreCase = true) && clean.endsWith("Z", ignoreCase = true) && clean.length >= 16) {
                    val hh = clean.substring(9, 11).toIntOrNull() ?: 0
                    val mm = clean.substring(11, 13).toIntOrNull() ?: 0
                    val ss = clean.substring(13, 15).toIntOrNull() ?: 0
                    val utcCal = java.util.GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
                        set(y, m - 1, d, hh, mm, ss)
                        set(java.util.Calendar.MILLISECOND, 0)
                    }
                    out.add(CalDate.fromEpochMillis(utcCal.timeInMillis).toIsoString())
                } else {
                    out.add(CalDate(y, m, d).toIsoString())
                }
            }
        }
        return out.sorted().joinToString(",")
    }
}
