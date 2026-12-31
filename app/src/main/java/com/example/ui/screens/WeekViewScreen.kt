package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.sp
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

private val WEEK_HOUR_HEIGHT: Dp = 54.dp
private const val WEEK_PAGER_ORIGIN = 1000
private const val WEEK_PAGER_COUNT = 2000

internal data class WeekDragResult(
    val targetDayIndex: Int,
    val targetStartMinutes: Int
)

internal fun computeWeekDragTarget(
    originDayIndex: Int,
    originStartMinutes: Int,
    dragDeltaX: Float,
    dragDeltaY: Float,
    colWidthPx: Float,
    hourHeightPx: Float,
    allowDayShift: Boolean = true
): WeekDragResult {
    val safeCol = colWidthPx.coerceAtLeast(1f)
    val safeHour = hourHeightPx.coerceAtLeast(1f)
    val dayDelta = if (allowDayShift) (dragDeltaX / safeCol).roundToInt() else 0
    val targetDayIndex = (originDayIndex + dayDelta).coerceIn(0, 6)
    val rawMinutes = (dragDeltaY / safeHour) * 60f
    val snappedMinutesDelta = (rawMinutes / 15f).roundToInt() * 15
    val targetStartMinutes = (originStartMinutes + snappedMinutesDelta).coerceIn(0, 24 * 60 - 15)
    return WeekDragResult(
        targetDayIndex = targetDayIndex,
        targetStartMinutes = targetStartMinutes
    )
}

private data class WeekActiveDrag(
    val occurrence: UnifiedOccurrence,
    val originDayIndex: Int,
    val originStartMinutes: Int,
    val durationMinutes: Int,
    val targetDayIndex: Int,
    val targetStartMinutes: Int,
    val rawDeltaX: Float,
    val rawDeltaY: Float,
    val allowDayShift: Boolean
)

