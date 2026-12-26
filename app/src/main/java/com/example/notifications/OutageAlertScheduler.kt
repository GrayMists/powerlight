package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.model.OblenergoCatalog
import com.example.data.model.RegionSchedule
import com.example.data.model.UserSettings
import com.example.domain.ScheduleCalculator

class OutageAlertScheduler(private val context: Context) {

    companion object {
        const val ACTION_OUTAGE_ALERT = "com.example.action.OUTAGE_ALERT"
        const val ACTION_BACKGROUND_SYNC = "com.example.action.BACKGROUND_SYNC"
        const val ACTION_WIDGET_TICK = "com.example.action.WIDGET_TICK"

        const val EXTRA_LOCATION_NAME = "extra_location_name"
        const val EXTRA_QUEUE_ID = "extra_queue_id"
        const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
        const val EXTRA_START_TEXT = "extra_start_text"
        const val EXTRA_END_TEXT = "extra_end_text"
        const val EXTRA_IS_POSSIBLE = "extra_is_possible"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        private const val MAX_SCHEDULED_ALERTS = 12
        private const val ALERT_REQUEST_CODE_BASE = 2000
        private const val SYNC_REQUEST_CODE = 3001
        private const val WIDGET_TICK_REQUEST_CODE = 3002
    }

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun rescheduleOutageAlerts(schedule: RegionSchedule?, settings: UserSettings) {
        cancelAllOutageAlerts()
        if (schedule == null || !settings.notificationsEnabled) return

        val region = OblenergoCatalog.findById(settings.regionId)
        val locationName = settings.displayLocationName(region)
        val events = ScheduleCalculator.computeUpcomingAlerts(
            schedule = schedule,
            leadMinutes = settings.alertLeadMinutes,
            notifyPossible = settings.notifyPossibleOutages
        ).take(MAX_SCHEDULED_ALERTS)

        events.forEachIndexed { index, event ->
            val requestCode = ALERT_REQUEST_CODE_BASE + index
            val intent = Intent(context, OutageAlertReceiver::class.java).apply {
                action = ACTION_OUTAGE_ALERT
                putExtra(EXTRA_LOCATION_NAME, locationName)
                putExtra(EXTRA_QUEUE_ID, settings.queueId)
                putExtra(EXTRA_LEAD_MINUTES, settings.alertLeadMinutes)
                putExtra(EXTRA_START_TEXT, ScheduleCalculator.formatMinute(event.startMinute))
                putExtra(EXTRA_END_TEXT, ScheduleCalculator.formatMinute(event.endMinute))
                putExtra(EXTRA_IS_POSSIBLE, event.isPossible)
                putExtra(EXTRA_NOTIFICATION_ID, 4000 + index)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // Play-policy compliant Doze-safe scheduling without restricted USE_EXACT_ALARM
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                event.alertTriggerMillis,
                pendingIntent
            )
        }
    }

    fun cancelAllOutageAlerts() {
        for (index in 0 until MAX_SCHEDULED_ALERTS) {
            val intent = Intent(context, OutageAlertReceiver::class.java).apply {
                action = ACTION_OUTAGE_ALERT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                ALERT_REQUEST_CODE_BASE + index,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    fun scheduleNextBackgroundSync(intervalMinutes: Int) {
        val safeMinutes = intervalMinutes.coerceIn(5, 180)
        val triggerAt = System.currentTimeMillis() + safeMinutes * 60_000L
        val intent = Intent(context, OutageAlertReceiver::class.java).apply {
            action = ACTION_BACKGROUND_SYNC
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            SYNC_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent
        )
    }

    fun scheduleNextWidgetTick() {
        // Refresh widget at the next 15-minute mark so countdown & timeline needle stay current
        val now = System.currentTimeMillis()
        val fifteenMinMs = 15 * 60_000L
        val nextTick = ((now / fifteenMinMs) + 1) * fifteenMinMs + 2_000L
        val intent = Intent(context, OutageAlertReceiver::class.java).apply {
            action = ACTION_WIDGET_TICK
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            WIDGET_TICK_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextTick,
            pendingIntent
        )
    }
}
