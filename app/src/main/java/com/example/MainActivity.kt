package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.caldav.ICalendarCodec
import com.example.data.local.ThemePreference
import com.example.domain.CalDate
import com.example.domain.EventTextExtractor
import com.example.domain.SuggestedEventDraft
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import java.util.TimeZone
import com.example.ui.CalendarViewMode
import com.example.ui.CalendarViewModel
import com.example.ui.components.AppleCalendarBottomBar
import com.example.ui.components.AppleCalendarTopBar
import com.example.ui.screens.DayTimelineScreen
import com.example.ui.screens.MonthViewScreen
import com.example.ui.screens.YearViewScreen
import com.example.ui.sheets.CalendarsAndCalDavSheet
import com.example.ui.sheets.EventDetailSheet
import com.example.ui.sheets.EventEditorSheet
import com.example.ui.sheets.SearchSheet
import com.example.ui.sheets.SettingsAndFossSheet
import com.example.ui.theme.KalenderTheme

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

    SideEffect {
        onUpdateSystemBars(useDarkTheme)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showSearchSheet by remember { mutableStateOf(false) }
    var showCalendarsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    var editingEvent by remember { mutableStateOf<UnifiedEvent?>(null) }
    var pendingSuggestedDraft by remember { mutableStateOf<SuggestedEventDraft?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var editorInitialHour by remember { mutableStateOf<Int?>(null) }
    var detailEvent by remember { mutableStateOf<UnifiedEvent?>(null) }

    var pendingImportCalendar by remember { mutableStateOf<UnifiedCalendar?>(null) }
    var pendingExportIcsContent by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val draft = extractSuggestedDraftFromIntent(
            context = context,
            intent = intent,
            defaultDurationMinutes = state.preferences.defaultDurationMinutes
        )
        onConsumeIncomingIntent()
        if (draft != null) {
            showSearchSheet = false
            showCalendarsSheet = false
            showSettingsSheet = false
            detailEvent = null
            editingEvent = null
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
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    viewModel.importIcs(text, target)
                }
            }
        }
        pendingImportCalendar = null
    }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        val payload = pendingExportIcsContent
        if (uri != null && payload != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
            }
        }
        pendingExportIcsContent = null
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
            CalendarViewMode.DAY -> viewModel.setViewMode(CalendarViewMode.MONTH)
            CalendarViewMode.YEAR -> viewModel.setViewMode(CalendarViewMode.MONTH)
            CalendarViewMode.MONTH -> Unit
        }
    }

    val calendarMap = remember(state.calendars) { state.calendars.associateBy { it.id } }

    KalenderTheme(darkTheme = useDarkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                AppleCalendarTopBar(
                    viewMode = state.viewMode,
                    visibleMonth = state.visibleMonth,
                    visibleYear = state.visibleYear,
                    monthSplitMode = state.preferences.monthSplitMode,
                    onBackClick = {
                        when (state.viewMode) {
                            CalendarViewMode.MONTH -> viewModel.setViewMode(CalendarViewMode.YEAR)
                            CalendarViewMode.DAY -> viewModel.setViewMode(CalendarViewMode.MONTH)
                            CalendarViewMode.YEAR -> Unit
                        }
                    },
                    onToggleMonthSplit = { viewModel.toggleMonthSplitMode() },
                    onSearchClick = { showSearchSheet = true },
                    onAddEventClick = {
                        editingEvent = null
                        pendingSuggestedDraft = null
                        editorInitialHour = null
                        showEditorSheet = true
                    }
                )
            },
            bottomBar = {
                AppleCalendarBottomBar(
                    onTodayClick = { viewModel.jumpToToday() },
                    onCalendarsClick = { showCalendarsSheet = true },
                    onSettingsClick = { showSettingsSheet = true }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = state.viewMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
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
                                onEventClick = { detailEvent = it },
                                onAddEventForSelectedDay = {
                                    editingEvent = null
                                    pendingSuggestedDraft = null
                                    editorInitialHour = 9
                                    showEditorSheet = true
                                },
                                onRequestCalendarPermission = requestCalendarPermissions
                            )
                        }
                        CalendarViewMode.DAY -> {
                            DayTimelineScreen(
                                selectedDate = state.selectedDate,
                                firstDayMonday = state.preferences.firstDayMonday,
                                occurrences = state.visibleOccurrences,
                                onSelectDate = { viewModel.selectDate(it, switchToDayView = false) },
                                onShiftWeek = { viewModel.shiftDay(it) },
                                onEventClick = { detailEvent = it },
                                onEmptyHourClick = { hour ->
                                    editingEvent = null
                                    pendingSuggestedDraft = null
                                    editorInitialHour = hour
                                    showEditorSheet = true
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showEditorSheet) {
            EventEditorSheet(
                existingEvent = editingEvent,
                suggestedDraft = pendingSuggestedDraft,
                initialDate = state.selectedDate,
                initialHour = editorInitialHour,
                defaultDurationMinutes = state.preferences.defaultDurationMinutes,
                calendars = state.calendars,
                onDismiss = {
                    showEditorSheet = false
                    editingEvent = null
                    pendingSuggestedDraft = null
                },
                onSave = { existingEv, targetCal, title, loc, desc, sMillis, eMillis, allDay, rrule ->
                    viewModel.saveEvent(
                        existingEvent = existingEv,
                        targetCalendar = targetCal,
                        title = title,
                        location = loc,
                        description = desc,
                        startMillis = sMillis,
                        endMillis = eMillis,
                        isAllDay = allDay,
                        recurrenceRule = rrule
                    )
                    showEditorSheet = false
                    editingEvent = null
                    pendingSuggestedDraft = null
                }
            )
        }

        detailEvent?.let { ev ->
            val cal = calendarMap[ev.unifiedCalendarId]
            EventDetailSheet(
                event = ev,
                calendar = cal,
                onDismiss = { detailEvent = null },
                onEdit = {
                    editingEvent = ev
                    pendingSuggestedDraft = null
                    detailEvent = null
                    showEditorSheet = true
                },
                onDelete = {
                    viewModel.deleteEvent(ev)
                    detailEvent = null
                }
            )
        }

        if (showSearchSheet) {
            SearchSheet(
                events = state.events,
                calendars = state.calendars,
                onDismiss = { showSearchSheet = false },
                onEventClick = { ev ->
                    showSearchSheet = false
                    val date = CalDate.fromEpochMillis(ev.startMillis)
                    viewModel.selectDate(date, switchToDayView = false)
                    detailEvent = ev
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
                        res.onSuccess { (fileName, content) ->
                            pendingExportIcsContent = content
                            exportIcsLauncher.launch(fileName)
                        }
                    }
                }
            )
        }

        if (showSettingsSheet) {
            SettingsAndFossSheet(
                preferences = state.preferences,
                onDismiss = { showSettingsSheet = false },
                onThemeChange = { viewModel.setThemePreference(it) },
                onFirstDayMondayChange = { viewModel.setFirstDayMonday(it) },
                onShowWeekNumbersChange = { viewModel.setShowWeekNumbers(it) },
                onDefaultDurationChange = { viewModel.setDefaultDurationMinutes(it) }
            )
        }
    }
}

