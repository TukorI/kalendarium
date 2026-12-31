package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.ui.zIndex
import com.example.R
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.ui.components.KalendariumMotion
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalKalenderColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val HOUR_HEIGHT: Dp = 64.dp
private const val DAY_PAGER_ORIGIN = 5000
private const val DAY_PAGER_COUNT = 10000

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
        val rawEndMin = ((e - dayStartMillis) / 60_000L).toInt().coerceIn(minOf(startMin + 15, 24 * 60), 24 * 60)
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
    onEventClick: (UnifiedOccurrence) -> Unit,
    onEmptyHourClick: (Int) -> Unit,
    onRescheduleEvent: (UnifiedEvent, Long, Long) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val haptics = LocalHapticFeedback.current
    val en = CalDate.isEnglishLocale()
    val today = CalDate.today()
    var pendingSeriesMove by remember { mutableStateOf<Triple<UnifiedEvent, Long, Long>?>(null) }
    val anchorDate = remember { today }
    val weekStart = selectedDate.startOfWeek(firstDayMonday)
    val weekDays = (0 until 7).map { weekStart.plusDays(it) }
    val weekdayInitials = CalDate.weekdaysInitialLocalized()

    val occurrencesByDate = remember(occurrences) {
        occurrences.groupBy { it.occurrenceDate }
    }
    val allDayEvents = remember(occurrencesByDate, selectedDate) {
        occurrencesByDate[selectedDate].orEmpty().filter { it.event.isAllDay }
    }

    val nowTime by produceState(initialValue = CalTime.fromEpochMillis(System.currentTimeMillis())) {
        while (true) {
            value = CalTime.fromEpochMillis(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    val targetPage = (DAY_PAGER_ORIGIN + anchorDate.daysUntil(selectedDate))
        .coerceIn(0, DAY_PAGER_COUNT - 1)
    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { DAY_PAGER_COUNT }
    )
    val currentSelectedDate by rememberUpdatedState(selectedDate)
    val currentOnSelectDate by rememberUpdatedState(onSelectDate)
    val currentOnRescheduleEvent by rememberUpdatedState(onRescheduleEvent)
    val lastSyncedPage = remember { mutableIntStateOf(targetPage) }

    LaunchedEffect(targetPage) {
        if (targetPage == lastSyncedPage.intValue) return@LaunchedEffect
        lastSyncedPage.intValue = targetPage
        if (pagerState.currentPage != targetPage) {
            val distance = abs(pagerState.currentPage - targetPage)
            runCatching {
                if (distance <= 7) {
                    pagerState.animateScrollToPage(
                        page = targetPage,
                        animationSpec = KalendariumMotion.gentleSpring()
                    )
                } else {
                    pagerState.scrollToPage(targetPage)
                }
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow {
            if (!pagerState.isScrollInProgress) pagerState.settledPage else null
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { settled ->
                lastSyncedPage.intValue = settled
                val targetDate = anchorDate.plusDays(settled - DAY_PAGER_ORIGIN)
                if (targetDate != currentSelectedDate) {
                    currentOnSelectDate(targetDate)
                }
            }
    }

    val density = LocalDensity.current
    val hourHeightPx = remember(density) { with(density) { HOUR_HEIGHT.toPx() } }
    val defaultScrollPx = remember(density, today, selectedDate) {
        val targetHour = if (selectedDate == today) {
            (nowTime.hour - 1).coerceIn(6, 17)
        } else {
            7
        }
        with(density) { (targetHour * HOUR_HEIGHT).roundToPx() }
    }
    val sharedScrollPx = remember { mutableIntStateOf(defaultScrollPx) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Week Strip Header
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
                    contentDescription = stringResource(R.string.cd_prev_week),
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
                    val dayInitial = weekdayInitials[day.dayOfWeekIso() - 1]
                    val circleScale by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0.72f,
                        animationSpec = KalendariumMotion.tactileSpring(),
                        label = "week_strip_scale"
                    )
                    val circleBg by animateColorAsState(
                        targetValue = when {
                            isToday && isSelected -> ext.accentRed
                            isSelected -> MaterialTheme.colorScheme.onBackground
                            else -> Color.Transparent
                        },
                        animationSpec = tween(KalendariumMotion.FAST_MS),
                        label = "week_strip_bg"
                    )
                    val dayTextColor by animateColorAsState(
                        targetValue = when {
                            isToday && isSelected -> Color.White
                            isSelected -> MaterialTheme.colorScheme.background
                            isToday -> ext.accentRed
                            else -> MaterialTheme.colorScheme.onBackground
                        },
                        animationSpec = tween(KalendariumMotion.FAST_MS),
                        label = "week_strip_text"
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDate(day)
                            }
                            .padding(horizontal = 2.dp, vertical = 4.dp)
                            .testTag("week_strip_day_${day.toIsoString()}")
                    ) {
                        Text(
                            text = dayInitial,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier.size(30.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .graphicsLayer {
                                        scaleX = circleScale
                                        scaleY = circleScale
                                    }
                                    .background(circleBg, CircleShape)
                            )
                            Text(
                                text = day.day.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                color = dayTextColor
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
                    contentDescription = stringResource(R.string.cd_next_week),
                    tint = ext.accentRed
                )
            }
        }

        // Full Date Banner with directional slide
        AnimatedContent(
            targetState = selectedDate,
            transitionSpec = {
                val dir = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(
                    animationSpec = KalendariumMotion.snappySpring(),
                    initialOffsetX = { dir * (it / 5) }
                ) + fadeIn(tween(KalendariumMotion.FAST_MS))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(120),
                        targetOffsetX = { -dir * (it / 5) }
                    ) + fadeOut(tween(100)))
            },
            label = "day_date_banner"
        ) { activeDate ->
            Text(
                text = activeDate.formatGermanFull(),
                style = MaterialTheme.typography.titleMedium,
                color = if (activeDate == today) ext.accentRed else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

        // All-day sticky strip with smooth expand/collapse
        AnimatedVisibility(
            visible = allDayEvents.isNotEmpty(),
            enter = expandVertically(KalendariumMotion.gentleSpring()) + fadeIn(tween(180)),
            exit = shrinkVertically(KalendariumMotion.gentleSpring()) + fadeOut(tween(140))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.elevatedCard.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.all_day),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(56.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        allDayEvents.forEachIndexed { idx, occ ->
                            key("${occ.event.id}_${occ.startMillis}_$idx") {
                                val color = Color(occ.calendarColorHex)
                                val interaction = remember { MutableInteractionSource() }
                                Surface(
                                    color = color.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(interaction, pressedScale = 0.98f)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = ripple(),
                                            onClick = { onEventClick(occ) }
                                        )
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
                }
                HorizontalDivider(thickness = 0.5.dp, color = ext.separator)
            }
        }

        // Swipeable 24-Hour Timeline Pager
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            val pageDate = anchorDate.plusDays(page - DAY_PAGER_ORIGIN)
            val pageTimedEvents = remember(occurrencesByDate, pageDate) {
                occurrencesByDate[pageDate].orEmpty().filter { !it.event.isAllDay }
            }
            val timedLayouts = remember(pageDate, pageTimedEvents) {
                layoutDayTimedOccurrences(pageDate, pageTimedEvents)
            }
            val pageScrollState = rememberScrollState(initial = sharedScrollPx.intValue)

            LaunchedEffect(pageScrollState, pagerState.settledPage) {
                if (pagerState.settledPage == page) {
                    snapshotFlow { pageScrollState.value }
                        .collect { pos -> sharedScrollPx.intValue = pos }
                }
            }

            LaunchedEffect(sharedScrollPx.intValue, pagerState.settledPage) {
                if (pagerState.settledPage != page && !pageScrollState.isScrollInProgress) {
                    pageScrollState.scrollTo(sharedScrollPx.intValue)
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(pageScrollState)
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
                                text = String.format(Locale.US, "%02d:00", hour),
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

                    // Timed Event Blocks with Long-Press & Vertical Drag Reschedule (15-min snap)
                    timedLayouts.forEachIndexed { idx, block ->
                        val occ = block.occurrence
                        key("${occ.event.id}_${occ.startMillis}_${block.startMinutes}_$idx") {
                            val colGap = 3.dp
                            val colWidth = (timelineTotalWidth - colGap * (block.columnCount - 1)) / block.columnCount
                            val xOffset = timelineLeftMargin + block.columnIndex * (colWidth + colGap)
                            val blockHeight = ((block.durationMinutes / 60f) * HOUR_HEIGHT).coerceAtLeast(28.dp)
                            val color = Color(occ.calendarColorHex)
                            val interaction = remember { MutableInteractionSource() }
                            val dayStartMillis = occ.occurrenceDate.toEpochMillis(0, 0)
                            val isSingleDayEvent = CalDate.fromEpochMillis(occ.event.startMillis) ==
                                CalDate.fromEpochMillis((occ.event.endMillis - 1L).coerceAtLeast(occ.event.startMillis))
                            val startsOnThisDay = occ.startMillis >= dayStartMillis
                            val canDrag = !occ.event.isReadOnly && isSingleDayEvent && startsOnThisDay

                            var isDragging by remember { mutableStateOf(false) }
                            var rawDragPx by remember { mutableFloatStateOf(0f) }
                            var snappedDeltaMinutes by remember { mutableIntStateOf(0) }

                            val effectiveStartMin = (block.startMinutes + snappedDeltaMinutes)
                                .coerceIn(0, (24 * 60 - 15).coerceAtLeast(0))
                            val topOffset = (effectiveStartMin / 60f) * HOUR_HEIGHT + 8.dp

                            val durationMs = (occ.endMillis - occ.startMillis).coerceAtLeast(15 * 60_000L)
                            val previewStartMillis = if (isDragging) {
                                occ.occurrenceDate.toEpochMillis(effectiveStartMin / 60, effectiveStartMin % 60)
                            } else {
                                occ.startMillis
                            }
                            val previewEndMillis = if (isDragging) {
                                previewStartMillis + durationMs
                            } else {
                                occ.endMillis
                            }
                            val startTime = CalTime.fromEpochMillis(previewStartMillis)
                            val endTime = CalTime.fromEpochMillis(previewEndMillis)

                            Box(
                                modifier = Modifier
                                    .zIndex(if (isDragging) 20f else 1f)
                                    .offset(x = xOffset, y = topOffset)
                                    .width(colWidth)
                            ) {
                                // Floating live time pill above the block while dragging
                                if (isDragging) {
                                    Surface(
                                        color = ext.accentRed,
                                        shape = RoundedCornerShape(999.dp),
                                        shadowElevation = 4.dp,
                                        modifier = Modifier
                                            .offset(y = (-24).dp)
                                            .align(Alignment.TopStart)
                                    ) {
                                        Text(
                                            text = "${startTime.format24h()} – ${endTime.format24h()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Surface(
                                    color = color.copy(alpha = if (isDragging) 0.36f else 0.22f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = if (isDragging) BorderStroke(1.5.dp, ext.accentRed) else null,
                                    shadowElevation = if (isDragging) 6.dp else 0.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(blockHeight)
                                        .pressScale(interaction, pressedScale = 0.97f)
                                        .then(
                                            if (canDrag) {
                                                Modifier.pointerInput(occ.event.id, occ.startMillis, hourHeightPx) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            isDragging = true
                                                            rawDragPx = 0f
                                                            snappedDeltaMinutes = 0
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            rawDragPx += dragAmount.y
                                                            val rawMins = (rawDragPx / hourHeightPx) * 60f
                                                            val nextSnap = (rawMins / 15f).roundToInt() * 15
                                                            if (nextSnap != snappedDeltaMinutes) {
                                                                snappedDeltaMinutes = nextSnap
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        },
                                                        onDragEnd = {
                                                            val finalStartMin = (block.startMinutes + snappedDeltaMinutes)
                                                                .coerceIn(0, 24 * 60 - 15)
                                                            val finalDelta = finalStartMin - block.startMinutes
                                                            isDragging = false
                                                            rawDragPx = 0f
                                                            snappedDeltaMinutes = 0
                                                            if (finalDelta != 0) {
                                                                val durationMs = (occ.event.endMillis - occ.event.startMillis)
                                                                    .coerceAtLeast(15 * 60_000L)
                                                                val baseDate = CalDate.fromEpochMillis(occ.event.startMillis)
                                                                val newStart = baseDate.toEpochMillis(
                                                                    finalStartMin / 60,
                                                                    finalStartMin % 60
                                                                )
                                                                val newEnd = newStart + durationMs
                                                                if (occ.event.recurrenceRule.isNotBlank()) {
                                                                    pendingSeriesMove = Triple(occ.event, newStart, newEnd)
                                                                } else {
                                                                    currentOnRescheduleEvent(occ.event, newStart, newEnd)
                                                                }
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            isDragging = false
                                                            rawDragPx = 0f
                                                            snappedDeltaMinutes = 0
                                                        }
                                                    )
                                                }
                                            } else Modifier
                                        )
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = ripple(),
                                            onClick = { onEventClick(occ) }
                                        )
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
                        }
                    }

                    // Current Time Red Indicator Line with gentle pulsing halo (if viewing Today)
                    if (pageDate == today) {
                        val pulseTransition = rememberInfiniteTransition(label = "now_dot_pulse")
                        val haloAlpha by pulseTransition.animateFloat(
                            initialValue = 0.42f,
                            targetValue = 0.08f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1600),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "halo_alpha"
                        )
                        val haloScale by pulseTransition.animateFloat(
                            initialValue = 1.0f,
                            targetValue = 1.65f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1600),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "halo_scale"
                        )
                        val nowMinutes = nowTime.hour * 60 + nowTime.minute
                        val nowOffset = (nowMinutes / 60f) * HOUR_HEIGHT + 8.dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = nowOffset - 6.dp)
                                .padding(start = timelineLeftMargin - 7.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .graphicsLayer {
                                            scaleX = haloScale
                                            scaleY = haloScale
                                            alpha = haloAlpha
                                        }
                                        .background(ext.accentRed, CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .background(ext.accentRed, CircleShape)
                                )
                            }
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

    pendingSeriesMove?.let { (ev, newStart, newEnd) ->
        val newTime = CalTime.fromEpochMillis(newStart).format24h()
        AlertDialog(
            onDismissRequest = { pendingSeriesMove = null },
            title = {
                Text(if (en) "Move recurring series?" else "Terminserie verschieben?")
            },
            text = {
                Text(
                    if (en) {
                        "Moving \"${ev.title}\" to $newTime will update all occurrences in this series."
                    } else {
                        "Das Verschieben von „${ev.title}“ auf $newTime Uhr gilt für alle Termine dieser Serie."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSeriesMove = null
                        currentOnRescheduleEvent(ev, newStart, newEnd)
                    }
                ) {
                    Text(
                        text = if (en) "Move series" else "Serie verschieben",
                        color = ext.accentRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSeriesMove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
