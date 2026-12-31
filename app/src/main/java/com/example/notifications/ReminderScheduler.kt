package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.CalendarRepository
import com.example.data.local.AppDatabase
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.EventRecurrenceExpander
import com.example.domain.formatDisplayTitle
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedCalendar
import com.example.domain.CalendarSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Schedules local event reminders using AlarmManager.setAndAllowWhileIdle
 * (zero restricted SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM permissions required).
 */
object ReminderScheduler {

    const val CHANNEL_ID = "kalendarium_reminders"
    const val ACTION_EVENT_REMINDER = "com.example.kalendarium.ACTION_EVENT_REMINDER"
    const val ACTION_SNOOZE_REMINDER = "com.example.kalendarium.ACTION_SNOOZE_REMINDER"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_SUBTITLE = "extra_subtitle"
    const val EXTRA_DATE_ISO = "extra_date_iso"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_EVENT_ID = "extra_event_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"

    private const val PREFS_NAME = "kalendarium_scheduled_alarms"
    private const val KEY_CODES = "codes"
    private const val KEY_SNOOZES = "snoozes"
    private const val MAX_SCHEDULED_ALARMS = 64

    fun computeSnoozeTriggerMillis(nowMillis: Long, snoozeMinutes: Int): Long =
        nowMillis + snoozeMinutes.coerceIn(1, 24 * 60) * 60_000L

    fun scheduleSnooze(
        context: Context,
        title: String,
        subtitle: String,
        dateIso: String?,
        notificationId: Int,
        snoozeMinutes: Int,
        eventId: String? = null
    ) {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = computeSnoozeTriggerMillis(System.currentTimeMillis(), snoozeMinutes)
        scheduleSnoozeAlarmInternal(
            appContext = appContext,
            alarmManager = alarmManager,
            title = title,
            subtitle = subtitle,
            dateIso = dateIso,
            notificationId = notificationId,
            triggerAt = triggerAt,
            eventId = eventId
        )
        saveSnoozeRecord(
            context = appContext,
            notificationId = notificationId,
            triggerAt = triggerAt,
            title = title,
            subtitle = subtitle,
            dateIso = dateIso,
            eventId = eventId
        )
    }

