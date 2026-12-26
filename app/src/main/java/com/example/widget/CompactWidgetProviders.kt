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
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.model.LivePowerState
import com.example.data.model.OblenergoCatalog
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

/**
 * Shared base & updater for compact home screen widget variants:
 * - 2×2 Square Tile (SvitloCompactSquareWidgetProvider)
 * - 3×1 Narrow Strip (SvitloStripWidgetProvider)
 * - 2×1 Mini Badge (SvitloMiniBadgeWidgetProvider)
 */
object CompactWidgetsUpdater {

    fun updateAllCompactWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val squareIds = manager.getAppWidgetIds(ComponentName(context, SvitloCompactSquareWidgetProvider::class.java))
        val stripIds = manager.getAppWidgetIds(ComponentName(context, SvitloStripWidgetProvider::class.java))
        val badgeIds = manager.getAppWidgetIds(ComponentName(context, SvitloMiniBadgeWidgetProvider::class.java))
        if (squareIds.isEmpty() && stripIds.isEmpty() && badgeIds.isEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            val appCtx = context.applicationContext
            val repo = ScheduleRepository(appCtx)
            val settings = repo.getSettings()
            val schedule = repo.getCachedSchedule(settings.regionId, settings.queueId)

            for (id in squareIds) {
                manager.updateAppWidget(id, buildCompactSquareViews(appCtx, id, settings, schedule))
            }
            for (id in stripIds) {
                manager.updateAppWidget(id, buildStripViews(appCtx, id, settings, schedule))
            }
            for (id in badgeIds) {
                manager.updateAppWidget(id, buildMiniBadgeViews(appCtx, id, settings, schedule))
            }
        }
    }

    internal fun isDarkTheme(context: Context, settings: UserSettings): Boolean =
        when (settings.widgetThemeMode) {
            WidgetThemeMode.DARK -> true
            WidgetThemeMode.LIGHT -> false
            WidgetThemeMode.SYSTEM -> {
                val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightMode == Configuration.UI_MODE_NIGHT_YES
            }
        }

    private fun statusStyle(live: LivePowerState?, isDark: Boolean, compactLabel: Boolean): Triple<String, Int, Int> {
        return when {
            live == null -> Triple(
                if (compactLabel) "…" else "Очікування",
                R.drawable.widget_pill_possible,
                Color.parseColor("#F59E0B")
            )
            live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> Triple(
                if (compactLabel) "✕ Авар." else "Аварійні",
                R.drawable.widget_pill_off,
                Color.parseColor("#F87171")
            )
            live.currentSlotType == SlotType.DEFINITE_OUTAGE -> Triple(
                if (compactLabel) "✕ Немає" else "Відключення",
                R.drawable.widget_pill_off,
                Color.parseColor("#F87171")
            )
            live.currentSlotType == SlotType.POSSIBLE_OUTAGE -> Triple(
                if (compactLabel) "~ Можл." else "Можливе",
                R.drawable.widget_pill_possible,
                Color.parseColor("#FBBF24")
            )
            else -> Triple(
                if (compactLabel) "⚡ Є" else "Світло є",
                R.drawable.widget_pill_on,
                if (isDark) Color.parseColor("#34D399") else Color.parseColor("#059669")
            )
        }
    }

    private fun nextChangeVerb(live: LivePowerState): String = when (live.nextChangeSlotType) {
        SlotType.POWER_ON -> "Світло"
        SlotType.POSSIBLE_OUTAGE -> "Можл."
        SlotType.DEFINITE_OUTAGE -> "Вимкн."
        null -> if (live.currentSlotType == SlotType.DEFINITE_OUTAGE) "Світло" else "Вимкн."
    }

    private fun formatHoursCompact(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return when {
            h > 0 && m > 0 -> "${h}г${m}х"
            h > 0 -> "${h}г"
            else -> "${m}хв"
        }
    }

    private fun wireCommonClicks(
        context: Context,
        views: RemoteViews,
        appWidgetId: Int,
        requestOffset: Int,
        rootId: Int,
        regionBtnId: Int,
        refreshBtnId: Int?,
        providerClass: Class<*>
    ) {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            appWidgetId * 10 + requestOffset + 1,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(rootId, openAppPi)

        val configIntent = Intent(context, WidgetConfigureActivity::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val configPi = PendingIntent.getActivity(
            context,
            appWidgetId * 10 + requestOffset + 2,
            configIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(regionBtnId, configPi)

        if (refreshBtnId != null) {
            val refreshIntent = Intent(context, providerClass).apply {
                action = SvitloAppWidgetProvider.ACTION_REFRESH_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + requestOffset + 3,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(refreshBtnId, refreshPi)
        }
    }

    fun buildCompactSquareViews(
        context: Context,
        appWidgetId: Int,
        settings: UserSettings,
        schedule: RegionSchedule?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_svitlo_mini_square)
        val isDark = isDarkTheme(context, settings)
        val region = OblenergoCatalog.findById(settings.regionId)
        val locationLabel = settings.displayLocationName(region)

        val primaryText = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val secondaryText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val onColor = if (isDark) Color.parseColor("#34D399") else Color.parseColor("#047857")
        val offColor = if (isDark) Color.parseColor("#F87171") else Color.parseColor("#B91C1C")

        views.setInt(
            R.id.mini_sq_root,
            "setBackgroundResource",
            if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        )
        views.setTextColor(R.id.mini_sq_region_queue, if (isDark) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A"))
        views.setTextColor(R.id.mini_sq_next_time, primaryText)
        views.setTextColor(R.id.mini_sq_countdown, secondaryText)
        views.setTextColor(R.id.mini_sq_hours_on, onColor)
        views.setTextColor(R.id.mini_sq_hours_off, offColor)
        views.setTextViewText(R.id.mini_sq_region_queue, "$locationLabel • ${settings.queueId} ▾")

        wireCommonClicks(
            context = context,
            views = views,
            appWidgetId = appWidgetId,
            requestOffset = 100,
            rootId = R.id.mini_sq_root,
            regionBtnId = R.id.mini_sq_region_btn,
            refreshBtnId = R.id.mini_sq_refresh_btn,
            providerClass = SvitloCompactSquareWidgetProvider::class.java
        )

        val live = schedule?.let {
            ScheduleCalculator.computeLiveState(
                schedule = it,
                leadMinutes = settings.alertLeadMinutes,
                notifyPossible = settings.notifyPossibleOutages,
                notificationsEnabled = settings.notificationsEnabled
            )
        }
        val (badgeText, badgeBg, badgeColor) = statusStyle(live, isDark, compactLabel = false)
        views.setTextViewText(R.id.mini_sq_status_badge, badgeText)
        views.setInt(R.id.mini_sq_status_badge, "setBackgroundResource", badgeBg)
        views.setTextColor(R.id.mini_sq_status_badge, badgeColor)

        if (live == null) {
            views.setTextViewText(R.id.mini_sq_next_time, "Натисніть ↻")
            views.setTextViewText(R.id.mini_sq_countdown, "Немає даних")
            views.setTextViewText(R.id.mini_sq_hours_on, "⚡ —")
            views.setTextViewText(R.id.mini_sq_hours_off, "✕ —")
        } else {
            val nextTimeLine = when {
                live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Екстрені вимкн."
                live.nextChangeMinute != null -> "${nextChangeVerb(live)} о ${ScheduleCalculator.formatMinute(live.nextChangeMinute)}"
                else -> "Без відключень"
            }
            val countdownLine = when {
                live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Графік не діє"
                live.secondsUntilNextChange != null -> "через ${ScheduleCalculator.formatCountdownShortUk(live.secondsUntilNextChange)}"
                else -> "до кінця доби"
            }
            views.setTextViewText(R.id.mini_sq_next_time, nextTimeLine)
            views.setTextViewText(R.id.mini_sq_countdown, countdownLine)
            views.setTextViewText(R.id.mini_sq_hours_on, "⚡ ${formatHoursCompact(live.totalPowerMinutesToday)}")
            views.setTextViewText(R.id.mini_sq_hours_off, "✕ ${formatHoursCompact(live.totalOutageMinutesToday)}")
        }

        val stripBmp = WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = schedule?.today?.slots ?: emptyList(),
            currentMinuteOfDay = ScheduleCalculator.currentMinuteOfDay(),
            isDark = isDark,
            showCurrentTimeNeedle = true,
            showHourLabels = true,
            widthPx = 420,
            heightPx = 56
        )
        views.setImageViewBitmap(R.id.mini_sq_timeline, stripBmp)
        return views
    }

    fun buildStripViews(
        context: Context,
        appWidgetId: Int,
        settings: UserSettings,
        schedule: RegionSchedule?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_svitlo_strip)
        val isDark = isDarkTheme(context, settings)
        val region = OblenergoCatalog.findById(settings.regionId)
        val locationLabel = settings.displayLocationName(region)

        val primaryText = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val secondaryText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

        views.setInt(
            R.id.strip_root,
            "setBackgroundResource",
            if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        )
        views.setTextColor(R.id.strip_region_btn, if (isDark) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A"))
        views.setTextColor(R.id.strip_next_event, primaryText)
        views.setTextColor(R.id.strip_hours_summary, secondaryText)
        views.setTextViewText(R.id.strip_region_btn, "$locationLabel ${settings.queueId} ▾")

        wireCommonClicks(
            context = context,
            views = views,
            appWidgetId = appWidgetId,
            requestOffset = 200,
            rootId = R.id.strip_root,
            regionBtnId = R.id.strip_region_btn,
            refreshBtnId = R.id.strip_refresh_btn,
            providerClass = SvitloStripWidgetProvider::class.java
        )

        val live = schedule?.let {
            ScheduleCalculator.computeLiveState(
                schedule = it,
                leadMinutes = settings.alertLeadMinutes,
                notifyPossible = settings.notifyPossibleOutages,
                notificationsEnabled = settings.notificationsEnabled
            )
        }
        val (badgeText, badgeBg, badgeColor) = statusStyle(live, isDark, compactLabel = true)
        views.setTextViewText(R.id.strip_status_badge, badgeText)
        views.setInt(R.id.strip_status_badge, "setBackgroundResource", badgeBg)
        views.setTextColor(R.id.strip_status_badge, badgeColor)

        if (live == null) {
            views.setTextViewText(R.id.strip_next_event, "Оновити ↻")
            views.setTextViewText(R.id.strip_hours_summary, "⚡— ✕—")
        } else {
            val nextText = when {
                live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Аварійні"
                live.nextChangeMinute != null && live.secondsUntilNextChange != null -> {
                    val time = ScheduleCalculator.formatMinute(live.nextChangeMinute)
                    val delta = ScheduleCalculator.formatCountdownShortUk(live.secondsUntilNextChange)
                    "${nextChangeVerb(live)} $time ($delta)"
                }
                else -> "Без вимкн."
            }
            views.setTextViewText(R.id.strip_next_event, nextText)
            views.setTextViewText(
                R.id.strip_hours_summary,
                "⚡${formatHoursCompact(live.totalPowerMinutesToday)} ✕${formatHoursCompact(live.totalOutageMinutesToday)}"
            )
        }

        val stripBmp = WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = schedule?.today?.slots ?: emptyList(),
            currentMinuteOfDay = ScheduleCalculator.currentMinuteOfDay(),
            isDark = isDark,
            showCurrentTimeNeedle = true,
            showHourLabels = false,
            widthPx = 520,
            heightPx = 30
        )
        views.setImageViewBitmap(R.id.strip_timeline, stripBmp)
        return views
    }

    fun buildMiniBadgeViews(
        context: Context,
        appWidgetId: Int,
        settings: UserSettings,
        schedule: RegionSchedule?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_svitlo_mini_badge)
        val isDark = isDarkTheme(context, settings)
        val region = OblenergoCatalog.findById(settings.regionId)
        val locationLabel = settings.displayLocationName(region)

        val primaryText = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val secondaryText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

        views.setInt(
            R.id.badge_root,
            "setBackgroundResource",
            if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        )
        views.setTextColor(R.id.badge_next_time, primaryText)
        views.setTextColor(R.id.badge_region_btn, secondaryText)
        views.setTextColor(R.id.badge_countdown, if (isDark) Color.parseColor("#CBD5E1") else Color.parseColor("#334155"))
        views.setTextViewText(R.id.badge_region_btn, "$locationLabel ${settings.queueId}")

        wireCommonClicks(
            context = context,
            views = views,
            appWidgetId = appWidgetId,
            requestOffset = 300,
            rootId = R.id.badge_root,
            regionBtnId = R.id.badge_region_btn,
            refreshBtnId = null,
            providerClass = SvitloMiniBadgeWidgetProvider::class.java
        )

        val live = schedule?.let {
            ScheduleCalculator.computeLiveState(
                schedule = it,
                leadMinutes = settings.alertLeadMinutes,
                notifyPossible = settings.notifyPossibleOutages,
                notificationsEnabled = settings.notificationsEnabled
            )
        }
        val (badgeText, badgeBg, badgeColor) = statusStyle(live, isDark, compactLabel = true)
        views.setTextViewText(R.id.badge_status, badgeText)
        views.setInt(R.id.badge_status, "setBackgroundResource", badgeBg)
        views.setTextColor(R.id.badge_status, badgeColor)

        if (live == null) {
            views.setTextViewText(R.id.badge_next_time, "—")
            views.setTextViewText(R.id.badge_countdown, "…")
        } else {
            val nextTime = when {
                live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Авар."
                live.nextChangeMinute != null -> "→ ${ScheduleCalculator.formatMinute(live.nextChangeMinute)}"
                else -> "24г"
            }
            val countdown = when {
                live.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "!"
                live.secondsUntilNextChange != null -> ScheduleCalculator.formatCountdownShortUk(live.secondsUntilNextChange)
                else -> "Ок"
            }
            views.setTextViewText(R.id.badge_next_time, nextTime)
            views.setTextViewText(R.id.badge_countdown, countdown)
        }

        val stripBmp = WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = schedule?.today?.slots ?: emptyList(),
            currentMinuteOfDay = ScheduleCalculator.currentMinuteOfDay(),
            isDark = isDark,
            showCurrentTimeNeedle = true,
            showHourLabels = false,
            widthPx = 320,
            heightPx = 22
        )
        views.setImageViewBitmap(R.id.badge_timeline, stripBmp)
        return views
    }
}

abstract class BaseCompactWidgetProvider : AppWidgetProvider() {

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
        CompactWidgetsUpdater.updateAllCompactWidgets(context.applicationContext)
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

class SvitloCompactSquareWidgetProvider : BaseCompactWidgetProvider()
class SvitloStripWidgetProvider : BaseCompactWidgetProvider()
class SvitloMiniBadgeWidgetProvider : BaseCompactWidgetProvider()
