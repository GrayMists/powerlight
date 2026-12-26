package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LivePowerState
import com.example.data.model.OblenergoRegion
import com.example.data.model.OutageHistoryRecord
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.UserSettings
import com.example.domain.ScheduleCalculator
import com.example.ui.theme.OutageCrimson
import com.example.ui.theme.PossibleSlateAmber
import com.example.ui.theme.VoltEmerald
import com.example.ui.theme.VoltageAmber
import com.example.widget.WidgetClockBitmapRenderer
import com.example.widget.WidgetTimelineBitmapRenderer

@Composable
fun HomeWidgetPreviewCard(
    region: OblenergoRegion,
    settings: UserSettings,
    schedule: RegionSchedule?,
    liveState: LivePowerState?,
    recentHistory: List<OutageHistoryRecord>,
    isDarkPreview: Boolean,
    expanded: Boolean,
    onRegionClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDarkPreview) Color(0xFF111827) else Color(0xFFF8FAFC)
    val borderColor = if (isDarkPreview) Color(0xFF1F2937) else Color(0xFFCBD5E1)
    val textPrimary = if (isDarkPreview) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isDarkPreview) Color(0xFF94A3B8) else Color(0xFF475569)
    val onTextColor = if (isDarkPreview) Color(0xFF34D399) else Color(0xFF047857)
    val offTextColor = if (isDarkPreview) Color(0xFFF87171) else Color(0xFFB91C1C)

    val locationLabel = settings.displayLocationName(region)

    val (badgeText, badgeFg, badgeBg) = when {
        liveState == null -> Triple("Очікування", PossibleSlateAmber, PossibleSlateAmber.copy(alpha = 0.16f))
        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS ->
            Triple("Аварійні", OutageCrimson, OutageCrimson.copy(alpha = 0.18f))
        liveState.currentSlotType == SlotType.DEFINITE_OUTAGE ->
            Triple("Відключення", OutageCrimson, OutageCrimson.copy(alpha = 0.18f))
        liveState.currentSlotType == SlotType.POSSIBLE_OUTAGE ->
            Triple("Можливе", PossibleSlateAmber, PossibleSlateAmber.copy(alpha = 0.18f))
        else -> Triple("Світло є", onTextColor, VoltEmerald.copy(alpha = 0.16f))
    }

    val nextText = when {
        liveState == null -> "Натисніть ↻"
        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Екстрені вимкнення"
        liveState.nextChangeMinute != null && liveState.secondsUntilNextChange != null -> {
            val verb = when (liveState.nextChangeSlotType) {
                SlotType.POWER_ON -> "Світло о"
                SlotType.POSSIBLE_OUTAGE -> "Можл. о"
                SlotType.DEFINITE_OUTAGE -> "Вимкн. о"
                null -> if (liveState.currentSlotType == SlotType.DEFINITE_OUTAGE) "Світло о" else "Вимкн. о"
            }
            "$verb ${ScheduleCalculator.formatMinute(liveState.nextChangeMinute)} (${
                ScheduleCalculator.formatCountdownShortUk(liveState.secondsUntilNextChange)
            })"
        }
        else -> "Без відключень сьогодні"
    }

    val nowMin = ScheduleCalculator.currentMinuteOfDay()
    val slots = schedule?.today?.slots ?: emptyList()
    val timelineBmp = remember(slots, nowMin, isDarkPreview) {
        WidgetTimelineBitmapRenderer.render(
            slots = slots,
            currentMinuteOfDay = nowMin,
            isDark = isDarkPreview
        ).asImageBitmap()
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Top bar: Region/City selector + Updated + Refresh
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRegionClick)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = VoltageAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "$locationLabel • Черга ${settings.queueId} ▾",
                        style = MaterialTheme.typography.titleSmall,
                        color = textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (schedule != null) {
                    Text(
                        text = ScheduleCalculator.formatTimeMillisUk(schedule.fetchedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = textSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRefreshClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Оновити",
                        tint = textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Status badge + Next change
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeFg,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = nextText,
                    style = MaterialTheme.typography.titleSmall,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // WYSIWYG high-clarity 24-hour timeline with exact transition times (11:30, 15:00) & 2h scale
            Image(
                bitmap = timelineBmp,
                contentDescription = "24-годинна шкала",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
            )

            // Daily ON / OFF hours pills + alert badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(VoltEmerald.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (liveState != null) {
                            "⚡ Є: ${ScheduleCalculator.formatDurationUk(liveState.totalPowerMinutesToday)}"
                        } else "⚡ Є: —",
                        style = MaterialTheme.typography.labelSmall,
                        color = onTextColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(OutageCrimson.copy(alpha = 0.18f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (liveState != null) {
                            "✕ Немає: ${ScheduleCalculator.formatDurationUk(liveState.totalOutageMinutesToday)}"
                        } else "✕ Немає: —",
                        style = MaterialTheme.typography.labelSmall,
                        color = offTextColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (settings.notificationsEnabled) {
                    Spacer(Modifier.weight(1f))
                    val chipText = liveState?.nextAlertTimeText?.let {
                        "🔔 $it (-${settings.alertLeadMinutes}хв)"
                    } ?: "🔔 -${settings.alertLeadMinutes}хв"
                    Text(
                        text = chipText,
                        style = MaterialTheme.typography.labelSmall,
                        color = VoltageAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Intervals text summary
            val outages = schedule?.today?.outageSlots(false).orEmpty()
            val summary = if (outages.isEmpty()) {
                "Сьогодні відключень не заплановано"
            } else {
                "Вимкн.: " + outages.joinToString(", ") {
                    "${ScheduleCalculator.formatMinute(it.startMinute)}–${ScheduleCalculator.formatMinute(it.endMinute)}"
                }
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // History preview row inside widget
            if (recentHistory.isNotEmpty()) {
                val limit = if (expanded) 2 else 1
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    recentHistory.take(limit).forEach { rec ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Історія: ${ScheduleCalculator.formatShortDateUk(rec.dateIso)} о ${
                                    ScheduleCalculator.formatMinute(rec.startMinute)
                                } • ${ScheduleCalculator.formatDurationUk(rec.durationMinutes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClockWidgetPreviewCard(
    region: OblenergoRegion,
    settings: UserSettings,
    schedule: RegionSchedule?,
    liveState: LivePowerState?,
    recentHistory: List<OutageHistoryRecord>,
    isDarkPreview: Boolean,
    onRegionClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDarkPreview) Color(0xFF111827) else Color(0xFFF8FAFC)
    val borderColor = if (isDarkPreview) Color(0xFF1F2937) else Color(0xFFCBD5E1)
    val textPrimary = if (isDarkPreview) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isDarkPreview) Color(0xFF94A3B8) else Color(0xFF475569)
    val onTextColor = if (isDarkPreview) Color(0xFF34D399) else Color(0xFF047857)
    val offTextColor = if (isDarkPreview) Color(0xFFF87171) else Color(0xFFB91C1C)

    val locationLabel = settings.displayLocationName(region)
    val nowMin = ScheduleCalculator.currentMinuteOfDay()
    val slots = schedule?.today?.slots ?: emptyList()

    val clockBmp = remember(slots, liveState, nowMin, isDarkPreview) {
        WidgetClockBitmapRenderer.render(
            slots = slots,
            liveState = liveState,
            currentMinuteOfDay = nowMin,
            isDark = isDarkPreview
        ).asImageBitmap()
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 290.dp)
                .fillMaxWidth()
                .aspectRatio(0.95f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top compact header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onRegionClick)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = VoltageAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "$locationLabel • ${settings.queueId} ▾",
                            style = MaterialTheme.typography.labelLarge,
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onRefreshClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Оновити",
                            tint = textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // 24-hour Circular Clock Dial
                Image(
                    bitmap = clockBmp,
                    contentDescription = "Круговий 24-годинний годинник відключень",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                )

                // Daily ON / OFF totals pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(VoltEmerald.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (liveState != null) {
                                "⚡ Є: ${ScheduleCalculator.formatDurationUk(liveState.totalPowerMinutesToday)}"
                            } else "⚡ Є: —",
                            style = MaterialTheme.typography.labelSmall,
                            color = onTextColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(OutageCrimson.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (liveState != null) {
                                "✕ Немає: ${ScheduleCalculator.formatDurationUk(liveState.totalOutageMinutesToday)}"
                            } else "✕ Немає: —",
                            style = MaterialTheme.typography.labelSmall,
                            color = offTextColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val latestHistory = recentHistory.firstOrNull()
                val footerText = when {
                    settings.notificationsEnabled && liveState?.nextAlertTimeText != null ->
                        "🔔 Сповіщення о ${liveState.nextAlertTimeText} (-${settings.alertLeadMinutes}хв)"
                    latestHistory != null ->
                        "Попереднє: ${ScheduleCalculator.formatShortDateUk(latestHistory.dateIso)} о ${
                            ScheduleCalculator.formatMinute(latestHistory.startMinute)
                        } (${ScheduleCalculator.formatDurationUk(latestHistory.durationMinutes)})"
                    else -> null
                }
                if (footerText != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = footerText,
                        style = MaterialTheme.typography.labelSmall,
                        color = textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
