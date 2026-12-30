package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.ui.theme.LocalKalenderColors
import java.util.Locale

private val HOUR_HEIGHT: Dp = 64.dp

data class TimedBlockLayout(
    val occurrence: UnifiedOccurrence,
    val startMinutes: Int,
    val durationMinutes: Int,
    val columnIndex: Int,
    val columnCount: Int
)

fun layoutDayTimedOccurrences(
    selectedDate: CalDate,
    timedOccurrences: List<UnifiedOccurrence>
): List<TimedBlockLayout> {
    if (timedOccurrences.isEmpty()) return emptyList()
    val dayStartMillis = selectedDate.toEpochMillis(0, 0)
    val dayEndMillis = selectedDate.plusDays(1).toEpochMillis(0, 0)

    data class Clamped(
        val occ: UnifiedOccurrence,
        val startMin: Int,
        val endMin: Int
    )

    val clamped = timedOccurrences.mapNotNull { occ ->
        val s = occ.startMillis.coerceAtLeast(dayStartMillis)
        val e = occ.endMillis.coerceAtMost(dayEndMillis)
        if (e <= dayStartMillis || s >= dayEndMillis) return@mapNotNull null
        val startMin = ((s - dayStartMillis) / 60_000L).toInt().coerceIn(0, 24 * 60 - 1)
        val rawEndMin = ((e - dayStartMillis) / 60_000L).toInt().coerceIn(startMin + 15, 24 * 60)
        Clamped(occ, startMin, rawEndMin)
    }.sortedWith(compareBy<Clamped> { it.startMin }.thenByDescending { it.endMin })

    // Greedy overlap grouping + column assignment
    val groups = mutableListOf<MutableList<Clamped>>()
    var currentGroup = mutableListOf<Clamped>()
    var groupMaxEnd = -1
    for (item in clamped) {
        if (currentGroup.isEmpty() || item.startMin < groupMaxEnd) {
            currentGroup.add(item)
            groupMaxEnd = maxOf(groupMaxEnd, item.endMin)
        } else {
            groups.add(currentGroup)
            currentGroup = mutableListOf(item)
            groupMaxEnd = item.endMin
        }
    }
    if (currentGroup.isNotEmpty()) groups.add(currentGroup)

    val layouts = mutableListOf<TimedBlockLayout>()
    for (group in groups) {
        val colEnds = mutableListOf<Int>()
        val placed = mutableListOf<Pair<Clamped, Int>>()
        for (item in group) {
            var assignedCol = colEnds.indexOfFirst { it <= item.startMin }
            if (assignedCol == -1) {
                assignedCol = colEnds.size
                colEnds.add(item.endMin)
            } else {
                colEnds[assignedCol] = item.endMin
            }
            placed.add(item to assignedCol)
        }
        val totalCols = colEnds.size.coerceAtLeast(1)
        for ((item, colIdx) in placed) {
            layouts.add(
                TimedBlockLayout(
                    occurrence = item.occ,
                    startMinutes = item.startMin,
                    durationMinutes = (item.endMin - item.startMin).coerceAtLeast(25),
                    columnIndex = colIdx,
                    columnCount = totalCols
                )
            )
        }
    }
    return layouts
}

