package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewDay
import androidx.compose.material.icons.rounded.CalendarViewMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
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
    onSelectViewMode: (CalendarViewMode, Boolean?) -> Unit,
    onSearchClick: () -> Unit,
    onAddEventClick: () -> Unit,
    onAddBirthdayClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    var showViewMenu by remember { mutableStateOf(false) }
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
                    CalendarViewMode.WEEK, CalendarViewMode.AGENDA -> {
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
                                .testTag("nav_back_month_from_${mode.name.lowercase()}"),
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
                        val backLabel = when (dayReturnMode) {
                            CalendarViewMode.WEEK -> stringResource(R.string.week_view_label)
                            CalendarViewMode.AGENDA -> stringResource(R.string.agenda_view_label)
                            else -> month.monthNameShort()
                        }
                        val backCd = when (dayReturnMode) {
                            CalendarViewMode.WEEK -> stringResource(R.string.cd_to_week_view)
                            CalendarViewMode.AGENDA -> stringResource(R.string.cd_to_agenda_view)
                            else -> stringResource(R.string.cd_to_month_view)
                        }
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
                                contentDescription = backCd,
                                tint = ext.accentRed,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = backLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.accentRed,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Right: Unified View Mode Switcher, Search, Add
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    val activeViewIcon = when (viewMode) {
                        CalendarViewMode.WEEK -> Icons.Rounded.CalendarViewWeek
                        CalendarViewMode.AGENDA -> Icons.AutoMirrored.Rounded.ViewList
                        CalendarViewMode.DAY -> Icons.Rounded.CalendarViewDay
                        CalendarViewMode.YEAR -> Icons.Rounded.GridView
                        CalendarViewMode.MONTH -> if (monthSplitMode) {
                            Icons.Rounded.CalendarMonth
                        } else {
                            Icons.Rounded.CalendarViewMonth
                        }
                    }
                    IconButton(
                        onClick = { showViewMenu = true },
                        modifier = Modifier.testTag("view_mode_menu_button")
                    ) {
                        Icon(
                            imageVector = activeViewIcon,
                            contentDescription = stringResource(R.string.cd_view_mode),
                            tint = ext.accentRed,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showViewMenu,
                        onDismissRequest = { showViewMenu = false }
                    ) {
                        ViewModeMenuItem(
                            label = stringResource(R.string.view_month_split),
                            icon = Icons.Rounded.CalendarMonth,
                            selected = viewMode == CalendarViewMode.MONTH && monthSplitMode,
                            accent = ext.accentRed,
                            testTag = "view_opt_month_split",
                            onClick = {
                                showViewMenu = false
                                onSelectViewMode(CalendarViewMode.MONTH, true)
                            }
                        )
                        ViewModeMenuItem(
                            label = stringResource(R.string.view_month_grid),
                            icon = Icons.Rounded.CalendarViewMonth,
                            selected = viewMode == CalendarViewMode.MONTH && !monthSplitMode,
                            accent = ext.accentRed,
                            testTag = "view_opt_month_grid",
                            onClick = {
                                showViewMenu = false
                                onSelectViewMode(CalendarViewMode.MONTH, false)
                            }
                        )
                        ViewModeMenuItem(
                            label = stringResource(R.string.view_week),
                            icon = Icons.Rounded.CalendarViewWeek,
                            selected = viewMode == CalendarViewMode.WEEK,
                            accent = ext.accentRed,
                            testTag = "view_opt_week",
                            onClick = {
                                showViewMenu = false
                                onSelectViewMode(CalendarViewMode.WEEK, null)
                            }
                        )
                        ViewModeMenuItem(
                            label = stringResource(R.string.view_agenda),
                            icon = Icons.AutoMirrored.Rounded.ViewList,
                            selected = viewMode == CalendarViewMode.AGENDA,
                            accent = ext.accentRed,
                            testTag = "view_opt_agenda",
                            onClick = {
                                showViewMenu = false
                                onSelectViewMode(CalendarViewMode.AGENDA, null)
                            }
                        )
                        ViewModeMenuItem(
                            label = stringResource(R.string.view_year),
                            icon = Icons.Rounded.GridView,
                            selected = viewMode == CalendarViewMode.YEAR,
                            accent = ext.accentRed,
                            testTag = "view_opt_year",
                            onClick = {
                                showViewMenu = false
                                onSelectViewMode(CalendarViewMode.YEAR, null)
                            }
                        )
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

@Composable
private fun ViewModeMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else null,
        text = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
            )
        },
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    )
}
