package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object WidgetUpdater {

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appContext)
        updateProvider(appContext, mgr, KalendariumAgendaWidget::class.java)
        updateProvider(appContext, mgr, KalendariumMonthWidget::class.java)
    }

    private fun updateProvider(context: Context, mgr: AppWidgetManager, cls: Class<*>) {
        runCatching {
            val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, cls).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
