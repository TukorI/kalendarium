package com.example.ui.sheets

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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ThemePreference
import com.example.data.local.UserPreferences
import com.example.ui.theme.LocalKalenderColors

private const val SUPPORT_URL = "https://buymeacoffee.com/tukori"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndFossSheet(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onFirstDayMondayChange: (Boolean) -> Unit,
    onShowWeekNumbersChange: (Boolean) -> Unit,
    onDefaultDurationChange: (Int) -> Unit
) {
    val ext = LocalKalenderColors.current
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showThemeMenu by remember { mutableStateOf(false) }
    var showDurationMenu by remember { mutableStateOf(false) }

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
                    text = "Einstellungen",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 6.dp)
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_done_button")
                ) {
                    Text(
                        "Fertig",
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
                SectionHeader("DARSTELLUNG & KALENDER")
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
                        Text("Erscheinungsbild", style = MaterialTheme.typography.bodyLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = preferences.themePreference.labelDe,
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
                                text = { Text(pref.labelDe) },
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
                        Text("Woche beginnt montags", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (preferences.firstDayMonday) "Montag – Sonntag" else "Sonntag – Samstag",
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
                        Text("Kalenderwochen (KW)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "ISO-8601 Wochennummer in Monatsansicht",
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
                        Text("Standard-Termindauer", style = MaterialTheme.typography.bodyLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${preferences.defaultDurationMinutes} Min.",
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
                                text = { Text("$mins Minuten") },
                                onClick = {
                                    onDefaultDurationChange(mins)
                                    showDurationMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            SectionHeader("100% OPEN SOURCE & DATENSCHUTZ")
            GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                FossInfoRow(
                    icon = Icons.Rounded.VerifiedUser,
                    tint = Color(0xFF30D158),
                    title = "0 Tracker · 0 Telemetrie · 0 Werbung",
                    subtitle = "Keine Google Play Services, kein Firebase, keine Analyse-SDKs. Entwickelt für F-Droid und IzzyOnDroid."
                )
                HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                FossInfoRow(
                    icon = Icons.Rounded.Lock,
                    tint = Color(0xFF0A84FF),
                    title = "Android Keystore AES-GCM",
                    subtitle = "CalDAV-Passwörter werden lokal über den hardwaregestützten Android Keystore verschlüsselt gespeichert."
                )
                HorizontalDivider(thickness = 0.5.dp, color = ext.separator, modifier = Modifier.padding(start = 50.dp))
                FossInfoRow(
                    icon = Icons.Rounded.CheckCircle,
                    tint = ext.accentRed,
                    title = "Freie Software (GPL-3.0-or-later)",
                    subtitle = "Offene Standards (CalDAV RFC 4791 & iCalendar RFC 5545), reproduzierbarer FOSS-Build ohne proprietäre Blobs."
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            SectionHeader(stringResource(R.string.settings_section_support))
            GroupedFormCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable {
                            runCatching { uriHandler.openUri(SUPPORT_URL) }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("settings_support_link_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalCafe,
                        contentDescription = null,
                        tint = ext.accentRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.support_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.support_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            }
        }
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