    fun removeSnoozeRecord(context: Context, notificationId: Int) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = loadSnoozeRecords(prefs)
        val filtered = existing.filterNot { it.optInt("notifId") == notificationId }
        if (filtered.size != existing.size) {
            saveSnoozeList(prefs, filtered)
        }
    }

    private fun scheduleSnoozeAlarmInternal(
        appContext: Context,
        alarmManager: AlarmManager,
        title: String,
        subtitle: String,
        dateIso: String?,
        notificationId: Int,
        triggerAt: Long,
        eventId: String?
    ) {
        val snoozeRequestCode = notificationId xor 0x5A5A5A5A
        val intent = Intent(appContext, EventReminderReceiver::class.java).apply {
            action = ACTION_EVENT_REMINDER
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SUBTITLE, subtitle)
            if (!dateIso.isNullOrBlank()) {
                putExtra(EXTRA_DATE_ISO, dateIso)
            }
            if (!eventId.isNullOrBlank()) {
                putExtra(EXTRA_EVENT_ID, eventId)
            }
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            snoozeRequestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun cancelSnoozeAlarm(appContext: Context, alarmManager: AlarmManager, notificationId: Int) {
        val snoozeRequestCode = notificationId xor 0x5A5A5A5A
        val cancelIntent = Intent(appContext, EventReminderReceiver::class.java).apply {
            action = ACTION_EVENT_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            snoozeRequestCode,
            cancelIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun saveSnoozeRecord(
        context: Context,
        notificationId: Int,
        triggerAt: Long,
        title: String,
        subtitle: String,
        dateIso: String?,
        eventId: String?
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val items = loadSnoozeRecords(prefs)
            .filterNot { it.optInt("notifId") == notificationId }
            .toMutableList()
        items.add(
            org.json.JSONObject().apply {
                put("notifId", notificationId)
                put("triggerAt", triggerAt)
                put("title", title)
                put("subtitle", subtitle)
                put("dateIso", dateIso.orEmpty())
                put("eventId", eventId.orEmpty())
            }
        )
        saveSnoozeList(prefs, items)
    }

    private fun loadSnoozeRecords(prefs: android.content.SharedPreferences): List<org.json.JSONObject> {
        val raw = prefs.getString(KEY_SNOOZES, null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        }.getOrDefault(emptyList())
    }

    private fun saveSnoozeList(prefs: android.content.SharedPreferences, items: List<org.json.JSONObject>) {
        val arr = org.json.JSONArray()
        items.forEach { arr.put(it) }
        prefs.edit().putString(KEY_SNOOZES, arr.toString()).apply()
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val en = CalDate.isEnglishLocale()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    if (en) "Event reminders" else "Termin-Erinnerungen",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = if (en) {
                        "Local notifications for upcoming calendar events"
                    } else {
                        "Lokale Benachrichtigungen für anstehende Termine"
                    }
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    suspend fun rescheduleAll(
        context: Context,
        cancelExisting: Boolean = true,
        firedRequestCode: Int? = null
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return@withContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val oldEntries = prefs.getStringSet(KEY_CODES, emptySet()).orEmpty()
        if (cancelExisting) {
            for (entry in oldEntries) {
                val code = entry.substringBefore(':').toIntOrNull() ?: continue
                val cancelIntent = Intent(appContext, EventReminderReceiver::class.java).apply {
                    action = ACTION_EVENT_REMINDER
                }
                val pi = PendingIntent.getBroadcast(
                    appContext,
                    code,
                    cancelIntent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            }
        }

        val repo = CalendarRepository(AppDatabase.getInstance(appContext).calendarDao())
        val calendars = repo.getAllCalendarsOnce()
        val events = repo.getAllEventsWithReminders()
        val now = System.currentTimeMillis()
        val activeEventIds = events.map { "room_${it.id}" }.toSet()

        // Reconcile persisted snooze alarms: cancel expired/deleted ones, re-schedule live ones after reboot/edits
        val survivingSnoozes = mutableListOf<org.json.JSONObject>()
        for (snooze in loadSnoozeRecords(prefs)) {
            val nId = snooze.optInt("notifId", Int.MIN_VALUE)
            val triggerAt = snooze.optLong("triggerAt", 0L)
            val evId = snooze.optString("eventId", "")
            val eventStillExists = evId.isEmpty() || evId in activeEventIds
            if (nId == Int.MIN_VALUE || triggerAt <= now + 5_000L || !eventStillExists) {
                if (nId != Int.MIN_VALUE) cancelSnoozeAlarm(appContext, alarmManager, nId)
            } else {
                survivingSnoozes.add(snooze)
                scheduleSnoozeAlarmInternal(
                    appContext = appContext,
                    alarmManager = alarmManager,
                    title = snooze.optString("title"),
                    subtitle = snooze.optString("subtitle"),
                    dateIso = snooze.optString("dateIso").ifBlank { null },
                    notificationId = nId,
                    triggerAt = triggerAt,
                    eventId = evId.ifBlank { null }
                )
            }
        }
        saveSnoozeList(prefs, survivingSnoozes)

        val retainedEntries = if (cancelExisting) {
            emptySet()
        } else {
            oldEntries.filter { entry ->
                val code = entry.substringBefore(':').toIntOrNull()
                val triggerTs = entry.substringAfter(':', "").toLongOrNull()
                code != null &&
                    code != firedRequestCode &&
                    (triggerTs == null || triggerTs > now - 60_000L)
            }.toSet()
        }

        if (events.isEmpty()) {
            prefs.edit().putStringSet(KEY_CODES, retainedEntries).apply()
            return@withContext
        }

        val calMap = calendars.associate { c ->
            "room_${c.id}" to UnifiedCalendar(
                id = "room_${c.id}",
                name = c.name,
                accountLabel = null,
                colorHex = c.colorHex,
                isVisible = c.isVisible,
                isReadOnly = c.isReadOnly,
                source = if (c.accountId != null) CalendarSource.CALDAV_DIRECT else CalendarSource.LOCAL,
                localCalendarId = c.id
            )
        }
        val unified = events.map { ev ->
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
                source = calMap["room_${ev.calendarId}"]?.source ?: CalendarSource.LOCAL,
                localEventId = ev.id,
                reminderMinutes = ev.reminderMinutes
            )
        }

        val today = CalDate.today()
        val rangeStart = today.plusDays(-1)
        val rangeEnd = today.plusDays(30)
        val occurrences = EventRecurrenceExpander.expandUnifiedForRange(
            events = unified,
            calendarLookup = calMap,
            rangeStart = rangeStart,
            rangeEnd = rangeEnd
        )

        val newEntriesByCode = LinkedHashMap<Int, String>()
        for (entry in retainedEntries) {
            val code = entry.substringBefore(':').toIntOrNull() ?: continue
            newEntriesByCode[code] = entry
        }

        // Deduplicate multi-day event occurrences to only trigger on the occurrence start date
        val candidates = occurrences
            .filter { occ ->
                val rem = occ.event.reminderMinutes ?: return@filter false
                rem >= 0 && occ.occurrenceDate == CalDate.fromEpochMillis(occ.startMillis)
            }
            .mapNotNull { occ ->
                val remMins = occ.event.reminderMinutes ?: return@mapNotNull null
                // For all-day events, anchor trigger at 09:00 local time on the event day (minus offset)
                val baseTriggerAnchor = if (occ.event.isAllDay) {
                    occ.occurrenceDate.toEpochMillis(9, 0)
                } else {
                    occ.startMillis
                }
                val triggerAt = baseTriggerAnchor - remMins * 60_000L
                if (triggerAt <= now + 5_000L) null else triggerAt to occ
            }
            .sortedBy { it.first }
            .take(MAX_SCHEDULED_ALARMS)

        for ((triggerAt, occ) in candidates) {
            val requestCode = ("${occ.event.id}_${occ.occurrenceDate.toIsoString()}_${occ.startMillis}").hashCode()
            val timeText = if (occ.event.isAllDay) {
                if (CalDate.isEnglishLocale()) "All day" else "Ganztägig"
            } else {
                "${CalTime.fromEpochMillis(occ.startMillis).format24h()} – ${CalTime.fromEpochMillis(occ.endMillis).format24h()}"
            }
            val subtitle = buildString {
                append(timeText)
                if (occ.event.location.isNotBlank()) {
                    append(" · ")
                    append(occ.event.location)
                }
            }

            val intent = Intent(appContext, EventReminderReceiver::class.java).apply {
                action = ACTION_EVENT_REMINDER
                putExtra(EXTRA_TITLE, occ.formatDisplayTitle())
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_DATE_ISO, occ.occurrenceDate.toIsoString())
                putExtra(EXTRA_EVENT_ID, occ.event.id)
                putExtra(EXTRA_NOTIFICATION_ID, requestCode)
                putExtra(EXTRA_IS_SNOOZE, false)
            }
            val pi = PendingIntent.getBroadcast(
                appContext,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                newEntriesByCode[requestCode] = "$requestCode:$triggerAt"
            }
        }

        prefs.edit().putStringSet(KEY_CODES, newEntriesByCode.values.toSet()).apply()
    }
}
