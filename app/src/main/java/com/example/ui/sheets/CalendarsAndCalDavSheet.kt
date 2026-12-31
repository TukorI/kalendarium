package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CalDavAccountEntity
import com.example.domain.CalDate
import com.example.domain.CalendarSource
import com.example.domain.UnifiedCalendar
import com.example.ui.theme.CalendarColorOption
import com.example.ui.theme.LocalKalenderColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CalDavPreset(val label: String, val urlHint: String)

private val CALDAV_PRESETS = listOf(
    CalDavPreset("Nextcloud", "https://cloud.example.org/remote.php/dav"),
    CalDavPreset("Radicale", "https://radicale.example.org/"),
    CalDavPreset("Baïkal", "https://baikal.example.org/dav.php"),
    CalDavPreset("Posteo", "https://posteo.de:8443/calendars/"),
    CalDavPreset("Mailbox.org", "https://dav.mailbox.org/caldav/"),
    CalDavPreset("Fastmail", "https://caldav.fastmail.com/")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarsAndCalDavSheet(
    calendars: List<UnifiedCalendar>,
    accounts: List<CalDavAccountEntity>,
    hasCalendarPermission: Boolean,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleVisibility: (UnifiedCalendar, Boolean) -> Unit,
    onCreateLocalCalendar: (String, Long) -> Unit,
    onUpdateLocalCalendar: (UnifiedCalendar, String, Long) -> Unit = { _, _, _ -> },
    onDeleteLocalCalendar: (UnifiedCalendar) -> Unit,
    onAddCalDavAccount: (
        displayName: String,
        serverUrl: String,
        username: String,
        password: String,
        allowInsecureHttp: Boolean,
        onResult: (Result<Int>) -> Unit
    ) -> Unit,
    onSyncAll: () -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onImportIcsClick: (targetCalendar: UnifiedCalendar) -> Unit,
    onExportIcsClick: (calendar: UnifiedCalendar) -> Unit
) {
    val ext = LocalKalenderColors.current
    val en = CalDate.isEnglishLocale()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showNewLocalCalDialog by remember { mutableStateOf(false) }
    var editingLocalCalendar by remember { mutableStateOf<UnifiedCalendar?>(null) }
    var showAddCalDavDialog by remember { mutableStateOf(false) }
    var showImportTargetDialog by remember { mutableStateOf(false) }
    var pendingCalendarToDelete by remember { mutableStateOf<UnifiedCalendar?>(null) }
    var pendingAccountToDelete by remember { mutableStateOf<CalDavAccountEntity?>(null) }

    val systemCalendars = calendars.filter { it.source == CalendarSource.SYSTEM_DAVX5 }
    val localCalendars = calendars.filter { it.source == CalendarSource.LOCAL }
    val holidayCalendars = calendars.filter { it.source == CalendarSource.HOLIDAY }
    val writableCalendars = calendars.filter { !it.isReadOnly }

    val syncTimeFmt = remember(en) {
        SimpleDateFormat(if (en) "MMM d, HH:mm" else "dd.MM. HH:mm", Locale.getDefault())
    }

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
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (en) "Calendars" else "Kalender",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasCalendarPermission || accounts.isNotEmpty()) {
                        TextButton(onClick = onSyncAll, enabled = !isSyncing) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = ext.accentRed
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = ext.accentRed,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync", color = ext.accentRed)
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            if (en) "Done" else "Fertig",
                            color = ext.accentRed,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 10.dp, bottom = 24.dp)
            ) {
                // 1. DAVx5 & Android System Calendars
                SectionHeader(if (en) "DAVx⁵ & SYSTEM CALENDARS" else "DAVx⁵ & SYSTEMKALENDER")

                if (!hasCalendarPermission) {
                    GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (en) "Use DAVx⁵ & system calendars" else "DAVx⁵ & Systemkalender nutzen",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (en) {
                                    "Allow calendar access to automatically display and edit your CalDAV calendars synced via DAVx⁵."
                                } else {
                                    "Erlaube den Kalender-Zugriff, um deine über DAVx⁵ synchronisierten CalDAV-Kalender automatisch anzuzeigen und zu bearbeiten."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onRequestCalendarPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = ext.accentRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("request_calendar_permission_button")
                            ) {
                                Text(if (en) "Allow calendar access" else "Kalender-Zugriff erlauben")
                            }
                        }
                    }
                } else if (systemCalendars.isEmpty()) {
                    GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = if (en) {
                                "No DAVx⁵ or system calendars found. Once you sync an account in DAVx⁵, its calendars will appear here automatically."
                            } else {
                                "Keine DAVx⁵- oder Systemkalender gefunden. Sobald du ein Konto in DAVx⁵ synchronisierst, erscheinen die Kalender hier automatisch."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        systemCalendars.forEachIndexed { idx, cal ->
                            CalendarToggleRow(
                                calendar = cal,
                                en = en,
                                onToggle = { onToggleVisibility(cal, !cal.isVisible) },
                                onExport = { onExportIcsClick(cal) },
                                onDelete = null
                            )
                            if (idx < systemCalendars.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = ext.separator,
                                    modifier = Modifier.padding(start = 48.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // 2. Local Offline Calendars
                SectionHeader(if (en) "LOCAL CALENDARS (OFFLINE)" else "LOKALE KALENDER (OFFLINE)")
                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    localCalendars.forEachIndexed { idx, cal ->
                        CalendarToggleRow(
                            calendar = cal,
                            en = en,
                            onToggle = { onToggleVisibility(cal, !cal.isVisible) },
                            onEdit = { editingLocalCalendar = cal },
                            onExport = { onExportIcsClick(cal) },
                            onDelete = if (localCalendars.size > 1) {
                                { pendingCalendarToDelete = cal }
                            } else null
                        )
                        if (idx < localCalendars.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = ext.separator,
                                modifier = Modifier.padding(start = 48.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showNewLocalCalDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_local_calendar_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (en) "Local calendar" else "Lokaler Kalender")
                    }
                    OutlinedButton(
                        enabled = writableCalendars.isNotEmpty(),
                        onClick = {
                            if (writableCalendars.size == 1) {
                                onImportIcsClick(writableCalendars.first())
                            } else if (writableCalendars.size > 1) {
                                showImportTargetDialog = true
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_ics_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (en) "Import .ics" else ".ics Import")
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // 3. Optional Direct CalDAV Accounts (without DAVx5)
                SectionHeader(if (en) "DIRECT CALDAV (OPTIONAL WITHOUT DAVx⁵)" else "DIREKTES CALDAV (OPTIONAL OHNE DAVx⁵)")
                if (accounts.isEmpty()) {
                    GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudQueue,
                                    contentDescription = null,
                                    tint = ext.accentRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (en) "Direct CalDAV account (optional)" else "Direktes CalDAV-Konto (optional)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (en) {
                                    "If you don't use DAVx⁵, you can directly connect Nextcloud, Radicale, Baïkal, Posteo, or Mailbox.org here."
                                } else {
                                    "Falls du kein DAVx⁵ nutzt, kannst du Nextcloud, Radicale, Baïkal, Posteo oder Mailbox.org hier auch direkt verbinden."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    accounts.forEach { account ->
                        val accCalendars = calendars.filter { it.calDavAccountId == account.id }
                        GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(account.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = account.username,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val syncLabel = account.lastError?.let {
                                        if (en) "Error: $it" else "Fehler: $it"
                                    } ?: account.lastSyncedAt?.let {
                                        if (en) "Last synced: ${syncTimeFmt.format(Date(it))}"
                                        else "Zuletzt synchronisiert: ${syncTimeFmt.format(Date(it))}"
                                    } ?: if (en) "Ready" else "Bereit"
                                    Text(
                                        text = syncLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (account.lastError != null) ext.accentRed else ext.tertiaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { pendingAccountToDelete = account }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = if (en) "Remove account" else "Konto entfernen",
                                        tint = ext.accentRed
                                    )
                                }
                            }
                            if (accCalendars.isNotEmpty()) {
                                HorizontalDivider(thickness = 0.5.dp, color = ext.separator)
                                accCalendars.forEachIndexed { idx, cal ->
                                    CalendarToggleRow(
                                        calendar = cal,
                                        en = en,
                                        onToggle = { onToggleVisibility(cal, !cal.isVisible) },
                                        onExport = { onExportIcsClick(cal) },
                                        onDelete = null
                                    )
                                    if (idx < accCalendars.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = ext.separator,
                                            modifier = Modifier.padding(start = 48.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showAddCalDavDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("add_caldav_account_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (en) "Add direct CalDAV account" else "Direktes CalDAV-Konto hinzufügen")
                }

                if (holidayCalendars.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(if (en) "PUBLIC HOLIDAYS (OFFLINE)" else "FEIERTAGE (OFFLINE)")
                    GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        holidayCalendars.forEach { cal ->
                            CalendarToggleRow(
                                calendar = cal,
                                en = en,
                                onToggle = { onToggleVisibility(cal, !cal.isVisible) },
                                onExport = { onExportIcsClick(cal) },
                                onDelete = null
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewLocalCalDialog) {
        LocalCalendarDialog(
            en = en,
            title = if (en) "New local calendar" else "Neuer lokaler Kalender",
            confirmLabel = if (en) "Create" else "Erstellen",
            initialName = "",
            initialColor = CalendarColorOption.GREEN,
            onDismiss = { showNewLocalCalDialog = false },
            onConfirm = { name, colorHex ->
                onCreateLocalCalendar(name, colorHex)
                showNewLocalCalDialog = false
            }
        )
    }

    editingLocalCalendar?.let { targetCal ->
        val initialOption = CalendarColorOption.entries.firstOrNull { it.hex == targetCal.colorHex }
            ?: CalendarColorOption.BLUE
        LocalCalendarDialog(
            en = en,
            title = if (en) "Edit calendar" else "Kalender bearbeiten",
            confirmLabel = if (en) "Save" else "Sichern",
            initialName = targetCal.name,
            initialColor = initialOption,
            onDismiss = { editingLocalCalendar = null },
            onConfirm = { name, colorHex ->
                onUpdateLocalCalendar(targetCal, name, colorHex)
                editingLocalCalendar = null
            }
        )
    }

    pendingCalendarToDelete?.let { cal ->
        AlertDialog(
            onDismissRequest = { pendingCalendarToDelete = null },
            title = { Text(if (en) "Delete calendar?" else "Kalender löschen?") },
            text = {
                Text(
                    if (en) "The local calendar \"${cal.name}\" and all its events will be permanently deleted."
                    else "Der lokale Kalender „${cal.name}“ und alle darin enthaltenen Termine werden dauerhaft entfernt."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteLocalCalendar(cal)
                        pendingCalendarToDelete = null
                    }
                ) {
                    Text(if (en) "Delete" else "Löschen", color = ext.accentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCalendarToDelete = null }) {
                    Text(if (en) "Cancel" else "Abbrechen")
                }
            }
        )
    }

    pendingAccountToDelete?.let { acc ->
        AlertDialog(
            onDismissRequest = { pendingAccountToDelete = null },
            title = { Text(if (en) "Remove CalDAV account?" else "CalDAV-Konto entfernen?") },
            text = {
                Text(
                    if (en) "The account \"${acc.displayName}\" and its locally cached calendars will be removed from this device. Events on the server remain untouched."
                    else "Das Konto „${acc.displayName}“ und die lokal zwischengespeicherten Kalender werden von diesem Gerät entfernt. Termine auf dem Server bleiben erhalten."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAccount(acc.id)
                        pendingAccountToDelete = null
                    }
                ) {
                    Text(if (en) "Remove" else "Entfernen", color = ext.accentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAccountToDelete = null }) {
                    Text(if (en) "Cancel" else "Abbrechen")
                }
            }
        )
    }

    if (showImportTargetDialog) {
        AlertDialog(
            onDismissRequest = { showImportTargetDialog = false },
            title = { Text(if (en) "Import .ics into calendar" else ".ics in Kalender importieren") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    writableCalendars.forEachIndexed { idx, cal ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportTargetDialog = false
                                    onImportIcsClick(cal)
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(cal.colorHex))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cal.name, style = MaterialTheme.typography.bodyLarge)
                                cal.accountLabel?.let { label ->
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (idx < writableCalendars.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showImportTargetDialog = false }) {
                    Text(if (en) "Cancel" else "Abbrechen")
                }
            }
        )
    }

    if (showAddCalDavDialog) {
        AddCalDavAccountDialog(
            en = en,
            isBusy = isSyncing,
            onDismiss = { showAddCalDavDialog = false },
            onConnect = { displayName, url, user, pass, setErr ->
                onAddCalDavAccount(displayName, url, user, pass, false) { result ->
                    result.fold(
                        onSuccess = { showAddCalDavDialog = false },
                        onFailure = {
                            setErr(
                                it.localizedMessage
                                    ?: if (en) "Connection failed" else "Verbindung fehlgeschlagen"
                            )
                        }
                    )
                }
            }
        )
    }
}

@Composable
private fun LocalCalendarDialog(
    en: Boolean,
    title: String,
    confirmLabel: String,
    initialName: String,
    initialColor: CalendarColorOption,
    onDismiss: () -> Unit,
    onConfirm: (String, Long) -> Unit
) {
    val ext = LocalKalenderColors.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedColor by remember(initialColor) { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_calendar_name_input")
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(if (en) "Color" else "Farbe", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(8.dp))
                CalendarColorOption.entries.chunked(4).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowOptions.forEach { option ->
                            val isChosen = option == selectedColor
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { selectedColor = option },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(option.hex))
                                        .then(
                                            if (isChosen) Modifier.border(2.dp, Color.White, CircleShape)
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isChosen) {
                                        val checkTint = if (Color(option.hex).luminance() > 0.5f) Color.Black else Color.White
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = option.labelDe,
                                            tint = checkTint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name.trim(), selectedColor.hex)
                    }
                },
                modifier = Modifier.testTag("local_calendar_confirm_button")
            ) {
                Text(
                    confirmLabel,
                    color = if (name.isNotBlank()) ext.accentRed else ext.tertiaryText,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (en) "Cancel" else "Abbrechen")
            }
        }
    )
}

@Composable
private fun CalendarToggleRow(
    calendar: UnifiedCalendar,
    en: Boolean,
    onToggle: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onExport: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val color = Color(calendar.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (calendar.isVisible) color else Color.Transparent)
                .border(2.dp, color, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (calendar.isVisible) {
                val checkTint = if (color.luminance() > 0.5f) Color.Black else Color.White
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = if (en) "Visible" else "Sichtbar",
                    tint = checkTint,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = calendar.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!calendar.accountLabel.isNullOrBlank()) {
                val readOnlySuffix = if (calendar.isReadOnly) {
                    if (en) " · Read-only" else " · Schreibgeschützt"
                } else ""
                Text(
                    text = calendar.accountLabel + readOnlySuffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onEdit != null) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_calendar_${calendar.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = if (en) "Edit calendar" else "Kalender bearbeiten",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        IconButton(onClick = onExport) {
            Icon(
                imageVector = Icons.Rounded.FileUpload,
                contentDescription = if (en) "Export as .ics" else "Als .ics exportieren",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = if (en) "Delete calendar" else "Kalender löschen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AddCalDavAccountDialog(
    en: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConnect: (
        displayName: String,
        serverUrl: String,
        username: String,
        password: String,
        onError: (String) -> Unit
    ) -> Unit
) {
    val ext = LocalKalenderColors.current
    var displayName by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(if (en) "Connect CalDAV account" else "CalDAV-Konto verbinden") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = if (en) "Provider preset (optional):" else "Anbieter-Vorlage (optional):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CALDAV_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = displayName == preset.label,
                            onClick = {
                                displayName = preset.label
                                serverUrl = preset.urlHint
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(if (en) "Account name" else "Kontoname") },
                    placeholder = { Text(if (en) "e.g. Nextcloud" else "z. B. Nextcloud") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(if (en) "Server URL (HTTPS)" else "Server-URL (HTTPS)") },
                    placeholder = { Text("https://cloud.example.org/remote.php/dav") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caldav_url_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(if (en) "Username / Email" else "Benutzername / E-Mail") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caldav_user_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (en) "Password / App password" else "Passwort / App-Passwort") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caldav_pass_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (en) {
                        "Connections are strictly encrypted via HTTPS (including user-installed certificates for self-hosted servers)."
                    } else {
                        "Verbindungen erfolgen ausschließlich verschlüsselt über HTTPS (inkl. selbst installierter Nutzer-Zertifikate für eigene Server)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.accentRed
                    )
                }
                if (isBusy) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ext.accentRed
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (en) "Discovering CalDAV calendars…" else "Suche CalDAV-Kalender…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy && serverUrl.isNotBlank() && username.isNotBlank(),
                onClick = {
                    errorMessage = null
                    onConnect(displayName, serverUrl, username, password) { err ->
                        errorMessage = err
                    }
                },
                modifier = Modifier.testTag("caldav_connect_button")
            ) {
                Text(if (en) "Connect" else "Verbinden", color = ext.accentRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text(if (en) "Cancel" else "Abbrechen")
            }
        }
    )
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}
