package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.STANDARD_QUEUES
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.data.remote.ToeAddressBook
import com.example.data.repository.ScheduleRepository
import com.example.domain.ScheduleCalculator
import com.example.ui.MainUiState
import com.example.ui.components.HeroStatusCard
import com.example.ui.components.InteractiveTimelineCard
import com.example.ui.components.ToeAddressCard
import com.example.ui.components.TomorrowDaySummaryCard
import com.example.ui.components.TomorrowOverviewCard
import com.example.ui.components.TomorrowWaitingCard
import com.example.ui.theme.OutageCrimson
import com.example.ui.theme.PossibleSlateAmber
import com.example.ui.theme.VoltEmerald

@Composable
fun ScheduleScreen(
    uiState: MainUiState,
    onRefresh: () -> Unit,
    onOpenRegionPicker: () -> Unit,
    onSelectQueue: (String) -> Unit,
    toeAddresses: ToeAddressBook,
    onSelectToeAddress: (String) -> Unit,
    onRemoveToeAddress: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedDayTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Today, 1 = Tomorrow

    val currentMinute = ScheduleCalculator.currentMinuteOfDay(uiState.nowMillis)
    val locationLabel = uiState.settings.displayLocationName(uiState.region)
    val tomorrow = uiState.schedule?.tomorrow
    val tomorrowDateIso = tomorrow?.dateIso ?: ScheduleCalculator.tomorrowDateIso(uiState.nowMillis)
    val publishedTomorrow = tomorrow?.takeIf { it.status != ScheduleStatus.WAITING_FOR_SCHEDULE }
    val isTomorrowPublished = publishedTomorrow != null
    val openOfficialSite: () -> Unit = {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uiState.region.officialUrl))
        runCatching { context.startActivity(intent) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header: City/Region selector + Refresh button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenRegionPicker)
                        .testTag("schedule_region_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = locationLabel,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = uiState.region.providerNameUk,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Змінити регіон",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !uiState.isRefreshing,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("schedule_refresh_button")
                    ) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Quick horizontal queue selector bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Черга:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 2.dp)
                )
                STANDARD_QUEUES.forEach { queue ->
                    FilterChip(
                        selected = queue == uiState.settings.queueId,
                        onClick = { onSelectQueue(queue) },
                        label = {
                            Text(
                                text = queue,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("schedule_queue_$queue")
                    )
                }
            }
        }

        // Real error banner (when network fails or oblenergo blocks scraping)
        item {
            AnimatedVisibility(visible = uiState.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = uiState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRefresh,
                                modifier = Modifier.testTag("error_retry_button")
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uiState.region.officialUrl))
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier.testTag("error_open_site_button")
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

        // Stale-date warning banner (if an oblenergo mirror hasn't updated to today's date yet)
        val todayIsoNow = ScheduleCalculator.todayDateIso(uiState.nowMillis)
        val scheduleDateMismatch = uiState.schedule != null && uiState.schedule.today.dateIso != todayIsoNow
        if (scheduleDateMismatch) {
            item {
                val shownDate = ScheduleCalculator.formatDateUk(uiState.schedule!!.today.dateIso)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PossibleSlateAmber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, PossibleSlateAmber.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stale_date_warning_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = PossibleSlateAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Увага: джерело наразі повернуло графік за $shownDate (ще не оновлено за сьогодні). Натисніть «Оновити» або звіртеся з сайтом обленерго.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRefresh,
                                enabled = !uiState.isRefreshing,
                                modifier = Modifier.testTag("stale_date_refresh_button")
                            ) {
                                Text(stringResource(R.string.action_refresh))
                            }
                            OutlinedButton(
                                onClick = openOfficialSite,
                                modifier = Modifier.testTag("stale_date_open_site_button")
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

        if (uiState.region.id == ScheduleRepository.TERNOPIL_REGION_ID) {
            item {
                ToeAddressCard(
                    book = toeAddresses,
                    queueId = uiState.settings.queueId,
                    onSelect = onSelectToeAddress,
                    onRemove = onRemoveToeAddress
                )
            }
        }

        // Hero Live Telemetry Card
        if (uiState.liveState != null) {
            item {
                HeroStatusCard(
                    liveState = uiState.liveState,
                    leadMinutes = uiState.settings.alertLeadMinutes,
                    notificationsEnabled = uiState.settings.notificationsEnabled
                )
            }
        } else if (uiState.isRefreshing) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Отримуємо актуальний графік із ${uiState.region.providerNameUk}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.status_waiting),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Button(onClick = onRefresh) {
                            Text(stringResource(R.string.action_refresh))
                        }
                    }
                }
            }
        }

        // Today / Tomorrow Segmented Switcher
        if (uiState.schedule != null) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedDayTab == 0,
                        onClick = { selectedDayTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("tab_today_button")
                    ) {
                        val todayDate = ScheduleCalculator.formatShortDateUk(uiState.schedule.today.dateIso)
                        Text(
                            text = "${stringResource(R.string.tab_today)} ($todayDate)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = selectedDayTab == 1,
                        onClick = { selectedDayTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("tab_tomorrow_button")
                    ) {
                        val tomShortDate = ScheduleCalculator.formatShortDateUk(tomorrowDateIso)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isTomorrowPublished) VoltEmerald
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                    )
                            )
                            Text(
                                text = "${stringResource(R.string.tab_tomorrow)} ($tomShortDate)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (selectedDayTab == 1 && publishedTomorrow == null) {
                item {
                    TomorrowWaitingCard(
                        tomorrowDateIso = tomorrowDateIso,
                        providerNameUk = uiState.region.providerNameUk,
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        onOpenOfficialSite = openOfficialSite
                    )
                }
            } else {
                val activeDay = if (selectedDayTab == 0) uiState.schedule.today else publishedTomorrow!!

                if (selectedDayTab == 1) {
                    item {
                        TomorrowDaySummaryCard(
                            tomorrow = activeDay,
                            leadMinutes = uiState.settings.alertLeadMinutes,
                            notificationsEnabled = uiState.settings.notificationsEnabled,
                            notifyPossible = uiState.settings.notifyPossibleOutages
                        )
                    }
                }

                // 24-hour visual timeline & circular clock switcher
                item {
                    val tomorrowLabel = stringResource(R.string.tab_tomorrow)
                    val tomorrowSubtitle = ScheduleCalculator.formatWeekdayShortDateUk(activeDay.dateIso)
                    InteractiveTimelineCard(
                        slots = activeDay.slots,
                        showCurrentTimeNeedle = selectedDayTab == 0,
                        currentMinuteOfDay = currentMinute,
                        liveState = if (selectedDayTab == 0) uiState.liveState else null,
                        clockCenterTitle = if (selectedDayTab == 1) tomorrowLabel else null,
                        clockCenterSubtitle = if (selectedDayTab == 1) tomorrowSubtitle else null
                    )
                }

                // Immediately show tomorrow's schedule overview right on the Today screen
                if (selectedDayTab == 0) {
                    item {
                        TomorrowOverviewCard(
                            tomorrow = tomorrow,
                            tomorrowDateIso = tomorrowDateIso,
                            isRefreshing = uiState.isRefreshing,
                            onOpenTomorrowTab = { selectedDayTab = 1 },
                            onRefresh = onRefresh,
                            onOpenOfficialSite = openOfficialSite
                        )
                    }
                }

                // Detailed Interval Cards
                item {
                    val intervalsHeader = if (selectedDayTab == 0) {
                        "${stringResource(R.string.label_intervals_title)} (${stringResource(R.string.tab_today).lowercase()})"
                    } else {
                        "${stringResource(R.string.label_intervals_title)} (${ScheduleCalculator.formatWeekdayShortDateUk(activeDay.dateIso)})"
                    }
                    Text(
                        text = intervalsHeader,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                val normalized = ScheduleCalculator.normalizeSlots(activeDay.slots)
                items(normalized, key = { "${activeDay.dateIso}_${it.startMinute}_${it.endMinute}" }) { slot ->
                    val isCurrent = selectedDayTab == 0 &&
                        currentMinute >= slot.startMinute &&
                        currentMinute < slot.endMinute
                    val showAlertBadge = uiState.settings.notificationsEnabled &&
                        (slot.type == SlotType.DEFINITE_OUTAGE ||
                            (uiState.settings.notifyPossibleOutages && slot.type == SlotType.POSSIBLE_OUTAGE)) &&
                        (selectedDayTab == 1 || slot.startMinute > currentMinute)
                    IntervalRowCard(
                        slot = slot,
                        isCurrent = isCurrent,
                        leadMinutes = uiState.settings.alertLeadMinutes,
                        showAlertBadge = showAlertBadge
                    )
                }
            }

            // Source attribution footer
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uiState.schedule.sourceUrl))
                                runCatching { context.startActivity(intent) }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${stringResource(R.string.label_source_prefix)} ${uiState.schedule.sourceLabel}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            val updatedTime = ScheduleCalculator.formatTimeMillisUk(uiState.schedule.fetchedAtMillis)
                            val providerStamp = uiState.schedule.providerUpdatedText?.let { " • $it" } ?: ""
                            Text(
                                text = stringResource(R.string.label_updated_at, updatedTime) + providerStamp,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.action_open_site),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntervalRowCard(
    slot: TimeSlot,
    isCurrent: Boolean,
    leadMinutes: Int,
    showAlertBadge: Boolean
) {
    val accent = when (slot.type) {
        SlotType.POWER_ON -> VoltEmerald
        SlotType.DEFINITE_OUTAGE -> OutageCrimson
        SlotType.POSSIBLE_OUTAGE -> PossibleSlateAmber
    }
    val title = when (slot.type) {
        SlotType.POWER_ON -> stringResource(R.string.status_power_on)
        SlotType.DEFINITE_OUTAGE -> stringResource(R.string.status_outage)
        SlotType.POSSIBLE_OUTAGE -> stringResource(R.string.status_possible)
    }
    val icon = when (slot.type) {
        SlotType.POWER_ON -> Icons.Rounded.Bolt
        SlotType.DEFINITE_OUTAGE -> Icons.Rounded.PowerOff
        SlotType.POSSIBLE_OUTAGE -> Icons.Rounded.WarningAmber
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 1.dp,
            color = if (isCurrent) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${ScheduleCalculator.formatMinute(slot.startMinute)} – ${
                            ScheduleCalculator.formatMinute(slot.endMinute)
                        }",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (isCurrent) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accent
                        ) {
                            Text(
                                text = "ЗАРАЗ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "$title • ${ScheduleCalculator.formatDurationUk(slot.durationMinutes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showAlertBadge) {
                val alertMin = (slot.startMinute - leadMinutes).let { if (it < 0) it + 1440 else it }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = ScheduleCalculator.formatMinute(alertMin),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}
