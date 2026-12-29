package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.RecurrenceFrequency
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.ui.theme.LocalKalenderColors

@Composable
fun MonthViewScreen(
    visibleMonth: CalDate,
    selectedDate: CalDate,
    firstDayMonday: Boolean,
    showWeekNumbers: Boolean,
    splitMode: Boolean,
    hasCalendarPermission: Boolean,
    occurrences: List<UnifiedOccurrence>,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (CalDate) -> Unit,
    onOpenDayTimeline: (CalDate) -> Unit,
    onEventClick: (UnifiedEvent) -> Unit,
    onAddEventForSelectedDay: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val today = CalDate.today()
    val occurrencesByDate = occurrences.groupBy { it.occurrenceDate }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!hasCalendarPermission) {
            Surface(
                color = ext.elevatedCard,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onRequestCalendarPermission)
                    .testTag("grant_davx5_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = ext.accentRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "DAVx⁵ / Systemkalender verbinden",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Erlauben",
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.accentRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Month Title + Navigation Arrows
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = visibleMonth.monthNameFull(),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onShiftMonth(-1) },
                    modifier = Modifier.testTag("month_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Vorheriger Monat",
                        tint = ext.accentRed
                    )
                }
                IconButton(
                    onClick = { onShiftMonth(1) },
                    modifier = Modifier.testTag("month_next_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Nächster Monat",
                        tint = ext.accentRed
                    )
                }
            }
        }

        // Weekday Header Row (M D M D F S S)
        val weekdayLabels = if (firstDayMonday) {
            listOf("M", "D", "M", "D", "F", "S", "S")
        } else {
            listOf("S", "M", "D", "M", "D", "F", "S")
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showWeekNumbers) {
                Text(
                    text = "KW",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.tertiaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(26.dp)
                )
            }
            weekdayLabels.forEachIndexed { idx, label ->
                val isWeekend = if (firstDayMonday) idx >= 5 else (idx == 0 || idx == 6)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isWeekend) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

        // Calendar Grid
        val firstOfMonth = visibleMonth.startOfMonth()
        val daysInMonth = firstOfMonth.daysInMonth()
        val leadingEmpty = if (firstDayMonday) {
            firstOfMonth.dayOfWeekIso() - 1
        } else {
            val iso = firstOfMonth.dayOfWeekIso()
            if (iso == 7) 0 else iso
        }
        val totalCells = leadingEmpty + daysInMonth
        val weekCount = ((totalCells + 6) / 7).coerceAtLeast(5)
        val gridStartDate = firstOfMonth.plusDays(-leadingEmpty)

        // Calendar Grid with Horizontal Pager for smooth swiping between months
        val pagerState = androidx.compose.foundation.pager.rememberPagerState(
            initialPage = 1000,
            pageCount = { 2000 }
        )

        androidx.compose.runtime.LaunchedEffect(visibleMonth) {
            val targetPage = 1000 + (visibleMonth.year - CalDate.today().year) * 12 + (visibleMonth.month - CalDate.today().month)
            if (pagerState.currentPage != targetPage) {
                runCatching { pagerState.scrollToPage(targetPage) }
            }
        }

        androidx.compose.runtime.LaunchedEffect(pagerState.currentPage) {
            val diff = pagerState.currentPage - 1000
            val targetMonth = CalDate.today().startOfMonth().plusMonths(diff)
            if (targetMonth.year != visibleMonth.year || targetMonth.month != visibleMonth.month) {
                onShiftMonth((targetMonth.year * 12 + targetMonth.month) - (visibleMonth.year * 12 + visibleMonth.month))
            }
        }

        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!splitMode) Modifier.weight(1f) else Modifier)
        ) { page ->
            val diff = page - 1000
            val pageMonth = CalDate.today().startOfMonth().plusMonths(diff)
            val firstOfPageMonth = pageMonth.startOfMonth()
            val daysInPageMonth = firstOfPageMonth.daysInMonth()
            val pageLeadingEmpty = if (firstDayMonday) {
                firstOfPageMonth.dayOfWeekIso() - 1
            } else {
                val iso = firstOfPageMonth.dayOfWeekIso()
                if (iso == 7) 0 else iso
            }
            val pageTotalCells = pageLeadingEmpty + daysInPageMonth
            val pageWeekCount = ((pageTotalCells + 6) / 7).coerceAtLeast(5)
            val pageGridStartDate = firstOfPageMonth.plusDays(-pageLeadingEmpty)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
            ) {
                for (weekIdx in 0 until pageWeekCount) {
                    val weekFirstDate = pageGridStartDate.plusDays(weekIdx * 7)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!splitMode) Modifier.weight(1f) else Modifier)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (showWeekNumbers) {
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .padding(top = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = weekFirstDate.isoWeekNumber().toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.tertiaryText
                                )
                            }
                        }

                        for (col in 0 until 7) {
                            val cellDate = weekFirstDate.plusDays(col)
                            val isInCurrentMonth = cellDate.month == pageMonth.month && cellDate.year == pageMonth.year
                            val isToday = cellDate == today
                            val isSelected = cellDate == selectedDate
                            val dayEvents = occurrencesByDate[cellDate].orEmpty()

                            MonthDayCell(
                                date = cellDate,
                                isInCurrentMonth = isInCurrentMonth,
                                isToday = isToday,
                               isSelected = isSelected,
                                splitMode = splitMode,
                                dayOccurrences = dayEvents,
                                onClick = {
                                    if (isSelected) {
                                        onOpenDayTimeline(cellDate)
                                    } else {
                                        onSelectDate(cellDate)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ext.separator.copy(alpha = 0.6f))
                }
            }
        }

        // Split Mode: Apple Calendar Day Agenda List directly below the month grid
        if (splitMode) {
            val selectedDayEvents = occurrencesByDate[selectedDate].orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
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
                Text(
                    text = "Tagesansicht →",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.accentRed,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenDayTimeline(selectedDate) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("open_day_timeline_link")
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
                            imageVector = Icons.Rounded.EventNote,
                            contentDescription = null,
                            tint = ext.tertiaryText,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Keine Termine",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onAddEventForSelectedDay,
                            modifier = Modifier.testTag("empty_day_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Termin erstellen")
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
                    items(
                        items = selectedDayEvents,
                        key = { "${it.event.id}_${it.occurrenceDate.toIsoString()}" }
                    ) { occ ->
                        AgendaEventRow(
                            occurrence = occ,
                            onClick = { onEventClick(occ.event) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthDayCell(
    date: CalDate,
    isInCurrentMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    splitMode: Boolean,
    dayOccurrences: List<UnifiedOccurrence>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val circleColor = when {
        isToday -> ext.accentRed
        isSelected -> MaterialTheme.colorScheme.onBackground
        else -> Color.Transparent
    }
    val textColor = when {
        isToday -> Color.White
        isSelected -> MaterialTheme.colorScheme.background
        !isInCurrentMonth -> ext.tertiaryText
        else -> MaterialTheme.colorScheme.onBackground
    }

    Column(
        modifier = modifier
            .height(if (splitMode) 46.dp else 88.dp)
            .clickable(onClick = onClick)
            .padding(top = 4.dp, bottom = 2.dp, start = 2.dp, end = 2.dp)
            .testTag("month_day_${date.toIsoString()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(circleColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = date.day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }

        if (splitMode) {
            if (dayOccurrences.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dayOccurrences.take(3).forEach { occ ->
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(Color(occ.calendarColorHex), CircleShape)
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(2.dp))
            val visibleItems = if (dayOccurrences.size > 3) dayOccurrences.take(2) else dayOccurrences
            visibleItems.forEach { occ ->
                val color = Color(occ.calendarColorHex)
                Surface(
                    color = color.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp)
                ) {
                    Text(
                        text = occ.formatDisplayTitle(),
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }
            if (dayOccurrences.size > 3) {
                Text(
                    text = "+${dayOccurrences.size - 2}",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun AgendaEventRow(
    occurrence: UnifiedOccurrence,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val calColor = Color(occurrence.calendarColorHex)
    val startTime = CalTime.fromEpochMillis(occurrence.startMillis).format24h()
    val endTime = CalTime.fromEpochMillis(occurrence.endMillis).format24h()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("agenda_event_${occurrence.event.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(38.dp)
                .background(calColor, RoundedCornerShape(2.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = occurrence.formatDisplayTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (RecurrenceFrequency.fromRRule(occurrence.event.recurrenceRule) != RecurrenceFrequency.NONE) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Wiederkehrend",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (occurrence.event.location.isNotBlank()) {
                Text(
                    text = occurrence.event.location,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (occurrence.event.isAllDay) {
                Text(
                    text = "Ganztägig",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = startTime,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = endTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.tertiaryText
                )
            }
        }
    }
    HorizontalDivider(
        thickness = 0.5.dp,
        color = ext.separator.copy(alpha = 0.5f),
        modifier = Modifier.padding(start = 32.dp)
    )
}
