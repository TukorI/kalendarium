package com.example.ui.sheets

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.ThemePreference
import com.example.data.local.UserPreferences
import com.example.domain.CalDate
import com.example.domain.HolidayRegion
import com.example.domain.ReminderOption
import com.example.ui.theme.LocalKalenderColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndFossSheet(
    preferences: UserPreferences,
    hasNotificationPermission: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    onDismiss: () -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onFirstDayMondayChange: (Boolean) -> Unit,
    onShowWeekNumbersChange: (Boolean) -> Unit,
    onDynamicAppIconChange: (Boolean) -> Unit = {},
    onDefaultDurationChange: (Int) -> Unit,
    onDefaultReminderChange: (Int?) -> Unit = {},
    onHolidayRegionChange: (HolidayRegion) -> Unit = {},
    onCalDavSyncIntervalChange: (Int) -> Unit = {},
    onExportBackupClick: () -> Unit = {},
    onRestoreBackupClick: () -> Unit = {}
) {
    val ext = LocalKalenderColors.current
    val en = CalDate.isEnglishLocale()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showThemeMenu by remember { mutableStateOf(false) }
    var showDurationMenu by remember { mutableStateOf(false) }
    var showDefaultReminderMenu by remember { mutableStateOf(false) }
    var showHolidayMenu by remember { mutableStateOf(false) }
    var showSyncMenu by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val syncIntervalOptions = listOf(
        0 to stringResource(R.string.settings_sync_off),
        1 to stringResource(R.string.settings_sync_1h),
        3 to stringResource(R.string.settings_sync_3h),
        6 to stringResource(R.string.settings_sync_6h),
        24 to stringResource(R.string.settings_sync_24h)
    )
    val currentSyncLabel = syncIntervalOptions.firstOrNull { it.first == preferences.calDavSyncIntervalHours }?.second
        ?: stringResource(R.string.settings_sync_off)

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
                .fillMaxHeight(0.9f)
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
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 6.dp)
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_done_button")
                ) {
                    Text(
                        stringResource(R.string.action_done),
                        color = ext.accentRed,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = 28.dp)
            ) {
                SectionHeader("${stringResource(R.string.settings_section_appearance)} & ${stringResource(R.string.settings_section_calendar)}")
                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    // Theme selector
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showThemeMenu = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_theme_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (en) "Appearance" else "Erscheinungsbild", style = MaterialTheme.typography.bodyLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = preferences.themePreference.localizedLabel(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showThemeMenu,
                            onDismissRequest = { showThemeMenu = false }
                        ) {
                            ThemePreference.entries.forEach { pref ->
                                DropdownMenuItem(
                                    text = { Text(pref.localizedLabel()) },
                                    onClick = {
                                        onThemeChange(pref)
                                        showThemeMenu = false
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                    // First day Monday toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_week_start), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (preferences.firstDayMonday) {
                                    if (en) "Monday – Sunday" else "Montag – Sonntag"
                                } else {
                                    if (en) "Sunday – Saturday" else "Sonntag – Samstag"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.firstDayMonday,
                            onCheckedChange = onFirstDayMondayChange,
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF30D158))
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                    // Week numbers toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_week_numbers), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = stringResource(R.string.settings_week_numbers_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.showWeekNumbers,
                            onCheckedChange = onShowWeekNumbersChange,
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF30D158))
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                    // Dynamic day number app icon toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("settings_dynamic_icon_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_dynamic_icon), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = stringResource(R.string.settings_dynamic_icon_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = preferences.dynamicAppIcon,
                            onCheckedChange = onDynamicAppIconChange,
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF30D158)),
                            modifier = Modifier.testTag("settings_dynamic_icon_switch")
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                    // Default duration
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDurationMenu = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.settings_default_duration), style = MaterialTheme.typography.bodyLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (en) "${preferences.defaultDurationMinutes} min" else "${preferences.defaultDurationMinutes} Min.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showDurationMenu,
                            onDismissRequest = { showDurationMenu = false }
                        ) {
                            listOf(30, 60, 90).forEach { mins ->
                                DropdownMenuItem(
                                    text = { Text(if (en) "$mins minutes" else "$mins Minuten") },
                                    onClick = {
                                        onDefaultDurationChange(mins)
                                        showDurationMenu = false
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))

                    // Default reminder for newly created events
                    Box {
                        val activeDefaultReminder = ReminderOption.fromMinutes(preferences.defaultReminderMinutes)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showDefaultReminderMenu = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_default_reminder_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.settings_default_reminder), style = MaterialTheme.typography.bodyLarge)
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = activeDefaultReminder.localizedLabel(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showDefaultReminderMenu,
                            onDismissRequest = { showDefaultReminderMenu = false }
                        ) {
                            ReminderOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt.localizedLabel()) },
                                    onClick = {
                                        if (opt != ReminderOption.NONE) {
                                            onRequestNotificationPermission()
                                        }
                                        onDefaultReminderChange(opt.minutesBefore)
                                        showDefaultReminderMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Offline Public Holidays (D/A/CH)
                SectionHeader(stringResource(R.string.settings_section_holidays))
                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable { showHolidayMenu = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_holidays_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_holidays_label), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = stringResource(R.string.settings_holidays_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = preferences.holidayRegion.displayLabel(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.accentRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 2.dp)
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showHolidayMenu,
                            onDismissRequest = { showHolidayMenu = false }
                        ) {
                            HolidayRegion.entries.forEach { region ->
                                DropdownMenuItem(
                                    text = { Text(region.displayLabel()) },
                                    onClick = {
                                        onHolidayRegionChange(region)
                                        showHolidayMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Background CalDAV Sync & Notifications
                SectionHeader(stringResource(R.string.settings_section_sync))
                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable { showSyncMenu = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_sync_interval_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_sync_interval_label), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = stringResource(R.string.settings_sync_interval_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = currentSyncLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showSyncMenu,
                            onDismissRequest = { showSyncMenu = false }
                        ) {
                            syncIntervalOptions.forEach { (hours, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        onCalDavSyncIntervalChange(hours)
                                        showSyncMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable(enabled = !hasNotificationPermission, onClick = onRequestNotificationPermission)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_notifications_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (hasNotificationPermission) Color(0xFF30D158) else ext.accentRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.settings_notifications_label),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            Text(
                                text = if (hasNotificationPermission) {
                                    stringResource(R.string.settings_notifications_granted)
                                } else {
                                    stringResource(R.string.settings_notifications_request)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (hasNotificationPermission) Color(0xFF30D158) else ext.accentRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                SectionHeader(stringResource(R.string.settings_section_backup))
                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(onClick = onExportBackupClick)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("settings_backup_export_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Upload,
                            contentDescription = null,
                            tint = ext.accentRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_backup_export),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(R.string.settings_backup_export_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(onClick = onRestoreBackupClick)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("settings_backup_restore_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = Color(0xFF0A84FF),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_backup_restore),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(R.string.settings_backup_restore_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                SectionHeader(stringResource(R.string.settings_section_foss))
                GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FossInfoRow(
                        icon = Icons.Rounded.VerifiedUser,
                        tint = Color(0xFF30D158),
                        title = if (en) "0 Trackers · 0 Telemetry · 0 Ads" else "0 Tracker · 0 Telemetrie · 0 Werbung",
                        subtitle = if (en) {
                            "Your calendar data stays on your device. No analytics SDKs, no telemetry, and no advertising."
                        } else {
                            "Deine Kalenderdaten bleiben auf deinem Gerät. Keine Analyse-SDKs, keine Telemetrie und keine Werbung."
                        }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                    FossInfoRow(
                        icon = Icons.Rounded.Lock,
                        tint = Color(0xFF0A84FF),
                        title = "Android Keystore AES-GCM",
                        subtitle = if (en) {
                            "CalDAV passwords are stored locally using hardware-backed Android Keystore encryption."
                        } else {
                            "CalDAV-Passwörter werden lokal über den hardwaregestützten Android Keystore verschlüsselt gespeichert."
                        }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                    FossInfoRow(
                        icon = Icons.Rounded.CheckCircle,
                        tint = ext.accentRed,
                        title = if (en) "Open Source (GPL-3.0-or-later)" else "Open Source (GPL-3.0-or-later)",
                        subtitle = if (en) {
                            "Built on open standards (CalDAV RFC 4791 & iCalendar RFC 5545) with full offline support."
                        } else {
                            "Basiert auf offenen Standards (CalDAV RFC 4791 & iCalendar RFC 5545) und funktioniert vollständig offline."
                        }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { showPrivacyDialog = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("settings_privacy_policy_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Policy,
                            contentDescription = null,
                            tint = Color(0xFF30D158),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_privacy_policy_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_privacy_policy_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                    FossInfoRow(
                        icon = Icons.Rounded.Info,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        subtitle = if (en) {
                            "Package: ${BuildConfig.APPLICATION_ID}"
                        } else {
                            "Paket: ${BuildConfig.APPLICATION_ID}"
                        }
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.settings_privacy_policy_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = if (en) {
                            "Kalendarium does not collect, share, or sell any personal data. There are no ads, trackers, or analytics SDKs.\n\n" +
                                "• Local storage: All local calendars, events, reminders, and settings stay strictly on your device (cloud backup is disabled).\n\n" +
                                "• Calendar permission (optional): Used solely to read and edit Android system / DAVx⁵ calendars locally.\n\n" +
                                "• Notifications (optional): Used solely for local event reminders.\n\n" +
                                "• Internet (optional): Used exclusively when you manually add an HTTPS CalDAV server. Credentials are encrypted via Android Keystore (AES-256-GCM).\n\n" +
                                "• Deletion: You can delete any calendar or event inside the app or uninstall the app to erase all local data."
                        } else {
                            "Kalendarium erhebt, teilt oder verkauft keinerlei personenbezogene Daten. Es gibt keine Werbung, keine Tracker und keine Analyse-SDKs.\n\n" +
                                "• Lokale Speicherung: Alle lokalen Kalender, Termine, Erinnerungen und Einstellungen bleiben ausschließlich auf deinem Gerät (Cloud-Backup ist deaktiviert).\n\n" +
                                "• Kalender-Berechtigung (optional): Dient ausschließlich zum lokalen Lesen und Bearbeiten von System- und DAVx⁵-Kalendern.\n\n" +
                                "• Benachrichtigungen (optional): Dienen ausschließlich für lokale Termin-Erinnerungen.\n\n" +
                                "• Internet (optional): Wird nur genutzt, wenn du selbst ein HTTPS-CalDAV-Konto einrichtest. Zugangsdaten werden über den Android Keystore (AES-256-GCM) verschlüsselt.\n\n" +
                                "• Löschung: Du kannst Termine/Kalender jederzeit in der App entfernen oder alle lokalen Daten durch Deinstallation vollständig löschen."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.action_done), color = ext.accentRed, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun FossInfoRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