@Composable
fun DayTimelineScreen(
    selectedDate: CalDate,
    firstDayMonday: Boolean,
    occurrences: List<UnifiedOccurrence>,
    onSelectDate: (CalDate) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onEventClick: (UnifiedEvent) -> Unit,
    onEmptyHourClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val today = CalDate.today()
    val weekStart = selectedDate.startOfWeek(firstDayMonday)
    val weekDays = (0 until 7).map { weekStart.plusDays(it) }

    val dayOccurrences = remember(occurrences, selectedDate) {
        occurrences.filter { it.occurrenceDate == selectedDate }
    }
    val allDayEvents = remember(dayOccurrences) {
        dayOccurrences.filter { it.event.isAllDay }
    }
    val timedEvents = remember(dayOccurrences) {
        dayOccurrences.filter { !it.event.isAllDay }
    }
    val timedLayouts = remember(selectedDate, timedEvents) {
        layoutDayTimedOccurrences(selectedDate, timedEvents)
    }
    val nowTime by produceState(initialValue = CalTime.fromEpochMillis(System.currentTimeMillis())) {
        while (true) {
            value = CalTime.fromEpochMillis(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    val scrollState = rememberScrollState()
    val initialScrollPx = with(LocalDensity.current) { (7 * HOUR_HEIGHT).roundToPx() }
    LaunchedEffect(Unit) {
        scrollState.scrollTo(initialScrollPx)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Week Strip Header (Apple Calendar style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onShiftWeek(-7) },
                modifier = Modifier.testTag("week_prev_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Vorherige Woche",
                    tint = ext.accentRed
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                weekDays.forEach { day ->
                    val isToday = day == today
                    val isSelected = day == selectedDate
                    val dayInitial = CalDate.GERMAN_WEEKDAYS_INITIAL[day.dayOfWeekIso() - 1]
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectDate(day) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("week_strip_day_${day.toIsoString()}")
                    ) {
                        Text(
                            text = dayInitial,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(
                                    color = when {
                                        isToday && isSelected -> ext.accentRed
                                        isSelected -> MaterialTheme.colorScheme.onBackground
                                        else -> Color.Transparent
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day.day.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isToday && isSelected -> Color.White
                                    isSelected -> MaterialTheme.colorScheme.background
                                    isToday -> ext.accentRed
                                    else -> MaterialTheme.colorScheme.onBackground
                                }
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = { onShiftWeek(7) },
                modifier = Modifier.testTag("week_next_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Nächste Woche",
                    tint = ext.accentRed
                )
            }
        }

        // Full German Date Banner
        Text(
            text = selectedDate.formatGermanFull(),
            style = MaterialTheme.typography.titleMedium,
            color = if (selectedDate == today) ext.accentRed else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

        // All-day sticky strip
        if (allDayEvents.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.elevatedCard.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ganztägig",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(56.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    allDayEvents.forEach { occ ->
                        val color = Color(occ.calendarColorHex)
                        Surface(
                            color = color.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEventClick(occ.event) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(14.dp)
                                        .background(color, RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = occ.formatDisplayTitle(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = color,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)
        }

        // 24-Hour Timeline
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
        ) {
            val totalHeight = 24 * HOUR_HEIGHT
            val timelineLeftMargin = 58.dp
            val timelineTotalWidth = (maxWidth - timelineLeftMargin - 8.dp).coerceAtLeast(100.dp)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight)
            ) {
                // Hour Grid Lines + Labels
                for (hour in 0 until 24) {
                    val yOffset = hour * HOUR_HEIGHT
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = yOffset)
                            .height(HOUR_HEIGHT)
                            .clickable { onEmptyHourClick(hour) },
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = String.format(Locale.GERMANY, "%02d:00", hour),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .width(timelineLeftMargin)
                                .padding(start = 10.dp, top = 2.dp)
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = ext.separator.copy(alpha = 0.7f),
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 8.dp, end = 8.dp)
                        )
                    }
                }

                // Timed Event Blocks (with overlap columns + multi-day clamping)
                timedLayouts.forEach { block ->
                    val occ = block.occurrence
                    val colGap = 3.dp
                    val colWidth = (timelineTotalWidth - colGap * (block.columnCount - 1)) / block.columnCount
                    val xOffset = timelineLeftMargin + block.columnIndex * (colWidth + colGap)
                    val topOffset = (block.startMinutes / 60f) * HOUR_HEIGHT + 8.dp
                    val blockHeight = ((block.durationMinutes / 60f) * HOUR_HEIGHT).coerceAtLeast(28.dp)
                    val color = Color(occ.calendarColorHex)
                    val startTime = CalTime.fromEpochMillis(occ.startMillis)
                    val endTime = CalTime.fromEpochMillis(occ.endMillis)

                    Surface(
                        color = color.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .offset(x = xOffset, y = topOffset)
                            .width(colWidth)
                            .height(blockHeight)
                            .clickable { onEventClick(occ.event) }
                            .testTag("timeline_event_${occ.event.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(blockHeight)
                                    .background(color)
                            )
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .weight(1f)
                            ) {
                                Text(
                                    text = occ.formatDisplayTitle(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = color,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (block.durationMinutes >= 40) {
                                    val sub = buildString {
                                        append("${startTime.format24h()} – ${endTime.format24h()}")
                                        if (occ.event.location.isNotBlank()) {
                                            append(" · ${occ.event.location}")
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Current Time Red Indicator Line (if viewing Today)
                if (selectedDate == today) {
                    val nowMinutes = nowTime.hour * 60 + nowTime.minute
                    val nowOffset = (nowMinutes / 60f) * HOUR_HEIGHT + 8.dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(x = timelineLeftMargin - 5.dp, y = nowOffset - 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(ext.accentRed, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(1.5.dp)
                                .background(ext.accentRed)
                        )
                    }
                }
            }
        }
    }
}