private fun extractSuggestedDraftFromIntent(
    context: Context,
    intent: Intent,
    defaultDurationMinutes: Int
): SuggestedEventDraft? {
    return when (intent.action) {
        Intent.ACTION_PROCESS_TEXT -> {
            val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                ?.trim().orEmpty()
            if (selected.isEmpty()) null
            else EventTextExtractor.extractFromText(
                rawText = selected,
                defaultDurationMinutes = defaultDurationMinutes
            )
        }
        Intent.ACTION_SEND -> {
            val streamUri = readStreamUri(intent)
            if (streamUri != null) {
                readIcsDraft(context, streamUri)?.let { return it }
            }
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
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
                        badgeText = "Aus .ics-Daten erkannt"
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
            readIcsDraft(context, uri)
        }
        Intent.ACTION_INSERT -> {
            val title = intent.getStringExtra(CalendarContract.Events.TITLE)?.trim().orEmpty()
            val location = intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION)?.trim().orEmpty()
            val description = intent.getStringExtra(CalendarContract.Events.DESCRIPTION)?.trim().orEmpty()
            val rrule = intent.getStringExtra(CalendarContract.Events.RRULE)?.trim().orEmpty()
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
                badgeText = "Terminvorschlag übernommen"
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

private fun readIcsDraft(context: Context, uri: Uri): SuggestedEventDraft? {
    val content = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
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
            badgeText = "Aus .ics-Datei geladen"
        )
    }
    return EventTextExtractor.extractFromText(content)
}
