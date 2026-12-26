package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.LivePowerState
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.domain.ScheduleCalculator
import com.example.ui.theme.OutageCrimson
import com.example.ui.theme.PossibleSlateAmber
import com.example.ui.theme.VoltEmerald
import com.example.widget.WidgetClockBitmapRenderer
import com.example.widget.WidgetTimelineBitmapRenderer

@Composable
fun InteractiveTimelineCard(
    slots: List<TimeSlot>,
    showCurrentTimeNeedle: Boolean,
    currentMinuteOfDay: Int,
    modifier: Modifier = Modifier,
    title: String? = null,
    liveState: LivePowerState? = null,
    clockCenterTitle: String? = null,
    clockCenterSubtitle: String? = null
) {
    val normalized = remember(slots) { ScheduleCalculator.normalizeSlots(slots) }
    val halfHours = remember(normalized) { ScheduleCalculator.toHalfHourArray(normalized) }
    var inspectedIndex by remember(slots) { mutableStateOf<Int?>(null) }
    var viewMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Bar timeline, 1 = Circular clock
    val isDark = isSystemInDarkTheme()

    val totalOutageMin = remember(normalized) {
        normalized.filter { it.type == SlotType.DEFINITE_OUTAGE }.sumOf { it.durationMinutes }
    }
    val totalPossibleMin = remember(normalized) {
        normalized.filter { it.type == SlotType.POSSIBLE_OUTAGE }.sumOf { it.durationMinutes }
    }
    val totalPowerMin = (1440 - totalOutageMin).coerceAtLeast(0)

    val timelineBitmap = remember(normalized, showCurrentTimeNeedle, currentMinuteOfDay, isDark) {
        WidgetTimelineBitmapRenderer.render(
            slots = normalized,
            currentMinuteOfDay = currentMinuteOfDay,
            isDark = isDark,
            showCurrentTimeNeedle = showCurrentTimeNeedle,
            widthPx = 960,
            heightPx = 188
        ).asImageBitmap()
    }

    val clockBitmap = remember(
        viewMode,
        normalized,
        liveState,
        showCurrentTimeNeedle,
        currentMinuteOfDay,
        isDark,
        clockCenterTitle,
        clockCenterSubtitle
    ) {
        if (viewMode == 1) {
            WidgetClockBitmapRenderer.render(
                slots = normalized,
                liveState = if (showCurrentTimeNeedle) liveState else null,
                currentMinuteOfDay = currentMinuteOfDay,
                isDark = isDark,
                sizePx = 640,
                showCurrentTimeHand = showCurrentTimeNeedle,
                centerTitleOverride = if (!showCurrentTimeNeedle) clockCenterTitle else null,
                centerSubtitleOverride = if (!showCurrentTimeNeedle) clockCenterSubtitle else null
            ).asImageBitmap()
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title ?: stringResource(R.string.label_timeline_title),
                    style = MaterialTheme.typography.titleMedium
                )

                // Compact Bar / Clock view mode pill switcher
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ViewModeChip(
                            label = stringResource(R.string.view_mode_timeline),
                            icon = Icons.Rounded.ViewWeek,
                            selected = viewMode == 0,
                            onClick = { viewMode = 0 },
                            modifier = Modifier.testTag("timeline_mode_bar")
                        )
                        ViewModeChip(
                            label = stringResource(R.string.view_mode_clock),
                            icon = Icons.Rounded.AccessTime,
                            selected = viewMode == 1,
                            onClick = { viewMode = 1 },
                            modifier = Modifier.testTag("timeline_mode_clock")
                        )
                    }
                }
            }

            if (viewMode == 0) {
                Spacer(Modifier.height(4.dp))
                val inspectedText = inspectedIndex?.let { idx ->
                    val start = ScheduleCalculator.formatMinute(idx * 30)
                    val end = ScheduleCalculator.formatMinute((idx + 1) * 30)
                    val label = when (halfHours[idx]) {
                        SlotType.POWER_ON -> "Світло є"
                        SlotType.DEFINITE_OUTAGE -> "Відключення"
                        SlotType.POSSIBLE_OUTAGE -> "Можливе"
                    }
                    "$start–$end • $label"
                } ?: "Натисніть на шкалу для перевірки інтервалу"
                Text(
                    text = inspectedText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (inspectedIndex != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                Spacer(Modifier.height(8.dp))

                // High-clarity 24h timeline with exact transition time callouts (e.g. 11:30) and 2h scale
                Image(
                    bitmap = timelineBitmap,
                    contentDescription = title ?: stringResource(R.string.label_timeline_title),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .pointerInput(halfHours) {
                            detectTapGestures { offset ->
                                val idx = ((offset.x / size.width) * 48f).toInt().coerceIn(0, 47)
                                inspectedIndex = if (inspectedIndex == idx) null else idx
                            }
                        }
                )
            } else if (clockBitmap != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = clockBitmap,
                        contentDescription = stringResource(R.string.view_mode_clock),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .sizeIn(maxWidth = 264.dp)
                            .fillMaxWidth(0.76f)
                            .aspectRatio(1f)
                    )
                }
                Text(
                    text = "Внутрішнє кільце: 00–12 • Зовнішнє: 12–24",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Daily ON / OFF / Possible totals for the displayed day (Today or Tomorrow)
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

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LegendItem(VoltEmerald, stringResource(R.string.legend_power_on))
                LegendItem(OutageCrimson, stringResource(R.string.legend_outage))
                LegendItem(PossibleSlateAmber, stringResource(R.string.legend_possible))
            }
        }
    }
}

@Composable
private fun ViewModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
