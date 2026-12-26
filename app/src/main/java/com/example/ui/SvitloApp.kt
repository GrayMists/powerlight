package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.RegionCityPickerDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WidgetScreen
import kotlinx.coroutines.launch

enum class AppTab(
    val routeId: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SCHEDULE("schedule", R.string.nav_schedule, Icons.Rounded.Bolt, Icons.Outlined.Bolt),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
    WIDGET("widget", R.string.nav_widget, Icons.Rounded.Widgets, Icons.Outlined.Widgets),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun SvitloApp(
    viewModel: MainViewModel,
    initialTab: AppTab = AppTab.SCHEDULE
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val toeAddresses by viewModel.toeAddresses.collectAsStateWithLifecycle()
    val accessStatuses by viewModel.accessStatuses.collectAsStateWithLifecycle()
    val isCheckingAccess by viewModel.isCheckingAccess.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(initialTab) }
    var showRegionPicker by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialTab) {
        currentTab = initialTab
    }

    if (currentTab != AppTab.SCHEDULE) {
        BackHandler {
            currentTab = AppTab.SCHEDULE
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.routeId}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    ) {
                        when (currentTab) {
                            AppTab.SCHEDULE -> ScheduleScreen(
                                uiState = uiState,
                                onRefresh = viewModel::refreshSchedule,
                                onOpenRegionPicker = { showRegionPicker = true },
                                onSelectQueue = viewModel::selectQueue,
                                toeAddresses = toeAddresses,
                                onSelectToeAddress = viewModel::selectToeAddress,
                                onRemoveToeAddress = viewModel::removeToeAddress
                            )
                            AppTab.HISTORY -> HistoryScreen(
                                uiState = uiState,
                                onOpenRegionPicker = { showRegionPicker = true },
                                onAddManualRecord = { dateIso, startMin, durMin ->
                                    viewModel.addManualHistoryRecord(dateIso, startMin, durMin)
                                    showMessage("Відключення збережено в історію")
                                },
                                onDeleteRecord = viewModel::deleteHistoryRecord,
                                onClearAll = {
                                    viewModel.clearHistoryForCurrentRegion()
                                    showMessage("Історію очищено")
                                }
                            )
                            AppTab.WIDGET -> WidgetScreen(
                                uiState = uiState,
                                onOpenRegionPicker = { showRegionPicker = true },
                                onRefresh = viewModel::refreshSchedule,
                                onSelectWidgetTheme = viewModel::setWidgetTheme,
                                onShowMessage = showMessage
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                accessStatuses = accessStatuses,
                                isCheckingAccess = isCheckingAccess,
                                onCheckAllOblenergos = viewModel::checkAllOblenergosAccess,
                                onSelectRegionDirect = { regionId ->
                                    viewModel.selectRegion(regionId, "")
                                    val region = com.example.data.model.OblenergoCatalog.findById(regionId)
                                    showMessage("Обрано: ${region.nameUk} — оновлюємо графік…")
                                },
                                onOpenRegionPicker = { showRegionPicker = true },
                                onSelectQueue = viewModel::selectQueue,
                                onToggleNotifications = viewModel::setNotificationsEnabled,
                                onSetLeadMinutes = viewModel::setAlertLeadMinutes,
                                onToggleNotifyPossible = viewModel::setNotifyPossibleOutages,
                                onSetAutoRefreshMinutes = viewModel::setAutoRefreshMinutes,
                                onSendTestNotification = viewModel::sendTestNotification,
                                onShowMessage = showMessage
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRegionPicker) {
        RegionCityPickerDialog(
            currentRegionId = uiState.settings.regionId,
            currentCustomCity = uiState.settings.customCityName,
            onSelect = { regionId, customCity ->
                viewModel.selectRegion(regionId, customCity)
                showRegionPicker = false
                val region = com.example.data.model.OblenergoCatalog.findById(regionId)
                val label = customCity.ifBlank { region.nameUk }
                showMessage("Обрано: $label — оновлюємо графік…")
            },
            onDismiss = { showRegionPicker = false }
        )
    }
}
