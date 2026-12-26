package com.example.data.model

enum class SlotType {
    POWER_ON,
    DEFINITE_OUTAGE,
    POSSIBLE_OUTAGE
}

enum class ScheduleStatus {
    SCHEDULE_APPLIES,
    NO_OUTAGES,
    EMERGENCY_SHUTDOWNS,
    WAITING_FOR_SCHEDULE
}

enum class WidgetThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

data class TimeSlot(
    val startMinute: Int,
    val endMinute: Int,
    val type: SlotType
) {
    val durationMinutes: Int get() = (endMinute - startMinute).coerceAtLeast(0)
}

data class DaySchedule(
    val dateIso: String,
    val status: ScheduleStatus,
    val slots: List<TimeSlot>
) {
    fun outageSlots(includePossible: Boolean = false): List<TimeSlot> =
        slots.filter {
            it.type == SlotType.DEFINITE_OUTAGE ||
                (includePossible && it.type == SlotType.POSSIBLE_OUTAGE)
        }
}

data class RegionSchedule(
    val regionId: String,
    val queueId: String,
    val today: DaySchedule,
    val tomorrow: DaySchedule?,
    val fetchedAtMillis: Long,
    val providerUpdatedText: String?,
    val sourceLabel: String,
    val sourceUrl: String
)

data class LivePowerState(
    val currentSlotType: SlotType,
    val scheduleStatus: ScheduleStatus,
    val currentSlotStartMinute: Int,
    val currentSlotEndMinute: Int,
    val nextChangeMinute: Int?,
    val nextChangeIsTomorrow: Boolean,
    val secondsUntilNextChange: Long?,
    val currentIntervalProgress: Float,
    val nextOutageSlot: TimeSlot?,
    val nextOutageIsTomorrow: Boolean,
    val nextAlertTimeText: String?,
    val totalOutageMinutesToday: Int,
    val totalPowerMinutesToday: Int,
    val nextChangeSlotType: SlotType? = null,
    val totalPossibleMinutesToday: Int = 0
)

data class OutageHistoryRecord(
    val id: Long = 0L,
    val regionId: String,
    val regionName: String,
    val queueId: String,
    val dateIso: String,
    val startMinute: Int,
    val endMinute: Int,
    val durationMinutes: Int,
    val startTimestampMillis: Long,
    val isManual: Boolean = false
)

data class UserSettings(
    val regionId: String = "kyiv",
    val customCityName: String = "",
    val queueId: String = "1.1",
    val notificationsEnabled: Boolean = true,
    val alertLeadMinutes: Int = 30,
    val notifyPossibleOutages: Boolean = false,
    val autoRefreshMinutes: Int = 30,
    val widgetThemeMode: WidgetThemeMode = WidgetThemeMode.DARK
) {
    fun displayLocationName(region: OblenergoRegion): String {
        val city = customCityName.trim()
        return if (city.isNotEmpty()) city else region.shortNameUk
    }
}

sealed class FetchResult {
    data class Success(val schedule: RegionSchedule) : FetchResult()
    data class Error(
        val messageUk: String,
        val httpCode: Int? = null,
        val isWafBlocked: Boolean = false
    ) : FetchResult()
}
