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
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.UserSettings
import com.example.domain.ScheduleCalculator
import com.example.ui.theme.OutageCrimson
import com.example.ui.theme.PossibleSlateAmber
import com.example.ui.theme.VoltEmerald
import com.example.ui.theme.VoltageAmber
import com.example.widget.WidgetTimelineBitmapRenderer

private fun compactHoursLabel(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}г${m}х"
        h > 0 -> "${h}г"
        else -> "${m}хв"
    }
}

private fun nextVerbShort(liveState: LivePowerState): String = when (liveState.nextChangeSlotType) {
    SlotType.POWER_ON -> "Світло"
    SlotType.POSSIBLE_OUTAGE -> "Можл."
    SlotType.DEFINITE_OUTAGE -> "Вимкн."
    null -> if (liveState.currentSlotType == SlotType.DEFINITE_OUTAGE) "Світло" else "Вимкн."
}

private fun compactBadge(
    liveState: LivePowerState?,
    isDarkPreview: Boolean,
    shortLabel: Boolean
): Triple<String, Color, Color> {
    val onTextColor = if (isDarkPreview) Color(0xFF34D399) else Color(0xFF047857)
    return when {
        liveState == null -> Triple(
            if (shortLabel) "…" else "Очікування",
            PossibleSlateAmber,
            PossibleSlateAmber.copy(alpha = 0.16f)
        )
        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> Triple(
            if (shortLabel) "✕ Авар." else "Аварійні",
            OutageCrimson,
            OutageCrimson.copy(alpha = 0.18f)
        )
        liveState.currentSlotType == SlotType.DEFINITE_OUTAGE -> Triple(
            if (shortLabel) "✕ Немає" else "Відключення",
            OutageCrimson,
            OutageCrimson.copy(alpha = 0.18f)
        )
        liveState.currentSlotType == SlotType.POSSIBLE_OUTAGE -> Triple(
            if (shortLabel) "~ Можл." else "Можливе",
            PossibleSlateAmber,
            PossibleSlateAmber.copy(alpha = 0.18f)
        )
        else -> Triple(
            if (shortLabel) "⚡ Є" else "Світло є",
            onTextColor,
            VoltEmerald.copy(alpha = 0.16f)
        )
    }
}

/**
 * WYSIWYG Live Preview for the 2×2 Compact Square Tile widget.
 */
