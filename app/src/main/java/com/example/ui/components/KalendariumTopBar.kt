package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarViewMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CalDate
import com.example.ui.CalendarViewMode
import com.example.ui.theme.LocalKalenderColors

@Composable
fun KalendariumTopBar(
    viewMode: CalendarViewMode,
    dayReturnMode: CalendarViewMode = CalendarViewMode.MONTH,
    visibleMonth: CalDate,
    visibleYear: Int,
    monthSplitMode: Boolean,
    onBackClick: () -> Unit,
    onToggleWeekView: () -> Unit,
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
            // Left: Smoothly animated Back Navigation or Year Header
            AnimatedContent(
                targetState = Triple(viewMode, visibleMonth, visibleYear),
                transitionSpec = {
                    val drillingIn = targetState.first.ordinal > initialState.first.ordinal
                    val offsetSign = if (drillingIn) 1 else -1
                    (slideInHorizontally(
                        animationSpec = KalendariumMotion.snappySpring(),
                        initialOffsetX = { offsetSign * (it / 5) }
                    ) + fadeIn(tween(KalendariumMotion.FAST_MS))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(KalendariumMotion.FAST_MS),
                            targetOffsetX = { -offsetSign * (it / 5) }
                        ) + fadeOut(tween(120)))
                },
                label = "topbar_breadcrumb"
            ) { (mode, month, year) ->
                when (mode) {
                    CalendarViewMode.YEAR -> {
                        Text(
                            text = year.toString(),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    CalendarViewMode.MONTH -> {
                        val interaction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .pressScale(interaction)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = interaction,
                                    indication = ripple(),
                                    onClick = onBackClick
                                )
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("nav_back_year"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_to_year_view),
                                tint = ext.accentRed,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = month.year.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.accentRed,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    CalendarViewMode.WEEK -> {
                        val interaction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .pressScale(interaction)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = interaction,
                                    indication = ripple(),
                                    onClick = onBackClick
                                )
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("nav_back_month_from_week"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_to_month_view),
                                tint = ext.accentRed,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = month.monthNameShort(),
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.accentRed,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    CalendarViewMode.DAY -> {
                        val interaction = remember { MutableInteractionSource() }
                        val backToWeek = dayReturnMode == CalendarViewMode.WEEK
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .pressScale(interaction)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = interaction,
                                    indication = ripple(),
                                    onClick = onBackClick
                                )
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("nav_back_month"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(
                                    if (backToWeek) R.string.cd_to_week_view else R.string.cd_to_month_view
                                ),
                                tint = ext.accentRed,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = if (backToWeek) stringResource(R.string.week_view_label) else month.monthNameShort(),
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.accentRed,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Right: Toolbar Actions (Week View toggle, Split toggle, Search, Add)
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = viewMode == CalendarViewMode.MONTH || viewMode == CalendarViewMode.WEEK || viewMode == CalendarViewMode.DAY,
                    enter = fadeIn(tween(180)) + expandHorizontally(KalendariumMotion.snappySpring()),
                    exit = fadeOut(tween(130)) + shrinkHorizontally(KalendariumMotion.snappySpring())
                ) {
                    IconButton(
                        onClick = onToggleWeekView,
                        modifier = Modifier.testTag("toggle_week_view_button")
                    ) {
                        Icon(
                            imageVector = if (viewMode == CalendarViewMode.WEEK) {
                                Icons.Rounded.CalendarViewMonth
                            } else {
                                Icons.Rounded.CalendarViewWeek
                            },
                            contentDescription = if (viewMode == CalendarViewMode.WEEK) {
                                stringResource(R.string.cd_to_month_view)
                            } else {
                                stringResource(R.string.cd_to_week_view)
                            },
                            tint = ext.accentRed,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = viewMode == CalendarViewMode.MONTH,
                    enter = fadeIn(tween(180)) + expandHorizontally(KalendariumMotion.snappySpring()),
                    exit = fadeOut(tween(130)) + shrinkHorizontally(KalendariumMotion.snappySpring())
                ) {
                    IconButton(
                        onClick = onToggleMonthSplit,
                        modifier = Modifier.testTag("toggle_split_mode_button")
                    ) {
                        AnimatedContent(
                            targetState = monthSplitMode,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.8f, animationSpec = KalendariumMotion.snappySpring()) + fadeIn(tween(150))) togetherWith
                                    (scaleOut(targetScale = 0.8f, animationSpec = tween(120)) + fadeOut(tween(120)))
                            },
                            label = "split_icon"
                        ) { isSplit ->
                            Icon(
                                imageVector = if (isSplit) {
                                    Icons.Rounded.CalendarViewMonth
                                } else {
                                    Icons.AutoMirrored.Rounded.ViewList
                                },
                                contentDescription = stringResource(R.string.cd_toggle_month_split),
                                tint = ext.accentRed,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search_events),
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
                            contentDescription = stringResource(R.string.action_add),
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
                                Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, tint = ext.accentRed)
                            },
                            text = { Text(stringResource(R.string.action_add_event)) },
                            onClick = {
                                showAddMenu = false
                                onAddEventClick()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Rounded.Cake, contentDescription = null, tint = Color(0xFFFF2D55))
                            },
                            text = { Text(stringResource(R.string.action_add_birthday)) },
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
