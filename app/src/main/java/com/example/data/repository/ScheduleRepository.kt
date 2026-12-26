package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.CachedScheduleEntity
import com.example.data.local.OutageHistoryEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.DaySchedule
import com.example.data.model.FetchResult
import com.example.data.model.OblenergoCatalog
import com.example.data.model.OblenergoRegion
import com.example.data.model.OutageHistoryRecord
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.data.model.UserSettings
import com.example.data.model.WidgetThemeMode
import com.example.data.remote.OblenergoAccessStatus
import com.example.data.remote.OblenergoFetcher
import com.example.data.remote.ToeAddress
import com.example.data.remote.ToeAddressBook
import com.example.data.remote.ToeOfficialPage
import com.example.data.remote.ToeOfficialPageClient
import com.example.domain.ScheduleCalculator
import com.example.notifications.OutageAlertScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class ScheduleRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context),
    val settingsStore: SettingsDataStore = SettingsDataStore(context),
    private val fetcher: OblenergoFetcher = OblenergoFetcher(),
    val alertScheduler: OutageAlertScheduler = OutageAlertScheduler(context),
    private val toePage: ToeOfficialPageClient = ToeOfficialPageClient(context)
) {
    private val scheduleDao = database.scheduleDao()
    private val historyDao = database.outageHistoryDao()

    val settingsFlow: Flow<UserSettings> = settingsStore.settingsFlow

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentScheduleFlow: Flow<RegionSchedule?> = settingsFlow.flatMapLatest { settings ->
        scheduleDao.observeSchedule(cacheKey(settings.regionId, settings.queueId)).map { entity ->
            entity?.toDomain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentRegionHistoryFlow: Flow<List<OutageHistoryRecord>> = settingsFlow.flatMapLatest { settings ->
        historyDao.observeHistoryForRegion(settings.regionId).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getSettings(): UserSettings = settingsStore.getSettings()

    suspend fun getCachedSchedule(regionId: String, queueId: String): RegionSchedule? {
        return scheduleDao.getSchedule(cacheKey(regionId, queueId))?.toDomain()
    }

    suspend fun getRecentHistory(regionId: String, limit: Int = 3): List<OutageHistoryRecord> {
        return historyDao.getRecentHistoryForRegion(regionId, limit).map { it.toDomain() }
    }

    suspend fun refreshCurrentSchedule(): FetchResult {
        val settings = settingsStore.getSettings()
        return refreshSchedule(settings.regionId, settings.queueId, settings)
    }

    suspend fun refreshSchedule(
        regionId: String,
        queueId: String,
        settingsOverride: UserSettings? = null
    ): FetchResult {
        val settings = settingsOverride ?: settingsStore.getSettings()
        val region = OblenergoCatalog.findById(regionId)
        val isCurrent = settings.regionId == regionId && settings.queueId == queueId
        if (isCurrent) {
            // Plan the next sync before loading, so that one failed load does not end background updates
            alertScheduler.scheduleNextBackgroundSync(settings.autoRefreshMinutes)
            alertScheduler.scheduleNextWidgetTick()
        }
        val result = loadSchedule(region, queueId)
        if (result is FetchResult.Success) {
            storeSchedule(result.schedule, region, settings, isCurrent)
        }
        return result
    }

    private suspend fun loadSchedule(region: OblenergoRegion, queueId: String): FetchResult {
        val address = toePage.loadAddressBook().active
        if (region.id != TERNOPIL_REGION_ID || address == null || address.queueId != queueId) {
            return fetcher.fetchSchedule(region, queueId)
        }
        val official = toePage.fetch(region, address)
        if (toePage.loadAddressBook().activeAddress != address.address) {
            // Another address may share the queue number but not the schedule
            return FetchResult.Error("Адресу змінено під час завантаження.")
        }
        if (official is FetchResult.Success) return official

        // Today's official schedule is better than a fresh copy that ignores zones like "6.1#Пд"
        val cached = getCachedSchedule(region.id, queueId)
        val hasOfficialToday = cached != null &&
            cached.sourceLabel == ToeOfficialPage.SOURCE_LABEL &&
            cached.today.dateIso == ScheduleCalculator.todayDateIso()
        return if (hasOfficialToday) official else fetcher.fetchSchedule(region, queueId)
    }

    private suspend fun storeSchedule(
        schedule: RegionSchedule,
        region: OblenergoRegion,
        settings: UserSettings,
        isCurrent: Boolean
    ) {
        scheduleDao.upsertSchedule(schedule.toEntity())
        archiveCompletedOutages(schedule, region.nameUk)
        if (isCurrent) alertScheduler.rescheduleOutageAlerts(schedule, settings)
    }

    /** Addresses picked on the official Ternopiloblenergo site. */
    val toeAddresses: StateFlow<ToeAddressBook> get() = toePage.addressBook

    /** Saves the address shown on the official site and switches the app to its queue. */
    suspend fun saveToeAddress(page: ToeOfficialPage, siteEntry: String?) {
        val queueKey = page.queueKey ?: settingsStore.getSettings().queueId
        val item = ToeAddress(page.address, queueKey, siteEntry)
        changeToeAddresses { it.save(item) }
        if (toeAddresses.value.activeAddress != item.address) return
        val queueId = item.queueId
        val settings = settingsStore.getSettings()
        val region = OblenergoCatalog.findById(TERNOPIL_REGION_ID)
        val schedule = page.toSchedule(region, queueId) ?: return
        storeSchedule(schedule, region, settings, isCurrent = settings.regionId == region.id)
    }

    suspend fun selectToeAddress(address: String) = changeToeAddresses { it.select(address) }

    suspend fun removeToeAddress(address: String) = changeToeAddresses { it.remove(address) }

    private suspend fun changeToeAddresses(change: (ToeAddressBook) -> ToeAddressBook) {
        val before = toePage.loadAddressBook()
        toePage.updateAddressBook(change)
        val book = toeAddresses.value
        val active = book.active

        // The cache is keyed by queue number, but addresses in different zones can share a number and not a schedule
        val removedQueues = (before.items - book.items.toSet()).map { it.queueId }.filter { it != active?.queueId }
        val sharedQueue = active?.queueId?.takeIf { queueId ->
            before.activeAddress != active.address && (before.items + book.items).any {
                it.queueId == queueId && it.address != active.address
            }
        }
        (removedQueues + listOfNotNull(sharedQueue)).forEach {
            scheduleDao.deleteSchedule(cacheKey(TERNOPIL_REGION_ID, it))
        }
        if (active != null) settingsStore.updateQueue(active.queueId)
        rescheduleFromCache()
    }

    suspend fun checkAllRegionsAccess(queueId: String = "1.1"): List<OblenergoAccessStatus> {
        return fetcher.checkAllRegionsAccess(queueId)
    }

    suspend fun archiveCompletedOutages(schedule: RegionSchedule, regionNameUk: String) {
        val completed = ScheduleCalculator.extractCompletedOutages(schedule.today)
        if (completed.isEmpty()) return
        val entities = completed.map { (slot, startMillis) ->
            OutageHistoryEntity(
                regionId = schedule.regionId,
                regionName = regionNameUk,
                queueId = schedule.queueId,
                dateIso = schedule.today.dateIso,
                startMinute = slot.startMinute,
                endMinute = slot.endMinute,
                durationMinutes = slot.durationMinutes,
                startTimestampMillis = startMillis,
                isManual = false
            )
        }
        historyDao.insertIgnore(entities)
    }

    suspend fun addManualHistoryRecord(
        regionId: String,
        queueId: String,
        dateIso: String,
        startMinute: Int,
        durationMinutes: Int
    ) {
        val region = OblenergoCatalog.findById(regionId)
        val safeStart = startMinute.coerceIn(0, 1439)
        val safeDuration = durationMinutes.coerceIn(1, 1440)
        val endMinute = (safeStart + safeDuration).coerceAtMost(1440)
        val startMillis = ScheduleCalculator.dateMinuteToEpochMillis(dateIso, safeStart)
        historyDao.insertManual(
            OutageHistoryEntity(
                regionId = regionId,
                regionName = region.nameUk,
                queueId = queueId,
                dateIso = dateIso,
                startMinute = safeStart,
                endMinute = endMinute,
                durationMinutes = safeDuration,
                startTimestampMillis = startMillis,
                isManual = true
            )
        )
    }

    suspend fun deleteHistoryRecord(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearHistoryForCurrentRegion() {
        val settings = settingsStore.getSettings()
        historyDao.clearForRegion(settings.regionId)
    }

    suspend fun updateRegion(regionId: String, customCityName: String = "") {
        settingsStore.updateRegion(regionId, customCityName)
        rescheduleFromCache()
    }

    suspend fun updateQueue(queueId: String) {
        settingsStore.updateQueue(queueId)
        rescheduleFromCache()
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        settingsStore.updateNotificationsEnabled(enabled)
        rescheduleFromCache()
    }

    suspend fun updateAlertLeadMinutes(minutes: Int) {
        settingsStore.updateAlertLeadMinutes(minutes)
        rescheduleFromCache()
    }

    suspend fun updateNotifyPossible(enabled: Boolean) {
        settingsStore.updateNotifyPossible(enabled)
        rescheduleFromCache()
    }

    suspend fun updateAutoRefreshMinutes(minutes: Int) {
        settingsStore.updateAutoRefreshMinutes(minutes)
        alertScheduler.scheduleNextBackgroundSync(minutes)
    }

    suspend fun updateWidgetTheme(mode: WidgetThemeMode) {
        settingsStore.updateWidgetTheme(mode)
    }

    suspend fun rescheduleFromCache() {
        val settings = settingsStore.getSettings()
        val cached = getCachedSchedule(settings.regionId, settings.queueId)
        alertScheduler.rescheduleOutageAlerts(cached, settings)
        alertScheduler.scheduleNextBackgroundSync(settings.autoRefreshMinutes)
        alertScheduler.scheduleNextWidgetTick()
    }

    private fun cacheKey(regionId: String, queueId: String) = "${regionId}_${queueId}"

    private fun RegionSchedule.toEntity(): CachedScheduleEntity = CachedScheduleEntity(
        cacheKey = cacheKey(regionId, queueId),
        regionId = regionId,
        queueId = queueId,
        todayDateIso = today.dateIso,
        todayStatus = today.status.name,
        todaySlotsJson = serializeSlots(today.slots),
        tomorrowDateIso = tomorrow?.dateIso,
        tomorrowStatus = tomorrow?.status?.name,
        tomorrowSlotsJson = tomorrow?.let { serializeSlots(it.slots) },
        fetchedAtMillis = fetchedAtMillis,
        providerUpdatedText = providerUpdatedText,
        sourceLabel = sourceLabel,
        sourceUrl = sourceUrl
    )

    private fun CachedScheduleEntity.toDomain(): RegionSchedule {
        val todayStatusEnum = runCatching { ScheduleStatus.valueOf(todayStatus) }
            .getOrDefault(ScheduleStatus.SCHEDULE_APPLIES)
        val todayDay = DaySchedule(
            dateIso = todayDateIso,
            status = todayStatusEnum,
            slots = ScheduleCalculator.alignDetachedHalfHourTransitions(deserializeSlots(todaySlotsJson))
        )
        val tomorrowDay = if (tomorrowDateIso != null && tomorrowSlotsJson != null) {
            val tStatus = runCatching { ScheduleStatus.valueOf(tomorrowStatus ?: "") }
                .getOrDefault(ScheduleStatus.SCHEDULE_APPLIES)
            DaySchedule(
                dateIso = tomorrowDateIso,
                status = tStatus,
                slots = ScheduleCalculator.alignDetachedHalfHourTransitions(deserializeSlots(tomorrowSlotsJson))
            )
        } else {
            null
        }
        return RegionSchedule(
            regionId = regionId,
            queueId = queueId,
            today = todayDay,
            tomorrow = tomorrowDay,
            fetchedAtMillis = fetchedAtMillis,
            providerUpdatedText = providerUpdatedText,
            sourceLabel = sourceLabel,
            sourceUrl = sourceUrl
        )
    }

    private fun OutageHistoryEntity.toDomain(): OutageHistoryRecord = OutageHistoryRecord(
        id = id,
        regionId = regionId,
        regionName = regionName,
        queueId = queueId,
        dateIso = dateIso,
        startMinute = startMinute,
        endMinute = endMinute,
        durationMinutes = durationMinutes,
        startTimestampMillis = startTimestampMillis,
        isManual = isManual
    )

    private fun serializeSlots(slots: List<TimeSlot>): String {
        val array = JSONArray()
        for (slot in slots) {
            array.put(
                JSONObject().apply {
                    put("s", slot.startMinute)
                    put("e", slot.endMinute)
                    put("t", slot.type.name)
                }
            )
        }
        return array.toString()
    }

    private fun deserializeSlots(json: String): List<TimeSlot> {
        return runCatching {
            val array = JSONArray(json)
            val list = mutableListOf<TimeSlot>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val start = obj.optInt("s", 0)
                val end = obj.optInt("e", 1440)
                val type = runCatching { SlotType.valueOf(obj.optString("t", SlotType.POWER_ON.name)) }
                    .getOrDefault(SlotType.POWER_ON)
                list.add(TimeSlot(start, end, type))
            }
            if (list.isEmpty()) listOf(TimeSlot(0, 1440, SlotType.POWER_ON)) else list
        }.getOrElse { listOf(TimeSlot(0, 1440, SlotType.POWER_ON)) }
    }

    companion object {
        const val TERNOPIL_REGION_ID = "ternopil"
    }
}
