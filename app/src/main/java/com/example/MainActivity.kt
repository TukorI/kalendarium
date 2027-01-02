package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.caldav.ICalendarCodec
import com.example.data.local.ThemePreference
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.EventTextExtractor
import com.example.domain.SuggestedEventDraft
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.domain.isBirthday
import com.example.ui.CalendarViewMode
import com.example.ui.CalendarViewModel
import com.example.ui.components.AdaptiveSupportingCalendarPane
import com.example.ui.components.AdaptiveWidthClass
import com.example.ui.components.KalendariumBottomBar
import com.example.ui.components.KalendariumMotion
import com.example.ui.components.KalendariumNavigationRail
import com.example.ui.components.KalendariumTopBar
import com.example.ui.components.adaptiveWidthClassFor
import com.example.ui.screens.AgendaViewScreen
import com.example.ui.screens.DayTimelineScreen
import com.example.ui.screens.MonthViewScreen
import com.example.ui.screens.WeekViewScreen
import com.example.ui.screens.YearViewScreen
import com.example.ui.sheets.CalendarsAndCalDavSheet
import com.example.ui.sheets.EventDetailPane
import com.example.ui.sheets.EventDetailSheet
import com.example.ui.sheets.EventEditorSheet
import com.example.ui.sheets.SearchSheet
import com.example.ui.sheets.SettingsAndFossSheet
import com.example.ui.theme.KalenderTheme
import com.example.ui.theme.LocalKalenderColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.TimeZone

class MainActivity : ComponentActivity() {
    private val incomingIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingIntentState.value = intent
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val pendingIntent by incomingIntentState
            KalenderApp(
                incomingIntent = pendingIntent,
                onConsumeIncomingIntent = { incomingIntentState.value = null },
                onUpdateSystemBars = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        }
                    )
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntentState.value = intent
    }

    companion object {
        const val EXTRA_OPEN_DATE_ISO = "extra_open_date_iso"
    }
}

