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
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.UserSettings
import com.example.data.model.WidgetThemeMode
import com.example.data.repository.ScheduleRepository
import com.example.domain.ScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SvitloAppWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.action.REFRESH_WIDGET"
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val TAB_HISTORY = "history"

        fun updateAllWidgets(context: Context) {
            SvitloClockAppWidgetProvider.updateAllClockWidgets(context)
            CompactWidgetsUpdater.updateAllCompactWidgets(context)

            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SvitloAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                val repo = ScheduleRepository(context.applicationContext)
                val settings = repo.getSettings()
                val schedule = repo.getCachedSchedule(settings.regionId, settings.queueId)
                val recentHistory = repo.getRecentHistory(settings.regionId, limit = 2)
                for (widgetId in ids) {
                    val options = manager.getAppWidgetOptions(widgetId)
                    val views = buildRemoteViews(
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

        fun buildRemoteViews(
            context: Context,
            appWidgetId: Int,
            settings: UserSettings,
            schedule: RegionSchedule?,
            recentHistory: List<OutageHistoryRecord>,
            options: Bundle? = null
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_svitlo)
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

            // Apply theme styling
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
            )
            views.setTextColor(
                R.id.widget_region_queue,
                if (isDark) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A")
            )
            views.setTextColor(
                R.id.widget_next_event,
                if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
            )
            views.setTextColor(
                R.id.widget_intervals_summary,
                if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
            )
            views.setTextColor(
                R.id.widget_updated_time,
                Color.parseColor("#64748B")
            )
            views.setTextColor(
                R.id.widget_history_row,
                if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
            )
            views.setTextColor(
                R.id.widget_hours_on,
                if (isDark) Color.parseColor("#34D399") else Color.parseColor("#047857")
            )
            views.setTextColor(
                R.id.widget_hours_off,
                if (isDark) Color.parseColor("#F87171") else Color.parseColor("#B91C1C")
            )

            views.setTextViewText(
                R.id.widget_region_queue,
                "$locationLabel • Черга ${settings.queueId} ▾"
            )

            // Click on root -> open MainActivity
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPi)

            // Click on region/city header -> open WidgetConfigureActivity for manual city/region selection!
            val configIntent = Intent(context, WidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val configPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_region_btn, configPi)

            // Click on refresh button -> immediate refresh from Oblenergo
            val refreshIntent = Intent(context, SvitloAppWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            // Click on history footer -> open History tab directly
            val historyIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_TAB, TAB_HISTORY)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val historyPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 4,
                historyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_history_row, historyPi)

            if (schedule == null) {
                views.setTextViewText(R.id.widget_status_badge, "Очікування")
                views.setInt(R.id.widget_status_badge, "setBackgroundResource", R.drawable.widget_pill_possible)
                views.setTextColor(R.id.widget_status_badge, Color.parseColor("#F59E0B"))
                views.setTextViewText(R.id.widget_next_event, "Натисніть ↻")
                views.setTextViewText(R.id.widget_hours_on, "⚡ Є: —")
                views.setTextViewText(R.id.widget_hours_off, "✕ Немає: —")
                views.setTextViewText(R.id.widget_intervals_summary, "Натисніть для завантаження графіка")
                views.setTextViewText(R.id.widget_updated_time, "")
                views.setViewVisibility(R.id.widget_alert_chip, View.GONE)

                val emptyBitmap = WidgetTimelineBitmapRenderer.render(
                    slots = emptyList(),
                    currentMinuteOfDay = ScheduleCalculator.currentMinuteOfDay(),
                    isDark = isDark
                )
                views.setImageViewBitmap(R.id.widget_timeline_image, emptyBitmap)
            } else {
                val live = ScheduleCalculator.computeLiveState(
                    schedule = schedule,
                    leadMinutes = settings.alertLeadMinutes,
                    notifyPossible = settings.notifyPossibleOutages,
                    notificationsEnabled = settings.notificationsEnabled
                )

                val (badgeText, badgeBg, badgeColor) = when {
                    live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> Triple(
                        "Аварійні",
                        R.drawable.widget_pill_off,
                        Color.parseColor("#F87171")
                    )
                    live.currentSlotType == SlotType.DEFINITE_OUTAGE -> Triple(
                        "Відключення",
                        R.drawable.widget_pill_off,
                        Color.parseColor("#F87171")
                    )
                    live.currentSlotType == SlotType.POSSIBLE_OUTAGE -> Triple(
                        "Можливе",
                        R.drawable.widget_pill_possible,
                        Color.parseColor("#FBBF24")
                    )
                    else -> Triple(
                        "Світло є",
                        R.drawable.widget_pill_on,
                        if (isDark) Color.parseColor("#34D399") else Color.parseColor("#059669")
                    )
                }

                views.setTextViewText(R.id.widget_status_badge, badgeText)
                views.setInt(R.id.widget_status_badge, "setBackgroundResource", badgeBg)
                views.setTextColor(R.id.widget_status_badge, badgeColor)

                val nextText = when {
                    live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Екстрені вимкнення"
                    live.nextChangeMinute != null && live.secondsUntilNextChange != null -> {
                        val actionVerb = when (live.nextChangeSlotType) {
                            SlotType.POWER_ON -> "Світло о"
                            SlotType.POSSIBLE_OUTAGE -> "Можл. о"
                            SlotType.DEFINITE_OUTAGE -> "Вимкн. о"
                            null -> if (live.currentSlotType == SlotType.DEFINITE_OUTAGE) "Світло о" else "Вимкн. о"
                        }
                        val timeStr = ScheduleCalculator.formatMinute(live.nextChangeMinute)
                        val deltaStr = ScheduleCalculator.formatCountdownShortUk(live.secondsUntilNextChange)
                        "$actionVerb $timeStr ($deltaStr)"
                    }
                    else -> "Без відключень сьогодні"
                }
                views.setTextViewText(R.id.widget_next_event, nextText)
                views.setTextViewText(
                    R.id.widget_updated_time,
                    ScheduleCalculator.formatTimeMillisUk(schedule.fetchedAtMillis)
                )

                // Explicit daily ON / OFF hours summary
                views.setTextViewText(
                    R.id.widget_hours_on,
                    "⚡ Є: ${ScheduleCalculator.formatDurationUk(live.totalPowerMinutesToday)}"
                )
                views.setTextViewText(
                    R.id.widget_hours_off,
                    "✕ Немає: ${ScheduleCalculator.formatDurationUk(live.totalOutageMinutesToday)}"
                )

                val bitmap = WidgetTimelineBitmapRenderer.render(
                    slots = schedule.today.slots,
                    currentMinuteOfDay = ScheduleCalculator.currentMinuteOfDay(),
                    isDark = isDark
                )
                views.setImageViewBitmap(R.id.widget_timeline_image, bitmap)

                val outages = schedule.today.outageSlots(includePossible = false)
                val summary = if (outages.isEmpty()) {
                    "Сьогодні відключень не заплановано"
                } else {
                    "Вимкн.: " + outages.joinToString(", ") {
                        "${ScheduleCalculator.formatMinute(it.startMinute)}–${ScheduleCalculator.formatMinute(it.endMinute)}"
                    }
                }
                views.setTextViewText(R.id.widget_intervals_summary, summary)

                if (settings.notificationsEnabled && live.nextAlertTimeText != null) {
                    views.setViewVisibility(R.id.widget_alert_chip, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_alert_chip,
                        "🔔 ${live.nextAlertTimeText} (-${settings.alertLeadMinutes}хв)"
                    )
                } else if (settings.notificationsEnabled) {
                    views.setViewVisibility(R.id.widget_alert_chip, View.VISIBLE)
                    views.setTextViewText(R.id.widget_alert_chip, "🔔 -${settings.alertLeadMinutes}хв")
                } else {
                    views.setViewVisibility(R.id.widget_alert_chip, View.GONE)
                }
            }

            // Show saved Outage History right inside the widget!
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 130) ?: 130
            if (recentHistory.isNotEmpty()) {
                val maxItems = if (minHeightDp >= 175) 2 else 1
                val historyLines = recentHistory.take(maxItems).joinToString("\n") { rec ->
                    val dateStr = ScheduleCalculator.formatShortDateUk(rec.dateIso)
                    val startStr = ScheduleCalculator.formatMinute(rec.startMinute)
                    val durStr = ScheduleCalculator.formatDurationUk(rec.durationMinutes)
                    "Історія: $dateStr о $startStr • $durStr"
                }
                views.setViewVisibility(R.id.widget_history_row, View.VISIBLE)
                views.setTextViewText(R.id.widget_history_row, historyLines)
            } else {
                views.setViewVisibility(R.id.widget_history_row, View.GONE)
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
                updateAllWidgets(context.applicationContext)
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
        updateAllWidgets(context.applicationContext)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val repo = ScheduleRepository(context.applicationContext)
                    repo.refreshCurrentSchedule()
                    updateAllWidgets(context.applicationContext)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
