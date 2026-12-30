package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalKalenderColors

@Composable
fun AppleCalendarBottomBar(
    isViewingToday: Boolean = true,
    onTodayClick: () -> Unit,
    onCalendarsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKalenderColors.current

    Surface(
        color = ext.bottomBarBackground,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.5.dp, color = ext.separator)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // "Heute" is active red when viewing another date/month, muted when already on today
                BottomBarAction(
                    label = "Heute",
                    icon = Icons.Rounded.Today,
                    tint = if (!isViewingToday) ext.accentRed else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    onClick = onTodayClick,
                    testTag = "bottom_today_button"
                )
                // "Kalender" opens the calendar sheet - neutral color, not conflicting with active today
                BottomBarAction(
                    label = "Kalender",
                    icon = Icons.Rounded.CalendarMonth,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onCalendarsClick,
                    testTag = "bottom_calendars_button"
                )
                // "Einstellungen"
                BottomBarAction(
                    label = "Einstellungen",
                    icon = Icons.Outlined.Settings,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onSettingsClick,
                    testTag = "bottom_settings_button"
                )
            }
        }
    }
}

@Composable
private fun BottomBarAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = FontWeight.Medium
        )
    }
}
