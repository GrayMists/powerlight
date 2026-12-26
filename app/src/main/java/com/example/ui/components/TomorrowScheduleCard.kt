package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DaySchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.domain.ScheduleCalculator
import com.example.ui.theme.OutageCrimson
import com.example.ui.theme.PossibleSlateAmber
import com.example.ui.theme.VoltEmerald
import com.example.widget.WidgetTimelineBitmapRenderer

/**
 * Compact preview card displayed directly on the "Today" tab so tomorrow's schedule
 * is immediately visible at a glance without having to hunt for a tab.
 */
@Composable
fun TomorrowOverviewCard(
    tomorrow: DaySchedule?,
    tomorrowDateIso: String,
    isRefreshing: Boolean,
    onOpenTomorrowTab: () -> Unit,
    onRefresh: () -> Unit,
    onOpenOfficialSite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val publishedTomorrow = tomorrow?.takeIf { it.status != ScheduleStatus.WAITING_FOR_SCHEDULE }
    val isPublished = publishedTomorrow != null
    val dateLabel = remember(tomorrowDateIso) {
        ScheduleCalculator.formatWeekdayShortDateUk(tomorrowDateIso)
    }
    val isDark = isSystemInDarkTheme()

    val normalized = remember(publishedTomorrow) {
        if (publishedTomorrow != null) ScheduleCalculator.normalizeSlots(publishedTomorrow.slots) else emptyList()
    }
    val halfHours = remember(normalized) {
        if (normalized.isNotEmpty()) ScheduleCalculator.toHalfHourArray(normalized) else null
    }
    var inspectedIndex by remember(tomorrow) { mutableStateOf<Int?>(null) }

    val totalOutageMin = remember(normalized) {
        normalized.filter { it.type == SlotType.DEFINITE_OUTAGE }.sumOf { it.durationMinutes }
    }
    val totalPossibleMin = remember(normalized) {
        normalized.filter { it.type == SlotType.POSSIBLE_OUTAGE }.sumOf { it.durationMinutes }
    }
    val totalPowerMin = (1440 - totalOutageMin).coerceAtLeast(0)
    val outageWindows = remember(normalized) {
        normalized.filter { it.type == SlotType.DEFINITE_OUTAGE }
    }

    val badgeColor = when {
        !isPublished -> MaterialTheme.colorScheme.onSurfaceVariant
        totalOutageMin == 0 && totalPossibleMin == 0 -> VoltEmerald
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeBg = when {
        !isPublished -> MaterialTheme.colorScheme.surfaceVariant
        totalOutageMin == 0 && totalPossibleMin == 0 -> VoltEmerald.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeText = when {
        !isPublished -> stringResource(R.string.tomorrow_badge_waiting)
        totalOutageMin == 0 && totalPossibleMin == 0 -> stringResource(R.string.tomorrow_badge_no_outages)
        else -> stringResource(R.string.tomorrow_badge_published)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPublished) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tomorrow_overview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card header: Tomorrow title + date + status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isPublished) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPublished) Icons.Rounded.EventAvailable else Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = if (isPublished) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.tomorrow_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (isPublished && halfHours != null) {
                val tomorrowBitmap = remember(normalized, isDark) {
                    WidgetTimelineBitmapRenderer.render(
                        slots = normalized,
                        currentMinuteOfDay = 0,
                        isDark = isDark,
                        showCurrentTimeNeedle = false,
                        widthPx = 960,
                        heightPx = 188
                    ).asImageBitmap()
                }

                val inspectedText = inspectedIndex?.let { idx ->
                    val start = ScheduleCalculator.formatMinute(idx * 30)
                    val end = ScheduleCalculator.formatMinute((idx + 1) * 30)
                    val label = when (halfHours[idx]) {
                        SlotType.POWER_ON -> "Світло є"
                        SlotType.DEFINITE_OUTAGE -> "Відключення"
                        SlotType.POSSIBLE_OUTAGE -> "Можливе"
                    }
                    "Завтра $start–$end • $label"
                }

                if (inspectedText != null) {
                    Text(
                        text = inspectedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Image(
                    bitmap = tomorrowBitmap,
                    contentDescription = stringResource(R.string.tomorrow_section_title),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .pointerInput(halfHours) {
                            detectTapGestures { offset ->
                                val idx = ((offset.x / size.width) * 48f).toInt().coerceIn(0, 47)
                                inspectedIndex = if (inspectedIndex == idx) null else idx
                            }
                        }
                )

                // Tomorrow summary pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VoltEmerald.copy(alpha = 0.13f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "⚡ Є: ${ScheduleCalculator.formatDurationUk(totalPowerMin)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = VoltEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = OutageCrimson.copy(alpha = 0.13f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "✕ Немає: ${ScheduleCalculator.formatDurationUk(totalOutageMin)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = OutageCrimson,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    if (totalPossibleMin > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PossibleSlateAmber.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "~ ${ScheduleCalculator.formatDurationUk(totalPossibleMin)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PossibleSlateAmber,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Outage windows summary + "Детальніше" CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val windowsSummary = if (outageWindows.isNotEmpty()) {
                        "Вимкн.: " + outageWindows.joinToString(", ") {
                            "${ScheduleCalculator.formatMinute(it.startMinute)}–${ScheduleCalculator.formatMinute(it.endMinute)}"
                        }
                    } else if (totalPossibleMin > 0) {
                        val possibleWindows = normalized.filter { it.type == SlotType.POSSIBLE_OUTAGE }
                        "Можл.: " + possibleWindows.joinToString(", ") {
                            "${ScheduleCalculator.formatMinute(it.startMinute)}–${ScheduleCalculator.formatMinute(it.endMinute)}"
                        }
                    } else {
                        stringResource(R.string.status_no_outages)
                    }

                    Text(
                        text = windowsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    )

                    FilledTonalButton(
                        onClick = onOpenTomorrowTab,
                        modifier = Modifier.testTag("tomorrow_open_details_button")
                    ) {
                        Text(stringResource(R.string.tomorrow_open_details))
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.tomorrow_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.tomorrow_unavailable_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("tomorrow_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_refresh))
                    }
                    OutlinedButton(
                        onClick = onOpenOfficialSite,
                        modifier = Modifier.testTag("tomorrow_open_site_button")
                    ) {
                        Text(stringResource(R.string.action_open_site))
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Hero-style summary card shown at the top of the "Завтра" tab when tomorrow's schedule is published.
 */
@Composable
fun TomorrowDaySummaryCard(
    tomorrow: DaySchedule,
    leadMinutes: Int,
    notificationsEnabled: Boolean,
    notifyPossible: Boolean,
    modifier: Modifier = Modifier
) {
    val normalized = remember(tomorrow) { ScheduleCalculator.normalizeSlots(tomorrow.slots) }
    val dateLabel = remember(tomorrow.dateIso) {
        ScheduleCalculator.formatWeekdayShortDateUk(tomorrow.dateIso)
    }
    val definiteOutages = remember(normalized) {
        normalized.filter { it.type == SlotType.DEFINITE_OUTAGE }
    }
    val totalOutageMin = remember(definiteOutages) {
        definiteOutages.sumOf { it.durationMinutes }
    }
    val totalPossibleMin = remember(normalized) {
        normalized.filter { it.type == SlotType.POSSIBLE_OUTAGE }.sumOf { it.durationMinutes }
    }
    val totalPowerMin = (1440 - totalOutageMin).coerceAtLeast(0)

    val firstAlertSlot = remember(normalized, notifyPossible) {
        normalized.firstOrNull {
            it.type == SlotType.DEFINITE_OUTAGE ||
                (notifyPossible && it.type == SlotType.POSSIBLE_OUTAGE)
        }
    }

    val accent = when {
        tomorrow.status == ScheduleStatus.EMERGENCY_SHUTDOWNS -> OutageCrimson
        totalOutageMin > 0 -> OutageCrimson
        totalPossibleMin > 0 -> PossibleSlateAmber
        else -> VoltEmerald
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tomorrow_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.14f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.EventAvailable,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "${stringResource(R.string.tab_tomorrow)} • $dateLabel",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = when {
                            tomorrow.status == ScheduleStatus.EMERGENCY_SHUTDOWNS ->
                                stringResource(R.string.status_emergency)
                            definiteOutages.isNotEmpty() ->
                                "Заплановано відключень: ${definiteOutages.size}"
                            totalPossibleMin > 0 ->
                                "Лише можливі зони відключень"
                            else ->
                                stringResource(R.string.status_no_outages)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VoltEmerald.copy(alpha = 0.13f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text(
                            text = "Світло є",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ScheduleCalculator.formatDurationUk(totalPowerMin),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = VoltEmerald
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OutageCrimson.copy(alpha = 0.13f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text(
                            text = "Без світла",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ScheduleCalculator.formatDurationUk(totalOutageMin),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = OutageCrimson
                        )
                    }
                }
                if (totalPossibleMin > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PossibleSlateAmber.copy(alpha = 0.14f),
                        modifier = Modifier.weight(0.85f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                            Text(
                                text = "Можливо",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = ScheduleCalculator.formatDurationUk(totalPossibleMin),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PossibleSlateAmber
                            )
                        }
                    }
                }
            }

            if (notificationsEnabled && firstAlertSlot != null) {
                val alertMin = (firstAlertSlot.startMinute - leadMinutes).let { if (it < 0) it + 1440 else it }
                val prevDayNote = if (firstAlertSlot.startMinute < leadMinutes) " (сьогодні ввечері)" else ""
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Перше сповіщення о ${ScheduleCalculator.formatMinute(alertMin)}$prevDayNote — за $leadMinutes хв до ${
                                ScheduleCalculator.formatMinute(firstAlertSlot.startMinute)
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

/**
 * Honest waiting card shown on the "Завтра" tab when the oblenergo has not yet published tomorrow's schedule.
 */
@Composable
fun TomorrowWaitingCard(
    tomorrowDateIso: String,
    providerNameUk: String,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenOfficialSite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(tomorrowDateIso) {
        ScheduleCalculator.formatWeekdayShortDateUk(tomorrowDateIso)
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tomorrow_waiting_card")
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = "${stringResource(R.string.tab_tomorrow)} • $dateLabel",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.tomorrow_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$providerNameUk: ${stringResource(R.string.tomorrow_unavailable_hint)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Button(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("tomorrow_tab_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_refresh))
                }
                OutlinedButton(
                    onClick = onOpenOfficialSite,
                    modifier = Modifier.testTag("tomorrow_tab_open_site_button")
                ) {
                    Text(stringResource(R.string.action_open_site))
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
