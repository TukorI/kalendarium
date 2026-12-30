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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.RecurrenceFrequency
import com.example.domain.SuggestedEventDraft
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.birthYear
import com.example.domain.isBirthday
import com.example.ui.theme.LocalKalenderColors
import java.util.TimeZone

private val BIRTH_YEAR_LINE_REGEX = Regex("""(?im)^Geburtsjahr\s*:\s*\d{4}\s*\n?""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(
    existingEvent: UnifiedEvent?,
    suggestedDraft: SuggestedEventDraft? = null,
    isBirthdayMode: Boolean = false,
    initialDate: CalDate,
    initialHour: Int?,
    defaultDurationMinutes: Int,
    calendars: List<UnifiedCalendar>,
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
        recurrenceRule: String
    ) -> Unit
) {
    val ext = LocalKalenderColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val writableCalendars = remember(calendars) {
        calendars.filter { !it.isReadOnly }
    }

    val isInitiallyBirthday = existingEvent?.isBirthday() == true || isBirthdayMode
    var isBirthday by remember(existingEvent, isBirthdayMode) {
        mutableStateOf(isInitiallyBirthday)
    }
    var birthYearStr by remember(existingEvent, isBirthdayMode) {
        mutableStateOf(existingEvent?.birthYear()?.toString().orEmpty())
    }

    val initialStartMillis = existingEvent?.startMillis ?: suggestedDraft?.startMillis
    val defaultStartDate = initialStartMillis?.let { CalDate.fromEpochMillis(it) } ?: initialDate
    val defaultStartTime = initialStartMillis?.let { CalTime.fromEpochMillis(it) }
        ?: CalTime(initialHour ?: 9, 0)

    val defaultEndMillis = existingEvent?.endMillis
        ?: suggestedDraft?.endMillis
        ?: (defaultStartDate.toEpochMillis(defaultStartTime.hour, defaultStartTime.minute) +
            defaultDurationMinutes * 60_000L)
    val defaultEndDate = CalDate.fromEpochMillis(defaultEndMillis)
    val defaultEndTime = CalTime.fromEpochMillis(defaultEndMillis)

    val originalRRule = existingEvent?.recurrenceRule ?: suggestedDraft?.recurrenceRule ?: ""
    val initialRecurrence = remember(originalRRule, isInitiallyBirthday) {
        if (isInitiallyBirthday && existingEvent == null) {
            RecurrenceFrequency.YEARLY
        } else {
            RecurrenceFrequency.fromRRule(originalRRule)
        }
    }

    var title by remember(existingEvent, suggestedDraft) {
        mutableStateOf(existingEvent?.title ?: suggestedDraft?.title ?: "")
    }
    var location by remember(existingEvent, suggestedDraft) {
        mutableStateOf(existingEvent?.location ?: suggestedDraft?.location ?: "")
    }
    var description by remember(existingEvent, suggestedDraft) {
        val rawDesc = existingEvent?.description ?: suggestedDraft?.description ?: ""
        mutableStateOf(
            if (isInitiallyBirthday) rawDesc.replace(BIRTH_YEAR_LINE_REGEX, "").trim() else rawDesc
        )
    }
    var isAllDay by remember(existingEvent, suggestedDraft, isBirthday) {
        mutableStateOf(if (isBirthday) true else (existingEvent?.isAllDay ?: suggestedDraft?.isAllDay ?: false))
    }
    var startDate by remember(existingEvent, suggestedDraft) { mutableStateOf(defaultStartDate) }
    var startTime by remember(existingEvent, suggestedDraft) { mutableStateOf(defaultStartTime) }
    var endDate by remember(existingEvent, suggestedDraft) { mutableStateOf(defaultEndDate) }
    var endTime by remember(existingEvent, suggestedDraft) { mutableStateOf(defaultEndTime) }
    var recurrence by remember(existingEvent, suggestedDraft, isBirthday) {
        mutableStateOf(
            if (isBirthday) RecurrenceFrequency.YEARLY else RecurrenceFrequency.fromRRule(originalRRule)
        )
    }
    var selectedCalendarId by remember(existingEvent, writableCalendars, isBirthday) {
        val birthdayCal = if (isBirthday) {
            writableCalendars.firstOrNull {
                it.name.contains("geburtstag", ignoreCase = true) ||
                    it.name.contains("birthday", ignoreCase = true)
            }
        } else null
        mutableStateOf(
            existingEvent?.unifiedCalendarId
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
    var showRecurrenceMenu by remember { mutableStateOf(false) }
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
                    Text("Abbrechen", color = ext.accentRed, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = when {
                        isBirthday && existingEvent == null -> "Neuer Geburtstag"
                        isBirthday -> "Geburtstag bearbeiten"
                        existingEvent == null -> "Neuer Termin"
                        else -> "Termin bearbeiten"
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
                        val rrule = when {
                            recurrence == RecurrenceFrequency.NONE -> ""
                            recurrence == initialRecurrence && originalRRule.isNotBlank() -> originalRRule.trim()
                            else -> "FREQ=${recurrence.rruleValue}"
                        }
                        val cleanTitle = title.trim()
                        val finalTitle = if (isBirthday) {
                            when {
                                cleanTitle.isEmpty() -> "Geburtstag"
                                cleanTitle.contains("geburtstag", ignoreCase = true) ||
                                    cleanTitle.contains("birthday", ignoreCase = true) -> cleanTitle
                                else -> "$cleanTitle Geburtstag"
                            }
                        } else {
                            cleanTitle
                        }
                        val validYear = birthYearStr.trim().toIntOrNull()?.takeIf { it in 1900..2100 }
                        val cleanNotes = description.trim()
                        val finalDescription = if (isBirthday && validYear != null) {
                            if (cleanNotes.isNotEmpty()) "Geburtsjahr: $validYear\n$cleanNotes"
                            else "Geburtsjahr: $validYear"
                        } else {
                            cleanNotes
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
                            rrule
                        )
                    },
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Text(
                        text = if (existingEvent == null) "Hinzufügen" else "Sichern",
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
                                text = "${suggestedDraft.badgeText} · Lokal erkannt, bitte prüfen",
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
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                text = "Jährlicher Geburtstag · Alter wird automatisch berechnet",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FormTextFieldRow(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = if (isBirthday) "Name (z. B. Anna)" else "Titel",
                        testTag = "editor_title_input"
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                    if (isBirthday) {
                        FormTextFieldRow(
                            value = birthYearStr,
                            onValueChange = { input ->
                                birthYearStr = input.filter { it.isDigit() }.take(4)
                            },
                            placeholder = "Geburtsjahr (optional, z. B. 1995)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "editor_birthyear_input"
                        )
                    } else {
                        FormTextFieldRow(
                            value = location,
                            onValueChange = { location = it },
                            placeholder = "Ort oder Videoanruf",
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
                            Text("Ganztägig", style = MaterialTheme.typography.bodyLarge)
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
                        Text(if (isBirthday) "Datum" else "Beginn", style = MaterialTheme.typography.bodyLarge)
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
                            Text("Ende", style = MaterialTheme.typography.bodyLarge)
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

                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showRecurrenceMenu = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Wiederholung", style = MaterialTheme.typography.bodyLarge)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = recurrence.labelDe,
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
                                RecurrenceFrequency.entries.forEach { freq ->
                                    DropdownMenuItem(
                                        text = { Text(freq.labelDe) },
                                        onClick = {
                                            recurrence = freq
                                            showRecurrenceMenu = false
                                        }
                                    )
                                }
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
                            Text("Kalender", style = MaterialTheme.typography.bodyLarge)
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
                                        text = selectedCalendar?.name ?: "Persönlich",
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
                        placeholder = "Notizen",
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
                        startDate = picked
                        if (isBirthday || endDate < picked) endDate = picked
                    }
                    showStartDatePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Abbrechen") }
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
                        endDate = if (picked < startDate) startDate else picked
                    }
                    showEndDatePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Abbrechen") }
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
                TextButton(onClick = { showStartTimePicker = false }) { Text("Abbrechen") }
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
                        val totalEndMin = startTime.hour * 60 + startTime.minute + defaultDurationMinutes
                        if (totalEndMin >= 24 * 60) {
                            endDate = startDate.plusDays(1)
                            val wrapped = totalEndMin - 24 * 60
                            endTime = CalTime(wrapped / 60, wrapped % 60)
                        } else {
                            endTime = CalTime(totalEndMin / 60, totalEndMin % 60)
                        }
                    } else {
                        endTime = picked
                    }
                    showEndTimePicker = false
                }) { Text("OK", color = ext.accentRed) }
            },
            dismissButton = {
                TextButton(onClick = { showEndTimePicker = false }) { Text("Abbrechen") }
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
