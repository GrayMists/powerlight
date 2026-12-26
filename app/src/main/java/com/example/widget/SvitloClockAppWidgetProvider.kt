package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.model.OblenergoCatalog
import com.example.data.model.OutageHistoryRecord
import com.example.data.model.RegionSchedule
import com.example.data.model.UserSettings
import com.example.data.model.WidgetThemeMode
import com.example.data.repository.ScheduleRepository
import com.example.domain.ScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SvitloClockAppWidgetProvider : AppWidgetProvider() {

    companion object {
        fun updateAllClockWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SvitloClockAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                val repo = ScheduleRepository(context.applicationContext)
                val settings = repo.getSettings()
                val schedule = repo.getCachedSchedule(settings.regionId, settings.queueId)
                val recentHistory = repo.getRecentHistory(settings.regionId, limit = 1)
                for (widgetId in ids) {
                    val options = manager.getAppWidgetOptions(widgetId)
                    val views = buildClockRemoteViews(
                        context = context.applicationContext,
                        appWidgetId = widgetId,
                        settings = settings,
                        schedule = schedule,
                        recentHistory = recentHistory,
                        options = options
                    )
                    manager.updateAppWidget(widgetId, views)
                }
            }
        }

        fun buildClockRemoteViews(
            context: Context,
            appWidgetId: Int,
            settings: UserSettings,
            schedule: RegionSchedule?,
            recentHistory: List<OutageHistoryRecord>,
            options: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_svitlo_clock)
            val region = OblenergoCatalog.findById(settings.regionId)
            val locationLabel = settings.displayLocationName(region)

            val isDark = when (settings.widgetThemeMode) {
                WidgetThemeMode.DARK -> true
                WidgetThemeMode.LIGHT -> false
                WidgetThemeMode.SYSTEM -> {
                    val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    nightMode == Configuration.UI_MODE_NIGHT_YES
                }
            }

            views.setInt(
                R.id.clock_widget_root,
                "setBackgroundResource",
                if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
            )
            views.setTextColor(
                R.id.clock_widget_region_queue,
                if (isDark) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A")
            )
            views.setTextColor(
                R.id.clock_widget_footer,
                if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
            )

            views.setTextViewText(
                R.id.clock_widget_region_queue,
                "$locationLabel • ${settings.queueId} ▾"
            )

            // Open app on root click
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 51,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.clock_widget_root, openAppPi)

            // Manual region/city selector on header click
            val configIntent = Intent(context, WidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val configPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 52,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.clock_widget_region_btn, configPi)

            // Manual refresh
            val refreshIntent = Intent(context, SvitloClockAppWidgetProvider::class.java).apply {
                action = SvitloAppWidgetProvider.ACTION_REFRESH_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 53,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.clock_widget_refresh_btn, refreshPi)

            val live = schedule?.let {
                ScheduleCalculator.computeLiveState(
                    schedule = it,
                    leadMinutes = settings.alertLeadMinutes,
                    notifyPossible = settings.notifyPossibleOutages,
                    notificationsEnabled = settings.notificationsEnabled
                )
            }

            val dialBitmap = WidgetClockBitmapRenderer.render(
                slots = schedule?.today?.slots ?: emptyList(),
                liveState = live,
                currentMinuteOfDay = ScheduleCalculator.currentMinuteOfDay(),
                isDark = isDark
            )
            views.setImageViewBitmap(R.id.clock_widget_dial_image, dialBitmap)

            val onText = if (live != null) {
                "⚡ Є: ${ScheduleCalculator.formatDurationUk(live.totalPowerMinutesToday)}"
            } else {
                "⚡ Є: —"
            }
            val offText = if (live != null) {
                "✕ Немає: ${ScheduleCalculator.formatDurationUk(live.totalOutageMinutesToday)}"
            } else {
                "✕ Немає: —"
            }
            views.setTextViewText(R.id.clock_widget_hours_on, onText)
            views.setTextViewText(R.id.clock_widget_hours_off, offText)
            views.setTextColor(
                R.id.clock_widget_hours_on,
                if (isDark) Color.parseColor("#34D399") else Color.parseColor("#047857")
            )
            views.setTextColor(
                R.id.clock_widget_hours_off,
                if (isDark) Color.parseColor("#F87171") else Color.parseColor("#B91C1C")
            )

            // Footer: alert or latest history item (hidden when resized down to compact 2x2 so the dial stays large)
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180) ?: 180
            val latestHistory = recentHistory.firstOrNull()
            when {
                minHeightDp < 155 -> {
                    views.setViewVisibility(R.id.clock_widget_footer, View.GONE)
                }
                settings.notificationsEnabled && live?.nextAlertTimeText != null -> {
                    views.setViewVisibility(R.id.clock_widget_footer, View.VISIBLE)
                    views.setTextViewText(
                        R.id.clock_widget_footer,
                        "🔔 Сповіщення о ${live.nextAlertTimeText} (-${settings.alertLeadMinutes}хв)"
                    )
                }
                latestHistory != null -> {
                    views.setViewVisibility(R.id.clock_widget_footer, View.VISIBLE)
                    views.setTextViewText(
                        R.id.clock_widget_footer,
                        "Попереднє: ${ScheduleCalculator.formatShortDateUk(latestHistory.dateIso)} о ${
                            ScheduleCalculator.formatMinute(latestHistory.startMinute)
                        } (${ScheduleCalculator.formatDurationUk(latestHistory.durationMinutes)})"
                    )
                }
                else -> {
                    views.setViewVisibility(R.id.clock_widget_footer, View.GONE)
                }
            }

            return views
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = ScheduleRepository(context.applicationContext)
                val settings = repo.getSettings()
                val cached = repo.getCachedSchedule(settings.regionId, settings.queueId)
                val maxAgeMs = settings.autoRefreshMinutes.coerceIn(5, 15) * 60_000L
                val isDateStale = cached != null && cached.today.dateIso != ScheduleCalculator.todayDateIso()
                if (cached == null || isDateStale || System.currentTimeMillis() - cached.fetchedAtMillis > maxAgeMs) {
                    repo.refreshCurrentSchedule()
                } else {
                    repo.alertScheduler.scheduleNextWidgetTick()
                }
                SvitloAppWidgetProvider.updateAllWidgets(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateAllClockWidgets(context.applicationContext)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == SvitloAppWidgetProvider.ACTION_REFRESH_WIDGET) {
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
    }
}
