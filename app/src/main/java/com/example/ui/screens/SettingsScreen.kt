package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.STANDARD_QUEUES
import com.example.data.remote.OblenergoAccessStatus
import com.example.notifications.OutageNotificationHelper
import com.example.ui.MainUiState
import com.example.ui.components.OblenergoAccessCard
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    accessStatuses: List<OblenergoAccessStatus>,
    isCheckingAccess: Boolean,
    onCheckAllOblenergos: () -> Unit,
    onSelectRegionDirect: (String) -> Unit,
    onOpenRegionPicker: () -> Unit,
    onSelectQueue: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onSetLeadMinutes: (Int) -> Unit,
    onToggleNotifyPossible: (Boolean) -> Unit,
    onSetAutoRefreshMinutes: (Int) -> Unit,
    onSendTestNotification: () -> Boolean,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(OutageNotificationHelper.hasNotificationPermission(context))
    }
    var customMinutesInput by remember(uiState.settings.alertLeadMinutes) {
        mutableStateOf(uiState.settings.alertLeadMinutes.toString())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            onToggleNotifications(true)
            onShowMessage("Дозвіл на сповіщення надано")
        } else {
            onShowMessage("Без дозволу Android сповіщення не зможуть відображатися")
        }
    }

    LaunchedEffect(Unit) {
        hasNotifPermission = OutageNotificationHelper.hasNotificationPermission(context)
    }

    val locationLabel = uiState.settings.displayLocationName(uiState.region)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // 1. City, Region & Oblenergo Section
        item {
            SectionCard(title = stringResource(R.string.settings_region_section)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenRegionPicker)
                        .testTag("settings_region_button")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationCity,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$locationLabel (${uiState.region.nameUk})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = uiState.region.providerNameUk,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uiState.region.officialUrl))
                        runCatching { context.startActivity(intent) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_open_site))
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // 2. Queue Selection
        item {
            SectionCard(title = stringResource(R.string.settings_queue_section)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                            modifier = Modifier.testTag("settings_queue_$queue")
                        )
                    }
                }
            }
        }

        // 3. Personalized Notification Settings (default 30 min + custom minutes!)
        item {
            SectionCard(title = stringResource(R.string.settings_notifications_section)) {
                if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = stringResource(R.string.settings_permission_needed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier.testTag("request_notif_permission_button")
                            ) {
                                Text(stringResource(R.string.settings_permission_grant))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_notifications_enable),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.settings_notifications_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = uiState.settings.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleNotifications(enabled)
                            }
                        },
                        modifier = Modifier.testTag("settings_notifications_switch")
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Lead time header with live value
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_lead_time_label),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "За ${uiState.settings.alertLeadMinutes} хв",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Quick preset chips (30 min highlighted default)
                val presets = listOf(5, 15, 30, 45, 60, 90)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { min ->
                        FilterChip(
                            selected = uiState.settings.alertLeadMinutes == min,
                            onClick = {
                                onSetLeadMinutes(min)
                                customMinutesInput = min.toString()
                            },
                            label = {
                                Text(
                                    text = if (min == 30) "30 хв ★" else "$min хв",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("lead_preset_$min")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Fine-grained Slider (5..120 min)
                Slider(
                    value = uiState.settings.alertLeadMinutes.coerceIn(5, 120).toFloat(),
                    onValueChange = { value ->
                        val rounded = value.roundToInt()
                        customMinutesInput = rounded.toString()
                        onSetLeadMinutes(rounded)
                    },
                    valueRange = 5f..120f,
                    enabled = uiState.settings.notificationsEnabled,
                    modifier = Modifier.testTag("lead_time_slider")
                )

                // Exact Custom Minutes Input (1..180 min)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customMinutesInput,
                        onValueChange = { input ->
                            customMinutesInput = input.filter { it.isDigit() }.take(3)
                        },
                        label = { Text(stringResource(R.string.settings_lead_time_custom_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        enabled = uiState.settings.notificationsEnabled,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_lead_minutes_input")
                    )
                    Button(
                        onClick = {
                            val parsed = customMinutesInput.toIntOrNull()
                            if (parsed != null && parsed in 1..180) {
                                onSetLeadMinutes(parsed)
                                onShowMessage("Сповіщення встановлено за $parsed хв до відключення")
                            } else {
                                onShowMessage("Введіть значення від 1 до 180 хвилин")
                            }
                        },
                        enabled = uiState.settings.notificationsEnabled,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("apply_custom_lead_minutes_btn")
                    ) {
                        Text(stringResource(R.string.settings_lead_time_apply))
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_notify_possible),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = uiState.settings.notifyPossibleOutages,
                        onCheckedChange = onToggleNotifyPossible,
                        enabled = uiState.settings.notificationsEnabled,
                        modifier = Modifier.testTag("settings_notify_possible_switch")
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val sent = onSendTestNotification()
                            onShowMessage(
                                if (sent) context.getString(R.string.settings_test_sent)
                                else "Немає дозволу на показ сповіщень"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_test_notification_button")
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_test_notification))
                }
            }
        }

        // 4. Auto-sync interval
        item {
            SectionCard(title = stringResource(R.string.settings_sync_section)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_sync_interval),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 15, 30, 60, 120).forEach { interval ->
                        FilterChip(
                            selected = uiState.settings.autoRefreshMinutes == interval,
                            onClick = { onSetAutoRefreshMinutes(interval) },
                            label = {
                                Text(
                                    text = if (interval < 60) "$interval хв" else "${interval / 60} год",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("settings_sync_interval_$interval")
                        )
                    }
                }
            }
        }

        // 5. All 24 Oblenergos live connectivity diagnostic
        item {
            OblenergoAccessCard(
                currentRegionId = uiState.settings.regionId,
                accessStatuses = accessStatuses,
                isChecking = isCheckingAccess,
                onCheckAll = onCheckAllOblenergos,
                onSelectRegion = onSelectRegionDirect
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            content()
        }
    }
}
