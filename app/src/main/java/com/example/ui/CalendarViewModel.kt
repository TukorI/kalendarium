package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CalendarRepository
import com.example.data.RemoteWriteOutcome
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupPreferences
import com.example.data.backup.OfflineBackupCodec
import com.example.data.caldav.ICalendarCodec
import com.example.data.local.AppDatabase
import com.example.data.local.CalDavAccountEntity
import com.example.data.local.EventEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SyncAction
import com.example.data.local.ThemePreference
import com.example.data.local.UserPreferences
import com.example.data.system.SystemCalendarDataSource
import com.example.domain.CalDate
import com.example.domain.CalendarSource
import com.example.domain.EventRecurrenceExpander
import com.example.domain.HolidayProvider
import com.example.domain.HolidayRegion
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.isBirthday
import com.example.notifications.ReminderScheduler
import com.example.sync.CalDavSyncScheduler
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CalendarViewMode {
    YEAR,
    MONTH,
    WEEK,
    AGENDA,
    DAY
}

data class CalendarUiState(
    val viewMode: CalendarViewMode = CalendarViewMode.MONTH,
    val dayReturnMode: CalendarViewMode = CalendarViewMode.MONTH,
    val selectedDate: CalDate = CalDate.today(),
    val visibleMonth: CalDate = CalDate.today().startOfMonth(),
    val visibleYear: Int = CalDate.today().year,
    val agendaAnchorDate: CalDate = CalDate.today(),
    val agendaDaysAhead: Int = 120,
    val agendaScrollSignal: Int = 0,
    val calendars: List<UnifiedCalendar> = emptyList(),
    val accounts: List<CalDavAccountEntity> = emptyList(),
    val events: List<UnifiedEvent> = emptyList(),
    val visibleOccurrences: List<UnifiedOccurrence> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val hasCalendarPermission: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = AppDatabase.getInstance(application)
    private val repository = CalendarRepository(db.calendarDao())
    private val prefsRepository = PreferencesRepository(application)
    private val systemSource = SystemCalendarDataSource(application)

    private val viewMode = MutableStateFlow(CalendarViewMode.MONTH)
    private val dayReturnMode = MutableStateFlow(CalendarViewMode.MONTH)
    private val selectedDate = MutableStateFlow(CalDate.today())
    private val visibleMonth = MutableStateFlow(CalDate.today().startOfMonth())
    private val visibleYear = MutableStateFlow(CalDate.today().year)
    private val agendaAnchorDate = MutableStateFlow(CalDate.today())
    private val agendaDaysAhead = MutableStateFlow(120)
    private val agendaScrollSignal = MutableStateFlow(0)
    private val isSyncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val permissionVersion = MutableStateFlow(0)

    private val systemChangeTrigger = permissionVersion.flatMapLatest {
        systemSource.observeChanges()
    }

    private val hiddenSystemIdsFlow = prefsRepository.preferences
        .map { it.hiddenSystemCalendarIds }
        .distinctUntilChanged()

    private val systemSnapshotFlow = combine(
        systemChangeTrigger,
        hiddenSystemIdsFlow
    ) { _, hiddenIds -> hiddenIds }
        .mapLatest { hiddenIds ->
            val hasPerm = systemSource.hasReadPermission()
            val sysCals = if (hasPerm) {
                systemSource.getSystemCalendars(hiddenIds)
            } else {
                emptyList()
            }
            val sysEvents = if (hasPerm && sysCals.isNotEmpty()) {
                systemSource.getSystemEvents(sysCals)
            } else {
                emptyList()
            }
            SystemSnapshot(hasPerm, sysCals, sysEvents)
        }

    private val baseNavState = combine(
        viewMode,
        dayReturnMode,
        selectedDate,
        visibleMonth,
        visibleYear
    ) { mode, returnMode, sel, month, year ->
        NavSnapshot(mode, returnMode, sel, month, year, CalDate.today(), 120, 0)
    }

    private val navState = combine(
        baseNavState,
        agendaAnchorDate,
        agendaDaysAhead,
        agendaScrollSignal
    ) { base, anchor, daysAhead, scrollSig ->
        base.copy(agendaAnchorDate = anchor, agendaDaysAhead = daysAhead, agendaScrollSignal = scrollSig)
    }

    private val syncState = combine(isSyncing, statusMessage) { syncing, msg ->
        syncing to msg
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        navState,
        repository.calendars,
        repository.accounts,
        repository.visibleEvents,
        prefsRepository.preferences,
        systemSnapshotFlow,
        syncState
    ) { args ->
        val nav = args[0] as NavSnapshot
        @Suppress("UNCHECKED_CAST")
        val roomCalendars = args[1] as List<com.example.data.local.CalendarEntity>
        @Suppress("UNCHECKED_CAST")
        val accounts = args[2] as List<CalDavAccountEntity>
        @Suppress("UNCHECKED_CAST")
        val roomEvents = args[3] as List<EventEntity>
        val prefs = args[4] as UserPreferences
        val sysSnap = args[5] as SystemSnapshot
        @Suppress("UNCHECKED_CAST")
        val sync = args[6] as Pair<Boolean, String?>

        val hasPerm = sysSnap.hasPermission
        val sysCals = sysSnap.calendars
        val sysEvents = sysSnap.events

        val accountNameMap = accounts.associate { it.id to it.displayName }
        val unifiedRoomCals = roomCalendars.map { cal ->
            UnifiedCalendar(
                id = "room_${cal.id}",
                name = cal.name,
                accountLabel = cal.accountId?.let { accountNameMap[it] ?: "CalDAV" },
                colorHex = cal.colorHex,
                isVisible = cal.isVisible,
                isReadOnly = cal.isReadOnly,
                source = if (cal.accountId == null) CalendarSource.LOCAL else CalendarSource.CALDAV_DIRECT,
                localCalendarId = cal.id,
                calDavAccountId = cal.accountId
            )
        }

        val roomCalSourceMap = unifiedRoomCals.associateBy { it.localCalendarId }
        val unifiedRoomEvents = roomEvents.map { ev ->
            val parentCal = roomCalSourceMap[ev.calendarId]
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
                source = parentCal?.source ?: CalendarSource.LOCAL,
                localEventId = ev.id,
                isReadOnly = parentCal?.isReadOnly ?: false,
                reminderMinutes = ev.reminderMinutes
            )
        }

        val (rangeStart, rangeEnd) = when (nav.mode) {
            CalendarViewMode.MONTH -> {
                nav.visibleMonth.startOfMonth().plusMonths(-2).plusDays(-7) to
                    nav.visibleMonth.startOfMonth().plusMonths(3).plusDays(7)
            }
            CalendarViewMode.WEEK -> {
                val weekStart = nav.selectedDate.startOfWeek(prefs.firstDayMonday)
                weekStart.plusDays(-14) to weekStart.plusDays(20)
            }
            CalendarViewMode.AGENDA -> {
                nav.agendaAnchorDate.plusDays(-7) to nav.agendaAnchorDate.plusDays(nav.agendaDaysAhead)
            }
            CalendarViewMode.DAY -> {
                val weekStart = nav.selectedDate.startOfWeek(prefs.firstDayMonday)
                weekStart.plusDays(-7) to weekStart.plusDays(13)
            }
            CalendarViewMode.YEAR -> {
                nav.selectedDate to nav.selectedDate
            }
        }

        val holidayCalendar = if (prefs.holidayRegion != HolidayRegion.NONE) {
            listOf(HolidayProvider.virtualCalendar(prefs.holidayRegion, isVisible = prefs.holidaysVisible))
        } else {
            emptyList()
        }
        val holidayEvents = if (prefs.holidayRegion != HolidayRegion.NONE && prefs.holidaysVisible) {
            val baseYear = CalDate.today().year
            val years = buildSet {
                add(baseYear - 1)
                add(baseYear)
                add(baseYear + 1)
                add(nav.visibleYear)
                for (y in rangeStart.year..rangeEnd.year) add(y)
            }
            HolidayProvider.eventsForYears(
                region = prefs.holidayRegion,
                years = years
            )
        } else {
            emptyList()
        }

        val allCalendars = sysCals + unifiedRoomCals + holidayCalendar
        val allEvents = (sysEvents + unifiedRoomEvents + holidayEvents).sortedBy { it.startMillis }
        val roomCalMap = unifiedRoomCals.associateBy { it.id }

        val roomOccurrences = if (nav.mode != CalendarViewMode.YEAR) {
            EventRecurrenceExpander.expandUnifiedForRange(
                events = unifiedRoomEvents,
                calendarLookup = roomCalMap,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        } else emptyList()

        val sysOccurrences = if (hasPerm && sysCals.isNotEmpty() && nav.mode != CalendarViewMode.YEAR) {
            val sysMasterMap = sysEvents.mapNotNull { ev ->
                ev.systemEventId?.let { it to ev }
            }.toMap()
            systemSource.getSystemOccurrencesForRange(
                calendars = sysCals,
                masterEventsById = sysMasterMap,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        } else emptyList()

        val holidayOccurrences = if (nav.mode != CalendarViewMode.YEAR &&
            prefs.holidayRegion != HolidayRegion.NONE &&
            prefs.holidaysVisible
        ) {
            HolidayProvider.occurrencesForRange(
                region = prefs.holidayRegion,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        } else emptyList()

        val combinedOccurrences = (sysOccurrences + roomOccurrences + holidayOccurrences).sortedWith(
            compareBy<UnifiedOccurrence> { !it.event.isAllDay }
                .thenBy { it.startMillis }
                .thenBy { it.event.title.lowercase() }
        )

        CalendarUiState(
            viewMode = nav.mode,
            dayReturnMode = nav.dayReturnMode,
            selectedDate = nav.selectedDate,
            visibleMonth = nav.visibleMonth,
            visibleYear = nav.visibleYear,
            agendaAnchorDate = nav.agendaAnchorDate,
            agendaDaysAhead = nav.agendaDaysAhead,
            agendaScrollSignal = nav.agendaScrollSignal,
            calendars = allCalendars,
            accounts = accounts,
            events = allEvents,
            visibleOccurrences = combinedOccurrences,
            preferences = prefs,
            hasCalendarPermission = hasPerm,
            isSyncing = sync.first,
            statusMessage = sync.second
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CalendarUiState(hasCalendarPermission = systemSource.hasReadPermission())
        )

    init {
        viewModelScope.launch {
            repository.ensureDefaultCalendar()
            ReminderScheduler.rescheduleAll(appContext)
            DynamicIconManager.scheduleMidnightRefresh(appContext)
            WidgetUpdater.refreshAll(appContext)
            val prefs = prefsRepository.getPreferencesOnce()
            if (prefs.calDavSyncIntervalHours > 0) {
                CalDavSyncScheduler.schedule(appContext, prefs.calDavSyncIntervalHours)
            }
        }
    }

    private fun refreshBackgroundArtifacts() {
        viewModelScope.launch {
            ReminderScheduler.rescheduleAll(appContext)
            WidgetUpdater.refreshAll(appContext)
        }
    }

    fun onCalendarPermissionChanged() {
        permissionVersion.value += 1
        refreshBackgroundArtifacts()
    }

    fun onAppResumed() {
        permissionVersion.value += 1
        WidgetUpdater.refreshAll(appContext)
    }

    fun setViewMode(mode: CalendarViewMode) {
        val prevMode = viewMode.value
        if (mode == CalendarViewMode.DAY && prevMode != CalendarViewMode.DAY) {
            dayReturnMode.value = when (prevMode) {
                CalendarViewMode.WEEK -> CalendarViewMode.WEEK
                CalendarViewMode.AGENDA -> CalendarViewMode.AGENDA
                else -> CalendarViewMode.MONTH
            }
        }
        if (mode == CalendarViewMode.AGENDA && prevMode != CalendarViewMode.AGENDA && prevMode != CalendarViewMode.DAY) {
            agendaAnchorDate.value = selectedDate.value
        }
        viewMode.value = mode
        if (mode == CalendarViewMode.YEAR) {
            visibleYear.value = visibleMonth.value.year
        }
    }

    fun navigateBackFromDayView() {
        val target = when (dayReturnMode.value) {
            CalendarViewMode.WEEK -> CalendarViewMode.WEEK
            CalendarViewMode.AGENDA -> CalendarViewMode.AGENDA
            else -> CalendarViewMode.MONTH
        }
        if (target == CalendarViewMode.AGENDA) {
            visibleMonth.value = agendaAnchorDate.value.startOfMonth()
            visibleYear.value = agendaAnchorDate.value.year
        }
        viewMode.value = target
    }

    fun selectDate(date: CalDate, switchToDayView: Boolean = false) {
        selectedDate.value = date
        visibleMonth.value = date.startOfMonth()
        visibleYear.value = date.year
        if (switchToDayView) {
            if (viewMode.value != CalendarViewMode.DAY) {
                dayReturnMode.value = when (viewMode.value) {
                    CalendarViewMode.WEEK -> CalendarViewMode.WEEK
                    CalendarViewMode.AGENDA -> CalendarViewMode.AGENDA
                    else -> CalendarViewMode.MONTH
                }
            }
            viewMode.value = CalendarViewMode.DAY
        } else if (viewMode.value == CalendarViewMode.AGENDA) {
            agendaAnchorDate.value = date
            agendaScrollSignal.value += 1
        }
    }

    fun openMonth(year: Int, month: Int) {
        val first = CalDate(year, month, 1)
        visibleMonth.value = first
        visibleYear.value = year
        if (selectedDate.value.year != year || selectedDate.value.month != month) {
            val today = CalDate.today()
            selectedDate.value = if (today.year == year && today.month == month) today else first
        }
        viewMode.value = CalendarViewMode.MONTH
    }

    fun shiftMonth(delta: Int) {
        val next = visibleMonth.value.plusMonths(delta).startOfMonth()
        visibleMonth.value = next
        visibleYear.value = next.year
        if (selectedDate.value.year != next.year || selectedDate.value.month != next.month) {
            val today = CalDate.today()
            selectedDate.value = if (today.year == next.year && today.month == next.month) today else next
        }
    }

    fun shiftYear(delta: Int) {
        visibleYear.value += delta
    }

    fun shiftDay(delta: Int) {
        val next = selectedDate.value.plusDays(delta)
        selectedDate.value = next
        visibleMonth.value = next.startOfMonth()
        visibleYear.value = next.year
    }

    fun shiftAgendaWindow(days: Int) {
        val next = agendaAnchorDate.value.plusDays(days)
        agendaAnchorDate.value = next
        selectedDate.value = next
        visibleMonth.value = next.startOfMonth()
        visibleYear.value = next.year
        agendaScrollSignal.value += 1
    }

    fun loadMoreAgendaDays() {
        agendaDaysAhead.value = (agendaDaysAhead.value + 90).coerceAtMost(365)
    }

    fun jumpToToday() {
        val today = CalDate.today()
        selectedDate.value = today
        agendaAnchorDate.value = today
        visibleMonth.value = today.startOfMonth()
        visibleYear.value = today.year
        if (viewMode.value == CalendarViewMode.YEAR) {
            viewMode.value = CalendarViewMode.MONTH
        } else if (viewMode.value == CalendarViewMode.AGENDA) {
            agendaScrollSignal.value += 1
        }
    }

    fun toggleMonthSplitMode() {
        viewModelScope.launch {
            prefsRepository.setMonthSplitMode(!uiState.value.preferences.monthSplitMode)
        }
    }

    fun setMonthSplitMode(split: Boolean) {
        viewModelScope.launch {
            prefsRepository.setMonthSplitMode(split)
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch { prefsRepository.setThemePreference(pref) }
    }

    fun setFirstDayMonday(monday: Boolean) {
        viewModelScope.launch { prefsRepository.setFirstDayMonday(monday) }
    }

    fun setShowWeekNumbers(show: Boolean) {
        viewModelScope.launch { prefsRepository.setShowWeekNumbers(show) }
    }

    fun setDefaultDurationMinutes(minutes: Int) {
        viewModelScope.launch { prefsRepository.setDefaultDurationMinutes(minutes) }
    }

    fun setDefaultReminderMinutes(minutes: Int?) {
        viewModelScope.launch { prefsRepository.setDefaultReminderMinutes(minutes) }
    }

    fun setHolidayRegion(region: HolidayRegion) {
        viewModelScope.launch {
            prefsRepository.setHolidayRegion(region)
            WidgetUpdater.refreshAll(appContext)
        }
    }

    fun setCalDavSyncIntervalHours(hours: Int) {
        viewModelScope.launch {
            prefsRepository.setCalDavSyncIntervalHours(hours)
            CalDavSyncScheduler.schedule(appContext, hours)
            val en = CalDate.isEnglishLocale()
            statusMessage.value = if (hours <= 0) {
                if (en) "Background CalDAV sync disabled" else "Hintergrund-Sync deaktiviert"
            } else {
                if (en) "Background CalDAV sync: every ${hours}h" else "Hintergrund-Sync: alle $hours Std."
            }
        }
    }

    fun setDynamicAppIcon(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setDynamicAppIcon(enabled)
            val en = CalDate.isEnglishLocale()
            statusMessage.value = if (enabled) {
                if (en) "App icon updates to today's date when closing the app"
                else "App-Icon zeigt beim Schließen automatisch das heutige Datum"
            } else {
                if (en) "App icon resets to static logo when closing the app"
                else "App-Icon wechselt beim Schließen zurück zum klassischen Logo"
            }
        }
    }

    fun syncAppIcon() {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = prefsRepository.getPreferencesOnce()
            DynamicIconManager.syncIcon(appContext, prefs.dynamicAppIcon)
            DynamicIconManager.scheduleMidnightRefresh(appContext)
        }
    }

    fun setCalendarVisibility(calendar: UnifiedCalendar, visible: Boolean) {
        viewModelScope.launch {
            when (calendar.source) {
                CalendarSource.SYSTEM_DAVX5 -> {
                    calendar.systemCalendarId?.let {
                        prefsRepository.setSystemCalendarVisibility(it, visible)
                    }
                }
                CalendarSource.LOCAL, CalendarSource.CALDAV_DIRECT -> {
                    calendar.localCalendarId?.let {
                        repository.setCalendarVisibility(it, visible)
                    }
                }
                CalendarSource.HOLIDAY -> {
                    prefsRepository.setHolidaysVisible(visible)
                }
            }
            refreshBackgroundArtifacts()
        }
    }

    fun createLocalCalendar(name: String, colorHex: Long) {
        viewModelScope.launch {
            repository.createLocalCalendar(name, colorHex)
            val en = CalDate.isEnglishLocale()
            statusMessage.value = if (en) "Calendar \"$name\" created" else "Kalender „$name“ erstellt"
        }
    }

    fun updateLocalCalendar(calendar: UnifiedCalendar, name: String, colorHex: Long) {
        val localId = calendar.localCalendarId ?: return
        if (calendar.source != CalendarSource.LOCAL) return
        viewModelScope.launch {
            repository.updateLocalCalendar(localId, name, colorHex)
            refreshBackgroundArtifacts()
            val en = CalDate.isEnglishLocale()
            val clean = name.trim().ifBlank { calendar.name }
            statusMessage.value = if (en) "Calendar \"$clean\" updated" else "Kalender „$clean“ aktualisiert"
        }
    }

    fun deleteLocalCalendar(calendar: UnifiedCalendar) {
        val localId = calendar.localCalendarId ?: return
        viewModelScope.launch {
            repository.deleteLocalCalendar(localId)
            refreshBackgroundArtifacts()
            val en = CalDate.isEnglishLocale()
            statusMessage.value = if (en) "Calendar deleted" else "Kalender gelöscht"
        }
    }

    private suspend fun persistEventInternal(
        existingEvent: UnifiedEvent?,
        targetCalendar: UnifiedCalendar,
        title: String,
        location: String,
        description: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        recurrenceRule: String,
        reminderMinutes: Int?,
        triggerSystemRefresh: Boolean,
        overrideExDates: String? = null
    ): Result<RemoteWriteOutcome> {
        return when (targetCalendar.source) {
            CalendarSource.HOLIDAY -> {
                Result.failure(IllegalStateException("Read-only holiday calendar"))
            }
            CalendarSource.SYSTEM_DAVX5 -> {
                val sysCalId = targetCalendar.systemCalendarId
                if (sysCalId == null) {
                    val en = CalDate.isEnglishLocale()
                    Result.failure(
                        IllegalStateException(if (en) "System calendar not found." else "Systemkalender nicht gefunden.")
                    )
                } else {
                    val existingSysId = if (existingEvent?.source == CalendarSource.SYSTEM_DAVX5) {
                        existingEvent.systemEventId
                    } else null
                    val rawResult = systemSource.insertOrUpdateSystemEvent(
                        existingSystemEventId = existingSysId,
                        systemCalendarId = sysCalId,
                        title = title,
                        location = location,
                        description = description,
                        startMillis = startMillis,
                        endMillis = endMillis,
                        isAllDay = isAllDay,
                        recurrenceRule = recurrenceRule,
                        reminderMinutes = reminderMinutes,
                        exDates = overrideExDates,
                        previousReminderMinutes = existingEvent?.reminderMinutes,
                        hasPreviousReminderSnapshot = existingEvent?.source == CalendarSource.SYSTEM_DAVX5
                    )
                    val en = CalDate.isEnglishLocale()
                    rawResult.map {
                        var warning: String? = null
                        if (existingEvent != null && existingEvent.source != CalendarSource.SYSTEM_DAVX5) {
                            val delRes = existingEvent.localEventId?.let { repository.deleteEvent(it) }
                            if (delRes != null && delRes.isFailure) {
                                warning = if (en) {
                                    "Could not delete old copy"
                                } else {
                                    "Alte Kopie konnte nicht gelöscht werden"
                                }
                            }
                        }
                        if (triggerSystemRefresh) {
                            permissionVersion.value += 1
                        }
                        RemoteWriteOutcome(
                            isRemoteSynced = warning == null,
                            warning = warning
                        )
                    }
                }
            }
            CalendarSource.LOCAL, CalendarSource.CALDAV_DIRECT -> {
                val localCalId = targetCalendar.localCalendarId
                if (localCalId == null) {
                    val en = CalDate.isEnglishLocale()
                    Result.failure(
                        IllegalStateException(if (en) "Calendar not found." else "Kalender nicht gefunden.")
                    )
                } else {
                    val existingLocalId = if (existingEvent?.source != CalendarSource.SYSTEM_DAVX5) {
                        existingEvent?.localEventId
                    } else null
                    val rawResult = repository.saveEvent(
                        existingEventId = existingLocalId,
                        calendarId = localCalId,
                        title = title,
                        location = location,
                        description = description,
                        startMillis = startMillis,
                        endMillis = endMillis,
                        isAllDay = isAllDay,
                        recurrenceRule = recurrenceRule,
                        reminderMinutes = reminderMinutes,
                        exDates = overrideExDates ?: existingEvent?.exDates
                    )
                    val en = CalDate.isEnglishLocale()
                    rawResult.map { outcome ->
                        var finalOutcome = outcome
                        if (existingEvent != null && existingEvent.source == CalendarSource.SYSTEM_DAVX5) {
                            val delRes = existingEvent.systemEventId?.let { systemSource.deleteSystemEvent(it) }
                            if (delRes != null && delRes.isFailure) {
                                val msg = if (en) {
                                    "Could not delete old system copy"
                                } else {
                                    "Alte System-Kopie konnte nicht gelöscht werden"
                                }
                                finalOutcome = outcome.copy(
                                    isRemoteSynced = false,
                                    warning = listOfNotNull(outcome.warning, msg).joinToString(" · ")
                                )
                            }
                            if (triggerSystemRefresh) {
                                permissionVersion.value += 1
                            }
                        }
                        finalOutcome
                    }
                }
            }
        }
    }

    fun saveEvent(
        existingEvent: UnifiedEvent?,
        targetCalendar: UnifiedCalendar,
        title: String,
        location: String,
        description: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        recurrenceRule: String,
        reminderMinutes: Int? = null
    ) {
        viewModelScope.launch {
            val res = persistEventInternal(
                existingEvent = existingEvent,
                targetCalendar = targetCalendar,
                title = title,
                location = location,
                description = description,
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = isAllDay,
                recurrenceRule = recurrenceRule,
                reminderMinutes = reminderMinutes,
                triggerSystemRefresh = true
            )
            if (res.isSuccess) {
                refreshBackgroundArtifacts()
            }
            val en = CalDate.isEnglishLocale()
            statusMessage.value = res.fold(
                onSuccess = { outcome ->
                    if (!outcome.isRemoteSynced) {
                        if (en) "Saved locally · CalDAV sync failed (${outcome.warning ?: "offline"})"
                        else "Lokal gespeichert · CalDAV-Sync ausstehend (${outcome.warning ?: "offline"})"
                    } else if (existingEvent == null) {
                        if (en) "Event saved" else "Termin gespeichert"
                    } else {
                        if (en) "Event updated" else "Termin aktualisiert"
                    }
                },
                onFailure = { it.localizedMessage ?: if (en) "Failed to save" else "Fehler beim Speichern" }
            )
        }
    }

    fun rescheduleEvent(event: UnifiedEvent, newStartMillis: Long, newEndMillis: Long) {
        if (event.isReadOnly || event.source == CalendarSource.HOLIDAY) return
        val cal = uiState.value.calendars.firstOrNull { it.id == event.unifiedCalendarId } ?: return
        val oldDate = CalDate.fromEpochMillis(event.startMillis)
        val newDate = CalDate.fromEpochMillis(newStartMillis)
        val dayDelta = oldDate.daysUntil(newDate)
        val shiftedExDates = if (event.recurrenceRule.isNotBlank() && dayDelta != 0 && event.exDates.isNotBlank()) {
            shiftExDates(event.exDates, dayDelta)
        } else {
            event.exDates
        }
        val shiftedRule = if (event.recurrenceRule.isNotBlank() && dayDelta != 0) {
            shiftRRuleUntil(event.recurrenceRule, dayDelta)
        } else {
            event.recurrenceRule
        }
        viewModelScope.launch {
            val res = persistEventInternal(
                existingEvent = event,
                targetCalendar = cal,
                title = event.title,
                location = event.location,
                description = event.description,
                startMillis = newStartMillis,
                endMillis = newEndMillis,
                isAllDay = event.isAllDay,
                recurrenceRule = shiftedRule,
                reminderMinutes = event.reminderMinutes,
                triggerSystemRefresh = true,
                overrideExDates = shiftedExDates.takeIf { it != event.exDates }
            )
            if (res.isSuccess) {
                refreshBackgroundArtifacts()
            }
            val en = CalDate.isEnglishLocale()
            val newTime = com.example.domain.CalTime.fromEpochMillis(newStartMillis).format24h()
            val targetLabel = if (newDate != oldDate) {
                "${newDate.weekdayShort()}, ${newDate.formatGermanShort()}, $newTime"
            } else {
                newTime
            }
            statusMessage.value = res.fold(
                onSuccess = { outcome ->
                    if (!outcome.isRemoteSynced) {
                        if (en) "Moved locally to $targetLabel · CalDAV sync pending"
                        else "Lokal verschoben auf $targetLabel Uhr · CalDAV-Sync ausstehend"
                    } else {
                        if (en) "Moved to $targetLabel" else "Verschoben auf $targetLabel Uhr"
                    }
                },
                onFailure = { it.localizedMessage ?: if (en) "Could not move event" else "Verschieben fehlgeschlagen" }
            )
        }
    }

    fun deleteSingleOccurrence(occurrence: UnifiedOccurrence) {
        val event = occurrence.event
        if (event.isReadOnly || event.source == CalendarSource.HOLIDAY) return
        val instanceStartDate = CalDate.fromEpochMillis(occurrence.startMillis)
        viewModelScope.launch {
            val res: Result<RemoteWriteOutcome> = when (event.source) {
                CalendarSource.SYSTEM_DAVX5 -> {
                    val sysId = event.systemEventId
                    if (sysId != null) {
                        systemSource.excludeSystemOccurrenceDate(
                            systemEventId = sysId,
                            occurrenceStartMillis = occurrence.startMillis,
                            occurrenceDate = instanceStartDate,
                            isAllDay = event.isAllDay
                        ).map { RemoteWriteOutcome() }.also {
                            permissionVersion.value += 1
                        }
                    } else Result.success(RemoteWriteOutcome())
                }
                CalendarSource.LOCAL, CalendarSource.CALDAV_DIRECT -> {
                    val localId = event.localEventId
                    if (localId != null) {
                        repository.excludeOccurrenceDate(localId, instanceStartDate)
                    } else {
                        Result.success(RemoteWriteOutcome())
                    }
                }
                CalendarSource.HOLIDAY -> Result.success(RemoteWriteOutcome())
            }
            if (res.isSuccess) {
                refreshBackgroundArtifacts()
            }
            val en = CalDate.isEnglishLocale()
            statusMessage.value = res.fold(
                onSuccess = { outcome ->
                    if (!outcome.isRemoteSynced) {
                        if (en) "Occurrence removed locally · CalDAV sync pending"
                        else "Einzeltermin lokal entfernt · CalDAV-Sync ausstehend"
                    } else {
                        if (en) "Occurrence removed" else "Einzeltermin entfernt"
                    }
                },
                onFailure = { it.localizedMessage ?: if (en) "Failed to remove" else "Fehler beim Entfernen" }
            )
        }
    }

    fun deleteEvent(event: UnifiedEvent) {
        if (event.source == CalendarSource.HOLIDAY) return
        viewModelScope.launch {
            val res: Result<RemoteWriteOutcome> = when (event.source) {
                CalendarSource.SYSTEM_DAVX5 -> {
                    val sysId = event.systemEventId
                    if (sysId != null) {
                        systemSource.deleteSystemEvent(sysId).map { RemoteWriteOutcome() }.also {
                            permissionVersion.value += 1
                        }
                    } else Result.success(RemoteWriteOutcome())
                }
                CalendarSource.LOCAL, CalendarSource.CALDAV_DIRECT -> {
                    val localId = event.localEventId
                    if (localId != null) repository.deleteEvent(localId) else Result.success(RemoteWriteOutcome())
                }
                CalendarSource.HOLIDAY -> Result.success(RemoteWriteOutcome())
            }
            if (res.isSuccess) {
                refreshBackgroundArtifacts()
            }
            val en = CalDate.isEnglishLocale()
            statusMessage.value = res.fold(
                onSuccess = { outcome ->
                    if (!outcome.isRemoteSynced) {
                        if (en) "Deleted locally · server deletion pending"
                        else "Lokal gelöscht · Server-Löschung ausstehend"
                    } else {
                        if (en) "Event deleted" else "Termin gelöscht"
                    }
                },
                onFailure = { it.localizedMessage ?: if (en) "Failed to delete" else "Fehler beim Löschen" }
            )
        }
    }

    fun addCalDavAccount(
        displayName: String,
        serverUrl: String,
        username: String,
        password: String,
        allowInsecureHttp: Boolean,
        onComplete: (Result<Int>) -> Unit
    ) {
        viewModelScope.launch {
            isSyncing.value = true
            val res = repository.addAndSyncCalDavAccount(
                displayName = displayName,
                serverUrl = serverUrl,
                username = username,
                password = password,
                allowInsecureHttp = allowInsecureHttp
            )
            isSyncing.value = false
            res.onSuccess { count ->
                refreshBackgroundArtifacts()
                val en = CalDate.isEnglishLocale()
                statusMessage.value = if (en) "$count CalDAV calendars connected" else "$count CalDAV-Kalender verbunden"
            }
            onComplete(res)
        }
    }

    fun syncAll() {
        viewModelScope.launch {
            isSyncing.value = true
            if (systemSource.hasReadPermission()) {
                systemSource.requestSystemCalendarSync()
                permissionVersion.value += 1
            }
            val accounts = repository.getAllAccounts()
            val en = CalDate.isEnglishLocale()
            if (accounts.isNotEmpty()) {
                val res = repository.syncAllAccounts()
                if (res.isSuccess) refreshBackgroundArtifacts()
                statusMessage.value = res.fold(
                    onSuccess = { count ->
                        if (en) "Synced ($count events)" else "Synchronisiert ($count Termine)"
                    },
                    onFailure = { it.localizedMessage ?: if (en) "CalDAV sync failed" else "CalDAV-Sync fehlgeschlagen" }
                )
            } else if (systemSource.hasReadPermission()) {
                WidgetUpdater.refreshAll(appContext)
                statusMessage.value = if (en) "System / DAVx⁵ sync requested" else "Systemkalender / DAVx⁵-Sync angestoßen"
            } else {
                statusMessage.value = if (en) "Calendar permission or account required" else "Kalender-Berechtigung oder Konto erforderlich"
            }
            isSyncing.value = false
        }
    }

    fun deleteCalDavAccount(accountId: Long) {
        viewModelScope.launch {
            repository.deleteCalDavAccount(accountId)
            refreshBackgroundArtifacts()
            val en = CalDate.isEnglishLocale()
            statusMessage.value = if (en) "CalDAV account removed" else "CalDAV-Konto entfernt"
        }
    }

    fun importIcs(icsContent: String, targetCalendar: UnifiedCalendar) {
        viewModelScope.launch {
            val en = CalDate.isEnglishLocale()
            val parsed = ICalendarCodec.parseVEvents(icsContent)
            if (parsed.isEmpty()) {
                statusMessage.value = if (en) "No valid events found in .ics file" else "Keine gültigen Termine in der .ics-Datei gefunden"
                return@launch
            }
            var imported = 0
            for (item in parsed) {
                val res = persistEventInternal(
                    existingEvent = null,
                    targetCalendar = targetCalendar,
                    title = item.title,
                    location = item.location,
                    description = item.description,
                    startMillis = item.startMillis,
                    endMillis = item.endMillis,
                    isAllDay = item.isAllDay,
                    recurrenceRule = item.recurrenceRule,
                    reminderMinutes = item.reminderMinutes,
                    triggerSystemRefresh = false
                )
                if (res.isSuccess) imported++
            }
            if (targetCalendar.source == CalendarSource.SYSTEM_DAVX5 && imported > 0) {
                permissionVersion.value += 1
            }
            if (imported > 0) refreshBackgroundArtifacts()
            statusMessage.value = if (imported > 0) {
                if (en) "$imported events imported into \"${targetCalendar.name}\""
                else "$imported Termine in „${targetCalendar.name}“ importiert"
            } else {
                if (en) "Import failed" else "Import fehlgeschlagen"
            }
        }
    }

    fun resolveUpcomingOccurrenceForEvent(event: UnifiedEvent): UnifiedOccurrence? {
        val baseDate = CalDate.fromEpochMillis(event.startMillis)
        val calMap = uiState.value.calendars.associateBy { it.id }
        val cal = calMap[event.unifiedCalendarId]
        if (event.recurrenceRule.isBlank()) {
            return if (event.isBirthday(cal?.name)) {
                UnifiedOccurrence(
                    event = event,
                    occurrenceDate = baseDate,
                    startMillis = event.startMillis,
                    endMillis = event.endMillis,
                    calendarColorHex = cal?.colorHex ?: 0xFFFF2D55L,
                    calendarName = cal?.name ?: if (CalDate.isEnglishLocale()) "Calendar" else "Kalender"
                )
            } else {
                null
            }
        }
        val now = System.currentTimeMillis()
        val today = CalDate.today()
        val searchStart = if (baseDate < today) today else baseDate
        val upcoming = EventRecurrenceExpander.expandUnifiedForRange(
            events = listOf(event),
            calendarLookup = calMap,
            rangeStart = searchStart,
            rangeEnd = searchStart.plusYears(4)
        ).firstOrNull { it.endMillis >= now }
        if (upcoming != null) return upcoming

        return EventRecurrenceExpander.expandUnifiedForRange(
            events = listOf(event),
            calendarLookup = calMap,
            rangeStart = baseDate,
            rangeEnd = today
        ).lastOrNull()
    }

    fun exportCalendarIcs(calendar: UnifiedCalendar, onResult: (Result<Pair<String, String>>) -> Unit) {
        viewModelScope.launch {
            val res = runCatching {
                val eventsForCal = when (calendar.source) {
                    CalendarSource.SYSTEM_DAVX5 -> {
                        val forcedVisible = calendar.copy(isVisible = true)
                        systemSource.getSystemEvents(listOf(forcedVisible))
                            .map { ue ->
                                EventEntity(
                                    calendarId = 0L,
                                    uid = ue.uid,
                                    title = ue.title,
                                    location = ue.location,
                                    description = ue.description,
                                    startMillis = ue.startMillis,
                                    endMillis = ue.endMillis,
                                    isAllDay = ue.isAllDay,
                                    recurrenceRule = ue.recurrenceRule,
                                    reminderMinutes = ue.reminderMinutes,
                                    pendingSyncAction = SyncAction.SYNCED
                                )
                            }
                    }
                    CalendarSource.LOCAL, CalendarSource.CALDAV_DIRECT -> {
                        repository.getEventsForLocalCalendar(calendar.localCalendarId ?: 0L)
                    }
                    CalendarSource.HOLIDAY -> {
                        val region = uiState.value.preferences.holidayRegion
                        val baseYear = CalDate.today().year
                        HolidayProvider.eventsForYears(region, setOf(baseYear, baseYear + 1))
                            .map { ue ->
                                EventEntity(
                                    calendarId = 0L,
                                    uid = ue.uid,
                                    title = ue.title,
                                    location = ue.location,
                                    description = ue.description,
                                    startMillis = ue.startMillis,
                                    endMillis = ue.endMillis,
                                    isAllDay = true,
                                    pendingSyncAction = SyncAction.SYNCED
                                )
                            }
                    }
                }
                val ics = ICalendarCodec.serializeCalendar(calendar.name, eventsForCal)
                val safeName = calendar.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kalender" }
                "$safeName.ics" to ics
            }
            onResult(res)
        }
    }

    fun exportOfflineBackup(onResult: (Result<Pair<String, String>>) -> Unit) {
        viewModelScope.launch {
            val res = runCatching {
                val prefs = prefsRepository.getPreferencesOnce()
                val localCals = repository.exportLocalBackupCalendars()
                val payload = BackupPayload(
                    version = BackupPayload.CURRENT_VERSION,
                    exportedAt = System.currentTimeMillis(),
                    preferences = BackupPreferences.fromUserPreferences(prefs),
                    calendars = localCals
                )
                val json = OfflineBackupCodec.encode(payload)
                val fileName = "kalendarium-backup-${CalDate.today().toIsoString()}.json"
                fileName to json
            }
            onResult(res)
        }
    }

    fun restoreOfflineBackup(jsonContent: String) {
        viewModelScope.launch {
            val en = CalDate.isEnglishLocale()
            val decoded = OfflineBackupCodec.decode(jsonContent)
            decoded.fold(
                onSuccess = { payload ->
                    val currentPrefs = prefsRepository.getPreferencesOnce()
                    val restoredPrefs = payload.preferences.toUserPreferences(currentPrefs.hiddenSystemCalendarIds)
                    val (calCount, eventCount) = repository.restoreLocalBackupCalendars(payload.calendars)
                    prefsRepository.applyBackupPreferences(restoredPrefs)
                    CalDavSyncScheduler.schedule(appContext, restoredPrefs.calDavSyncIntervalHours)
                    DynamicIconManager.syncIcon(appContext, restoredPrefs.dynamicAppIcon)
                    refreshBackgroundArtifacts()
                    statusMessage.value = if (en) {
                        "Backup restored: $calCount calendars, $eventCount events"
                    } else {
                        "Backup wiederhergestellt: $calCount Kalender, $eventCount Termine"
                    }
                },
                onFailure = { err ->
                    statusMessage.value = err.localizedMessage
                        ?: if (en) "Backup could not be restored" else "Backup konnte nicht wiederhergestellt werden"
                }
            )
        }
    }

    fun showMessage(message: String) {
        statusMessage.value = message
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private data class NavSnapshot(
        val mode: CalendarViewMode,
        val dayReturnMode: CalendarViewMode,
        val selectedDate: CalDate,
        val visibleMonth: CalDate,
        val visibleYear: Int,
        val agendaAnchorDate: CalDate,
        val agendaDaysAhead: Int,
        val agendaScrollSignal: Int
    )

    private data class SystemSnapshot(
        val hasPermission: Boolean,
        val calendars: List<UnifiedCalendar>,
        val events: List<UnifiedEvent>
    )

    companion object {
        internal fun shiftExDates(exDates: String, dayDelta: Int): String {
            if (dayDelta == 0 || exDates.isBlank()) return exDates
            return exDates
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { token ->
                    val parts = token.split('-')
                    val y = parts.getOrNull(0)?.toIntOrNull()
                    val m = parts.getOrNull(1)?.toIntOrNull()
                    val d = parts.getOrNull(2)?.toIntOrNull()
                    if (parts.size == 3 && y != null && m != null && m in 1..12 && d != null && d in 1..CalDate(y, m, 1).daysInMonth()) {
                        CalDate(y, m, d).plusDays(dayDelta).toIsoString()
                    } else {
                        token
                    }
                }
                .distinct()
                .sorted()
                .joinToString(",")
        }

        private val RRULE_UNTIL_REGEX = Regex("""(^|;)(UNTIL=)([^;]+)""", RegexOption.IGNORE_CASE)

        internal fun shiftRRuleUntil(rrule: String, dayDelta: Int): String {
            if (dayDelta == 0 || rrule.isBlank()) return rrule
            return RRULE_UNTIL_REGEX.replace(rrule) { match ->
                val prefix = match.groupValues[1]
                val key = match.groupValues[2]
                val raw = match.groupValues[3].trim()
                val digits = raw.filter { it.isDigit() }
                val shifted = when {
                    raw.length == 8 && digits.length == 8 -> {
                        val y = digits.substring(0, 4).toIntOrNull()
                        val m = digits.substring(4, 6).toIntOrNull()
                        val d = digits.substring(6, 8).toIntOrNull()
                        if (y != null && m != null && d != null && m in 1..12 && d in 1..CalDate(y, m, 1).daysInMonth()) {
                            val nd = CalDate(y, m, d).plusDays(dayDelta)
                            String.format(java.util.Locale.US, "%04d%02d%02d", nd.year, nd.month, nd.day)
                        } else raw
                    }
                    digits.length >= 14 && raw.endsWith("Z", ignoreCase = true) -> {
                        val y = digits.substring(0, 4).toIntOrNull()
                        val m = digits.substring(4, 6).toIntOrNull()
                        val d = digits.substring(6, 8).toIntOrNull()
                        val hh = digits.substring(8, 10).toIntOrNull()
                        val mm = digits.substring(10, 12).toIntOrNull()
                        val ss = digits.substring(12, 14).toIntOrNull()
                        if (y != null && m != null && d != null && hh != null && mm != null && ss != null && m in 1..12 &&
                            d in 1..CalDate(y, m, 1).daysInMonth() && hh in 0..23 && mm in 0..59 && ss in 0..59
                        ) {
                            val utcCal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
                                set(y, m - 1, d, hh, mm, ss)
                                set(java.util.Calendar.MILLISECOND, 0)
                                add(java.util.Calendar.DAY_OF_MONTH, dayDelta)
                            }
                            String.format(
                                java.util.Locale.US,
                                "%04d%02d%02dT%02d%02d%02dZ",
                                utcCal.get(java.util.Calendar.YEAR),
                                utcCal.get(java.util.Calendar.MONTH) + 1,
                                utcCal.get(java.util.Calendar.DAY_OF_MONTH),
                                utcCal.get(java.util.Calendar.HOUR_OF_DAY),
                                utcCal.get(java.util.Calendar.MINUTE),
                                utcCal.get(java.util.Calendar.SECOND)
                            )
                        } else raw
                    }
                    else -> raw
                }
                "$prefix$key$shifted"
            }
        }
    }
}
