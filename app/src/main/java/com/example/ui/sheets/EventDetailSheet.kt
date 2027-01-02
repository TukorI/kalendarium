package com.example.ui.sheets

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SyncAction
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.CalendarSource
import com.example.domain.RRuleSpec
import com.example.domain.RecurrencePreset
import com.example.domain.ReminderOption
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.domain.isBirthday
import com.example.ui.theme.LocalKalenderColors

private val URL_REGEX = Regex("""https?://[^\s<>()]+""", RegexOption.IGNORE_CASE)
private val PHONE_REGEX = Regex("""(?<![\dA-Za-z])(\+?\d[\d\s\-/()]{6,}\d)(?![\dA-Za-z])""")
private val ISO_DATE_REGEX = Regex("""^\d{4}[-/]\d{2}[-/]\d{2}$""")

internal fun isLikelyPhoneNumber(candidate: String): Boolean {
    val trimmed = candidate.trim()
    if (ISO_DATE_REGEX.matches(trimmed)) return false
    return trimmed.count { it.isDigit() } in 7..16
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailSheet(
    event: UnifiedEvent,
    calendar: UnifiedCalendar?,
    occurrence: UnifiedOccurrence? = null,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit = {},
    onShare: () -> Unit = {},
    onDeleteSingleOccurrence: ((UnifiedOccurrence) -> Unit)? = null,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null
    ) {
        EventDetailBody(
            event = event,
            calendar = calendar,
            occurrence = occurrence,
            isInlinePane = false,
            onDismiss = onDismiss,
            onEdit = onEdit,
            onDuplicate = onDuplicate,
            onShare = onShare,
            onDeleteSingleOccurrence = onDeleteSingleOccurrence,
            onDelete = onDelete
        )
    }
}

/**
 * Inline supporting pane variant of EventDetailSheet for Expanded tablet/foldable two-pane layouts.
 */
