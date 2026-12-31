package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.formatDisplayTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class KalendariumMonthWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val upcoming = WidgetDataLoader.loadUpcomingOccurrences(context, daysAhead = 7)
                val today = CalDate.today()
                val en = CalDate.isEnglishLocale()
                val todayEvents = upcoming.filter { it.occurrenceDate == today }
                val nextEvent = upcoming.firstOrNull()

                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_month)

                    views.setTextViewText(
                        R.id.widget_today_weekday,
                        today.weekdayShort().uppercase()
                    )
                    views.setTextViewText(R.id.widget_today_day_num, today.day.toString())
                    views.setTextViewText(
                        R.id.widget_today_month_kw,
                        "${today.monthNameShort()} ${today.year} · ${CalDate.weekPrefixLocalized()} ${today.isoWeekNumber()}"
                    )

                    val summaryText = when {
                        todayEvents.isEmpty() && nextEvent == null ->
                            if (en) "Free schedule" else "Keine Termine"
                        todayEvents.isEmpty() && nextEvent != null -> {
                            val prefix = if (nextEvent.occurrenceDate == today.plusDays(1)) {
                                if (en) "Tomorrow" else "Morgen"
                            } else {
                                nextEvent.occurrenceDate.formatGermanShort()
                            }
                            "$prefix: ${nextEvent.formatDisplayTitle()}"
                        }
                        else -> {
                            val first = todayEvents.first()
                            val dayStartMs = today.toEpochMillis(0, 0)
                            val dayEndMs = today.plusDays(1).toEpochMillis(0, 0)
                            val timeStr = when {
                                first.event.isAllDay ||
                                    (first.startMillis <= dayStartMs && first.endMillis >= dayEndMs) ->
                                    if (en) "All day" else "Ganztägig"
                                first.startMillis < dayStartMs ->
                                    "→ ${CalTime.fromEpochMillis(first.endMillis).format24h()}"
                                first.endMillis > dayEndMs ->
                                    "${CalTime.fromEpochMillis(first.startMillis).format24h()} →"
                                else ->
                                    CalTime.fromEpochMillis(first.startMillis).format24h()
                            }
                            val extra = if (todayEvents.size > 1) " (+${todayEvents.size - 1})" else ""
                            "$timeStr · ${first.formatDisplayTitle()}$extra"
                        }
                    }
                    views.setTextViewText(R.id.widget_today_next_event, summaryText)

                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_OPEN_DATE_ISO, today.toIsoString())
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        3000 + appWidgetId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_month_root, openPi)

                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
