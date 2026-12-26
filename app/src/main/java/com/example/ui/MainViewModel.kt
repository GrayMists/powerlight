package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SvitloApplication
import com.example.data.model.FetchResult
import com.example.data.model.LivePowerState
import com.example.data.model.OblenergoCatalog
import com.example.data.model.OblenergoRegion
import com.example.data.model.OutageHistoryRecord
import com.example.data.model.RegionSchedule
import com.example.data.model.UserSettings
import com.example.data.model.WidgetThemeMode
import com.example.data.remote.OblenergoAccessStatus
import com.example.data.remote.ToeAddressBook
import com.example.domain.ScheduleCalculator
import com.example.notifications.OutageNotificationHelper
import com.example.widget.SvitloAppWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val region: OblenergoRegion = OblenergoCatalog.findById("kyiv"),
    val schedule: RegionSchedule? = null,
    val liveState: LivePowerState? = null,
    val history: List<OutageHistoryRecord> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val isWafBlocked: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = (application as SvitloApplication).repository

    private val isRefreshingFlow = MutableStateFlow(false)
    private val errorStateFlow = MutableStateFlow<Pair<String?, Boolean>>(null to false)
    private val tickerMillisFlow = MutableStateFlow(System.currentTimeMillis())

    private val _accessStatuses = MutableStateFlow<List<OblenergoAccessStatus>>(emptyList())
    val accessStatuses: StateFlow<List<OblenergoAccessStatus>> = _accessStatuses

    private val _isCheckingAccess = MutableStateFlow(false)
    val isCheckingAccess: StateFlow<Boolean> = _isCheckingAccess

    val uiState: StateFlow<MainUiState> = combine(
        repository.settingsFlow,
        repository.currentScheduleFlow,
        repository.currentRegionHistoryFlow,
        isRefreshingFlow,
        errorStateFlow,
        tickerMillisFlow
    ) { values ->
        val settings = values[0] as UserSettings
        val schedule = values[1] as RegionSchedule?
        @Suppress("UNCHECKED_CAST")
        val history = values[2] as List<OutageHistoryRecord>
        val isRefreshing = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val errPair = values[4] as Pair<String?, Boolean>
        val nowMillis = values[5] as Long

        val region = OblenergoCatalog.findById(settings.regionId)
        val live = schedule?.let {
            ScheduleCalculator.computeLiveState(
                schedule = it,
                leadMinutes = settings.alertLeadMinutes,
                notifyPossible = settings.notifyPossibleOutages,
                notificationsEnabled = settings.notificationsEnabled,
                nowMillis = nowMillis
            )
        }

        MainUiState(
            settings = settings,
            region = region,
            schedule = schedule,
            liveState = live,
            history = history,
            isRefreshing = isRefreshing,
            errorMessage = errPair.first,
            isWafBlocked = errPair.second,
            nowMillis = nowMillis
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        startLiveClock()
        refreshSchedule()
    }

    private fun startLiveClock() {
        viewModelScope.launch {
            var lastDateIso = ScheduleCalculator.todayDateIso()
            var lastAutoRefreshAt = System.currentTimeMillis()
            while (isActive) {
                val now = System.currentTimeMillis()
                tickerMillisFlow.value = now
                val currentDateIso = ScheduleCalculator.todayDateIso(now)
                if (currentDateIso != lastDateIso) {
                    lastDateIso = currentDateIso
                    lastAutoRefreshAt = now
                    refreshSchedule()
                } else if (now - lastAutoRefreshAt >= 5 * 60_000L) {
                    lastAutoRefreshAt = now
                    refreshScheduleIfStale(maxAgeMillis = 4 * 60_000L)
                }
                delay(1000L)
            }
        }
    }

    fun refreshScheduleIfStale(maxAgeMillis: Long = 2 * 60_000L) {
        val currentSchedule = uiState.value.schedule
        val todayIso = ScheduleCalculator.todayDateIso()
        val isStale = currentSchedule == null ||
            currentSchedule.today.dateIso != todayIso ||
            (System.currentTimeMillis() - currentSchedule.fetchedAtMillis) >= maxAgeMillis
        if (isStale) {
            refreshSchedule()
        }
    }

    fun refreshSchedule() {
        if (isRefreshingFlow.value) return
        viewModelScope.launch {
            isRefreshingFlow.value = true
            errorStateFlow.value = null to false
            when (val res = repository.refreshCurrentSchedule()) {
                is FetchResult.Success -> {
                    errorStateFlow.value = null to false
                    SvitloAppWidgetProvider.updateAllWidgets(appContext)
                }
                is FetchResult.Error -> {
                    errorStateFlow.value = res.messageUk to res.isWafBlocked
                }
            }
            isRefreshingFlow.value = false
        }
    }

    fun checkAllOblenergosAccess() {
        if (_isCheckingAccess.value) return
        viewModelScope.launch {
            _isCheckingAccess.value = true
            val queue = uiState.value.settings.queueId
            _accessStatuses.value = repository.checkAllRegionsAccess(queue)
            _isCheckingAccess.value = false
        }
    }

    fun selectRegion(regionId: String, customCityName: String = "") {
        viewModelScope.launch {
            repository.updateRegion(regionId, customCityName)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
            refreshSchedule()
        }
    }

    val toeAddresses: StateFlow<ToeAddressBook> = repository.toeAddresses

    fun selectToeAddress(address: String) = changeToeAddress { repository.selectToeAddress(address) }

    fun removeToeAddress(address: String) = changeToeAddress { repository.removeToeAddress(address) }

    private fun changeToeAddress(change: suspend () -> Unit) {
        viewModelScope.launch {
            change()
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
            // A load for the previous address may still be running
            isRefreshingFlow.first { !it }
            refreshSchedule()
        }
    }

    fun selectQueue(queueId: String) {
        viewModelScope.launch {
            repository.updateQueue(queueId)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
            refreshSchedule()
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateNotificationsEnabled(enabled)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun setAlertLeadMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateAlertLeadMinutes(minutes)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun setNotifyPossibleOutages(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateNotifyPossible(enabled)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun setAutoRefreshMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateAutoRefreshMinutes(minutes)
        }
    }

    fun setWidgetTheme(mode: WidgetThemeMode) {
        viewModelScope.launch {
            repository.updateWidgetTheme(mode)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun sendTestNotification(): Boolean {
        val state = uiState.value
        val location = state.settings.displayLocationName(state.region)
        return OutageNotificationHelper.showTestNotification(
            context = appContext,
            locationName = location,
            queueId = state.settings.queueId,
            leadMinutes = state.settings.alertLeadMinutes
        )
    }

    fun addManualHistoryRecord(dateIso: String, startMinute: Int, durationMinutes: Int) {
        viewModelScope.launch {
            val settings = uiState.value.settings
            repository.addManualHistoryRecord(
                regionId = settings.regionId,
                queueId = settings.queueId,
                dateIso = dateIso,
                startMinute = startMinute,
                durationMinutes = durationMinutes
            )
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun deleteHistoryRecord(id: Long) {
        viewModelScope.launch {
            repository.deleteHistoryRecord(id)
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun clearHistoryForCurrentRegion() {
        viewModelScope.launch {
            repository.clearHistoryForCurrentRegion()
            SvitloAppWidgetProvider.updateAllWidgets(appContext)
        }
    }
}
