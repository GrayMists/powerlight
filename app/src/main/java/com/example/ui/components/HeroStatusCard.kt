package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.LivePowerState
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.domain.ScheduleCalculator
import com.example.ui.theme.OutageCrimson
import com.example.ui.theme.PossibleSlateAmber
import com.example.ui.theme.VoltEmerald

@Composable
fun HeroStatusCard(
    liveState: LivePowerState,
    leadMinutes: Int,
    notificationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val accentColor by animateColorAsState(
        targetValue = when {
            liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> OutageCrimson
            liveState.currentSlotType == SlotType.DEFINITE_OUTAGE -> OutageCrimson
            liveState.currentSlotType == SlotType.POSSIBLE_OUTAGE -> PossibleSlateAmber
            else -> VoltEmerald
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "heroAccent"
    )

    val statusTitle = when {
        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS ->
            stringResource(R.string.status_emergency)
        liveState.currentSlotType == SlotType.DEFINITE_OUTAGE ->
            stringResource(R.string.status_outage)
        liveState.currentSlotType == SlotType.POSSIBLE_OUTAGE ->
            stringResource(R.string.status_possible)
        else -> stringResource(R.string.status_power_on)
    }

    val statusIcon = when {
        liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> Icons.Rounded.WarningAmber
        liveState.currentSlotType == SlotType.DEFINITE_OUTAGE -> Icons.Rounded.PowerOff
        liveState.currentSlotType == SlotType.POSSIBLE_OUTAGE -> Icons.Rounded.WarningAmber
        else -> Icons.Rounded.Bolt
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.12f),
                            radius = size.width * 0.72f
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.width * 0.72f
                    )
                }
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Status Pill + Daily Ratio
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentColor.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = statusTitle.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "${ScheduleCalculator.formatMinute(liveState.currentSlotStartMinute)} – ${
                            ScheduleCalculator.formatMinute(liveState.currentSlotEndMinute)
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Live Countdown Display
                if (liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS) {
                    Text(
                        text = "Графік тимчасово не діє",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "В регіоні застосовано екстрені відключення за командою Укренерго.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (liveState.secondsUntilNextChange != null && liveState.nextChangeMinute != null) {
                    val caption = when (liveState.nextChangeSlotType) {
                        SlotType.POWER_ON -> stringResource(R.string.label_until_power)
                        SlotType.POSSIBLE_OUTAGE -> stringResource(R.string.label_until_possible)
                        SlotType.DEFINITE_OUTAGE -> stringResource(R.string.label_until_outage)
                        null -> if (liveState.currentSlotType == SlotType.DEFINITE_OUTAGE) {
                            stringResource(R.string.label_until_power)
                        } else {
                            stringResource(R.string.label_until_outage)
                        }
                    }
                    val targetDayPrefix = if (liveState.nextChangeIsTomorrow) "завтра о " else "о "
                    val targetTime = ScheduleCalculator.formatMinute(liveState.nextChangeMinute)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "$caption ($targetDayPrefix$targetTime)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ScheduleCalculator.formatCountdownHms(liveState.secondsUntilNextChange),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    LinearProgressIndicator(
                        progress = { liveState.currentIntervalProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.label_next_outage_none),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Сьогодні електропостачання стабільне згідно з актуальними даними обленерго.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Daily ON / OFF hours breakdown pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VoltEmerald.copy(alpha = 0.14f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = VoltEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Є: ${ScheduleCalculator.formatDurationUk(liveState.totalPowerMinutesToday)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = VoltEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OutageCrimson.copy(alpha = 0.14f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerOff,
                                contentDescription = null,
                                tint = OutageCrimson,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Немає: ${ScheduleCalculator.formatDurationUk(liveState.totalOutageMinutesToday)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = OutageCrimson,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Armed notification status row
                if (notificationsEnabled && liveState.nextAlertTimeText != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.label_alert_armed,
                                    liveState.nextAlertTimeText,
                                    leadMinutes
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (notificationsEnabled) {
                            "Сповіщення активні (за $leadMinutes хв)"
                        } else {
                            "Сповіщення вимкнено"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
