package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.domain.CalTime
import com.example.domain.RecurrenceFrequency
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.ui.components.KalendariumMotion
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalKalenderColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.abs

private const val MONTH_PAGER_ORIGIN = 1000
private const val MONTH_PAGER_COUNT = 2000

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
    onEventClick: (UnifiedOccurrence) -> Unit,
    onAddEventForSelectedDay: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    isTwoPane: Boolean = false,
    hideBuiltInSideAgenda: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val haptics = LocalHapticFeedback.current
    val today = CalDate.today()
    val anchorMonth = remember { today.startOfMonth() }
    val occurrencesByDate = remember(occurrences) { occurrences.groupBy { it.occurrenceDate } }

    val targetPageForVisible = (
        MONTH_PAGER_ORIGIN +
            (visibleMonth.year - anchorMonth.year) * 12 +
            (visibleMonth.month - anchorMonth.month)
        ).coerceIn(0, MONTH_PAGER_COUNT - 1)

    val pagerState = rememberPagerState(
        initialPage = targetPageForVisible,
        pageCount = { MONTH_PAGER_COUNT }
    )

    val currentVisibleMonth by rememberUpdatedState(visibleMonth)
    val currentOnShiftMonth by rememberUpdatedState(onShiftMonth)
    val lastSyncedPage = remember { mutableIntStateOf(targetPageForVisible) }
    val displayedMonth by remember {
        derivedStateOf { anchorMonth.plusMonths(pagerState.currentPage - MONTH_PAGER_ORIGIN) }
    }

    LaunchedEffect(targetPageForVisible) {
        if (targetPageForVisible == lastSyncedPage.intValue) return@LaunchedEffect
        lastSyncedPage.intValue = targetPageForVisible
        if (pagerState.currentPage != targetPageForVisible) {
            val distance = abs(pagerState.currentPage - targetPageForVisible)
            runCatching {
                if (distance <= 2) {
                    pagerState.animateScrollToPage(
                        page = targetPageForVisible,
                        animationSpec = KalendariumMotion.gentleSpring()
                    )
                } else {
                    pagerState.scrollToPage(targetPageForVisible)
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
                val targetMonth = anchorMonth.plusMonths(settled - MONTH_PAGER_ORIGIN)
                val vis = currentVisibleMonth
                val delta = (targetMonth.year * 12 + targetMonth.month) - (vis.year * 12 + vis.month)
                if (delta != 0) {
                    currentOnShiftMonth(delta)
                }
            }
    }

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
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onRequestCalendarPermission)
                    .testTag("grant_davx5_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            text = stringResource(R.string.connect_system_calendars),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.action_allow),
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.accentRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Month Title + Navigation Arrows with directional flow
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = displayedMonth,
                transitionSpec = {
                    val forward = (targetState.year * 12 + targetState.month) >=
                        (initialState.year * 12 + initialState.month)
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(
                        animationSpec = KalendariumMotion.snappySpring(),
                        initialOffsetX = { dir * (it / 4) }
                    ) + fadeIn(tween(KalendariumMotion.FAST_MS))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(KalendariumMotion.FAST_MS),
                            targetOffsetX = { -dir * (it / 4) }
                        ) + fadeOut(tween(110)))
                },
                modifier = Modifier.weight(1f),
                label = "month_title"
            ) { month ->
                Text(
                    text = month.monthNameFull(),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onShiftMonth(-1) },
                    modifier = Modifier.testTag("month_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_prev_month),
                        tint = ext.accentRed
                    )
                }
                IconButton(
                    onClick = { onShiftMonth(1) },
                    modifier = Modifier.testTag("month_next_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_month),
                        tint = ext.accentRed
                    )
                }
            }
        }

        val effectiveGridSplitStyle = splitMode && !isTwoPane

        val gridContent: @Composable (Modifier) -> Unit = { gridMod ->
            Column(modifier = gridMod) {
                // Weekday Header Row (localized)
                val baseInitials = CalDate.weekdaysInitialLocalized()
                val weekdayLabels = if (firstDayMonday) {
                    baseInitials
                } else {
                    listOf(baseInitials.last()) + baseInitials.dropLast(1)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showWeekNumbers) {
                        Text(
                            text = CalDate.weekPrefixLocalized(),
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

                // Calendar Grid with Horizontal Pager for smooth swiping between months
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!effectiveGridSplitStyle) Modifier.weight(1f) else Modifier)
                ) { page ->
                    val pageMonth = anchorMonth.plusMonths(page - MONTH_PAGER_ORIGIN)
                    val firstOfPageMonth = pageMonth.startOfMonth()
                    val daysInPageMonth = firstOfPageMonth.daysInMonth()
                    val pageLeadingEmpty = if (firstDayMonday) {
                        firstOfPageMonth.dayOfWeekIso() - 1
                    } else {
                        val iso = firstOfPageMonth.dayOfWeekIso()
                        if (iso == 7) 0 else iso
                    }
                    val pageTotalCells = pageLeadingEmpty + daysInPageMonth
                    val pageWeekCount = if (effectiveGridSplitStyle) 6 else ((pageTotalCells + 6) / 7).coerceAtLeast(5)
                    val pageGridStartDate = firstOfPageMonth.plusDays(-pageLeadingEmpty)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!effectiveGridSplitStyle) Modifier.fillMaxHeight() else Modifier)
                    ) {
                        for (weekIdx in 0 until pageWeekCount) {
                            val weekFirstDate = pageGridStartDate.plusDays(weekIdx * 7)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!effectiveGridSplitStyle) Modifier.weight(1f) else Modifier)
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
                                        val kwReferenceDate = if (firstDayMonday) weekFirstDate else weekFirstDate.plusDays(1)
                                        Text(
                                            text = kwReferenceDate.isoWeekNumber().toString(),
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
                                    val dayEvents = if (isInCurrentMonth) occurrencesByDate[cellDate].orEmpty() else emptyList()

                                    MonthDayCell(
                                        date = cellDate,
                                        isInCurrentMonth = isInCurrentMonth,
                                        isToday = isToday,
                                        isSelected = isSelected,
                                        splitMode = effectiveGridSplitStyle,
                                        dayOccurrences = dayEvents,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (isSelected && isInCurrentMonth) {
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
            }
        }

        val agendaContent: @Composable (Modifier) -> Unit = { agendaMod ->
            Column(modifier = agendaMod) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = selectedDate,
                        transitionSpec = {
                            val dir = if (targetState >= initialState) 1 else -1
                            (slideInHorizontally(
                                animationSpec = KalendariumMotion.snappySpring(),
                                initialOffsetX = { dir * (it / 6) }
                            ) + fadeIn(tween(KalendariumMotion.FAST_MS))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(120),
                                    targetOffsetX = { -dir * (it / 6) }
                                ) + fadeOut(tween(100)))
                        },
                        modifier = Modifier.weight(1f),
                        label = "agenda_date_header"
                    ) { date ->
                        Text(
                            text = date.formatGermanFull(),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (date == today) ext.accentRed else MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.day_view_link),
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.accentRed,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenDayTimeline(selectedDate) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("open_day_timeline_link")
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

                AnimatedContent(
                    targetState = selectedDate,
                    transitionSpec = {
                        val dir = if (targetState >= initialState) 1 else -1
                        (slideInHorizontally(
                            animationSpec = KalendariumMotion.gentleSpring(),
                            initialOffsetX = { dir * (it / 8) }
                        ) + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(150),
                                targetOffsetX = { -dir * (it / 8) }
                            ) + fadeOut(tween(120)))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = "agenda_day_content"
                ) { activeDate ->
                    val dayEvents = occurrencesByDate[activeDate].orEmpty()
                    if (dayEvents.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.EventNote,
                                    contentDescription = null,
                                    tint = ext.tertiaryText,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.no_events_day),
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
                                    Text(stringResource(R.string.create_event_cta))
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            itemsIndexed(
                                items = dayEvents,
                                key = { idx, it -> "${it.event.id}_${it.occurrenceDate.toIsoString()}_${it.startMillis}_$idx" }
                            ) { _, occ ->
                                AgendaEventRow(
                                    occurrence = occ,
                                    onClick = { onEventClick(occ) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(200),
                                        placementSpec = KalendariumMotion.snappySpring(),
                                        fadeOutSpec = tween(150)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("month_two_pane_row")
            ) {
                gridContent(
                    Modifier
                        .weight(1.35f)
                        .fillMaxHeight()
                )
                if (!hideBuiltInSideAgenda) {
                    VerticalDivider(thickness = 0.5.dp, color = ext.separator)
                    agendaContent(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        } else {
            gridContent(
                Modifier
                    .fillMaxWidth()
                    .then(if (!effectiveGridSplitStyle) Modifier.weight(1f) else Modifier)
            )
            if (effectiveGridSplitStyle) {
                agendaContent(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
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
    val showSelectedCircle = isInCurrentMonth && isSelected
    val circleColor = when {
        showSelectedCircle && isToday -> ext.accentRed
        showSelectedCircle -> MaterialTheme.colorScheme.onBackground
        else -> Color.Transparent
    }
    val textColor = when {
        !isInCurrentMonth -> ext.tertiaryText
        showSelectedCircle && isToday -> Color.White
        showSelectedCircle -> MaterialTheme.colorScheme.background
        isToday -> ext.accentRed
        else -> MaterialTheme.colorScheme.onBackground
    }

    Column(
        modifier = modifier
            .then(if (splitMode) Modifier.height(48.dp) else Modifier.fillMaxHeight())
            .clickable(onClick = onClick)
            .padding(top = 4.dp, bottom = 2.dp, start = 2.dp, end = 2.dp)
            .testTag("month_day_${date.toIsoString()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .then(
                    if (showSelectedCircle) Modifier.background(circleColor, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = date.day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isInCurrentMonth && (isToday || isSelected)) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }

        if (splitMode) {
            if (isInCurrentMonth && dayOccurrences.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                ext.tertiaryText
                            },
                            shape = CircleShape
                        )
                )
            }
        } else if (isInCurrentMonth) {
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
    val dayStartMillis = occurrence.occurrenceDate.toEpochMillis(0, 0)
    val dayEndMillis = occurrence.occurrenceDate.plusDays(1).toEpochMillis(0, 0)
    val startsBeforeToday = occurrence.startMillis < dayStartMillis
    val endsAtOrAfterMidnight = occurrence.endMillis >= dayEndMillis
    val spansFullDay = startsBeforeToday && endsAtOrAfterMidnight
    val startTime = if (startsBeforeToday) "00:00" else CalTime.fromEpochMillis(occurrence.startMillis).format24h()
    val endTime = if (endsAtOrAfterMidnight) "24:00" else CalTime.fromEpochMillis(occurrence.endMillis).format24h()
    val interaction = remember { MutableInteractionSource() }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(interaction, pressedScale = 0.985f)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    onClick = onClick
                )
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
                            contentDescription = stringResource(R.string.cd_recurring),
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
                if (occurrence.event.isAllDay || spansFullDay) {
                    Text(
                        text = stringResource(R.string.all_day),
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
}