@Composable
fun EventDetailPane(
    event: UnifiedEvent,
    calendar: UnifiedCalendar?,
    occurrence: UnifiedOccurrence? = null,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit = {},
    onShare: () -> Unit = {},
    onDeleteSingleOccurrence: ((UnifiedOccurrence) -> Unit)? = null,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxHeight()
            .testTag("tablet_event_detail_pane")
    ) {
        EventDetailBody(
            event = event,
            calendar = calendar,
            occurrence = occurrence,
            isInlinePane = true,
            onDismiss = onDismiss,
            onEdit = onEdit,
            onDuplicate = onDuplicate,
            onShare = onShare,
            onDeleteSingleOccurrence = onDeleteSingleOccurrence,
            onDelete = onDelete
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventDetailBody(
    event: UnifiedEvent,
    calendar: UnifiedCalendar?,
    occurrence: UnifiedOccurrence? = null,
    isInlinePane: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit = {},
    onShare: () -> Unit = {},
    onDeleteSingleOccurrence: ((UnifiedOccurrence) -> Unit)? = null,
    onDelete: () -> Unit
) {
    val ext = LocalKalenderColors.current
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val effectiveStartMillis = occurrence?.startMillis ?: event.startMillis
    val effectiveEndMillis = occurrence?.endMillis ?: event.endMillis
    val startDate = CalDate.fromEpochMillis(effectiveStartMillis)
    val endDate = CalDate.fromEpochMillis(effectiveEndMillis)
    val startTime = CalTime.fromEpochMillis(effectiveStartMillis)
    val endTime = CalTime.fromEpochMillis(effectiveEndMillis)
    val effectiveOccurrence = occurrence ?: if (event.isBirthday(calendar?.name)) {
        UnifiedOccurrence(
            event = event,
            occurrenceDate = startDate,
            startMillis = effectiveStartMillis,
            endMillis = effectiveEndMillis,
            calendarColorHex = calendar?.colorHex ?: 0xFFFF2D55L,
            calendarName = calendar?.name ?: ""
        )
    } else null
    val displayTitle = effectiveOccurrence?.formatDisplayTitle() ?: event.title
    val rruleSpec = remember(event.recurrenceRule) { RRuleSpec.parse(event.recurrenceRule) }
    val calColor = Color(calendar?.colorHex ?: occurrence?.calendarColorHex ?: 0xFF0A84FF)
    val en = CalDate.isEnglishLocale()

    val detectedUrls = remember(event.description) {
        URL_REGEX.findAll(event.description).map { it.value.trimEnd('.', ',', ';', ')') }.distinct().take(4).toList()
    }
    val detectedPhones = remember(event.description) {
        PHONE_REGEX.findAll(event.description)
            .map { it.groupValues[1].trim() }
            .filter(::isLikelyPhoneNumber)
            .distinct()
            .take(3)
            .toList()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isInlinePane) Modifier.fillMaxHeight() else Modifier.navigationBarsPadding())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        if (en) "Close" else "Schließen",
                        color = ext.accentRed,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = stringResource(R.string.detail_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!event.isReadOnly) {
                    TextButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("detail_edit_button")
                    ) {
                        Text(
                            stringResource(R.string.action_edit),
                            color = ext.accentRed,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(64.dp))
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp, bottom = 24.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = startDate.formatGermanFull(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (event.isAllDay) {
                        Text(
                            text = if (endDate > startDate) {
                                if (en) "All day until ${endDate.formatGermanShort()}"
                                else "Ganztägig bis ${endDate.formatGermanShort()}"
                            } else {
                                stringResource(R.string.all_day)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (endDate > startDate) {
                        val suffix = if (en) "" else " Uhr"
                        Text(
                            text = "${startDate.formatGermanShort()}, ${startTime.format24h()} – ${endDate.formatGermanShort()}, ${endTime.format24h()}$suffix",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val suffix = if (en) "" else " Uhr"
                        Text(
                            text = "${startTime.format24h()} – ${endTime.format24h()}$suffix",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Quick actions: Duplicate + Share
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = ext.elevatedCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onShare)
                            .testTag("detail_share_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = ext.accentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_share),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (event.source != CalendarSource.HOLIDAY) {
                        Surface(
                            color = ext.elevatedCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onDuplicate)
                                .testTag("detail_duplicate_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = ext.accentRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_duplicate),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.detail_calendar), style = MaterialTheme.typography.bodyLarge)
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(calColor, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = calendar?.name ?: occurrence?.calendarName ?: if (en) "Local" else "Lokal",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (event.source != CalendarSource.LOCAL && event.source != CalendarSource.HOLIDAY) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            val statusText = when (event.source) {
                                CalendarSource.SYSTEM_DAVX5 ->
                                    calendar?.accountLabel ?: if (en) "DAVx⁵ / System calendar" else "DAVx⁵ / Systemkalender"
                                CalendarSource.CALDAV_DIRECT ->
                                    if (event.pendingSyncAction == SyncAction.SYNCED) {
                                        if (en) "CalDAV synced" else "CalDAV synchronisiert"
                                    } else {
                                        if (en) "Pending CalDAV sync" else "Ausstehender CalDAV-Sync"
                                    }
                                CalendarSource.LOCAL, CalendarSource.HOLIDAY -> ""
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (event.isReadOnly) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.detail_read_only_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (rruleSpec.preset != RecurrencePreset.NONE) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${stringResource(R.string.detail_recurrence)}: ${rruleSpec.formatHumanReadable()}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    if (event.reminderMinutes != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = ext.accentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${stringResource(R.string.detail_reminder)}: ${ReminderOption.formatMinutes(event.reminderMinutes)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    // Clickable Location (opens Maps/OSM via geo: or HTTPS link directly)
                    if (event.location.isNotBlank()) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { openLocationInExternalApp(context, event.location) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("detail_location_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = ext.accentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = event.location,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = ext.accentRed,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.detail_open_map),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (event.description.isNotBlank()) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Notes,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(event.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (detectedUrls.isNotEmpty() || detectedPhones.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 28.dp)
                                ) {
                                    detectedUrls.forEach { url ->
                                        AssistChip(
                                            onClick = { openUrlSafe(context, url) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Link,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = url.removePrefix("https://").removePrefix("http://"),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                    detectedPhones.forEach { phone ->
                                        AssistChip(
                                            onClick = { dialPhoneSafe(context, phone) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Call,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = phone,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!event.isReadOnly) {
                    Spacer(modifier = Modifier.height(22.dp))
                    Surface(
                        color = ext.elevatedCard,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = ext.accentRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("detail_delete_button")
                        ) {
                            Text(
                                text = if (en) "Delete event" else "Termin löschen",
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.accentRed
                            )
                        }
                    }
                }
            }
        }

    if (showDeleteConfirm) {
        val occToDelete = occurrence
        if (occToDelete != null &&
            rruleSpec.preset != RecurrencePreset.NONE &&
            onDeleteSingleOccurrence != null &&
            !event.isReadOnly
        ) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = {
                    Text(
                        if (en) "Delete recurring event?" else "Serientermin löschen?"
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val occStartDate = CalDate.fromEpochMillis(occToDelete.startMillis)
                        Text(
                            if (en) {
                                "Do you want to delete only \"${event.title}\" on ${occStartDate.formatGermanShort()} or the entire series?"
                            } else {
                                "Möchtest du nur „${event.title}“ am ${occStartDate.formatGermanShort()} oder die gesamte Serie löschen?"
                            }
                        )
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                showDeleteConfirm = false
                                onDeleteSingleOccurrence(occToDelete)
                            },
                            modifier = Modifier.testTag("detail_delete_single_button")
                        ) {
                            Text(
                                text = if (en) "Only this" else "Nur diesen",
                                color = ext.accentRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(
                            onClick = {
                                showDeleteConfirm = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("detail_delete_series_button")
                        ) {
                            Text(
                                text = if (en) "All" else "Gesamte Serie",
                                color = ext.accentRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text(stringResource(R.string.detail_delete_confirm_title)) },
                text = {
                    Text(
                        if (en) "\"${event.title}\" will be permanently removed."
                        else "„${event.title}“ wird unwiderruflich entfernt."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            onDelete()
                        }
                    ) {
                        Text(stringResource(R.string.action_delete), color = ext.accentRed, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }
    }
}

private fun openLocationInExternalApp(context: Context, location: String) {
    val trimmed = location.trim()
    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        openUrlSafe(context, trimmed)
        return
    }
    runCatching {
        val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(trimmed)}")
        val intent = Intent(Intent.ACTION_VIEW, geoUri)
        context.startActivity(intent)
    }.onFailure {
        val msg = if (CalDate.isEnglishLocale()) "No maps app available" else "Keine Karten-App gefunden"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
}

private fun openUrlSafe(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }.onFailure {
        val msg = if (CalDate.isEnglishLocale()) "No app available to open link" else "Keine App für diesen Link gefunden"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
}

private fun dialPhoneSafe(context: Context, phone: String) {
    runCatching {
        val clean = phone.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
        context.startActivity(intent)
    }.onFailure {
        val msg = if (CalDate.isEnglishLocale()) "No phone app available" else "Keine Telefon-App gefunden"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
}