@Composable
fun KalenderApp(
    incomingIntent: Intent? = null,
    onConsumeIncomingIntent: () -> Unit = {},
    onUpdateSystemBars: (Boolean) -> Unit = {},
    viewModel: CalendarViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    val useDarkTheme = when (state.preferences.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val coroutineScope = rememberCoroutineScope()

    var hasNotificationPermission by remember {
        mutableStateOf(checkNotificationPermission(context))
    }

    LaunchedEffect(useDarkTheme) {
        onUpdateSystemBars(useDarkTheme)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = checkNotificationPermission(context)
                viewModel.onAppResumed()
            } else if (event == Lifecycle.Event.ON_STOP) {
                viewModel.syncAppIcon()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showSearchSheet by remember { mutableStateOf(false) }
    var showCalendarsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    var editingEvent by remember { mutableStateOf<UnifiedEvent?>(null) }
    var duplicateSourceEvent by remember { mutableStateOf<UnifiedEvent?>(null) }
    var pendingSuggestedDraft by remember { mutableStateOf<SuggestedEventDraft?>(null) }
    var editorIsBirthdayMode by remember { mutableStateOf(false) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var editorInitialHour by remember { mutableStateOf<Int?>(null) }
    var detailEvent by remember { mutableStateOf<UnifiedEvent?>(null) }
    var detailOccurrence by remember { mutableStateOf<UnifiedOccurrence?>(null) }

    var pendingImportCalendar by remember { mutableStateOf<UnifiedCalendar?>(null) }
    var pendingExportIcsContent by remember { mutableStateOf<String?>(null) }
    var pendingExportBackupContent by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val openDateIso = intent.getStringExtra(MainActivity.EXTRA_OPEN_DATE_ISO)
        if (!openDateIso.isNullOrBlank()) {
            parseIsoDate(openDateIso)?.let { targetDate ->
                viewModel.selectDate(targetDate, switchToDayView = true)
            }
        }
        val draft = withContext(Dispatchers.IO) {
            extractSuggestedDraftFromIntent(
                context = context,
                intent = intent,
                defaultDurationMinutes = state.preferences.defaultDurationMinutes
            )
        }
        onConsumeIncomingIntent()
        if (draft != null) {
            showSearchSheet = false
            showCalendarsSheet = false
            showSettingsSheet = false
            detailEvent = null
            detailOccurrence = null
            editingEvent = null
            duplicateSourceEvent = null
            editorIsBirthdayMode = false
            editorInitialHour = null
            pendingSuggestedDraft = draft
            viewModel.selectDate(
                date = CalDate.fromEpochMillis(draft.startMillis),
                switchToDayView = false
            )
            showEditorSheet = true
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onCalendarPermissionChanged()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    }

    val requestNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val requestCalendarPermissions = {
        calendarPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR
            )
        )
    }

    val importIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingImportCalendar
        pendingImportCalendar = null
        if (uri != null && target != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching { readBoundedUtf8FromUri(context, uri, MAX_ICS_IMPORT_BYTES) }
                }
                readResult.fold(
                    onSuccess = { text ->
                        if (!text.isNullOrBlank()) {
                            viewModel.importIcs(text, target)
                        } else {
                            viewModel.showMessage(
                                if (CalDate.isEnglishLocale()) "The selected .ics file is empty"
                                else "Die ausgewählte .ics-Datei ist leer"
                            )
                        }
                    },
                    onFailure = { err ->
                        viewModel.showMessage(
                            err.localizedMessage ?: if (CalDate.isEnglishLocale()) "Error reading .ics file"
                            else "Fehler beim Lesen der .ics-Datei"
                        )
                    }
                )
            }
        }
    }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        val payload = pendingExportIcsContent
        pendingExportIcsContent = null
        if (uri != null && payload != null) {
            coroutineScope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Could not open output stream.")
                        stream.bufferedWriter().use { it.write(payload) }
                    }
                }
                val en = CalDate.isEnglishLocale()
                writeResult.fold(
                    onSuccess = { viewModel.showMessage(if (en) "Calendar exported as .ics" else "Kalender als .ics exportiert") },
                    onFailure = { viewModel.showMessage(if (en) "Error saving .ics file" else "Fehler beim Speichern der .ics-Datei") }
                )
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = pendingExportBackupContent
        pendingExportBackupContent = null
        if (uri != null && payload != null) {
            coroutineScope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Could not open output stream.")
                        stream.bufferedWriter().use { it.write(payload) }
                    }
                }
                val en = CalDate.isEnglishLocale()
                writeResult.fold(
                    onSuccess = { viewModel.showMessage(if (en) "Offline backup saved" else "Offline-Backup gespeichert") },
                    onFailure = { viewModel.showMessage(if (en) "Error saving backup file" else "Fehler beim Speichern des Backups") }
                )
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching { readBoundedUtf8FromUri(context, uri, MAX_BACKUP_IMPORT_BYTES) }
                }
                val en = CalDate.isEnglishLocale()
                readResult.fold(
                    onSuccess = { text ->
                        if (!text.isNullOrBlank()) {
                            viewModel.restoreOfflineBackup(text)
                        } else {
                            viewModel.showMessage(
                                if (en) "The selected backup file is empty" else "Die ausgewählte Backup-Datei ist leer"
                            )
                        }
                    },
                    onFailure = { err ->
                        viewModel.showMessage(
                            err.localizedMessage ?: if (en) "Error reading backup file"
                            else "Fehler beim Lesen der Backup-Datei"
                        )
                    }
                )
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    BackHandler(enabled = state.viewMode != CalendarViewMode.MONTH) {
        when (state.viewMode) {
            CalendarViewMode.DAY -> viewModel.navigateBackFromDayView()
            CalendarViewMode.WEEK -> viewModel.setViewMode(CalendarViewMode.MONTH)
            CalendarViewMode.AGENDA -> viewModel.setViewMode(CalendarViewMode.MONTH)
            CalendarViewMode.YEAR -> viewModel.setViewMode(CalendarViewMode.MONTH)
            CalendarViewMode.MONTH -> Unit
        }
    }

    val calendarMap = remember(state.calendars) { state.calendars.associateBy { it.id } }

    KalenderTheme(darkTheme = useDarkTheme) {
        val ext = LocalKalenderColors.current
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthClass = adaptiveWidthClassFor(maxWidth.value)
            val isCompact = widthClass == AdaptiveWidthClass.COMPACT
            val isExpanded = widthClass == AdaptiveWidthClass.EXPANDED

            BackHandler(enabled = isExpanded && detailEvent != null) {
                detailEvent = null
                detailOccurrence = null
            }

            val today = CalDate.today()
            val isViewingToday = when (state.viewMode) {
                CalendarViewMode.YEAR -> false
                CalendarViewMode.AGENDA -> state.agendaAnchorDate == today
                else -> state.selectedDate == today && state.visibleMonth == today.startOfMonth()
            }

            val openNewEventForSelectedDay = {
                editingEvent = null
                duplicateSourceEvent = null
                pendingSuggestedDraft = null
                editorIsBirthdayMode = false
                editorInitialHour = 9
                showEditorSheet = true
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (!isCompact) {
                    KalendariumNavigationRail(
                        viewMode = state.viewMode,
                        isViewingToday = isViewingToday,
                        onSelectViewMode = { targetMode -> viewModel.setViewMode(targetMode) },
                        onTodayClick = { viewModel.jumpToToday() },
                        onCalendarsClick = { showCalendarsSheet = true },
                        onSettingsClick = { showSettingsSheet = true }
                    )
                }

                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        KalendariumTopBar(
                            viewMode = state.viewMode,
                            dayReturnMode = state.dayReturnMode,
                            visibleMonth = state.visibleMonth,
                            visibleYear = state.visibleYear,
                            monthSplitMode = state.preferences.monthSplitMode,
                            onBackClick = {
                                when (state.viewMode) {
                                    CalendarViewMode.MONTH -> viewModel.setViewMode(CalendarViewMode.YEAR)
                                    CalendarViewMode.WEEK -> viewModel.setViewMode(CalendarViewMode.MONTH)
                                    CalendarViewMode.AGENDA -> viewModel.setViewMode(CalendarViewMode.MONTH)
                                    CalendarViewMode.DAY -> viewModel.navigateBackFromDayView()
                                    CalendarViewMode.YEAR -> Unit
                                }
                            },
                            onSelectViewMode = { targetMode, split ->
                                if (split != null) {
                                    viewModel.setMonthSplitMode(split)
                                }
                                viewModel.setViewMode(targetMode)
                            },
                            onSearchClick = { showSearchSheet = true },
                            onAddEventClick = {
                                editingEvent = null
                                duplicateSourceEvent = null
                                pendingSuggestedDraft = null
                                editorIsBirthdayMode = false
                                editorInitialHour = null
                                showEditorSheet = true
                            },
                            onAddBirthdayClick = {
                                editingEvent = null
                                duplicateSourceEvent = null
                                pendingSuggestedDraft = null
                                editorIsBirthdayMode = true
                                editorInitialHour = null
                                showEditorSheet = true
                            }
                        )
                    },
                    bottomBar = {
                        if (isCompact) {
                            KalendariumBottomBar(
                                isViewingToday = isViewingToday,
                                onTodayClick = { viewModel.jumpToToday() },
                                onCalendarsClick = { showCalendarsSheet = true },
                                onSettingsClick = { showSettingsSheet = true }
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            AnimatedContent(
                                targetState = state.viewMode,
                                transitionSpec = {
                                    val drillingIn = targetState.ordinal > initialState.ordinal
                                    if (drillingIn) {
                                        (scaleIn(
                                            initialScale = 0.94f,
                                            animationSpec = KalendariumMotion.gentleSpring()
                                        ) + fadeIn(tween(KalendariumMotion.STANDARD_MS))) togetherWith
                                            (scaleOut(
                                                targetScale = 1.05f,
                                                animationSpec = tween(180)
                                            ) + fadeOut(tween(150)))
                                    } else {
                                        (scaleIn(
                                            initialScale = 1.05f,
                                            animationSpec = KalendariumMotion.gentleSpring()
                                        ) + fadeIn(tween(KalendariumMotion.STANDARD_MS))) togetherWith
                                            (scaleOut(
                                                targetScale = 0.94f,
                                                animationSpec = tween(180)
                                            ) + fadeOut(tween(150)))
                                    }
                                },
                                label = "calendar_view_mode"
                            ) { mode ->
                                when (mode) {
                                    CalendarViewMode.YEAR -> {
                                        YearViewScreen(
                                            year = state.visibleYear,
                                            firstDayMonday = state.preferences.firstDayMonday,
                                            onShiftYear = { viewModel.shiftYear(it) },
                                            onMonthClick = { month -> viewModel.openMonth(state.visibleYear, month) }
                                        )
                                    }
                                    CalendarViewMode.MONTH -> {
                                        MonthViewScreen(
                                            visibleMonth = state.visibleMonth,
                                            selectedDate = state.selectedDate,
                                            firstDayMonday = state.preferences.firstDayMonday,
                                            showWeekNumbers = state.preferences.showWeekNumbers,
                                            splitMode = state.preferences.monthSplitMode,
                                            hasCalendarPermission = state.hasCalendarPermission,
                                            occurrences = state.visibleOccurrences,
                                            onShiftMonth = { viewModel.shiftMonth(it) },
                                            onSelectDate = { viewModel.selectDate(it, switchToDayView = false) },
                                            onOpenDayTimeline = { viewModel.selectDate(it, switchToDayView = true) },
                                            onEventClick = { occ ->
                                                detailEvent = occ.event
                                                detailOccurrence = occ
                                            },
                                            onAddEventForSelectedDay = openNewEventForSelectedDay,
                                            onRequestCalendarPermission = requestCalendarPermissions,
                                            isTwoPane = isExpanded,
                                            hideBuiltInSideAgenda = isExpanded && detailEvent != null
                                        )
                                    }
                                    CalendarViewMode.WEEK -> {
                                        WeekViewScreen(
                                            selectedDate = state.selectedDate,
                                            firstDayMonday = state.preferences.firstDayMonday,
                                            showWeekNumbers = state.preferences.showWeekNumbers,
                                            occurrences = state.visibleOccurrences,
                                            onSelectDate = { viewModel.selectDate(it, switchToDayView = false) },
                                            onOpenDayTimeline = { viewModel.selectDate(it, switchToDayView = true) },
                                            onShiftWeek = { viewModel.shiftDay(it) },
                                            onEventClick = { occ ->
                                                detailEvent = occ.event
                                                detailOccurrence = occ
                                            },
                                            onEmptyCellClick = { date, hour ->
                                                viewModel.selectDate(date, switchToDayView = false)
                                                editingEvent = null
                                                duplicateSourceEvent = null
                                                pendingSuggestedDraft = null
                                                editorIsBirthdayMode = false
                                                editorInitialHour = hour
                                                showEditorSheet = true
                                            },
                                            onRescheduleEvent = { ev, newStart, newEnd ->
                                                viewModel.rescheduleEvent(ev, newStart, newEnd)
                                            }
                                        )
                                    }
                                    CalendarViewMode.AGENDA -> {
                                        AgendaViewScreen(
                                            selectedDate = state.agendaAnchorDate,
                                            daysAhead = state.agendaDaysAhead,
                                            showWeekNumbers = state.preferences.showWeekNumbers,
                                            occurrences = state.visibleOccurrences,
                                            scrollToTopSignal = state.agendaScrollSignal,
                                            onShiftWindow = { viewModel.shiftAgendaWindow(it) },
                                            onLoadMoreDays = { viewModel.loadMoreAgendaDays() },
                                            onOpenDayTimeline = { viewModel.selectDate(it, switchToDayView = true) },
                                            onEventClick = { occ ->
                                                detailEvent = occ.event
                                                detailOccurrence = occ
                                            },
                                            onAddEventForDate = { date ->
                                                viewModel.selectDate(date, switchToDayView = false)
                                                editingEvent = null
                                                duplicateSourceEvent = null
                                                pendingSuggestedDraft = null
                                                editorIsBirthdayMode = false
                                                editorInitialHour = 9
                                                showEditorSheet = true
                                            }
                                        )
                                    }
                                    CalendarViewMode.DAY -> {
                                        DayTimelineScreen(
                                            selectedDate = state.selectedDate,
                                            firstDayMonday = state.preferences.firstDayMonday,
                                            occurrences = state.visibleOccurrences,
                                            onSelectDate = { viewModel.selectDate(it, switchToDayView = false) },
                                            onShiftWeek = { viewModel.shiftDay(it) },
                                            onEventClick = { occ ->
                                                detailEvent = occ.event
                                                detailOccurrence = occ
                                            },
                                            onEmptyHourClick = { hour ->
                                                editingEvent = null
                                                duplicateSourceEvent = null
                                                pendingSuggestedDraft = null
                                                editorIsBirthdayMode = false
                                                editorInitialHour = hour
                                                showEditorSheet = true
                                            },
                                            onRescheduleEvent = { ev, newStart, newEnd ->
                                                viewModel.rescheduleEvent(ev, newStart, newEnd)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Expanded tablet/foldable right-hand supporting pane
                        val activeDetailEv = detailEvent
                        if (isExpanded && activeDetailEv != null) {
                            val ev = state.events.firstOrNull { it.id == activeDetailEv.id } ?: activeDetailEv
                            val cal = calendarMap[ev.unifiedCalendarId]
                            val occ = detailOccurrence?.takeIf { it.event.id == ev.id }
                            VerticalDivider(thickness = 0.5.dp, color = ext.separator)
                            EventDetailPane(
                                event = ev,
                                calendar = cal,
                                occurrence = occ,
                                onDismiss = {
                                    detailEvent = null
                                    detailOccurrence = null
                                },
                                onEdit = {
                                    editingEvent = ev
                                    duplicateSourceEvent = null
                                    pendingSuggestedDraft = null
                                    editorIsBirthdayMode = false
                                    detailEvent = null
                                    detailOccurrence = null
                                    showEditorSheet = true
                                },
                                onDuplicate = {
                                    editingEvent = null
                                    duplicateSourceEvent = ev.copy(
                                        startMillis = occ?.startMillis ?: ev.startMillis,
                                        endMillis = occ?.endMillis ?: ev.endMillis,
                                        exDates = ""
                                    )
                                    pendingSuggestedDraft = null
                                    editorIsBirthdayMode = false
                                    detailEvent = null
                                    detailOccurrence = null
                                    showEditorSheet = true
                                },
                                onShare = {
                                    shareEventText(context, ev, occ, cal?.name)
                                },
                                onDeleteSingleOccurrence = { occToDelete ->
                                    viewModel.deleteSingleOccurrence(occToDelete)
                                    detailEvent = null
                                    detailOccurrence = null
                                },
                                onDelete = {
                                    viewModel.deleteEvent(ev)
                                    detailEvent = null
                                    detailOccurrence = null
                                },
                                modifier = Modifier.width(380.dp)
                            )
                        } else if (isExpanded && (state.viewMode == CalendarViewMode.AGENDA || state.viewMode == CalendarViewMode.DAY)) {
                            VerticalDivider(thickness = 0.5.dp, color = ext.separator)
                            AdaptiveSupportingCalendarPane(
                                visibleMonth = state.visibleMonth,
                                selectedDate = state.selectedDate,
                                firstDayMonday = state.preferences.firstDayMonday,
                                occurrences = state.visibleOccurrences,
                                onShiftMonth = { viewModel.shiftMonth(it) },
                                onSelectDate = { date ->
                                    viewModel.selectDate(date, switchToDayView = false)
                                },
                                onEventClick = { occ ->
                                    detailEvent = occ.event
                                    detailOccurrence = occ
                                },
                                onAddEventForSelectedDay = openNewEventForSelectedDay,
                                modifier = Modifier.width(340.dp)
                            )
                        }
                    }
                }
            }

            if (showEditorSheet) {
                EventEditorSheet(
                    existingEvent = editingEvent,
                    duplicateSource = duplicateSourceEvent,
                    suggestedDraft = pendingSuggestedDraft,
                    isBirthdayMode = editorIsBirthdayMode,
                    initialDate = state.selectedDate,
                    initialHour = editorInitialHour,
                    defaultDurationMinutes = state.preferences.defaultDurationMinutes,
                    defaultReminderMinutes = state.preferences.defaultReminderMinutes,
                    calendars = state.calendars,
                    onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
                    onDismiss = {
                        showEditorSheet = false
                        editingEvent = null
                        duplicateSourceEvent = null
                        pendingSuggestedDraft = null
                        editorIsBirthdayMode = false
                    },
                    onSave = { existingEv, targetCal, title, loc, desc, sMillis, eMillis, allDay, rrule, reminderMins ->
                        viewModel.saveEvent(
                            existingEvent = existingEv,
                            targetCalendar = targetCal,
                            title = title,
                            location = loc,
                            description = desc,
                            startMillis = sMillis,
                            endMillis = eMillis,
                            isAllDay = allDay,
                            recurrenceRule = rrule,
                            reminderMinutes = reminderMins
                        )
                        showEditorSheet = false
                        editingEvent = null
                        duplicateSourceEvent = null
                        pendingSuggestedDraft = null
                        editorIsBirthdayMode = false
                    }
                )
            }

            if (!isExpanded) {
                detailEvent?.let { selectedEv ->
                    val ev = state.events.firstOrNull { it.id == selectedEv.id } ?: selectedEv
                    val cal = calendarMap[ev.unifiedCalendarId]
                    val occ = detailOccurrence?.takeIf { it.event.id == ev.id }
                    EventDetailSheet(
                        event = ev,
                        calendar = cal,
                        occurrence = occ,
                        onDismiss = {
                            detailEvent = null
                            detailOccurrence = null
                        },
                        onEdit = {
                            editingEvent = ev
                            duplicateSourceEvent = null
                            pendingSuggestedDraft = null
                            editorIsBirthdayMode = false
                            detailEvent = null
                            detailOccurrence = null
                            showEditorSheet = true
                        },
                        onDuplicate = {
                            editingEvent = null
                            duplicateSourceEvent = ev.copy(
                                startMillis = occ?.startMillis ?: ev.startMillis,
                                endMillis = occ?.endMillis ?: ev.endMillis,
                                exDates = ""
                            )
                            pendingSuggestedDraft = null
                            editorIsBirthdayMode = false
                            detailEvent = null
                            detailOccurrence = null
                            showEditorSheet = true
                        },
                        onShare = {
                            shareEventText(context, ev, occ, cal?.name)
                        },
                        onDeleteSingleOccurrence = { occToDelete ->
                            viewModel.deleteSingleOccurrence(occToDelete)
                            detailEvent = null
                            detailOccurrence = null
                        },
                        onDelete = {
                            viewModel.deleteEvent(ev)
                            detailEvent = null
                            detailOccurrence = null
                        }
                    )
                }
            }

        if (showSearchSheet) {
            SearchSheet(
                events = state.events,
                calendars = state.calendars,
                resolveUpcomingOccurrence = { ev -> viewModel.resolveUpcomingOccurrenceForEvent(ev) },
                onDismiss = { showSearchSheet = false },
                onEventClick = { ev ->
                    showSearchSheet = false
                    val upcoming = viewModel.resolveUpcomingOccurrenceForEvent(ev)
                    val targetDate = upcoming?.occurrenceDate ?: CalDate.fromEpochMillis(ev.startMillis)
                    viewModel.selectDate(targetDate, switchToDayView = false)
                    detailEvent = ev
                    detailOccurrence = upcoming
                }
            )
        }

        if (showCalendarsSheet) {
            CalendarsAndCalDavSheet(
                calendars = state.calendars,
                accounts = state.accounts,
                hasCalendarPermission = state.hasCalendarPermission,
                isSyncing = state.isSyncing,
                onDismiss = { showCalendarsSheet = false },
                onRequestCalendarPermission = requestCalendarPermissions,
                onToggleVisibility = { cal, vis -> viewModel.setCalendarVisibility(cal, vis) },
                onCreateLocalCalendar = { name, color -> viewModel.createLocalCalendar(name, color) },
                onUpdateLocalCalendar = { cal, name, color -> viewModel.updateLocalCalendar(cal, name, color) },
                onDeleteLocalCalendar = { viewModel.deleteLocalCalendar(it) },
                onAddCalDavAccount = { name, url, user, pass, allowHttp, cb ->
                    viewModel.addCalDavAccount(name, url, user, pass, allowHttp, cb)
                },
                onSyncAll = { viewModel.syncAll() },
                onDeleteAccount = { viewModel.deleteCalDavAccount(it) },
                onImportIcsClick = { cal ->
                    pendingImportCalendar = cal
                    importIcsLauncher.launch(arrayOf("text/calendar", "*/*"))
                },
                onExportIcsClick = { cal ->
                    viewModel.exportCalendarIcs(cal) { res ->
                        res.fold(
                            onSuccess = { (fileName, content) ->
                                pendingExportIcsContent = content
                                exportIcsLauncher.launch(fileName)
                            },
                            onFailure = { err ->
                                viewModel.showMessage(
                                    err.localizedMessage ?: if (CalDate.isEnglishLocale()) "Export failed"
                                    else "Fehler beim Exportieren"
                                )
                            }
                        )
                    }
                }
            )
        }

        if (showSettingsSheet) {
            SettingsAndFossSheet(
                preferences = state.preferences,
                hasNotificationPermission = hasNotificationPermission,
                onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
                onDismiss = { showSettingsSheet = false },
                onThemeChange = { viewModel.setThemePreference(it) },
                onFirstDayMondayChange = { viewModel.setFirstDayMonday(it) },
                onShowWeekNumbersChange = { viewModel.setShowWeekNumbers(it) },
                onDynamicAppIconChange = { viewModel.setDynamicAppIcon(it) },
                onDefaultDurationChange = { viewModel.setDefaultDurationMinutes(it) },
                onDefaultReminderChange = { viewModel.setDefaultReminderMinutes(it) },
                onHolidayRegionChange = { viewModel.setHolidayRegion(it) },
                onCalDavSyncIntervalChange = { viewModel.setCalDavSyncIntervalHours(it) },
                onExportBackupClick = {
                    viewModel.exportOfflineBackup { res ->
                        res.fold(
                            onSuccess = { (fileName, json) ->
                                pendingExportBackupContent = json
                                exportBackupLauncher.launch(fileName)
                            },
                            onFailure = { err ->
                                viewModel.showMessage(
                                    err.localizedMessage ?: if (CalDate.isEnglishLocale()) "Backup export failed"
                                    else "Backup-Export fehlgeschlagen"
                                )
                            }
                        )
                    }
                },
                onRestoreBackupClick = {
                    restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
        }
        }
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}

private fun parseIsoDate(iso: String): CalDate? {
    val parts = iso.trim().split('-')
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12) return null
    val maxD = CalDate(y, m, 1).daysInMonth()
    if (d !in 1..maxD) return null
    return CalDate(y, m, d)
}

private fun shareEventText(
    context: Context,
    event: UnifiedEvent,
    occurrence: UnifiedOccurrence?,
    calendarName: String? = null
) {
    val startMs = occurrence?.startMillis ?: event.startMillis
    val endMs = occurrence?.endMillis ?: event.endMillis
    val startDate = CalDate.fromEpochMillis(startMs)
    val endDate = CalDate.fromEpochMillis(endMs)
    val effectiveOccurrence = occurrence ?: if (event.isBirthday(calendarName)) {
        UnifiedOccurrence(
            event = event,
            occurrenceDate = startDate,
            startMillis = startMs,
            endMillis = endMs,
            calendarColorHex = 0xFFFF2D55L,
            calendarName = calendarName.orEmpty()
        )
    } else null
    val title = effectiveOccurrence?.formatDisplayTitle() ?: event.title
    val en = CalDate.isEnglishLocale()
    val timeLine = if (event.isAllDay) {
        if (endDate > startDate) {
            "${startDate.formatGermanFull()} – ${endDate.formatGermanShort()}"
        } else {
            "${startDate.formatGermanFull()} (${if (en) "All day" else "Ganztägig"})"
        }
    } else {
        val st = CalTime.fromEpochMillis(startMs).format24h()
        val et = CalTime.fromEpochMillis(endMs).format24h()
        "${startDate.formatGermanFull()}, $st – $et"
    }
    val text = buildString {
        append(title)
        append("\n")
        append(timeLine)
        if (event.location.isNotBlank()) {
            append("\n")
            append(if (en) "Location: " else "Ort: ")
            append(event.location)
        }
        if (event.description.isNotBlank()) {
            append("\n\n")
            append(event.description)
        }
    }
    runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(
            Intent.createChooser(sendIntent, context.getString(R.string.detail_share_chooser))
        )
    }
}

private const val MAX_ICS_IMPORT_BYTES = 5 * 1024 * 1024
private const val MAX_BACKUP_IMPORT_BYTES = 10 * 1024 * 1024
private const val MAX_INTENT_TEXT_CHARS = 10_000

private fun extractSuggestedDraftFromIntent(
    context: Context,
    intent: Intent,
    defaultDurationMinutes: Int
): SuggestedEventDraft? {
    return when (intent.action) {
        Intent.ACTION_PROCESS_TEXT -> {
            val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                ?.trim()?.take(MAX_INTENT_TEXT_CHARS).orEmpty()
            if (selected.isEmpty()) null
            else EventTextExtractor.extractFromText(
                rawText = selected,
                defaultDurationMinutes = defaultDurationMinutes
            )
        }
        Intent.ACTION_SEND -> {
            val streamUri = readStreamUri(intent)
            if (streamUri != null) {
                readIcsDraft(context, streamUri, defaultDurationMinutes)?.let { return it }
            }
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.take(MAX_INTENT_TEXT_CHARS).orEmpty()
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.take(200)
            if (sharedText.contains("BEGIN:VEVENT", ignoreCase = true)) {
                ICalendarCodec.parseVEvents(sharedText).firstOrNull()?.let { ev ->
                    return SuggestedEventDraft(
                        title = ev.title,
                        location = ev.location,
                        description = ev.description,
                        startMillis = ev.startMillis,
                        endMillis = ev.endMillis,
                        isAllDay = ev.isAllDay,
                        recurrenceRule = ev.recurrenceRule,
                        reminderMinutes = ev.reminderMinutes,
                        hasExplicitReminder = true,
                        badgeText = if (CalDate.isEnglishLocale()) "Parsed from .ics data" else "Aus .ics-Daten erkannt"
                    )
                }
            }
            val combined = sharedText.ifEmpty { subject.orEmpty() }
            if (combined.isBlank()) null
            else EventTextExtractor.extractFromText(
                rawText = combined,
                subjectHint = subject,
                defaultDurationMinutes = defaultDurationMinutes
            )
        }
        Intent.ACTION_VIEW -> {
            val uri = intent.data ?: return null
            readIcsDraft(context, uri, defaultDurationMinutes)
        }
        Intent.ACTION_INSERT -> {
            val title = intent.getStringExtra(CalendarContract.Events.TITLE)?.trim()?.take(200).orEmpty()
            val location = intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION)?.trim()?.take(500).orEmpty()
            val description = intent.getStringExtra(CalendarContract.Events.DESCRIPTION)?.trim()?.take(MAX_INTENT_TEXT_CHARS).orEmpty()
            val rrule = intent.getStringExtra(CalendarContract.Events.RRULE)?.trim()?.take(256).orEmpty()
            val isAllDay = intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            val now = System.currentTimeMillis()
            val rawStart = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1L)
            val rawEnd = intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1L)
            val startMillis: Long
            val endMillis: Long
            if (isAllDay && rawStart > 0L) {
                val utc = TimeZone.getTimeZone("UTC")
                val sDate = CalDate.fromEpochMillis(rawStart, utc)
                val eDate = if (rawEnd > rawStart) {
                    CalDate.fromEpochMillis(rawEnd - 1L, utc).let { if (it < sDate) sDate else it }
                } else sDate
                startMillis = sDate.toEpochMillis(0, 0)
                endMillis = eDate.toEpochMillis(23, 59)
            } else {
                startMillis = if (rawStart > 0L) rawStart else now
                endMillis = if (rawEnd > startMillis) rawEnd else startMillis + defaultDurationMinutes * 60_000L
            }
            SuggestedEventDraft(
                title = title,
                location = location,
                description = description,
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = isAllDay,
                recurrenceRule = rrule,
                badgeText = if (CalDate.isEnglishLocale()) "Event suggestion imported" else "Terminvorschlag übernommen"
            )
        }
        else -> null
    }
}

private fun readStreamUri(intent: Intent): Uri? {
    val extraUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }
    return extraUri ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
}