@Composable
fun WeekViewScreen(
    selectedDate: CalDate,
    firstDayMonday: Boolean,
    showWeekNumbers: Boolean,
    occurrences: List<UnifiedOccurrence>,
    onSelectDate: (CalDate) -> Unit,
    onOpenDayTimeline: (CalDate) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onEventClick: (UnifiedOccurrence) -> Unit,
    onEmptyCellClick: (CalDate, Int) -> Unit,
    onRescheduleEvent: (UnifiedEvent, Long, Long) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val haptics = LocalHapticFeedback.current
    val en = CalDate.isEnglishLocale()
    val today = CalDate.today()
    val anchorWeekStart = remember(firstDayMonday) { today.startOfWeek(firstDayMonday) }
    val selectedWeekStart = selectedDate.startOfWeek(firstDayMonday)

    val occurrencesByDate = remember(occurrences) {
        occurrences.groupBy { it.occurrenceDate }
    }

    val nowTime by produceState(initialValue = CalTime.fromEpochMillis(System.currentTimeMillis())) {
        while (true) {
            value = CalTime.fromEpochMillis(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    val weekDelta = anchorWeekStart.daysUntil(selectedWeekStart) / 7
    val targetPage = (WEEK_PAGER_ORIGIN + weekDelta).coerceIn(0, WEEK_PAGER_COUNT - 1)
    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { WEEK_PAGER_COUNT }
    )
    val currentSelectedWeekStart by rememberUpdatedState(selectedWeekStart)
    val currentAnchorWeekStart by rememberUpdatedState(anchorWeekStart)
    val currentOnSelectDate by rememberUpdatedState(onSelectDate)
    val currentOnRescheduleEvent by rememberUpdatedState(onRescheduleEvent)
    val lastSyncedPage = remember { mutableIntStateOf(targetPage) }

    var isAnyDragActive by remember { mutableStateOf(false) }
    var pendingSeriesMove by remember { mutableStateOf<Triple<UnifiedEvent, Long, Long>?>(null) }

    LaunchedEffect(targetPage) {
        if (targetPage == lastSyncedPage.intValue) return@LaunchedEffect
        lastSyncedPage.intValue = targetPage
        if (pagerState.currentPage != targetPage) {
            val dist = abs(pagerState.currentPage - targetPage)
            runCatching {
                if (dist <= 4) {
                    pagerState.animateScrollToPage(targetPage, animationSpec = KalendariumMotion.gentleSpring())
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
                val pageWeekStart = currentAnchorWeekStart.plusDays((settled - WEEK_PAGER_ORIGIN) * 7)
                if (pageWeekStart != currentSelectedWeekStart) {
                    val todayInWeek = today >= pageWeekStart && today <= pageWeekStart.plusDays(6)
                    currentOnSelectDate(if (todayInWeek) today else pageWeekStart)
                }
            }
    }

    val density = LocalDensity.current
    val hourHeightPx = remember(density) { with(density) { WEEK_HOUR_HEIGHT.toPx() } }
    val defaultScrollPx = remember(density) {
        val targetHour = (nowTime.hour - 1).coerceIn(6, 16)
        with(density) { (targetHour * WEEK_HOUR_HEIGHT).roundToPx() }
    }
    val sharedScrollPx = remember { mutableIntStateOf(defaultScrollPx) }
    val timeGutterWidth = 44.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Week range header bar
        val weekEnd = selectedWeekStart.plusDays(6)
        val headerRangeText = when {
            selectedWeekStart.month == weekEnd.month ->
                "${selectedWeekStart.monthNameFull()} ${selectedWeekStart.year}"
            selectedWeekStart.year == weekEnd.year ->
                "${selectedWeekStart.monthNameShort()} – ${weekEnd.monthNameShort()} ${weekEnd.year}"
            else ->
                "${selectedWeekStart.monthNameShort()} ${selectedWeekStart.year} – ${weekEnd.monthNameShort()} ${weekEnd.year}"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = headerRangeText,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp)
                )
                if (showWeekNumbers) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = ext.accentRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        val kwRef = if (firstDayMonday) selectedWeekStart else selectedWeekStart.plusDays(1)
                        Text(
                            text = "${CalDate.weekPrefixLocalized()} ${kwRef.isoWeekNumber()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.accentRed,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onShiftWeek(-7) },
                    modifier = Modifier.testTag("week_grid_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_prev_week),
                        tint = ext.accentRed
                    )
                }
                IconButton(
                    onClick = { onShiftWeek(7) },
                    modifier = Modifier.testTag("week_grid_next_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_week),
                        tint = ext.accentRed
                    )
                }
            }
        }

        // Swipeable 7-day pages (horizontal swipe locked while dragging an event)
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isAnyDragActive,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            val pageWeekStart = anchorWeekStart.plusDays((page - WEEK_PAGER_ORIGIN) * 7)
            val weekDays = remember(pageWeekStart) { (0 until 7).map { pageWeekStart.plusDays(it) } }
            val anyAllDay = remember(occurrencesByDate, weekDays) {
                weekDays.any { day -> occurrencesByDate[day].orEmpty().any { it.event.isAllDay } }
            }
            val pageScrollState = rememberScrollState(initial = sharedScrollPx.intValue)
            var activeDrag by remember(pageWeekStart) { mutableStateOf<WeekActiveDrag?>(null) }

            LaunchedEffect(activeDrag != null) {
                if (activeDrag != null) {
                    isAnyDragActive = true
                } else if (pagerState.currentPage == page) {
                    isAnyDragActive = false
                }
            }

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

            Column(modifier = Modifier.fillMaxSize()) {
                // 7-day column header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(timeGutterWidth))
                    weekDays.forEachIndexed { dayIdx, day ->
                        val isToday = day == today
                        val isSelected = day == selectedDate
                        val isDragTargetDay = activeDrag?.targetDayIndex == dayIdx
                        val bgColor by animateColorAsState(
                            targetValue = when {
                                isDragTargetDay -> ext.accentRed
                                isToday -> ext.accentRed
                                isSelected -> MaterialTheme.colorScheme.onBackground
                                else -> Color.Transparent
                            },
                            animationSpec = tween(KalendariumMotion.FAST_MS),
                            label = "week_day_hdr_bg"
                        )
                        val textColor by animateColorAsState(
                            targetValue = when {
                                isDragTargetDay || isToday -> Color.White
                                isSelected -> MaterialTheme.colorScheme.background
                                else -> MaterialTheme.colorScheme.onBackground
                            },
                            animationSpec = tween(KalendariumMotion.FAST_MS),
                            label = "week_day_hdr_txt"
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenDayTimeline(day)
                                }
                                .padding(vertical = 2.dp)
                                .testTag("week_col_header_${day.toIsoString()}")
                        ) {
                            Text(
                                text = day.weekdayShort().take(2),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday || isDragTargetDay) ext.accentRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isToday || isDragTargetDay) FontWeight.Bold else FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .background(bgColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = day.day.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = textColor,
                                    fontWeight = if (isToday || isSelected || isDragTargetDay) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

                // All-day strip across 7 columns
                AnimatedVisibility(
                    visible = anyAllDay,
                    enter = expandVertically(KalendariumMotion.gentleSpring()) + fadeIn(tween(180)),
                    exit = shrinkVertically(KalendariumMotion.gentleSpring()) + fadeOut(tween(140))
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ext.elevatedCard.copy(alpha = 0.55f))
                                .padding(end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = stringResource(R.string.all_day).take(4),
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .width(timeGutterWidth)
                                    .padding(start = 6.dp, top = 3.dp)
                            )
                            weekDays.forEach { day ->
                                val dayAllDay = occurrencesByDate[day].orEmpty().filter { it.event.isAllDay }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 1.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    dayAllDay.take(2).forEach { occ ->
                                        val color = Color(occ.calendarColorHex)
                                        Surface(
                                            color = color.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(4.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onEventClick(occ) }
                                        ) {
                                            Text(
                                                text = occ.formatDisplayTitle(),
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                color = color,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (dayAllDay.size > 2) {
                                        Text(
                                            text = "+${dayAllDay.size - 2}",
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ext.separator)
                    }
                }

                // Scrollable 24-hour 7-column grid (vertical scroll locked while dragging an event)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(pageScrollState, enabled = activeDrag == null)
                ) {
                    val containerMaxWidth = maxWidth
                    val totalHeight = 24 * WEEK_HOUR_HEIGHT
                    val gridWidth = (containerMaxWidth - timeGutterWidth - 4.dp).coerceAtLeast(140.dp)
                    val colWidth = gridWidth / 7f
                    val colWidthPx = with(density) { colWidth.toPx() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(totalHeight)
                    ) {
                        // Hour labels + horizontal lines
                        for (hour in 0 until 24) {
                            val yOffset = hour * WEEK_HOUR_HEIGHT
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = yOffset)
                                    .height(WEEK_HOUR_HEIGHT),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%02d:00", hour),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .width(timeGutterWidth)
                                        .padding(start = 6.dp, top = 2.dp)
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = ext.separator.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 7.dp, end = 4.dp)
                                )
                            }
                        }

                        // Vertical day columns with clickable empty hour slots + event blocks
                        weekDays.forEachIndexed { dayIdx, day ->
                            val colX = timeGutterWidth + colWidth * dayIdx
                            val isTodayCol = day == today
                            val isDragTargetCol = activeDrag?.targetDayIndex == dayIdx
                            val dayTimed = remember(occurrencesByDate, day) {
                                occurrencesByDate[day].orEmpty().filter { !it.event.isAllDay }
                            }
                            val layouts = remember(day, dayTimed) {
                                layoutDayTimedOccurrences(day, dayTimed)
                            }

                            Box(
                                modifier = Modifier
                                    .offset(x = colX)
                                    .width(colWidth)
                                    .fillMaxHeight()
                                    .background(
                                        when {
                                            isDragTargetCol -> ext.accentRed.copy(alpha = 0.09f)
                                            isTodayCol -> ext.accentRed.copy(alpha = 0.035f)
                                            else -> Color.Transparent
                                        }
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(0.5.dp)
                                        .fillMaxHeight()
                                        .background(ext.separator.copy(alpha = 0.5f))
                                )

                                // Hour click slots
                                for (hour in 0 until 24) {
                                    Box(
                                        modifier = Modifier
                                            .offset(y = hour * WEEK_HOUR_HEIGHT)
                                            .fillMaxWidth()
                                            .height(WEEK_HOUR_HEIGHT)
                                            .clickable { onEmptyCellClick(day, hour) }
                                    )
                                }

                                // Timed event blocks in this column
                                layouts.forEachIndexed { idx, block ->
                                    val occ = block.occurrence
                                    key("${occ.event.id}_${day.toIsoString()}_${block.startMinutes}_$idx") {
                                        val innerGap = 1.dp
                                        val itemWidth = ((colWidth - 2.dp) - innerGap * (block.columnCount - 1)) / block.columnCount
                                        val itemX = 1.dp + block.columnIndex * (itemWidth + innerGap)
                                        val topOffset = (block.startMinutes / 60f) * WEEK_HOUR_HEIGHT + 7.dp
                                        val blockHeight = ((block.durationMinutes / 60f) * WEEK_HOUR_HEIGHT).coerceAtLeast(22.dp)
                                        val color = Color(occ.calendarColorHex)
                                        val interaction = remember { MutableInteractionSource() }

                                        val dayStartMillis = day.toEpochMillis(0, 0)
                                        val isSingleDayEvent = CalDate.fromEpochMillis(occ.event.startMillis) ==
                                            CalDate.fromEpochMillis((occ.event.endMillis - 1L).coerceAtLeast(occ.event.startMillis))
                                        val startsOnThisDay = occ.startMillis >= dayStartMillis
                                        val canDrag = !occ.event.isReadOnly && isSingleDayEvent && startsOnThisDay
                                        val allowDayShift = !occ.event.recurrenceRule.contains("BYDAY=", ignoreCase = true)
                                        val isBeingDragged = activeDrag?.let {
                                            it.occurrence.event.id == occ.event.id &&
                                                it.originDayIndex == dayIdx &&
                                                it.originStartMinutes == block.startMinutes
                                        } == true

                                        Surface(
                                            color = color.copy(alpha = 0.26f),
                                            shape = RoundedCornerShape(5.dp),
                                            modifier = Modifier
                                                .offset(x = itemX, y = topOffset)
                                                .width(itemWidth)
                                                .height(blockHeight)
                                                .alpha(if (isBeingDragged) 0.28f else 1f)
                                                .pressScale(interaction, pressedScale = 0.96f)
                                                .then(
                                                    if (canDrag) {
                                                        Modifier.pointerInput(
                                                            pageWeekStart,
                                                            occ.event.id,
                                                            occ.startMillis,
                                                            dayIdx,
                                                            block.startMinutes,
                                                            colWidthPx,
                                                            hourHeightPx
                                                        ) {
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = {
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    isAnyDragActive = true
                                                                    activeDrag = WeekActiveDrag(
                                                                        occurrence = occ,
                                                                        originDayIndex = dayIdx,
                                                                        originStartMinutes = block.startMinutes,
                                                                        durationMinutes = block.durationMinutes,
                                                                        targetDayIndex = dayIdx,
                                                                        targetStartMinutes = block.startMinutes,
                                                                        rawDeltaX = 0f,
                                                                        rawDeltaY = 0f,
                                                                        allowDayShift = allowDayShift
                                                                    )
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    val cur = activeDrag ?: return@detectDragGesturesAfterLongPress
                                                                    val nextX = cur.rawDeltaX + dragAmount.x
                                                                    val nextY = cur.rawDeltaY + dragAmount.y
                                                                    val target = computeWeekDragTarget(
                                                                        originDayIndex = cur.originDayIndex,
                                                                        originStartMinutes = cur.originStartMinutes,
                                                                        dragDeltaX = nextX,
                                                                        dragDeltaY = nextY,
                                                                        colWidthPx = colWidthPx,
                                                                        hourHeightPx = hourHeightPx,
                                                                        allowDayShift = cur.allowDayShift
                                                                    )
                                                                    if (target.targetDayIndex != cur.targetDayIndex ||
                                                                        target.targetStartMinutes != cur.targetStartMinutes
                                                                    ) {
                                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    activeDrag = cur.copy(
                                                                        targetDayIndex = target.targetDayIndex,
                                                                        targetStartMinutes = target.targetStartMinutes,
                                                                        rawDeltaX = nextX,
                                                                        rawDeltaY = nextY
                                                                    )
                                                                },
                                                                onDragEnd = {
                                                                    val finished = activeDrag
                                                                    activeDrag = null
                                                                    isAnyDragActive = false
                                                                    if (finished != null) {
                                                                        val dayShift = finished.targetDayIndex - finished.originDayIndex
                                                                        val timeChanged = finished.targetStartMinutes != finished.originStartMinutes
                                                                        if (dayShift != 0 || timeChanged) {
                                                                            val ev = finished.occurrence.event
                                                                            val durationMs = (ev.endMillis - ev.startMillis)
                                                                                .coerceAtLeast(15 * 60_000L)
                                                                            val newBaseDate = if (ev.recurrenceRule.isNotBlank()) {
                                                                                CalDate.fromEpochMillis(ev.startMillis).plusDays(dayShift)
                                                                            } else {
                                                                                weekDays[finished.targetDayIndex]
                                                                            }
                                                                            val newStart = newBaseDate.toEpochMillis(
                                                                                finished.targetStartMinutes / 60,
                                                                                finished.targetStartMinutes % 60
                                                                            )
                                                                            val newEnd = newStart + durationMs
                                                                            if (ev.recurrenceRule.isNotBlank()) {
                                                                                pendingSeriesMove = Triple(ev, newStart, newEnd)
                                                                            } else {
                                                                                currentOnRescheduleEvent(ev, newStart, newEnd)
                                                                            }
                                                                        }
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    activeDrag = null
                                                                    isAnyDragActive = false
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
                                                .testTag("week_event_${occ.event.id}")
                                        ) {
                                            Row(modifier = Modifier.fillMaxSize()) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(2.5.dp)
                                                        .fillMaxHeight()
                                                        .background(color)
                                                )
                                                Text(
                                                    text = occ.formatDisplayTitle(),
                                                    fontSize = 10.sp,
                                                    lineHeight = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = color,
                                                    maxLines = if (block.durationMinutes >= 55) 2 else 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Current-time red indicator line on today's column
                                if (isTodayCol) {
                                    val nowMinutes = nowTime.hour * 60 + nowTime.minute
                                    val nowOffset = (nowMinutes / 60f) * WEEK_HOUR_HEIGHT + 7.dp
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .offset(y = nowOffset - 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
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

                        // Floating cross-column drag ghost preview + live day/time pill
                        activeDrag?.let { drag ->
                            val ghostColor = Color(drag.occurrence.calendarColorHex)
                            val targetDay = weekDays[drag.targetDayIndex]
                            val ghostX = timeGutterWidth + colWidth * drag.targetDayIndex + 1.dp
                            val ghostY = (drag.targetStartMinutes / 60f) * WEEK_HOUR_HEIGHT + 7.dp
                            val ghostHeight = ((drag.durationMinutes / 60f) * WEEK_HOUR_HEIGHT).coerceAtLeast(24.dp)
                            val pillLabel = String.format(
                                Locale.US,
                                "%s · %02d:%02d",
                                targetDay.weekdayShort().take(2),
                                drag.targetStartMinutes / 60,
                                drag.targetStartMinutes % 60
                            )
                            val pillWidth = 76.dp
                            val pillX = (ghostX - 8.dp).coerceIn(timeGutterWidth, (containerMaxWidth - pillWidth - 4.dp).coerceAtLeast(timeGutterWidth))
                            val pillY = (ghostY - 24.dp).coerceAtLeast(2.dp)

                            Surface(
                                color = ext.accentRed,
                                shape = RoundedCornerShape(999.dp),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .zIndex(35f)
                                    .offset(x = pillX, y = pillY)
                            ) {
                                Text(
                                    text = pillLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            Surface(
                                color = ghostColor.copy(alpha = 0.38f),
                                shape = RoundedCornerShape(5.dp),
                                border = BorderStroke(1.5.dp, ext.accentRed),
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .zIndex(30f)
                                    .offset(x = ghostX, y = ghostY)
                                    .width((colWidth - 2.dp).coerceAtLeast(20.dp))
                                    .height(ghostHeight)
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(ghostColor)
                                    )
                                    Text(
                                        text = drag.occurrence.formatDisplayTitle(),
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingSeriesMove?.let { (ev, newStart, newEnd) ->
        val oldDate = CalDate.fromEpochMillis(ev.startMillis)
        val newDate = CalDate.fromEpochMillis(newStart)
        val newTime = CalTime.fromEpochMillis(newStart).format24h()
        val targetLabel = if (newDate != oldDate) {
            "${newDate.weekdayShort()}, $newTime"
        } else {
            newTime
        }
        AlertDialog(
            onDismissRequest = { pendingSeriesMove = null },
            title = {
                Text(if (en) "Move recurring series?" else "Terminserie verschieben?")
            },
            text = {
                Text(
                    if (en) {
                        "Moving \"${ev.title}\" to $targetLabel will update all occurrences in this series."
                    } else {
                        "Das Verschieben von „${ev.title}“ auf $targetLabel Uhr gilt für alle Termine dieser Serie."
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

