package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.domain.CalDate
import com.example.domain.CalTime
import com.example.domain.formatDisplayTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class KalendariumAgendaWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val upcoming = WidgetDataLoader.loadUpcomingOccurrences(context, daysAhead = 14)
                val today = CalDate.today()
                val en = CalDate.isEnglishLocale()
                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_agenda)

                    views.setTextViewText(R.id.widget_agenda_day_label, today.formatGermanFull())
                    views.setTextViewText(
                        R.id.widget_agenda_kw,
                        "${CalDate.weekPrefixLocalized()} ${today.isoWeekNumber()}"
                    )

                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_OPEN_DATE_ISO, today.toIsoString())
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        1000 + appWidgetId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_agenda_root, openPi)

                    val rowIds = listOf(
                        Triple(R.id.widget_row_1, R.id.widget_row_1_title, R.id.widget_row_1_meta),
                        Triple(R.id.widget_row_2, R.id.widget_row_2_title, R.id.widget_row_2_meta),
                        Triple(R.id.widget_row_3, R.id.widget_row_3_title, R.id.widget_row_3_meta),
                        Triple(R.id.widget_row_4, R.id.widget_row_4_title, R.id.widget_row_4_meta),
                        Triple(R.id.widget_row_5, R.id.widget_row_5_title, R.id.widget_row_5_meta)
                    )
                    val barIds = listOf(
                        R.id.widget_row_1_bar,
                        R.id.widget_row_2_bar,
                        R.id.widget_row_3_bar,
                        R.id.widget_row_4_bar,
                        R.id.widget_row_5_bar
                    )

                    val items = upcoming.take(5)
                    if (items.isEmpty()) {
                        views.setViewVisibility(R.id.widget_agenda_empty, View.VISIBLE)
                        views.setTextViewText(
                            R.id.widget_agenda_empty,
                            if (en) "No upcoming events" else "Keine anstehenden Termine"
                        )
                        rowIds.forEach { (rowId, _, _) -> views.setViewVisibility(rowId, View.GONE) }
                    } else {
                        views.setViewVisibility(R.id.widget_agenda_empty, View.GONE)
                        rowIds.forEachIndexed { idx, (rowId, titleId, metaId) ->
                            val occ = items.getOrNull(idx)
                            if (occ == null) {
                                views.setViewVisibility(rowId, View.GONE)
                            } else {
                                views.setViewVisibility(rowId, View.VISIBLE)
                                views.setTextViewText(titleId, occ.formatDisplayTitle())
                                val dayPrefix = when (occ.occurrenceDate) {
                                    today -> if (en) "Today" else "Heute"
                                    today.plusDays(1) -> if (en) "Tomorrow" else "Morgen"
                                    else -> "${occ.occurrenceDate.weekdayShort()}, ${occ.occurrenceDate.formatGermanShort()}"
                                }
                                val dayStartMs = occ.occurrenceDate.toEpochMillis(0, 0)
                                val dayEndMs = occ.occurrenceDate.plusDays(1).toEpochMillis(0, 0)
                                val startsBefore = occ.startMillis < dayStartMs
                                val startsAtOrBefore = occ.startMillis <= dayStartMs
                                val endsAtOrAfter = occ.endMillis >= dayEndMs
                                val timePart = when {
                                    occ.event.isAllDay || (startsAtOrBefore && endsAtOrAfter) ->
                                        if (en) "All day" else "Ganztägig"
                                    startsBefore ->
                                        "→ ${CalTime.fromEpochMillis(occ.endMillis).format24h()}"
                                    endsAtOrAfter ->
                                        "${CalTime.fromEpochMillis(occ.startMillis).format24h()} →"
                                    else ->
                                        CalTime.fromEpochMillis(occ.startMillis).format24h()
                                }
                                views.setTextViewText(metaId, "$dayPrefix · $timePart")
                                views.setInt(barIds[idx], "setBackgroundColor", occ.calendarColorHex.toInt())

                                val rowIntent = Intent(context, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    putExtra(MainActivity.EXTRA_OPEN_DATE_ISO, occ.occurrenceDate.toIsoString())
                                }
                                val rowPi = PendingIntent.getActivity(
                                    context,
                                    2000 + appWidgetId * 10 + idx,
                                    rowIntent,
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                )
                                views.setOnClickPendingIntent(rowId, rowPi)
                            }
                        }
                    }

                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