@Composable
fun CompactSquareWidgetPreviewCard(
    region: OblenergoRegion,
    settings: UserSettings,
    schedule: RegionSchedule?,
    liveState: LivePowerState?,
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
    val (badgeText, badgeFg, badgeBg) = compactBadge(liveState, isDarkPreview, shortLabel = false)
    val nowMin = ScheduleCalculator.currentMinuteOfDay()
    val slots = schedule?.today?.slots ?: emptyList()

    val stripBmp = remember(slots, nowMin, isDarkPreview) {
        WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = slots,
            currentMinuteOfDay = nowMin,
            isDark = isDarkPreview,
            showCurrentTimeNeedle = true,
            showHourLabels = true,
            widthPx = 420,
            heightPx = 56
        ).asImageBitmap()
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 186.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRegionClick),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = VoltageAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "$locationLabel • ${settings.queueId} ▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRefreshClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Оновити",
                            tint = textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(badgeBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val nextTime = when {
                        liveState == null -> "Натисніть ↻"
                        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Екстрені вимкн."
                        liveState.nextChangeMinute != null ->
                            "${nextVerbShort(liveState)} о ${ScheduleCalculator.formatMinute(liveState.nextChangeMinute)}"
                        else -> "Без відключень"
                    }
                    val countdown = when {
                        liveState == null -> "Немає даних"
                        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Графік не діє"
                        liveState.secondsUntilNextChange != null ->
                            "через ${ScheduleCalculator.formatCountdownShortUk(liveState.secondsUntilNextChange)}"
                        else -> "до кінця доби"
                    }
                    Text(
                        text = nextTime,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = countdown,
                        style = MaterialTheme.typography.labelSmall,
                        color = textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Image(
                        bitmap = stripBmp,
                        contentDescription = "24-годинна міні-шкала",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (liveState != null) "⚡ ${compactHoursLabel(liveState.totalPowerMinutesToday)}" else "⚡ —",
                            style = MaterialTheme.typography.labelSmall,
                            color = onTextColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (liveState != null) "✕ ${compactHoursLabel(liveState.totalOutageMinutesToday)}" else "✕ —",
                            style = MaterialTheme.typography.labelSmall,
                            color = offTextColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * WYSIWYG Live Preview for the 3×1 Narrow Strip widget (1 row tall × 3 cells wide).
 */
@Composable
fun StripWidgetPreviewCard(
    region: OblenergoRegion,
    settings: UserSettings,
    schedule: RegionSchedule?,
    liveState: LivePowerState?,
    isDarkPreview: Boolean,
    onRegionClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDarkPreview) Color(0xFF111827) else Color(0xFFF8FAFC)
    val borderColor = if (isDarkPreview) Color(0xFF1F2937) else Color(0xFFCBD5E1)
    val textPrimary = if (isDarkPreview) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isDarkPreview) Color(0xFF94A3B8) else Color(0xFF475569)

    val locationLabel = settings.displayLocationName(region)
    val (badgeText, badgeFg, badgeBg) = compactBadge(liveState, isDarkPreview, shortLabel = true)
    val nowMin = ScheduleCalculator.currentMinuteOfDay()
    val slots = schedule?.today?.slots ?: emptyList()

    val stripBmp = remember(slots, nowMin, isDarkPreview) {
        WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = slots,
            currentMinuteOfDay = nowMin,
            isDark = isDarkPreview,
            showCurrentTimeNeedle = true,
            showHourLabels = false,
            widthPx = 520,
            heightPx = 30
        ).asImageBitmap()
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$locationLabel ${settings.queueId} ▾",
                        style = MaterialTheme.typography.labelMedium,
                        color = textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRegionClick)
                    )
                    Spacer(Modifier.width(6.dp))
                    val nextText = when {
                        liveState == null -> "Оновити ↻"
                        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Аварійні"
                        liveState.nextChangeMinute != null && liveState.secondsUntilNextChange != null ->
                            "${nextVerbShort(liveState)} ${ScheduleCalculator.formatMinute(liveState.nextChangeMinute)} (${
                                ScheduleCalculator.formatCountdownShortUk(liveState.secondsUntilNextChange)
                            })"
                        else -> "Без вимкн."
                    }
                    Text(
                        text = nextText,
                        style = MaterialTheme.typography.labelMedium,
                        color = textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRefreshClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Оновити",
                            tint = textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = stripBmp,
                        contentDescription = "24-годинна міні-шкала",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    val hoursSummary = if (liveState != null) {
                        "⚡${compactHoursLabel(liveState.totalPowerMinutesToday)} ✕${compactHoursLabel(liveState.totalOutageMinutesToday)}"
                    } else "⚡— ✕—"
                    Text(
                        text = hoursSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * WYSIWYG Live Preview for the 2×1 Ultra-Compact Mini Badge widget.
 */
@Composable
fun MiniBadgeWidgetPreviewCard(
    region: OblenergoRegion,
    settings: UserSettings,
    schedule: RegionSchedule?,
    liveState: LivePowerState?,
    isDarkPreview: Boolean,
    onRegionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDarkPreview) Color(0xFF111827) else Color(0xFFF8FAFC)
    val borderColor = if (isDarkPreview) Color(0xFF1F2937) else Color(0xFFCBD5E1)
    val textPrimary = if (isDarkPreview) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isDarkPreview) Color(0xFF94A3B8) else Color(0xFF475569)

    val locationLabel = settings.displayLocationName(region)
    val (badgeText, badgeFg, badgeBg) = compactBadge(liveState, isDarkPreview, shortLabel = true)
    val nowMin = ScheduleCalculator.currentMinuteOfDay()
    val slots = schedule?.today?.slots ?: emptyList()

    val stripBmp = remember(slots, nowMin, isDarkPreview) {
        WidgetTimelineBitmapRenderer.renderCompactStrip(
            slots = slots,
            currentMinuteOfDay = nowMin,
            isDark = isDarkPreview,
            showCurrentTimeNeedle = true,
            showHourLabels = false,
            widthPx = 320,
            heightPx = 22
        ).asImageBitmap()
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 186.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val nextTime = when {
                        liveState == null -> "—"
                        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "Авар."
                        liveState.nextChangeMinute != null -> "→ ${ScheduleCalculator.formatMinute(liveState.nextChangeMinute)}"
                        else -> "24г"
                    }
                    Text(
                        text = nextTime,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$locationLabel ${settings.queueId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onRegionClick)
                    )
                    Spacer(Modifier.width(4.dp))
                    val countdown = when {
                        liveState == null -> "…"
                        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "!"
                        liveState.secondsUntilNextChange != null ->
                            ScheduleCalculator.formatCountdownShortUk(liveState.secondsUntilNextChange)
                        else -> "Ок"
                    }
                    Text(
                        text = countdown,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    )
                }

                Image(
                    bitmap = stripBmp,
                    contentDescription = "24-годинна міні-шкала",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                )
            }
        }
    }
}
