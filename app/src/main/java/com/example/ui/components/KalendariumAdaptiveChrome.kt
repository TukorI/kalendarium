package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.CalDate
import com.example.domain.UnifiedOccurrence
import com.example.ui.CalendarViewMode
import com.example.ui.screens.AgendaEventRow
import com.example.ui.theme.LocalKalenderColors

/**
 * Container-based adaptive width breakpoints following Material 3 Window Size Classes.
 * - COMPACT: < 600dp (standard phones)
 * - MEDIUM: 600dp..839dp (foldables / landscape phones) -> NavigationRail
 * - EXPANDED: >= 840dp (tablets / unfolded foldables) -> NavigationRail + Two-Pane workspace
 */
enum class AdaptiveWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

fun adaptiveWidthClassFor(widthDp: Float): AdaptiveWidthClass = when {
    widthDp >= 840f -> AdaptiveWidthClass.EXPANDED
    widthDp >= 600f -> AdaptiveWidthClass.MEDIUM
    else -> AdaptiveWidthClass.COMPACT
}

@Composable
fun KalendariumNavigationRail(
    viewMode: CalendarViewMode,
    isViewingToday: Boolean,
    onSelectViewMode: (CalendarViewMode) -> Unit,
    onTodayClick: () -> Unit,
    onCalendarsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val haptics = LocalHapticFeedback.current
    val todayTint by animateColorAsState(
        targetValue = if (!isViewingToday) {
            ext.accentRed
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(KalendariumMotion.STANDARD_MS),
        label = "rail_today_tint"
    )

    Row(modifier = modifier.fillMaxHeight()) {
        Surface(
            color = ext.bottomBarBackground,
            modifier = Modifier
                .width(84.dp)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RailNavItem(
                        label = stringResource(R.string.month_view_label),
                        icon = Icons.Rounded.CalendarMonth,
                        selected = viewMode == CalendarViewMode.MONTH,
                        accent = ext.accentRed,
                        testTag = "rail_view_month",
                        onClick = { onSelectViewMode(CalendarViewMode.MONTH) }
                    )
                    RailNavItem(
                        label = stringResource(R.string.week_view_label),
                        icon = Icons.Rounded.CalendarViewWeek,
                        selected = viewMode == CalendarViewMode.WEEK,
                        accent = ext.accentRed,
                        testTag = "rail_view_week",
                        onClick = { onSelectViewMode(CalendarViewMode.WEEK) }
                    )
                    RailNavItem(
                        label = stringResource(R.string.agenda_view_label),
                        icon = Icons.AutoMirrored.Rounded.ViewList,
                        selected = viewMode == CalendarViewMode.AGENDA,
                        accent = ext.accentRed,
                        testTag = "rail_view_agenda",
                        onClick = { onSelectViewMode(CalendarViewMode.AGENDA) }
                    )
                    RailNavItem(
                        label = stringResource(R.string.view_year),
                        icon = Icons.Rounded.GridView,
                        selected = viewMode == CalendarViewMode.YEAR,
                        accent = ext.accentRed,
                        testTag = "rail_view_year",
                        onClick = { onSelectViewMode(CalendarViewMode.YEAR) }
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = ext.separator,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    RailActionItem(
                        label = stringResource(R.string.nav_today),
                        icon = Icons.Rounded.Today,
                        tint = todayTint,
                        testTag = "rail_today_button",
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTodayClick()
                        }
                    )
                    RailActionItem(
                        label = stringResource(R.string.nav_calendars),
                        icon = Icons.Rounded.Layers,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        testTag = "rail_calendars_button",
                        onClick = onCalendarsClick
                    )
                    RailActionItem(
                        label = stringResource(R.string.nav_settings),
                        icon = Icons.Outlined.Settings,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        testTag = "rail_settings_button",
                        onClick = onSettingsClick
                    )
                }
            }
        }
        VerticalDivider(thickness = 0.5.dp, color = ext.separator)
    }
}

