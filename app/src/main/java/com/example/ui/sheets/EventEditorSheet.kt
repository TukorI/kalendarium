package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.RRuleSpec
import com.example.domain.RecurrenceEndType
import com.example.domain.RecurrencePreset
import com.example.domain.ReminderOption
import com.example.domain.SuggestedEventDraft
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.birthYear
import com.example.domain.isBirthday
import com.example.ui.theme.LocalKalenderColors
import java.util.TimeZone

private val BIRTH_YEAR_LINE_REGEX = Regex("""(?im)^(?:Geburtsjahr|geboren|born)\s*[:.]?\s*(?:19|20)\d{2}\s*(?:\r?\n|$)""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(
    existingEvent: UnifiedEvent?,
    duplicateSource: UnifiedEvent? = null,
    suggestedDraft: SuggestedEventDraft? = null,
    isBirthdayMode: Boolean = false,
    initialDate: CalDate,
    initialHour: Int?,
    defaultDurationMinutes: Int,
    defaultReminderMinutes: Int? = null,
    calendars: List<UnifiedCalendar>,
    onRequestNotificationPermission: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        existingEvent: UnifiedEvent?,
        calendar: UnifiedCalendar,
        title: String,
        location: String,
        description: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        recurrenceRule: String,
        reminderMinutes: Int?
    ) -> Unit
) {
    val ext = LocalKalenderColors.current
    val en = CalDate.isEnglishLocale()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val writableCalendars = remember(calendars) {
        calendars.filter { !it.isReadOnly }
    }

    val templateEvent = existingEvent ?: duplicateSource
    val sourceCalName = remember(templateEvent, calendars) {
        calendars.firstOrNull { it.id == templateEvent?.unifiedCalendarId }?.name
    }
    val isInitiallyBirthday = templateEvent?.isBirthday(sourceCalName) == true || isBirthdayMode
    var isBirthday by remember(templateEvent, isBirthdayMode) {
        mutableStateOf(isInitiallyBirthday)
    }
    var birthYearStr by remember(templateEvent, isBirthdayMode) {
        mutableStateOf(templateEvent?.birthYear()?.toString().orEmpty())
    }

    val initialStartMillis = templateEvent?.startMillis ?: suggestedDraft?.startMillis
    val defaultStartDate = initialStartMillis?.let { CalDate.fromEpochMillis(it) } ?: initialDate
    val defaultStartTime = initialStartMillis?.let { CalTime.fromEpochMillis(it) }
        ?: CalTime(initialHour ?: 9, 0)

    val defaultEndMillis = templateEvent?.endMillis
        ?: suggestedDraft?.endMillis
        ?: (defaultStartDate.toEpochMillis(defaultStartTime.hour, defaultStartTime.minute) +
            defaultDurationMinutes * 60_000L)
    val defaultEndDate = CalDate.fromEpochMillis(defaultEndMillis)
    val defaultEndTime = CalTime.fromEpochMillis(defaultEndMillis)

    val originalRRule = templateEvent?.recurrenceRule ?: suggestedDraft?.recurrenceRule ?: ""
    val initialSpec = remember(originalRRule, isInitiallyBirthday) {
        if (isInitiallyBirthday && templateEvent == null) {
            RRuleSpec(preset = RecurrencePreset.YEARLY)
        } else {
            RRuleSpec.parse(originalRRule)
        }
    }

    var title by remember(templateEvent, suggestedDraft) {
        mutableStateOf(templateEvent?.title ?: suggestedDraft?.title ?: "")
    }
    var location by remember(templateEvent, suggestedDraft) {
        mutableStateOf(templateEvent?.location ?: suggestedDraft?.location ?: "")
    }
    val initialRawDesc = templateEvent?.description ?: suggestedDraft?.description ?: ""
    val initialLocation = templateEvent?.location ?: suggestedDraft?.location ?: ""
    val initialIsAllDay = templateEvent?.isAllDay ?: suggestedDraft?.isAllDay ?: false
    var description by remember(templateEvent, suggestedDraft) {
        mutableStateOf(
            if (isInitiallyBirthday) initialRawDesc.replace(BIRTH_YEAR_LINE_REGEX, "").trim() else initialRawDesc
        )
    }
    var isAllDay by remember(templateEvent, suggestedDraft, isBirthdayMode) {
        mutableStateOf(if (isInitiallyBirthday) true else initialIsAllDay)
    }
    var startDate by remember(templateEvent, suggestedDraft) { mutableStateOf(defaultStartDate) }
    var startTime by remember(templateEvent, suggestedDraft) { mutableStateOf(defaultStartTime) }
    var endDate by remember(templateEvent, suggestedDraft) { mutableStateOf(defaultEndDate) }
    var endTime by remember(templateEvent, suggestedDraft) { mutableStateOf(defaultEndTime) }

    var recurrencePreset by remember(templateEvent, suggestedDraft, isBirthdayMode) {
        mutableStateOf(if (isInitiallyBirthday && templateEvent == null) RecurrencePreset.YEARLY else initialSpec.preset)
    }
    var recurrenceEndType by remember(templateEvent, suggestedDraft) {
        mutableStateOf(initialSpec.endType)
    }
    var recurrenceUntilDate by remember(templateEvent, suggestedDraft) {
        mutableStateOf(initialSpec.untilDate ?: defaultStartDate.plusMonths(3))
    }
    var recurrenceCount by remember(templateEvent, suggestedDraft) {
        mutableIntStateOf(initialSpec.count)
    }
    val originalReminderMinutes = when {
        templateEvent != null -> templateEvent.reminderMinutes
        suggestedDraft?.hasExplicitReminder == true -> suggestedDraft.reminderMinutes
        else -> defaultReminderMinutes
    }
    var reminderOption by remember(templateEvent, suggestedDraft, defaultReminderMinutes) {
        mutableStateOf(ReminderOption.fromMinutes(originalReminderMinutes))
    }
    var reminderModified by remember(templateEvent, suggestedDraft, defaultReminderMinutes) {
        mutableStateOf(false)
    }

    var selectedCalendarId by remember(templateEvent, writableCalendars, isBirthdayMode) {
        val birthdayCal = if (isInitiallyBirthday) {
            writableCalendars.firstOrNull {
                it.name.contains("geburtstag", ignoreCase = true) ||
                    it.name.contains("birthday", ignoreCase = true)
            }
        } else null
        mutableStateOf(
            templateEvent?.unifiedCalendarId?.takeIf { id -> writableCalendars.any { it.id == id } }
                ?: birthdayCal?.id
                ?: writableCalendars.firstOrNull { it.isVisible }?.id
                ?: writableCalendars.firstOrNull()?.id
                ?: ""
        )
    }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showUntilDatePicker by remember { mutableStateOf(false) }
    var showRecurrenceMenu by remember { mutableStateOf(false) }
    var showRecurrenceEndMenu by remember { mutableStateOf(false) }
    var showReminderMenu by remember { mutableStateOf(false) }
    var showCalendarMenu by remember { mutableStateOf(false) }

    val selectedCalendar = writableCalendars.firstOrNull { it.id == selectedCalendarId }
        ?: writableCalendars.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("editor_cancel_button")
                ) {
                    Text(
                        stringResource(R.string.action_cancel),
                        color = ext.accentRed,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = when {
                        isBirthday && existingEvent == null -> if (en) "New Birthday" else "Neuer Geburtstag"
                        isBirthday -> if (en) "Edit Birthday" else "Geburtstag bearbeiten"
                        duplicateSource != null && existingEvent == null -> if (en) "Duplicate Event" else "Termin duplizieren"
                        existingEvent == null -> stringResource(R.string.editor_new_title)
                        else -> stringResource(R.string.editor_edit_title)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    enabled = selectedCalendar != null,
                    onClick = {
                        val targetCal = selectedCalendar ?: return@TextButton
                        val sMillis = if (isAllDay) {
                            startDate.toEpochMillis(0, 0)
                        } else {
                            startDate.toEpochMillis(startTime.hour, startTime.minute)
                        }
                        val rawEnd = if (isAllDay) {
                            val safeEndDate = if (isBirthday || endDate < startDate) startDate else endDate
                            safeEndDate.toEpochMillis(23, 59)
                        } else {
                            val candidate = endDate.toEpochMillis(endTime.hour, endTime.minute)
                            if (candidate <= sMillis) sMillis + defaultDurationMinutes * 60_000L else candidate
                        }
                        val preserveCustom = recurrencePreset == initialSpec.preset
                        val currentSpec = RRuleSpec(
                            preset = recurrencePreset,
                            endType = recurrenceEndType,
                            untilDate = recurrenceUntilDate,
                            count = recurrenceCount,
                            customInterval = if (preserveCustom) initialSpec.customInterval else null,
                            customByDay = if (preserveCustom) initialSpec.customByDay else null
                        )
                        val rrule = when {
                            recurrencePreset == RecurrencePreset.NONE -> ""
                            currentSpec == initialSpec && originalRRule.isNotBlank() -> originalRRule.trim()
                            else -> currentSpec.toRRuleString(isAllDay = isAllDay)
                        }
                        val cleanTitle = title.trim()
                        val finalTitle = if (isBirthday) {
                            when {
                                cleanTitle.isEmpty() -> if (en) "Birthday" else "Geburtstag"
                                cleanTitle.contains("geburtstag", ignoreCase = true) ||
                                    cleanTitle.contains("birthday", ignoreCase = true) -> cleanTitle
                                else -> if (en) "$cleanTitle Birthday" else "$cleanTitle Geburtstag"
                            }
                        } else {
                            cleanTitle
                        }
                        val validYear = birthYearStr.trim().toIntOrNull()?.takeIf { it in 1900..2100 }
                        val cleanNotes = description.trim()
                        val alreadyHasSameBirthYear = validYear != null &&
                            Regex("""(?:Geburtsjahr|geboren|born|geb\.)\s*[:.]?\s*$validYear\b""", RegexOption.IGNORE_CASE)
                                .containsMatchIn(cleanNotes)
                        val finalDescription = if (isBirthday && validYear != null && !alreadyHasSameBirthYear) {
                            if (cleanNotes.isNotEmpty()) "Geburtsjahr: $validYear\n$cleanNotes"
                            else "Geburtsjahr: $validYear"
                        } else {
                            cleanNotes
                        }
                        val finalReminderMinutes = if (!reminderModified && originalReminderMinutes != null) {
                            originalReminderMinutes
                        } else {
                            reminderOption.minutesBefore
                        }
                        onSave(
                            existingEvent,
                            targetCal,
                            finalTitle,
                            if (isBirthday) "" else location,
                            finalDescription,
                            sMillis,
                            rawEnd,
                            isAllDay,
                            rrule,
                            finalReminderMinutes
                        )
                    },
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Text(
                        text = if (existingEvent == null) stringResource(R.string.action_add) else stringResource(R.string.action_save),
                        color = ext.accentRed,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp, bottom = 28.dp)
            ) {
                if (existingEvent == null && suggestedDraft != null) {
                    Surface(
                        color = ext.accentRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .testTag("editor_suggestion_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventAvailable,
                                contentDescription = null,
                                tint = ext.accentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (en) {
                                    "${suggestedDraft.badgeText} · Detected locally, please verify"
                                } else {
                                    "${suggestedDraft.badgeText} · Lokal erkannt, bitte prüfen"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                if (isBirthday) {
                    Surface(
                        color = Color(0xFFFF2D55).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .testTag("editor_birthday_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cake,
                                contentDescription = null,
                                tint = Color(0xFFFF2D55),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (en) {
                                    "Yearly birthday · Age calculated automatically"
                                } else {
                                    "Jährlicher Geburtstag · Alter wird berechnet"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    isBirthday = false
                                    val strippedInitialDesc = initialRawDesc.replace(BIRTH_YEAR_LINE_REGEX, "").trim()
                                    if (description.trim() == strippedInitialDesc && initialRawDesc.isNotBlank()) {
                                        description = initialRawDesc
                                    }
                                    if (location.isBlank() && initialLocation.isNotBlank()) {
                                        location = initialLocation
                                    }
                                    isAllDay = initialIsAllDay
                                    if (existingEvent == null && duplicateSource == null) {
                                        recurrencePreset = initialSpec.preset.takeIf { it != RecurrencePreset.YEARLY || !isInitiallyBirthday }
                                            ?: RecurrencePreset.NONE
                                    }
                                },
                                modifier = Modifier.testTag("editor_birthday_opt_out")
                            ) {
                                Text(
                                    text = if (en) "Regular" else "Normal",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.accentRed
                                )
                            }
                        }
                    }
                }

                if (existingEvent != null && recurrencePreset != RecurrencePreset.NONE) {
                    Surface(
                        color = ext.elevatedCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .testTag("editor_series_banner")
                    ) {
                        Text(
                            text = if (en) {
                                "Editing recurring series (starts ${defaultStartDate.formatGermanShort()} ${defaultStartDate.year})"
                            } else {
                                "Terminserie bearbeiten · gilt für alle Termine ab ${defaultStartDate.formatGermanShort()} ${defaultStartDate.year}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FormTextFieldRow(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = if (isBirthday) {
                            if (en) "Name (e.g. Anna)" else "Name (z. B. Anna)"
                        } else {
                            stringResource(R.string.editor_title_placeholder)
                        },
                        testTag = "editor_title_input"
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                    if (isBirthday) {
                        FormTextFieldRow(
                            value = birthYearStr,
                            onValueChange = { input ->
                                birthYearStr = input.filter { it.isDigit() }.take(4)
                            },
                            placeholder = if (en) "Birth year (optional, e.g. 1995)" else "Geburtsjahr (optional, z. B. 1995)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "editor_birthyear_input"
                        )
                    } else {
                        FormTextFieldRow(
                            value = location,
                            onValueChange = { location = it },
                            placeholder = stringResource(R.string.editor_location_placeholder),
                            testTag = "editor_location_input"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    if (!isBirthday) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.all_day), style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = isAllDay,
                                onCheckedChange = { isAllDay = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF30D158)),
                                modifier = Modifier.testTag("editor_allday_switch")
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isBirthday) stringResource(R.string.editor_date) else stringResource(R.string.editor_start),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateTimePill(
                                text = "${startDate.formatGermanShort()} ${startDate.year}",
                                onClick = { showStartDatePicker = true }
                            )
                            if (!isAllDay) {
                                DateTimePill(
                                    text = startTime.format24h(),
                                    onClick = { showStartTimePicker = true }
                                )
                            }
                        }
                    }

                    if (!isBirthday) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.editor_end), style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateTimePill(
                                    text = "${endDate.formatGermanShort()} ${endDate.year}",
                                    onClick = { showEndDatePicker = true }
                                )
                                if (!isAllDay) {
                                    DateTimePill(
                                        text = endTime.format24h(),
                                        onClick = { showEndTimePicker = true }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                        // Extended Recurrence Preset Picker
                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showRecurrenceMenu = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("editor_recurrence_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.detail_recurrence), style = MaterialTheme.typography.bodyLarge)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = recurrencePreset.localizedLabel(),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showRecurrenceMenu,
                                onDismissRequest = { showRecurrenceMenu = false }
                            ) {
                                RecurrencePreset.entries.forEach { preset ->
                                    DropdownMenuItem(
                                        text = { Text(preset.localizedLabel()) },
                                        onClick = {
                                            recurrencePreset = preset
                                            if (preset == RecurrencePreset.NONE) {
                                                recurrenceEndType = RecurrenceEndType.NEVER
                                            }
                                            showRecurrenceMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // Optional Recurrence End Condition
                        if (recurrencePreset != RecurrencePreset.NONE) {
                            HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showRecurrenceEndMenu = true }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("editor_recurrence_end_row"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(stringResource(R.string.editor_recurrence_end), style = MaterialTheme.typography.bodyLarge)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = recurrenceEndType.localizedLabel(),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showRecurrenceEndMenu,
                                    onDismissRequest = { showRecurrenceEndMenu = false }
                                ) {
                                    RecurrenceEndType.entries.forEach { endOpt ->
                                        DropdownMenuItem(
                                            text = { Text(endOpt.localizedLabel()) },
                                            onClick = {
                                                recurrenceEndType = endOpt
                                                showRecurrenceEndMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (recurrenceEndType == RecurrenceEndType.UNTIL_DATE) {
                                HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (en) "Repeat until" else "Wiederholen bis",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    DateTimePill(
                                        text = "${recurrenceUntilDate.formatGermanShort()} ${recurrenceUntilDate.year}",
                                        onClick = { showUntilDatePicker = true }
                                    )
                                }
                            } else if (recurrenceEndType == RecurrenceEndType.COUNT) {
                                HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.editor_recurrence_count_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        DateTimePill(
                                            text = "−",
                                            onClick = { recurrenceCount = (recurrenceCount - 1).coerceAtLeast(1) }
                                        )
                                        Text(
                                            text = recurrenceCount.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        DateTimePill(
                                            text = "+",
                                            onClick = { recurrenceCount = (recurrenceCount + 1).coerceAtMost(999) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                    // Reminder Picker
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showReminderMenu = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("editor_reminder_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hasActiveReminder = if (!reminderModified && originalReminderMinutes != null) {
                                true
                            } else {
                                reminderOption != ReminderOption.NONE
                            }
                            val reminderLabelText = if (!reminderModified && originalReminderMinutes != null) {
                                ReminderOption.formatMinutes(originalReminderMinutes)
                            } else {
                                reminderOption.localizedLabel()
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (hasActiveReminder) ext.accentRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.editor_reminder_label), style = MaterialTheme.typography.bodyLarge)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = reminderLabelText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showReminderMenu,
                            onDismissRequest = { showReminderMenu = false }
                        ) {
                            ReminderOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt.localizedLabel()) },
                                    onClick = {
                                        reminderOption = opt
                                        reminderModified = true
                                        showReminderMenu = false
                                        if (opt != ReminderOption.NONE) {
                                            onRequestNotificationPermission()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCalendarMenu = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.detail_calendar), style = MaterialTheme.typography.bodyLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(
                                            Color(selectedCalendar?.colorHex ?: 0xFF0A84FF),
                                            CircleShape
                                        )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = selectedCalendar?.name ?: if (en) "Personal" else "Persönlich",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    selectedCalendar?.accountLabel?.let { label ->
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.tertiaryText
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showCalendarMenu,
                            onDismissRequest = { showCalendarMenu = false }
                        ) {
                            writableCalendars.forEach { cal ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(Color(cal.colorHex), CircleShape)
                                        )
                                    },
                                    text = {
                                        Column {
                                            Text(cal.name)
                                            cal.accountLabel?.let {
                                                Text(
                                                    it,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedCalendarId = cal.id
                                        showCalendarMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FormTextFieldRow(
                        value = description,
                        onValueChange = { description = it },
                        placeholder = stringResource(R.string.editor_notes_placeholder),
                        singleLine = false,
                        minLines = 3,
                        testTag = "editor_notes_input"
                    )
                }
            }
        }
    }

    if (showStartDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = startDate.toEpochMillis(12, 0, TimeZone.getTimeZone("UTC"))
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = CalDate.fromEpochMillis(millis, TimeZone.getTimeZone("UTC"))
                        val oldSpanDays = startDate.daysUntil(endDate).coerceAtLeast(0)
                        startDate = picked
                        endDate = if (isBirthday) picked else picked.plusDays(oldSpanDays)
                        if (recurrenceUntilDate < picked) {
                            recurrenceUntilDate = picked
                        }
                    }
                    showStartDatePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showEndDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = endDate.toEpochMillis(12, 0, TimeZone.getTimeZone("UTC"))
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = CalDate.fromEpochMillis(millis, TimeZone.getTimeZone("UTC"))
                        val safeEnd = if (picked < startDate) startDate else picked
                        endDate = safeEnd
                        if (!isAllDay && safeEnd == startDate && endTime <= startTime) {
                            val totalEndMin = startTime.hour * 60 + startTime.minute + defaultDurationMinutes
                            if (totalEndMin >= 24 * 60) {
                                endDate = startDate.plusDays(1)
                                val wrapped = totalEndMin - 24 * 60
                                endTime = CalTime(wrapped / 60, wrapped % 60)
                            } else {
                                endTime = CalTime(totalEndMin / 60, totalEndMin % 60)
                            }
                        }
                    }
                    showEndDatePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showUntilDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = recurrenceUntilDate.toEpochMillis(12, 0, TimeZone.getTimeZone("UTC"))
        )
        DatePickerDialog(
            onDismissRequest = { showUntilDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = CalDate.fromEpochMillis(millis, TimeZone.getTimeZone("UTC"))
                        recurrenceUntilDate = if (picked < startDate) startDate else picked
                    }
                    showUntilDatePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showUntilDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showStartTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = startTime.hour,
            initialMinute = startTime.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showStartTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val newStart = CalTime(timeState.hour, timeState.minute)
                    startTime = newStart
                    if (endDate == startDate && endTime <= newStart) {
                        val totalEndMin = newStart.hour * 60 + newStart.minute + defaultDurationMinutes
                        if (totalEndMin >= 24 * 60) {
                            endDate = startDate.plusDays(1)
                            val wrapped = totalEndMin - 24 * 60
                            endTime = CalTime(wrapped / 60, wrapped % 60)
                        } else {
                            endTime = CalTime(totalEndMin / 60, totalEndMin % 60)
                        }
                    }
                    showStartTimePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showStartTimePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            text = { TimePicker(state = timeState) }
        )
    }

    if (showEndTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = endTime.hour,
            initialMinute = endTime.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showEndTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = CalTime(timeState.hour, timeState.minute)
                    if (endDate == startDate && picked <= startTime) {
                        endDate = startDate.plusDays(1)
                    }
                    endTime = picked
                    showEndTimePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showEndTimePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            text = { TimePicker(state = timeState) }
        )
    }
}

@Composable
fun GroupedFormCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val ext = LocalKalenderColors.current
    Surface(
        color = ext.elevatedCard,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun FormTextFieldRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    testTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onBackground
            ),
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            cursorBrush = SolidColor(LocalKalenderColors.current.accentRed),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun DateTimePill(
    text: String,
    onClick: () -> Unit
) {
    val ext = LocalKalenderColors.current
    Surface(
        color = ext.secondaryCard,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}