private fun readIcsDraft(
    context: Context,
    uri: Uri,
    defaultDurationMinutes: Int
): SuggestedEventDraft? {
    if (!uri.scheme.equals("content", ignoreCase = true)) {
        return null
    }
    val content = runCatching {
        readBoundedUtf8FromUri(context, uri, MAX_ICS_IMPORT_BYTES)
    }.getOrNull()?.trim() ?: return null

    val parsed = ICalendarCodec.parseVEvents(content).firstOrNull()
    if (parsed != null) {
        return SuggestedEventDraft(
            title = parsed.title,
            location = parsed.location,
            description = parsed.description,
            startMillis = parsed.startMillis,
            endMillis = parsed.endMillis,
            isAllDay = parsed.isAllDay,
            recurrenceRule = parsed.recurrenceRule,
            reminderMinutes = parsed.reminderMinutes,
            hasExplicitReminder = true,
            badgeText = if (CalDate.isEnglishLocale()) "Loaded from .ics file" else "Aus .ics-Datei geladen"
        )
    }
    return EventTextExtractor.extractFromText(
        rawText = content,
        defaultDurationMinutes = defaultDurationMinutes
    )
}

private fun readBoundedUtf8FromUri(context: Context, uri: Uri, maxBytes: Int): String? {
    val limitMb = (maxBytes / (1024 * 1024)).coerceAtLeast(1)
    return context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    if (CalDate.isEnglishLocale()) "The selected file exceeds the $limitMb MB safety limit."
                    else "Die ausgewählte Datei überschreitet das Sicherheitslimit von $limitMb MB."
                )
            }
            out.write(buffer, 0, read)
        }
        out.toString(Charsets.UTF_8.name())
    }
}
