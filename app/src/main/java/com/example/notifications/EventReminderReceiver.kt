package com.example.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.ui.DynamicIconManager
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class EventReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ReminderScheduler.ACTION_EVENT_REMINDER -> {
                showReminderNotification(context, intent)
                val firedCode = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, Int.MIN_VALUE)
                    .takeIf { it != Int.MIN_VALUE }
                val isSnooze = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_SNOOZE, false)
                if (isSnooze && firedCode != null) {
                    ReminderScheduler.removeSnoozeRecord(context, firedCode)
                } else {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            ReminderScheduler.rescheduleAll(
                                context = context,
                                cancelExisting = false,
                                firedRequestCode = firedCode
                            )
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
            ReminderScheduler.ACTION_SNOOZE_REMINDER -> {
                val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.app_name)
                val subtitle = intent.getStringExtra(ReminderScheduler.EXTRA_SUBTITLE).orEmpty()
                val dateIso = intent.getStringExtra(ReminderScheduler.EXTRA_DATE_ISO)
                val eventId = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_ID)
                val notifId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, title.hashCode())
                val snoozeMins = intent.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, 15).coerceIn(1, 24 * 60)
                runCatching {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
                ReminderScheduler.scheduleSnooze(
                    context = context,
                    title = title,
                    subtitle = subtitle,
                    dateIso = dateIso,
                    notificationId = notifId,
                    snoozeMinutes = snoozeMins,
                    eventId = eventId
                )
            }
            DynamicIconManager.ACTION_MIDNIGHT_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = PreferencesRepository(context).getPreferencesOnce()
                        DynamicIconManager.syncIcon(context, prefs.dynamicAppIcon)
                        DynamicIconManager.scheduleMidnightRefresh(context)
                        ReminderScheduler.rescheduleAll(context)
                        WidgetUpdater.refreshAll(context)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun showReminderNotification(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ReminderScheduler.ensureNotificationChannel(context)

        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.app_name)
        val subtitle = intent.getStringExtra(ReminderScheduler.EXTRA_SUBTITLE).orEmpty()
        val dateIso = intent.getStringExtra(ReminderScheduler.EXTRA_DATE_ISO)
        val eventId = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_ID)
        val notifId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, title.hashCode())

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!dateIso.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_DATE_ISO, dateIso)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snooze15Pi = buildSnoozePendingIntent(
            context = context,
            title = title,
            subtitle = subtitle,
            dateIso = dateIso,
            eventId = eventId,
            notifId = notifId,
            snoozeMinutes = 15,
            requestCode = notifId xor 0x3C3C3C3C
        )
        val snooze60Pi = buildSnoozePendingIntent(
            context = context,
            title = title,
            subtitle = subtitle,
            dateIso = dateIso,
            eventId = eventId,
            notifId = notifId,
            snoozeMinutes = 60,
            requestCode = notifId xor 0x69696969
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, context.getString(R.string.reminder_snooze_15m), snooze15Pi)
            .addAction(0, context.getString(R.string.reminder_snooze_60m), snooze60Pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun buildSnoozePendingIntent(
        context: Context,
        title: String,
        subtitle: String,
        dateIso: String?,
        eventId: String?,
        notifId: Int,
        snoozeMinutes: Int,
        requestCode: Int
    ): PendingIntent {
        val snoozeIntent = Intent(context, EventReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_SNOOZE_REMINDER
            putExtra(ReminderScheduler.EXTRA_TITLE, title)
            putExtra(ReminderScheduler.EXTRA_SUBTITLE, subtitle)
            if (!dateIso.isNullOrBlank()) {
                putExtra(ReminderScheduler.EXTRA_DATE_ISO, dateIso)
            }
            if (!eventId.isNullOrBlank()) {
                putExtra(ReminderScheduler.EXTRA_EVENT_ID, eventId)
            }
            putExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, notifId)
            putExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
