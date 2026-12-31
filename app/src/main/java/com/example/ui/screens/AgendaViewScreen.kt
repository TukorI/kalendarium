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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CalDate
import com.example.domain.UnifiedOccurrence
import com.example.ui.theme.LocalKalenderColors

internal data class AgendaDaySection(
    val date: CalDate,
    val occurrences: List<UnifiedOccurrence>,
    val showMonthBanner: Boolean
)

internal fun buildAgendaSections(
    anchorDate: CalDate,
    daysAhead: Int,
    occurrences: List<UnifiedOccurrence>
): List<AgendaDaySection> {
    val endDate = anchorDate.plusDays(daysAhead)
    val grouped = occurrences
        .filter { it.occurrenceDate >= anchorDate && it.occurrenceDate <= endDate }
        .groupBy { it.occurrenceDate }

    val activeDates = linkedSetOf(anchorDate)
    grouped.keys.sorted().forEach { activeDates.add(it) }

    val sections = mutableListOf<AgendaDaySection>()
    var lastYear = -1
    var lastMonth = -1
    for (date in activeDates) {
        val showMonth = date.year != lastYear || date.month != lastMonth
        lastYear = date.year
        lastMonth = date.month
        sections.add(
            AgendaDaySection(
                date = date,
                occurrences = grouped[date].orEmpty(),
                showMonthBanner = showMonth
            )
        )
    }
    return sections
}

@Composable
fun AgendaViewScreen(
    selectedDate: CalDate,
    daysAhead: Int,
    showWeekNumbers: Boolean,
    occurrences: List<UnifiedOccurrence>,
    scrollToTopSignal: Int,
    onShiftWindow: (Int) -> Unit,
    onLoadMoreDays: () -> Unit,
    onOpenDayTimeline: (CalDate) -> Unit,
    onEventClick: (UnifiedOccurrence) -> Unit,
    onAddEventForDate: (CalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val en = CalDate.isEnglishLocale()
    val today = CalDate.today()
    val listState = rememberLazyListState()

    val sections = remember(selectedDate, daysAhead, occurrences) {
        buildAgendaSections(
            anchorDate = selectedDate,
            daysAhead = daysAhead,
            occurrences = occurrences
        )
    }
    val totalEventCount = remember(sections) { sections.sumOf { it.occurrences.size } }
    val endDate = remember(selectedDate, daysAhead) { selectedDate.plusDays(daysAhead) }

    LaunchedEffect(scrollToTopSignal, selectedDate) {
        if (scrollToTopSignal > 0) {
            listState.animateScrollToItem(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header row with title, range subtitle, and -30/+30 day shift arrows
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.agenda_view_label),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val rangeLabel = "${selectedDate.formatGermanShort()} – ${endDate.formatGermanShort()} ${endDate.year}"
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onShiftWindow(-30) },
                    modifier = Modifier.testTag("agenda_prev_month_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_prev_month),
                        tint = ext.accentRed
                    )
                }
                IconButton(
                    onClick = { onShiftWindow(30) },
                    modifier = Modifier.testTag("agenda_next_month_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_month),
                        tint = ext.accentRed
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("agenda_lazy_list"),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            sections.forEach { section ->
                if (section.showMonthBanner) {
                    item(key = "month_banner_${section.date.year}_${section.date.month}") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = section.date.formatMonthYear().uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.accentRed,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                item(key = "day_header_${section.date.toIsoString()}") {
                    val isToday = section.date == today
                    val isTomorrow = section.date == today.plusDays(1)
                    val relativePrefix = when {
                        isToday -> if (en) "Today · " else "Heute · "
                        isTomorrow -> if (en) "Tomorrow · " else "Morgen · "
                        else -> ""
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onOpenDayTimeline(section.date) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("agenda_day_header_${section.date.toIsoString()}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$relativePrefix${section.date.formatGermanFull()}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isToday) ext.accentRed else MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (showWeekNumbers) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${CalDate.weekPrefixLocalized()} ${section.date.isoWeekNumber()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.tertiaryText
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = ext.separator.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                if (section.occurrences.isEmpty()) {
                    item(key = "empty_anchor_${section.date.toIsoString()}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (section.date == today) {
                                    if (en) "No events today" else "Heute keine Termine"
                                } else {
                                    stringResource(R.string.no_events_day)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                color = ext.accentRed.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onAddEventForDate(section.date) }
                                    .testTag("agenda_quick_add_anchor")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = ext.accentRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.action_add),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.accentRed,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = section.occurrences,
                        key = { idx, occ ->
                            "agenda_${section.date.toIsoString()}_${occ.event.id}_${occ.startMillis}_$idx"
                        }
                    ) { _, occ ->
                        AgendaEventRow(
                            occurrence = occ,
                            onClick = { onEventClick(occ) }
                        )
                    }
                }
            }

            if (totalEventCount == 0) {
                item(key = "agenda_empty_window") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.EventNote,
                            contentDescription = null,
                            tint = ext.tertiaryText,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (en) "No upcoming events in this range" else "Keine anstehenden Termine in diesem Zeitraum",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = { onAddEventForDate(selectedDate) },
                            modifier = Modifier.testTag("agenda_empty_create_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.create_event_cta))
                        }
                    }
                }
            }

            if (daysAhead < 365) {
                item(key = "agenda_load_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedButton(
                            onClick = onLoadMoreDays,
                            modifier = Modifier.testTag("agenda_load_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (en) "Load 3 more months" else "Weitere 3 Monate laden")
                        }
                    }
                }
            }
        }
    }
}
