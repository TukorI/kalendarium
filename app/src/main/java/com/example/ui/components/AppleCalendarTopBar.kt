package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarViewMonth
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CalDate
import com.example.ui.CalendarViewMode
import com.example.ui.theme.LocalKalenderColors

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun AppleCalendarTopBar(
    viewMode: CalendarViewMode,
    visibleMonth: CalDate,
    visibleYear: Int,
    monthSplitMode: Boolean,
    onBackClick: () -> Unit,
    onToggleMonthSplit: () -> Unit,
    onSearchClick: () -> Unit,
    onAddEventClick: () -> Unit,
    onAddBirthdayClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    var showAddMenu by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .heightIn(min = 52.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: iOS-style Red Back Navigation or Year Header
            when (viewMode) {
                CalendarViewMode.YEAR -> {
                    Text(
                        text = visibleYear.toString(),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                CalendarViewMode.MONTH -> {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBackClick)
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("nav_back_year"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Zur Jahresansicht",
                            tint = ext.accentRed,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = visibleMonth.year.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.accentRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                CalendarViewMode.DAY -> {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBackClick)
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("nav_back_month"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Zur Monatsansicht",
                            tint = ext.accentRed,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = visibleMonth.monthNameShort(),
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.accentRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Right: Apple Calendar Toolbar Actions (Split toggle, Search, Add)
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (viewMode == CalendarViewMode.MONTH) {
                    IconButton(
                        onClick = onToggleMonthSplit,
                        modifier = Modifier.testTag("toggle_split_mode_button")
                    ) {
                        Icon(
                            imageVector = if (monthSplitMode) {
                                Icons.Rounded.CalendarViewMonth
                            } else {
                                Icons.AutoMirrored.Rounded.ViewList
                            },
                            contentDescription = "Monatsdarstellung wechseln",
                            tint = ext.accentRed,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Termine suchen",
                        tint = ext.accentRed,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Box {
                    IconButton(
                        onClick = { showAddMenu = true },
                        modifier = Modifier.testTag("add_event_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Hinzufügen",
                            tint = ext.accentRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Rounded.EventNote, contentDescription = null, tint = ext.accentRed)
                            },
                            text = { Text("Neuer Termin") },
                            onClick = {
                                showAddMenu = false
                                onAddEventClick()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Rounded.Cake, contentDescription = null, tint = Color(0xFFFF2D55))
                            },
                            text = { Text("Neuer Geburtstag 🎂") },
                            onClick = {
                                showAddMenu = false
                                onAddBirthdayClick()
                            }
                        )
                    }
                }
            }
        }
    }
}
