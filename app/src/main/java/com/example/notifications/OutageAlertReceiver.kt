package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.repository.ScheduleRepository
import com.example.widget.SvitloAppWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class OutageAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            OutageAlertScheduler.ACTION_OUTAGE_ALERT -> {
                val locationName = intent.getStringExtra(OutageAlertScheduler.EXTRA_LOCATION_NAME) ?: "Регіон"
                val queueId = intent.getStringExtra(OutageAlertScheduler.EXTRA_QUEUE_ID) ?: "1.1"
                val leadMinutes = intent.getIntExtra(OutageAlertScheduler.EXTRA_LEAD_MINUTES, 30)
                val startText = intent.getStringExtra(OutageAlertScheduler.EXTRA_START_TEXT) ?: "--:--"
                val endText = intent.getStringExtra(OutageAlertScheduler.EXTRA_END_TEXT) ?: "--:--"
                val isPossible = intent.getBooleanExtra(OutageAlertScheduler.EXTRA_IS_POSSIBLE, false)
                val notifId = intent.getIntExtra(OutageAlertScheduler.EXTRA_NOTIFICATION_ID, 4000)

                OutageNotificationHelper.showOutageWarning(
                    context = context,
                    notificationId = notifId,
                    locationName = locationName,
                    queueId = queueId,
                    leadMinutes = leadMinutes,
                    startText = startText,
                    endText = endText,
                    isPossible = isPossible
                )
            }

            OutageAlertScheduler.ACTION_BACKGROUND_SYNC -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = ScheduleRepository(context.applicationContext)
                        repo.refreshCurrentSchedule()
                        SvitloAppWidgetProvider.updateAllWidgets(context.applicationContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            OutageAlertScheduler.ACTION_WIDGET_TICK -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = ScheduleRepository(context.applicationContext)
                        val settings = repo.getSettings()
                        val cached = repo.getCachedSchedule(settings.regionId, settings.queueId)
                        if (cached != null) {
                            val region = com.example.data.model.OblenergoCatalog.findById(settings.regionId)
                            repo.archiveCompletedOutages(cached, region.nameUk)
                        }
                        repo.alertScheduler.scheduleNextWidgetTick()
                        SvitloAppWidgetProvider.updateAllWidgets(context.applicationContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = ScheduleRepository(context.applicationContext)
                        repo.rescheduleFromCache()
                        SvitloAppWidgetProvider.updateAllWidgets(context.applicationContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
