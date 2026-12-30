package com.example.ui.sheets

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.UnifiedCalendar
import com.example.domain.UnifiedEvent
import com.example.domain.UnifiedOccurrence
import com.example.domain.formatDisplayTitle
import com.example.domain.isBirthday
import com.example.ui.components.KalendariumMotion
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalKalenderColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSheet(
    events: List<UnifiedEvent>,
    calendars: List<UnifiedCalendar>,
    resolveUpcomingOccurrence: (UnifiedEvent) -> UnifiedOccurrence? = { null },
    onDismiss: () -> Unit,
    onEventClick: (UnifiedEvent) -> Unit
) {
    val ext = LocalKalenderColors.current
    val en = CalDate.isEnglishLocale()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val calMap = remember(calendars) { calendars.associateBy { it.id } }

    val upcomingMap = remember(events, calMap) {
        events.filter {
            it.recurrenceRule.isNotBlank() || it.isBirthday(calMap[it.unifiedCalendarId]?.name)
        }.associate { it.id to resolveUpcomingOccurrence(it) }
    }

    val filtered = remember(query, events, upcomingMap) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            val now = System.currentTimeMillis()
            val upcoming = events.filter { (upcomingMap[it.id]?.endMillis ?: it.endMillis) >= now }
                .sortedBy { upcomingMap[it.id]?.startMillis ?: it.startMillis }
            val recentPast = events.filter { (upcomingMap[it.id]?.endMillis ?: it.endMillis) < now }
                .sortedByDescending { upcomingMap[it.id]?.startMillis ?: it.startMillis }
            (upcoming + recentPast).take(30)
        } else {
            events.filter { ev ->
                ev.title.lowercase().contains(q) ||
                    ev.location.lowercase().contains(q) ||
                    ev.description.lowercase().contains(q)
            }.sortedBy { upcomingMap[it.id]?.startMillis ?: it.startMillis }
        }
    }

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
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ext.elevatedCard,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = if (en) "Search events…" else "Termine suchen…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onBackground
                                ),
                                cursorBrush = SolidColor(ext.accentRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_input")
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = if (en) "Clear input" else "Eingabe löschen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(onClick = onDismiss) {
                    Text(if (en) "Cancel" else "Abbrechen", color = ext.accentRed)
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (query.isBlank()) {
                            if (en) "No events yet" else "Noch keine Termine vorhanden"
                        } else {
                            if (en) "No results" else "Keine Treffer"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(filtered, key = { it.id }) { ev ->
                        val upcoming = upcomingMap[ev.id]
                        val displayStartMillis = upcoming?.startMillis ?: ev.startMillis
                        val date = CalDate.fromEpochMillis(displayStartMillis)
                        val time = CalTime.fromEpochMillis(displayStartMillis)
                        val color = Color(calMap[ev.unifiedCalendarId]?.colorHex ?: 0xFF0A84FF)
                        val interaction = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(180),
                                placementSpec = KalendariumMotion.snappySpring(),
                                fadeOutSpec = tween(140)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressScale(interaction, pressedScale = 0.985f)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = ripple(),
                                        onClick = { onEventClick(ev) }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(34.dp)
                                        .background(color, RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = upcoming?.formatDisplayTitle() ?: ev.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (ev.recurrenceRule.isNotBlank()) {
                                                append("↻ ")
                                            }
                                            append(date.formatGermanFull())
                                            if (!ev.isAllDay) {
                                                append(if (en) " · ${time.format24h()}" else " · ${time.format24h()} Uhr")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = ext.separator.copy(alpha = 0.5f),
                                modifier = Modifier.padding(start = 32.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