@Composable
private fun RailNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick
            )
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RailActionItem(
    label: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick
            )
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Right-hand supporting pane for Expanded tablets/foldables in Agenda & Day views:
 * combines an interactive mini-month jump calendar with the selected day's quick event summary.
 */
@Composable
fun AdaptiveSupportingCalendarPane(
    visibleMonth: CalDate,
    selectedDate: CalDate,
    firstDayMonday: Boolean,
    occurrences: List<UnifiedOccurrence>,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (CalDate) -> Unit,
    onEventClick: (UnifiedOccurrence) -> Unit,
    onAddEventForSelectedDay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val today = CalDate.today()
    val occurrencesByDate = remember(occurrences) { occurrences.groupBy { it.occurrenceDate } }
    val selectedDayEvents = occurrencesByDate[selectedDate].orEmpty()

    val firstOfMonth = visibleMonth.startOfMonth()
    val daysCount = firstOfMonth.daysInMonth()
    val startOffset = if (firstDayMonday) {
        firstOfMonth.dayOfWeekIso() - 1
    } else {
        val iso = firstOfMonth.dayOfWeekIso()
        if (iso == 7) 0 else iso
    }
    val baseInitials = CalDate.weekdaysInitialLocalized()
    val weekdayLabels = if (firstDayMonday) baseInitials else listOf(baseInitials.last()) + baseInitials.dropLast(1)

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxHeight()
            .testTag("tablet_supporting_pane")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact mini-month navigator card
            Surface(
                color = ext.elevatedCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${visibleMonth.monthNameFull()} ${visibleMonth.year}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(
                                onClick = { onShiftMonth(-1) },
                                modifier = Modifier.testTag("supporting_prev_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_prev_month),
                                    tint = ext.accentRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onShiftMonth(1) },
                                modifier = Modifier.testTag("supporting_next_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_next_month),
                                    tint = ext.accentRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        weekdayLabels.forEach { lbl ->
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    var dayCursor = 1
                    for (week in 0 until 6) {
                        if (dayCursor > daysCount) break
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 7) {
                                val cellIndex = week * 7 + col
                                if (cellIndex < startOffset || dayCursor > daysCount) {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                } else {
                                    val cellDate = CalDate(visibleMonth.year, visibleMonth.month, dayCursor)
                                    val isToday = cellDate == today
                                    val isSelected = cellDate == selectedDate
                                    val hasEvents = occurrencesByDate[cellDate].orEmpty().isNotEmpty()
                                    val circleColor = when {
                                        isSelected && isToday -> ext.accentRed
                                        isSelected -> MaterialTheme.colorScheme.onBackground
                                        else -> Color.Transparent
                                    }
                                    val textColor = when {
                                        isSelected && isToday -> Color.White
                                        isSelected -> MaterialTheme.colorScheme.background
                                        isToday -> ext.accentRed
                                        else -> MaterialTheme.colorScheme.onBackground
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .clickable { onSelectDate(cellDate) }
                                            .testTag("supporting_day_${cellDate.toIsoString()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .background(circleColor, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = dayCursor.toString(),
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = textColor
                                                )
                                            }
                                            if (hasEvents) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .background(
                                                            if (isToday) ext.accentRed else ext.tertiaryText,
                                                            CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }
                                    dayCursor++
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            // Selected Day Summary Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedDate.formatGermanFull(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selectedDate == today) ext.accentRed else MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            if (selectedDayEvents.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.EventNote,
                            contentDescription = null,
                            tint = ext.tertiaryText,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.no_events_day),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = onAddEventForSelectedDay,
                            modifier = Modifier.testTag("supporting_pane_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.create_event_cta))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(
                        items = selectedDayEvents,
                        key = { idx, it -> "supp_${it.event.id}_${it.occurrenceDate.toIsoString()}_${it.startMillis}_$idx" }
                    ) { _, occ ->
                        AgendaEventRow(
                            occurrence = occ,
                            onClick = { onEventClick(occ) }
                        )
                    }
                }
            }
        }
    }
}
