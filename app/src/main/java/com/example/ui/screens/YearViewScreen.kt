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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.CalDate
import com.example.ui.components.KalendariumMotion
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalKalenderColors

@Composable
fun YearViewScreen(
    year: Int,
    firstDayMonday: Boolean,
    onShiftYear: (Int) -> Unit,
    onMonthClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current
    val haptics = LocalHapticFeedback.current
    val today = CalDate.today()
    val months = remember { (1..12).toList() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.year_overview_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onShiftYear(-1) },
                    modifier = Modifier.testTag("year_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_prev_year),
                        tint = ext.accentRed
                    )
                }
                IconButton(
                    onClick = { onShiftYear(1) },
                    modifier = Modifier.testTag("year_next_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_year),
                        tint = ext.accentRed
                    )
                }
            }
        }

        AnimatedContent(
            targetState = year,
            transitionSpec = {
                val dir = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(
                    animationSpec = KalendariumMotion.gentleSpring(),
                    initialOffsetX = { dir * (it / 5) }
                ) + fadeIn(tween(KalendariumMotion.STANDARD_MS))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(160),
                        targetOffsetX = { -dir * (it / 5) }
                    ) + fadeOut(tween(130)))
            },
            modifier = Modifier.fillMaxSize(),
            label = "year_grid_transition"
        ) { activeYear ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columnCount = if (maxWidth >= 600.dp) 4 else 3
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columnCount),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(months, key = { it }) { month ->
                        MiniMonthCard(
                            year = activeYear,
                            month = month,
                            today = today,
                            firstDayMonday = firstDayMonday,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onMonthClick(month)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMonthCard(
    year: Int,
    month: Int,
    today: CalDate,
    firstDayMonday: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalKalenderColors.current
    val interaction = remember { MutableInteractionSource() }
    val firstOfMonth = CalDate(year, month, 1)
    val daysCount = firstOfMonth.daysInMonth()
    val startOffset = if (firstDayMonday) {
        firstOfMonth.dayOfWeekIso() - 1
    } else {
        val iso = firstOfMonth.dayOfWeekIso()
        if (iso == 7) 0 else iso
    }
    val isCurrentMonth = today.year == year && today.month == month

    Column(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick
            )
            .padding(4.dp)
            .testTag("mini_month_$month")
    ) {
        Text(
            text = firstOfMonth.monthNameShort(),
            style = MaterialTheme.typography.titleMedium,
            color = if (isCurrentMonth) ext.accentRed else MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        var dayCursor = 1
        for (week in 0 until 6) {
            if (dayCursor > daysCount) break
            Row(
                modifier = Modifier.fillMaxWidth()
            ) {
                for (col in 0 until 7) {
                    val cellIndex = week * 7 + col
                    if (cellIndex < startOffset || dayCursor > daysCount) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val currentDay = dayCursor
                        val isToday = isCurrentMonth && today.day == currentDay
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .then(
                                    if (isToday) {
                                        Modifier.background(ext.accentRed, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentDay.toString(),
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                color = if (isToday) Color.White else MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                        }
                        dayCursor++
                    }
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
        }
    }
}
