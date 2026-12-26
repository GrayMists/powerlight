package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.OutageHistoryRecord
import com.example.domain.ScheduleCalculator
import com.example.ui.MainUiState
import com.example.ui.theme.OutageCrimson

@Composable
fun HistoryScreen(
    uiState: MainUiState,
    onOpenRegionPicker: () -> Unit,
    onAddManualRecord: (dateIso: String, startMinute: Int, durationMinutes: Int) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val history = uiState.history
    val totalMinutes = remember(history) { history.sumOf { it.durationMinutes } }
    val avgMinutes = remember(history) {
        if (history.isEmpty()) 0 else totalMinutes / history.size
    }
    val locationLabel = uiState.settings.displayLocationName(uiState.region)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Screen header + region switcher
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = stringResource(R.string.history_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenRegionPicker)
                        .testTag("history_region_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$locationLabel • ${uiState.region.nameUk}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Змінити регіон",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Summary metrics row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HistoryStatCard(
                    label = stringResource(R.string.history_stat_count),
                    value = history.size.toString(),
                    modifier = Modifier.weight(1f)
                )
                HistoryStatCard(
                    label = stringResource(R.string.history_stat_total),
                    value = ScheduleCalculator.formatDurationUk(totalMinutes),
                    modifier = Modifier.weight(1.2f)
                )
                HistoryStatCard(
                    label = stringResource(R.string.history_stat_avg),
                    value = ScheduleCalculator.formatDurationUk(avgMinutes),
                    modifier = Modifier.weight(1.2f)
                )
            }
        }

        // Action buttons: Add manual record + Clear history
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("history_add_manual_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.history_add_manual))
                }
                if (history.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("history_clear_button")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.history_clear_region),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Empty state or detailed history records list
        if (history.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.history_empty_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.history_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(history, key = { it.id }) { record ->
                HistoryRecordCard(
                    record = record,
                    onDelete = { onDeleteRecord(record.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddManualOutageDialog(
            onDismiss = { showAddDialog = false },
            onSave = { dateIso, startMin, durationMin ->
                onAddManualRecord(dateIso, startMin, durationMin)
                showAddDialog = false
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.history_clear_region)) },
            text = { Text("Видалити всі збережені записи історії відключень для регіону «${uiState.region.nameUk}»?") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearConfirm = false
                    }
                ) {
                    Text("Видалити")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.history_dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun HistoryStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun HistoryRecordCard(
    record: OutageHistoryRecord,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = OutageCrimson.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PowerOff,
                                contentDescription = null,
                                tint = OutageCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Черга ${record.queueId} • ${record.regionName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (record.isManual) {
                                stringResource(R.string.history_source_manual)
                            } else {
                                stringResource(R.string.history_source_auto)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Видалити запис",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Explicit Date, Start Time, and Duration columns
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryDetailPill(
                    icon = Icons.Rounded.CalendarToday,
                    label = stringResource(R.string.history_col_date),
                    value = ScheduleCalculator.formatDateUk(record.dateIso),
                    modifier = Modifier.weight(1.1f)
                )
                HistoryDetailPill(
                    icon = Icons.Rounded.Schedule,
                    label = stringResource(R.string.history_col_start),
                    value = ScheduleCalculator.formatMinute(record.startMinute),
                    modifier = Modifier.weight(0.9f)
                )
                HistoryDetailPill(
                    icon = Icons.Rounded.Timelapse,
                    label = stringResource(R.string.history_col_duration),
                    value = ScheduleCalculator.formatDurationUk(record.durationMinutes),
                    modifier = Modifier.weight(1.1f)
                )
            }
        }
    }
}

@Composable
private fun HistoryDetailPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun AddManualOutageDialog(
    onDismiss: () -> Unit,
    onSave: (dateIso: String, startMinute: Int, durationMinutes: Int) -> Unit
) {
    val defaultDateUk = remember { ScheduleCalculator.formatDateUk(ScheduleCalculator.todayDateIso()) }
    var dateInput by remember { mutableStateOf(defaultDateUk) }
    var startInput by remember { mutableStateOf("12:00") }
    var durationInput by remember { mutableStateOf("180") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = {
                        dateInput = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.history_dialog_date)) },
                    placeholder = { Text("20.11.2026") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_history_date_input")
                )
                OutlinedTextField(
                    value = startInput,
                    onValueChange = {
                        startInput = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.history_dialog_start)) },
                    placeholder = { Text("14:00") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_history_start_input")
                )
                OutlinedTextField(
                    value = durationInput,
                    onValueChange = {
                        durationInput = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.history_dialog_duration)) },
                    placeholder = { Text("180") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_history_duration_input")
                )
                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dateParts = dateInput.trim().split(".")
                    val timeParts = startInput.trim().split(":")
                    val dur = durationInput.trim().toIntOrNull()
                    if (dateParts.size != 3 || dateParts[2].length != 4) {
                        validationError = "Введіть дату у форматі ДД.ММ.РРРР"
                        return@Button
                    }
                    val dd = dateParts[0].toIntOrNull()?.coerceIn(1, 31)
                    val mm = dateParts[1].toIntOrNull()?.coerceIn(1, 12)
                    val yyyy = dateParts[2].toIntOrNull()
                    if (dd == null || mm == null || yyyy == null) {
                        validationError = "Некоректна дата"
                        return@Button
                    }
                    val hh = timeParts.getOrNull(0)?.toIntOrNull()
                    val min = timeParts.getOrNull(1)?.toIntOrNull()
                    if (hh == null || min == null || hh !in 0..23 || min !in 0..59) {
                        validationError = "Введіть час початку у форматі ГГ:ХХ (напр. 14:30)"
                        return@Button
                    }
                    if (dur == null || dur !in 1..1440) {
                        validationError = "Введіть тривалість від 1 до 1440 хвилин"
                        return@Button
                    }
                    val dateIso = String.format(java.util.Locale.US, "%04d-%02d-%02d", yyyy, mm, dd)
                    onSave(dateIso, hh * 60 + min, dur)
                },
                modifier = Modifier.testTag("manual_history_save_button")
            ) {
                Text(stringResource(R.string.history_dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.history_dialog_cancel))
            }
        }
    )
}
