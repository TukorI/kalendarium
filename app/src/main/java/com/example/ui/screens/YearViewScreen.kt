package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CalDate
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
    val today = CalDate.today()
    val months = (1..12).toList()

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
                text = "Jahresübersicht",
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
                        contentDescription = "Vorheriges Jahr",
                        tint = ext.accentRed
                    )
                }
                IconButton(
                    onClick = { onShiftYear(1) },
                    modifier = Modifier.testTag("year_next_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Nächstes Jahr",
                        tint = ext.accentRed
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(months, key = { it }) { month ->
                MiniMonthCard(
                    year = year,
                    month = month,
                    today = today,
                    firstDayMonday = firstDayMonday,
                    onClick = { onMonthClick(month) }
                )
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("mini_month_$month")
    ) {
        Text(
            text = CalDate.GERMAN_MONTHS_SHORT[month - 1],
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
