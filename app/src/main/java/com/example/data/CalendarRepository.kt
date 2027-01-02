package com.example.data

import com.example.data.backup.BackupCalendar
import com.example.data.backup.BackupEvent
import com.example.data.caldav.CalDavClient
import com.example.data.caldav.ICalendarCodec
import com.example.data.local.CalDavAccountEntity
import com.example.data.local.CalendarDao
import com.example.data.local.CalendarEntity
import com.example.data.local.CredentialCipher
import com.example.data.local.EventEntity
import com.example.data.local.SyncAction
import com.example.domain.CalDate
import com.example.ui.theme.CalendarColorOption
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class RemoteWriteOutcome(
    val isRemoteSynced: Boolean = true,
    val warning: String? = null
)

class CalendarRepository(
    private val dao: CalendarDao,
    private val calDavClient: CalDavClient = CalDavClient()
) {
    val accounts: Flow<List<CalDavAccountEntity>> = dao.observeAccounts()
    val calendars: Flow<List<CalendarEntity>> = dao.observeCalendars()
    val visibleEvents: Flow<List<EventEntity>> = dao.observeVisibleEvents()

    suspend fun ensureDefaultCalendar() {
        if (dao.getAllCalendars().isEmpty()) {
            dao.insertCalendar(
                CalendarEntity(
                    accountId = null,
                    name = if (CalDate.isEnglishLocale()) "Personal" else "Persönlich",
                    colorHex = CalendarColorOption.BLUE.hex,
                    isVisible = true
                )
            )
        }
    }

    suspend fun createLocalCalendar(name: String, colorHex: Long) {
        val fallback = if (CalDate.isEnglishLocale()) "Calendar" else "Kalender"
        dao.insertCalendar(
            CalendarEntity(
                accountId = null,
                name = name.trim().ifBlank { fallback },
                colorHex = colorHex,
                isVisible = true
            )
        )
    }

    suspend fun updateLocalCalendar(calendarId: Long, name: String, colorHex: Long) {
        val existing = dao.getCalendarById(calendarId) ?: return
        if (existing.accountId != null) return
        val cleanName = name.trim().ifBlank { existing.name }
        dao.updateCalendar(
            existing.copy(
                name = cleanName,
                colorHex = colorHex
            )
        )
    }

    suspend fun setCalendarVisibility(calendarId: Long, visible: Boolean) {
        dao.setCalendarVisibility(calendarId, visible)
    }

    suspend fun deleteLocalCalendar(calendarId: Long) {
        val cal = dao.getCalendarById(calendarId) ?: return
        if (cal.accountId == null) {
            dao.deleteCalendarById(calendarId)
            ensureDefaultCalendar()
        }
    }

    suspend fun exportLocalBackupCalendars(): List<BackupCalendar> {
        val localCalendars = dao.getAllCalendars().filter { it.accountId == null }
        return localCalendars.map { cal ->
            val events = dao.getEventsForCalendar(cal.id)
                .filter { it.pendingSyncAction != SyncAction.DELETE }
                .map { ev ->
                    BackupEvent(
                        uid = ev.uid,
                        title = ev.title,
                        location = ev.location,
                        description = ev.description,
                        startMillis = ev.startMillis,
                        endMillis = ev.endMillis,
                        isAllDay = ev.isAllDay,
                        recurrenceRule = ev.recurrenceRule,
                        exDates = ev.exDates,
                        reminderMinutes = ev.reminderMinutes,
                        updatedAt = ev.updatedAt
                    )
                }
            BackupCalendar(
                name = cal.name,
                colorHex = cal.colorHex,
                isVisible = cal.isVisible,
                events = events
            )
        }
    }

    suspend fun restoreLocalBackupCalendars(backupCalendars: List<BackupCalendar>): Pair<Int, Int> {
        val existingLocals = dao.getAllCalendars().filter { it.accountId == null }.toMutableList()
        var restoredCalCount = 0
        var restoredEventCount = 0
        for (bCal in backupCalendars) {
            val matchIdx = existingLocals.indexOfFirst { it.name.trim().equals(bCal.name, ignoreCase = true) }
            val targetCalId = if (matchIdx >= 0) {
                val updatedCal = existingLocals[matchIdx].copy(
                    name = bCal.name,
                    colorHex = bCal.colorHex,
                    isVisible = bCal.isVisible
                )
                dao.updateCalendar(updatedCal)
                existingLocals[matchIdx] = updatedCal
                updatedCal.id
            } else {
                val newEntity = CalendarEntity(
                    accountId = null,
                    name = bCal.name,
                    colorHex = bCal.colorHex,
                    isVisible = bCal.isVisible
                )
                val insertedId = dao.insertCalendar(newEntity)
                existingLocals.add(newEntity.copy(id = insertedId))
                insertedId
            }
            restoredCalCount++

            for (bEv in bCal.events) {
                val existingEv = dao.getEventByUid(targetCalId, bEv.uid)
                if (existingEv != null) {
                    // Never overwrite a newer local event with an older backup snapshot
                    if (bEv.updatedAt > 0L && existingEv.updatedAt > bEv.updatedAt) {
                        continue
                    }
                    dao.updateEvent(
                        existingEv.copy(
                            title = bEv.title,
                            location = bEv.location,
                            description = bEv.description,
                            startMillis = bEv.startMillis,
                            endMillis = bEv.endMillis,
                            isAllDay = bEv.isAllDay,
                            recurrenceRule = bEv.recurrenceRule,
                            exDates = bEv.exDates,
                            reminderMinutes = bEv.reminderMinutes,
                            pendingSyncAction = SyncAction.SYNCED,
                            updatedAt = if (bEv.updatedAt > 0L) bEv.updatedAt else System.currentTimeMillis()
                        )
                    )
                } else {
                    dao.insertEvent(
                        EventEntity(
                            calendarId = targetCalId,
                            uid = bEv.uid,
                            title = bEv.title,
                            location = bEv.location,
                            description = bEv.description,
                            startMillis = bEv.startMillis,
                            endMillis = bEv.endMillis,
                            isAllDay = bEv.isAllDay,
                            recurrenceRule = bEv.recurrenceRule,
                            exDates = bEv.exDates,
                            reminderMinutes = bEv.reminderMinutes,
                            pendingSyncAction = SyncAction.SYNCED,
                            updatedAt = if (bEv.updatedAt > 0L) bEv.updatedAt else System.currentTimeMillis()
                        )
                    )
                }
                restoredEventCount++
            }
        }
        ensureDefaultCalendar()
        return restoredCalCount to restoredEventCount
    }

    suspend fun getEventsForLocalCalendar(calendarId: Long): List<EventEntity> =
        dao.getEventsForCalendar(calendarId)

    suspend fun getAllCalendarsOnce(): List<CalendarEntity> = dao.getAllCalendars()

    suspend fun getVisibleEventsOnce(): List<EventEntity> = dao.getVisibleEventsOnce()

    suspend fun getAllEventsWithReminders(): List<EventEntity> = dao.getAllEventsWithReminders()

    suspend fun getVisibleEventsWithReminders(): List<EventEntity> = dao.getVisibleEventsWithReminders()

    suspend fun saveEvent(
        existingEventId: Long?,
        calendarId: Long,
        title: String,
        location: String,
        description: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        recurrenceRule: String,
        reminderMinutes: Int? = null,
        exDates: String? = null
    ): Result<RemoteWriteOutcome> = runCatching {
        val en = CalDate.isEnglishLocale()
        val targetCalendar = dao.getCalendarById(calendarId)
            ?: throw IllegalStateException(if (en) "Calendar not found." else "Kalender nicht gefunden.")
        val existing = existingEventId?.let { dao.getEventById(it) }
        val movedCalendar = existing != null && existing.calendarId != calendarId
        val targetAccountId = targetCalendar.accountId
        val targetCalDavUrl = targetCalendar.calDavUrl?.takeIf { it.isNotBlank() }
        val targetIsCalDav = targetAccountId != null && targetCalDavUrl != null
        var remoteWarning: String? = null

        // If event moved away from an old CalDAV calendar, delete the old remote copy (or queue tombstone if offline)
        if (movedCalendar && !existing.calDavHref.isNullOrBlank() && existing.pendingSyncAction != SyncAction.CREATE) {
            val oldCal = dao.getCalendarById(existing.calendarId)
            if (oldCal?.accountId != null) {
                runCatching {
                    val oldAccount = dao.getAccountById(oldCal.accountId)
                    if (oldAccount != null) {
                        val oldPass = CredentialCipher.decrypt(oldAccount.encryptedPassword)
                        calDavClient.deleteEvent(
                            targetEventUrl = existing.calDavHref,
                            etag = existing.etag,
                            username = oldAccount.username,
                            password = oldPass,
                            allowInsecureHttp = oldAccount.allowInsecureHttp
                        )
                    }
                }.onFailure { err ->
                    dao.insertEvent(
                        EventEntity(
                            id = 0L,
                            calendarId = existing.calendarId,
                            uid = existing.uid,
                            title = existing.title,
                            startMillis = existing.startMillis,
                            endMillis = existing.endMillis,
                            isAllDay = existing.isAllDay,
                            calDavHref = existing.calDavHref,
                            etag = existing.etag,
                            pendingSyncAction = SyncAction.DELETE,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    remoteWarning = err.localizedMessage
                        ?: if (en) "Old server copy queued for removal" else "Alte Server-Kopie zur Löschung vorgemerkt"
                }
            }
        }

        val uid = if (movedCalendar) UUID.randomUUID().toString() else (existing?.uid ?: UUID.randomUUID().toString())
        val safeUidSegment = sanitizeUidForHref(uid)
        val newCalDavHref = when {
            !targetIsCalDav -> null
            existing == null || movedCalendar -> "${targetCalDavUrl.trimEnd('/')}/$safeUidSegment.ics"
            else -> existing.calDavHref ?: "${targetCalDavUrl.trimEnd('/')}/$safeUidSegment.ics"
        }

        val defaultTitle = if (en) "New Event" else "Neuer Termin"
        val resolvedExDates = when {
            recurrenceRule.isBlank() -> ""
            exDates != null -> exDates
            else -> existing?.exDates.orEmpty()
        }

        val updated = if (existing == null || movedCalendar) {
            EventEntity(
                id = existing?.id ?: 0L,
                calendarId = calendarId,
                uid = uid,
                title = title.trim().ifBlank { defaultTitle },
                location = location.trim(),
                description = description.trim(),
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = isAllDay,
                recurrenceRule = recurrenceRule,
                exDates = resolvedExDates,
                reminderMinutes = reminderMinutes,
                calDavHref = newCalDavHref,
                etag = null,
                pendingSyncAction = if (targetIsCalDav) SyncAction.CREATE else SyncAction.SYNCED,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            existing.copy(
                calendarId = calendarId,
                title = title.trim().ifBlank { defaultTitle },
                location = location.trim(),
                description = description.trim(),
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = isAllDay,
                recurrenceRule = recurrenceRule,
                exDates = resolvedExDates,
                reminderMinutes = reminderMinutes,
                calDavHref = newCalDavHref,
                pendingSyncAction = if (targetIsCalDav) {
                    if (existing.pendingSyncAction == SyncAction.CREATE) SyncAction.CREATE else SyncAction.UPDATE
                } else {
                    SyncAction.SYNCED
                },
                updatedAt = System.currentTimeMillis()
            )
        }

        val savedId = dao.insertEvent(updated)
        val persisted = updated.copy(id = existing?.id ?: savedId)

        if (targetAccountId != null && targetCalDavUrl != null) {
            val pushRes = runCatching {
                val account = dao.getAccountById(targetAccountId)
                if (account != null) {
                    val password = CredentialCipher.decrypt(account.encryptedPassword)
                    val targetHref = persisted.calDavHref
                        ?: "${targetCalDavUrl.trimEnd('/')}/${sanitizeUidForHref(persisted.uid)}.ics"
                    val ics = ICalendarCodec.serializeEvent(persisted)
                    val (href, newEtag) = calDavClient.putEvent(
                        targetEventUrl = targetHref,
                        icsPayload = ics,
                        etag = if (persisted.pendingSyncAction == SyncAction.UPDATE) persisted.etag else null,
                        username = account.username,
                        password = password,
                        allowInsecureHttp = account.allowInsecureHttp
                    )
                    dao.updateEvent(
                        persisted.copy(
                            calDavHref = href,
                            etag = newEtag ?: persisted.etag,
                            pendingSyncAction = SyncAction.SYNCED
                        )
                    )
                }
            }
            pushRes.onFailure { err ->
                remoteWarning = err.localizedMessage
                    ?: if (en) "CalDAV upload failed" else "CalDAV-Übertragung fehlgeschlagen"
            }
        }
        RemoteWriteOutcome(isRemoteSynced = remoteWarning == null, warning = remoteWarning)
    }

    suspend fun excludeOccurrenceDate(eventId: Long, date: CalDate): Result<RemoteWriteOutcome> = runCatching {
        val en = CalDate.isEnglishLocale()
        val existing = dao.getEventById(eventId)
            ?: throw IllegalStateException(if (en) "Event not found." else "Termin nicht gefunden.")
        val updatedDates = existing.exDates
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
            .apply { add(date.toIsoString()) }
            .sorted()
            .joinToString(",")

        val cal = dao.getCalendarById(existing.calendarId)
        val calAccountId = cal?.accountId
        val calUrl = cal?.calDavUrl?.takeIf { it.isNotBlank() }
        val isCalDav = calAccountId != null && calUrl != null
        val nextAction = if (isCalDav) {
            if (existing.pendingSyncAction == SyncAction.CREATE) SyncAction.CREATE else SyncAction.UPDATE
        } else {
            SyncAction.SYNCED
        }
        val persisted = existing.copy(
            exDates = updatedDates,
            pendingSyncAction = nextAction,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateEvent(persisted)

        var remoteWarning: String? = null
        if (calAccountId != null && calUrl != null) {
            val pushRes = runCatching {
                val account = dao.getAccountById(calAccountId)
                if (account != null) {
                    val password = CredentialCipher.decrypt(account.encryptedPassword)
                    val targetHref = persisted.calDavHref
                        ?: "${calUrl.trimEnd('/')}/${sanitizeUidForHref(persisted.uid)}.ics"
                    val (href, newEtag) = calDavClient.putEvent(
                        targetEventUrl = targetHref,
                        icsPayload = ICalendarCodec.serializeEvent(persisted),
                        etag = if (persisted.pendingSyncAction == SyncAction.UPDATE) persisted.etag else null,
                        username = account.username,
                        password = password,
                        allowInsecureHttp = account.allowInsecureHttp
                    )
                    dao.updateEvent(
                        persisted.copy(
                            calDavHref = href,
                            etag = newEtag ?: persisted.etag,
                            pendingSyncAction = SyncAction.SYNCED
                        )
                    )
                }
            }
            pushRes.onFailure { err ->
                remoteWarning = err.localizedMessage
                    ?: if (en) "CalDAV update queued" else "CalDAV-Änderung vorgemerkt"
            }
        }
        RemoteWriteOutcome(isRemoteSynced = remoteWarning == null, warning = remoteWarning)
    }

    suspend fun deleteEvent(eventId: Long): Result<RemoteWriteOutcome> = runCatching {
        val en = CalDate.isEnglishLocale()
        val event = dao.getEventById(eventId) ?: return@runCatching RemoteWriteOutcome()
        val calendar = dao.getCalendarById(event.calendarId)
        val accountId = calendar?.accountId
        val remoteHref = event.calDavHref?.takeIf { it.isNotBlank() }

        if (accountId == null || remoteHref == null || event.pendingSyncAction == SyncAction.CREATE) {
            dao.deleteEventById(eventId)
            return@runCatching RemoteWriteOutcome()
        }

        dao.updateEvent(event.copy(pendingSyncAction = SyncAction.DELETE))
        var remoteWarning: String? = null
        runCatching {
            val account = dao.getAccountById(accountId)
            if (account != null) {
                val password = CredentialCipher.decrypt(account.encryptedPassword)
                calDavClient.deleteEvent(
                    targetEventUrl = remoteHref,
                    etag = event.etag,
                    username = account.username,
                    password = password,
                    allowInsecureHttp = account.allowInsecureHttp
                )
                dao.deleteEventById(eventId)
            }
        }.onFailure { err ->
            remoteWarning = err.localizedMessage
                ?: if (en) "Server deletion queued" else "Löschung auf Server vorgemerkt"
        }
        RemoteWriteOutcome(isRemoteSynced = remoteWarning == null, warning = remoteWarning)
    }

    suspend fun addAndSyncCalDavAccount(
        displayName: String,
        serverUrl: String,
        username: String,
        password: String,
        allowInsecureHttp: Boolean
    ): Result<Int> = runCatching {
        val discovery = calDavClient.discoverCalendars(
            serverUrl = serverUrl,
            username = username.trim(),
            password = password,
            allowInsecureHttp = allowInsecureHttp
        )
        val encrypted = CredentialCipher.encrypt(password)
        val accountId = dao.insertAccount(
            CalDavAccountEntity(
                displayName = displayName.trim().ifBlank { discovery.normalizedServerUrl },
                serverUrl = discovery.normalizedServerUrl,
                username = username.trim(),
                encryptedPassword = encrypted,
                principalUrl = discovery.principalUrl,
                calendarHomeUrl = discovery.calendarHomeUrl,
                allowInsecureHttp = allowInsecureHttp,
                lastSyncedAt = System.currentTimeMillis(),
                lastError = null
            )
        )

        try {
            val palette = DEFAULT_CALDAV_PALETTE
            discovery.calendars.forEachIndexed { idx, info ->
                dao.insertCalendar(
                    CalendarEntity(
                        accountId = accountId,
                        name = info.displayName,
                        colorHex = info.colorHex ?: palette[idx % palette.size].hex,
                        isVisible = true,
                        calDavUrl = info.href,
                        cTag = info.cTag
                    )
                )
            }

            syncAccount(accountId).getOrThrow()
            discovery.calendars.size
        } catch (t: Throwable) {
            dao.deleteAccountById(accountId)
            throw t
        }
    }

    suspend fun deleteCalDavAccount(accountId: Long) {
        dao.deleteAccountById(accountId)
        ensureDefaultCalendar()
    }

    suspend fun getAllAccounts(): List<CalDavAccountEntity> = dao.getAllAccounts()

    suspend fun syncAllAccounts(): Result<Int> = runCatching {
        val allAccounts = dao.getAllAccounts()
        var totalSyncedEvents = 0
        val failures = mutableListOf<String>()
        for (account in allAccounts) {
            syncAccount(account.id).fold(
                onSuccess = { totalSyncedEvents += it },
                onFailure = { err ->
                    val fallback = if (CalDate.isEnglishLocale()) "Sync failed" else "Sync fehlgeschlagen"
                    failures.add("${account.displayName}: ${err.localizedMessage ?: fallback}")
                }
            )
        }
        if (failures.isNotEmpty()) {
            throw IllegalStateException(failures.joinToString(" · "))
        }
        totalSyncedEvents
    }

    suspend fun syncAccount(accountId: Long): Result<Int> = runCatching {
        val en = CalDate.isEnglishLocale()
        val account = dao.getAccountById(accountId)
            ?: throw IllegalStateException(if (en) "CalDAV account not found." else "CalDAV-Konto nicht gefunden.")
        val password = CredentialCipher.decrypt(account.encryptedPassword)

        try {
            val discovery = calDavClient.discoverCalendars(
                serverUrl = account.serverUrl,
                username = account.username,
                password = password,
                allowInsecureHttp = account.allowInsecureHttp
            )
            val palette = DEFAULT_CALDAV_PALETTE
            val discoveredUrls = discovery.calendars.map { it.href }.toSet()
            discovery.calendars.forEachIndexed { idx, remoteCal ->
                val existingCal = dao.getCalendarByUrl(remoteCal.href)
                if (existingCal == null) {
                    dao.insertCalendar(
                        CalendarEntity(
                            accountId = account.id,
                            name = remoteCal.displayName,
                            colorHex = remoteCal.colorHex ?: palette[idx % palette.size].hex,
                            isVisible = true,
                            calDavUrl = remoteCal.href,
                            cTag = remoteCal.cTag
                        )
                    )
                } else {
                    dao.updateCalendar(
                        existingCal.copy(
                            name = remoteCal.displayName,
                            colorHex = remoteCal.colorHex ?: existingCal.colorHex,
                            cTag = remoteCal.cTag ?: existingCal.cTag
                        )
                    )
                }
            }

            if (discoveredUrls.isNotEmpty()) {
                val existingAccountCalendars = dao.getCalendarsByAccount(account.id)
                for (localCal in existingAccountCalendars) {
                    val url = localCal.calDavUrl ?: continue
                    if (url !in discoveredUrls) {
                        val hasUnsyncedEdits = dao.getEventsForCalendar(localCal.id).any {
                            it.pendingSyncAction == SyncAction.CREATE || it.pendingSyncAction == SyncAction.UPDATE
                        }
                        if (!hasUnsyncedEdits) {
                            dao.deleteCalendarById(localCal.id)
                        }
                    }
                }
            }

            val accountCalendars = dao.getCalendarsByAccount(account.id)
            var syncedCount = 0
            var firstConflictError: String? = null

            for (calendar in accountCalendars) {
                val calUrl = calendar.calDavUrl ?: continue
                val localEvents = dao.getEventsForCalendar(calendar.id)

                for (local in localEvents) {
                    when (local.pendingSyncAction) {
                        SyncAction.DELETE -> {
                            if (!local.calDavHref.isNullOrBlank()) {
                                try {
                                    calDavClient.deleteEvent(
                                        targetEventUrl = local.calDavHref,
                                        etag = local.etag,
                                        username = account.username,
                                        password = password,
                                        allowInsecureHttp = account.allowInsecureHttp
                                    )
                                } catch (e: com.example.data.caldav.CalDavException) {
                                    if (e.httpCode == 412) {
                                        firstConflictError = firstConflictError ?: e.localizedMessage
                                        continue
                                    } else throw e
                                }
                            }
                            dao.deleteEventById(local.id)
                        }
                        SyncAction.CREATE, SyncAction.UPDATE -> {
                            val targetHref = local.calDavHref
                                ?: "${calUrl.trimEnd('/')}/${sanitizeUidForHref(local.uid)}.ics"
                            val ics = ICalendarCodec.serializeEvent(local)
                            try {
                                val (href, newEtag) = calDavClient.putEvent(
                                    targetEventUrl = targetHref,
                                    icsPayload = ics,
                                    etag = if (local.pendingSyncAction == SyncAction.UPDATE) local.etag else null,
                                    username = account.username,
                                    password = password,
                                    allowInsecureHttp = account.allowInsecureHttp
                                )
                                dao.updateEvent(
                                    local.copy(
                                        calDavHref = href,
                                        etag = newEtag ?: local.etag,
                                        pendingSyncAction = SyncAction.SYNCED
                                    )
                                )
                            } catch (e: com.example.data.caldav.CalDavException) {
                                if (e.httpCode == 412) {
                                    firstConflictError = firstConflictError ?: e.localizedMessage
                                    continue
                                } else throw e
                            }
                        }
                    }
                }

                val remoteEvents = calDavClient.fetchCalendarEvents(
                    calendarUrl = calUrl,
                    username = account.username,
                    password = password,
                    allowInsecureHttp = account.allowInsecureHttp
                )
                val remoteHrefs = mutableSetOf<String>()
                for (remote in remoteEvents) {
                    remoteHrefs.add(remote.href)
                    val parsedList = ICalendarCodec.parseVEvents(remote.calendarData)
                    // Always prefer master VEVENT over RECURRENCE-ID exception overrides
                    val parsed = parsedList.firstOrNull { it.recurrenceId.isBlank() }
                        ?: parsedList.firstOrNull()
                        ?: continue
                    val existing = dao.getEventByHref(calendar.id, remote.href)
                        ?: dao.getEventByUid(calendar.id, parsed.uid)

                    if (existing == null) {
                        dao.insertEvent(
                            EventEntity(
                                calendarId = calendar.id,
                                uid = parsed.uid,
                                title = parsed.title,
                                location = parsed.location,
                                description = parsed.description,
                                startMillis = parsed.startMillis,
                                endMillis = parsed.endMillis,
                                isAllDay = parsed.isAllDay,
                                recurrenceRule = parsed.recurrenceRule,
                                exDates = parsed.exDates,
                                reminderMinutes = parsed.reminderMinutes,
                                calDavHref = remote.href,
                                etag = remote.etag,
                                pendingSyncAction = SyncAction.SYNCED,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    } else if (existing.pendingSyncAction == SyncAction.SYNCED) {
                        dao.updateEvent(
                            existing.copy(
                                title = parsed.title,
                                location = parsed.location,
                                description = parsed.description,
                                startMillis = parsed.startMillis,
                                endMillis = parsed.endMillis,
                                isAllDay = parsed.isAllDay,
                                recurrenceRule = parsed.recurrenceRule,
                                exDates = parsed.exDates,
                                reminderMinutes = parsed.reminderMinutes,
                                calDavHref = remote.href,
                                etag = remote.etag,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    syncedCount++
                }

                val currentLocal = dao.getEventsForCalendar(calendar.id)
                for (local in currentLocal) {
                    if (local.pendingSyncAction == SyncAction.SYNCED &&
                        !local.calDavHref.isNullOrBlank() &&
                        local.calDavHref !in remoteHrefs
                    ) {
                        dao.deleteEventById(local.id)
                    }
                }
            }

            dao.updateAccount(
                account.copy(
                    lastSyncedAt = System.currentTimeMillis(),
                    lastError = firstConflictError
                )
            )
            syncedCount
        } catch (t: Throwable) {
            dao.updateAccount(
                account.copy(
                    lastError = t.localizedMessage ?: if (en) "Synchronization failed" else "Synchronisation fehlgeschlagen"
                )
            )
            throw t
        }
    }

    companion object {
        private val DEFAULT_CALDAV_PALETTE = listOf(
            CalendarColorOption.BLUE,
            CalendarColorOption.GREEN,
            CalendarColorOption.ORANGE,
            CalendarColorOption.PURPLE,
            CalendarColorOption.MINT,
            CalendarColorOption.INDIGO,
            CalendarColorOption.YELLOW,
            CalendarColorOption.RED
        )

        internal fun sanitizeUidForHref(uid: String): String =
            uid.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("\\.{2,}"), "_")
                .trim('.')
                .take(128)
                .ifBlank { UUID.randomUUID().toString() }
    }
}
