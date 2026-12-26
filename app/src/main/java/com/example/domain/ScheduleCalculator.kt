package com.example.domain

import com.example.data.model.DaySchedule
import com.example.data.model.LivePowerState
import com.example.data.model.RegionSchedule
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ScheduleCalculator {
    val kyivTimeZone: TimeZone = TimeZone.getTimeZone("Europe/Kyiv")

    fun todayDateIso(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = kyivTimeZone }
        return sdf.format(Date(nowMillis))
    }

    fun tomorrowDateIso(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(kyivTimeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = kyivTimeZone }
        return sdf.format(cal.time)
    }

    fun currentMinuteOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(kyivTimeZone).apply { timeInMillis = nowMillis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun currentSecondOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(kyivTimeZone).apply { timeInMillis = nowMillis }
        return cal.get(Calendar.HOUR_OF_DAY) * 3600 +
            cal.get(Calendar.MINUTE) * 60 +
            cal.get(Calendar.SECOND)
    }

    fun dateMinuteToEpochMillis(dateIso: String, minuteOfDay: Int): Long {
        val parts = dateIso.split("-")
        if (parts.size != 3) return System.currentTimeMillis()
        val year = parts[0].toIntOrNull() ?: return System.currentTimeMillis()
        val month = (parts[1].toIntOrNull() ?: 1) - 1
        val day = parts[2].toIntOrNull() ?: 1
        val cal = Calendar.getInstance(kyivTimeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, minuteOfDay)
        }
        return cal.timeInMillis
    }

    fun formatMinute(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1440)
        val hours = clamped / 60
        val mins = clamped % 60
        return String.format(Locale.US, "%02d:%02d", hours, mins)
    }

    fun formatDateUk(dateIso: String): String {
        val parts = dateIso.split("-")
        if (parts.size != 3) return dateIso
        return "${parts[2]}.${parts[1]}.${parts[0]}"
    }

    fun formatShortDateUk(dateIso: String): String {
        val parts = dateIso.split("-")
        if (parts.size != 3) return dateIso
        return "${parts[2]}.${parts[1]}"
    }

    fun formatWeekdayShortDateUk(dateIso: String): String {
        val parts = dateIso.split("-")
        if (parts.size != 3) return dateIso
        val year = parts[0].toIntOrNull() ?: return formatShortDateUk(dateIso)
        val month = (parts[1].toIntOrNull() ?: 1) - 1
        val day = parts[2].toIntOrNull() ?: 1
        val cal = Calendar.getInstance(kyivTimeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayShort = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Пн"
            Calendar.TUESDAY -> "Вт"
            Calendar.WEDNESDAY -> "Ср"
            Calendar.THURSDAY -> "Чт"
            Calendar.FRIDAY -> "Пт"
            Calendar.SATURDAY -> "Сб"
            Calendar.SUNDAY -> "Нд"
            else -> ""
        }
        val shortDate = formatShortDateUk(dateIso)
        return if (dayShort.isNotEmpty()) "$dayShort, $shortDate" else shortDate
    }

    fun formatTimeMillisUk(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = kyivTimeZone }
        return sdf.format(Date(millis))
    }

    fun formatDurationUk(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "$hours год $mins хв"
            hours > 0 -> "$hours год"
            else -> "$mins хв"
        }
    }

    fun formatCountdownHms(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatCountdownShortUk(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val totalMinutes = ((safe + 59) / 60).toInt()
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${h}г ${m}хв"
            h > 0 -> "${h}г"
            else -> "${m}хв"
        }
    }

    /**
     * Converts arbitrary list of slots into normalized, contiguous 0..1440 slots
     * filling any gaps with POWER_ON and merging adjacent slots of the same type.
     */
    fun normalizeSlots(rawSlots: List<TimeSlot>): List<TimeSlot> {
        val halfHours = Array(48) { SlotType.POWER_ON }
        for (slot in rawSlots) {
            val startIdx = (slot.startMinute.coerceIn(0, 1440) / 30).coerceIn(0, 48)
            val endIdx = ((slot.endMinute.coerceIn(0, 1440) + 29) / 30).coerceIn(0, 48)
            for (i in startIdx until endIdx) {
                val existing = halfHours[i]
                halfHours[i] = when {
                    slot.type == SlotType.DEFINITE_OUTAGE -> SlotType.DEFINITE_OUTAGE
                    slot.type == SlotType.POSSIBLE_OUTAGE && existing != SlotType.DEFINITE_OUTAGE -> SlotType.POSSIBLE_OUTAGE
                    else -> existing
                }
            }
        }
        return mergeHalfHours(halfHours)
    }

    fun mergeHalfHours(halfHours: Array<SlotType>): List<TimeSlot> {
        if (halfHours.isEmpty()) return listOf(TimeSlot(0, 1440, SlotType.POWER_ON))
        val result = mutableListOf<TimeSlot>()
        var currentType = halfHours[0]
        var startIdx = 0
        for (i in 1 until halfHours.size) {
            if (halfHours[i] != currentType) {
                result.add(TimeSlot(startIdx * 30, i * 30, currentType))
                currentType = halfHours[i]
                startIdx = i
            }
        }
        result.add(TimeSlot(startIdx * 30, halfHours.size * 30, currentType))
        return result
    }

    fun toHalfHourArray(slots: List<TimeSlot>): Array<SlotType> {
        val arr = Array(48) { SlotType.POWER_ON }
        for (slot in slots) {
            val startIdx = (slot.startMinute.coerceIn(0, 1440) / 30).coerceIn(0, 48)
            val endIdx = (slot.endMinute.coerceIn(0, 1440) / 30).coerceIn(0, 48)
            for (i in startIdx until endIdx) {
                arr[i] = slot.type
            }
        }
        return arr
    }

    /**
     * Aligns single clock-hour half-hour transition slots (e.g. mfirst/msecond or first/second)
     * that were emitted on the wrong half of an hour bordering a DEFINITE_OUTAGE block,
     * eliminating physically impossible 30-minute green gaps like:
     *   [17:00–17:30 POSSIBLE] -> [17:30–18:00 POWER_ON] -> [18:00–21:00 DEFINITE]
     * or
     *   [11:00–13:00 DEFINITE] -> [13:00–13:30 POWER_ON] -> [13:30–14:00 POSSIBLE].
     */
    fun alignDetachedHalfHourTransitions(halfHours: Array<SlotType>): Array<SlotType> {
        if (halfHours.size != 48) return halfHours
        val result = halfHours.copyOf()
        for (hour in 0 until 24) {
            val firstIdx = hour * 2
            val secondIdx = firstIdx + 1
            val first = result[firstIdx]
            val second = result[secondIdx]
            if (first == second) continue

            val prevSlot = if (firstIdx > 0) result[firstIdx - 1] else SlotType.POWER_ON
            val nextSlot = if (secondIdx < 47) result[secondIdx + 1] else SlotType.POWER_ON

            // Detached non-power half-hour on the FIRST half, with POWER_ON before and DEFINITE_OUTAGE right after
            if (first != SlotType.POWER_ON &&
                second == SlotType.POWER_ON &&
                prevSlot == SlotType.POWER_ON &&
                nextSlot == SlotType.DEFINITE_OUTAGE
            ) {
                result[firstIdx] = SlotType.POWER_ON
                result[secondIdx] = first
            }
            // Detached non-power half-hour on the SECOND half, with DEFINITE_OUTAGE right before and POWER_ON after
            else if (first == SlotType.POWER_ON &&
                second != SlotType.POWER_ON &&
                prevSlot == SlotType.DEFINITE_OUTAGE &&
                nextSlot == SlotType.POWER_ON
            ) {
                result[firstIdx] = second
                result[secondIdx] = SlotType.POWER_ON
            }
        }
        return result
    }

    fun alignDetachedHalfHourTransitions(slots: List<TimeSlot>): List<TimeSlot> {
        val normalized = normalizeSlots(slots)
        val halfHours = toHalfHourArray(normalized)
        return mergeHalfHours(alignDetachedHalfHourTransitions(halfHours))
    }

    fun computeLiveState(
        schedule: RegionSchedule,
        leadMinutes: Int,
        notifyPossible: Boolean,
        notificationsEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): LivePowerState {
        val todaySlots = normalizeSlots(schedule.today.slots)
        val nowMinute = currentMinuteOfDay(nowMillis)
        val nowSecond = currentSecondOfDay(nowMillis)

        val currentSlot = todaySlots.firstOrNull { nowMinute >= it.startMinute && nowMinute < it.endMinute }
            ?: todaySlots.lastOrNull()
            ?: TimeSlot(0, 1440, SlotType.POWER_ON)

        val currentType = if (schedule.today.status == ScheduleStatus.EMERGENCY_SHUTDOWNS) {
            SlotType.DEFINITE_OUTAGE
        } else {
            currentSlot.type
        }

        // Find next state change (today or tomorrow)
        var nextChangeMinute: Int? = null
        var nextChangeTomorrow = false
        var nextChangeSlotType: SlotType? = null
        var secondsUntilNextChange: Long? = null

        val laterToday = todaySlots.firstOrNull { it.startMinute > nowMinute && it.type != currentType }
        if (laterToday != null) {
            nextChangeMinute = laterToday.startMinute
            nextChangeSlotType = laterToday.type
            secondsUntilNextChange = (laterToday.startMinute * 60L - nowSecond).coerceAtLeast(0L)
        } else if (schedule.tomorrow != null && schedule.tomorrow.status != ScheduleStatus.WAITING_FOR_SCHEDULE) {
            val tomorrowSlots = normalizeSlots(schedule.tomorrow.slots)
            val tomorrowChange = tomorrowSlots.firstOrNull { it.type != currentType }
            if (tomorrowChange != null) {
                nextChangeMinute = tomorrowChange.startMinute
                nextChangeTomorrow = true
                nextChangeSlotType = tomorrowChange.type
                secondsUntilNextChange = ((1440L - nowMinute) * 60L - (nowSecond % 60)) + tomorrowChange.startMinute * 60L
            }
        }

        val intervalSpanSec = ((currentSlot.endMinute - currentSlot.startMinute).coerceAtLeast(1) * 60f)
        val elapsedSec = (nowSecond - currentSlot.startMinute * 60).coerceAtLeast(0).toFloat()
        val progress = (elapsedSec / intervalSpanSec).coerceIn(0f, 1f)

        // Find next upcoming outage slot for 30-min (or custom N-min) alert preview
        val matchesOutage: (TimeSlot) -> Boolean = { slot ->
            slot.type == SlotType.DEFINITE_OUTAGE ||
                (notifyPossible && slot.type == SlotType.POSSIBLE_OUTAGE)
        }

        var nextOutage: TimeSlot? = todaySlots.firstOrNull { it.startMinute > nowMinute && matchesOutage(it) }
        var nextOutageTomorrow = false
        if (nextOutage == null &&
            schedule.tomorrow != null &&
            schedule.tomorrow.status != ScheduleStatus.WAITING_FOR_SCHEDULE
        ) {
            val tomorrowSlots = normalizeSlots(schedule.tomorrow.slots)
            val candidate = tomorrowSlots.firstOrNull { matchesOutage(it) }
            if (candidate != null) {
                nextOutage = candidate
                nextOutageTomorrow = true
            }
        }

        val nextAlertTimeText = if (notificationsEnabled && nextOutage != null) {
            val dateIso = if (nextOutageTomorrow) {
                schedule.tomorrow?.dateIso ?: tomorrowDateIso(nowMillis)
            } else {
                schedule.today.dateIso
            }
            val startMillis = dateMinuteToEpochMillis(dateIso, nextOutage.startMinute)
            val alertMillis = startMillis - leadMinutes * 60_000L
            if (alertMillis > nowMillis) {
                formatTimeMillisUk(alertMillis)
            } else {
                null
            }
        } else {
            null
        }

        val totalOutageMin = todaySlots
            .filter { it.type == SlotType.DEFINITE_OUTAGE }
            .sumOf { it.durationMinutes }
        val totalPossibleMin = todaySlots
            .filter { it.type == SlotType.POSSIBLE_OUTAGE }
            .sumOf { it.durationMinutes }
        val totalPowerMin = (1440 - totalOutageMin).coerceAtLeast(0)

        return LivePowerState(
            currentSlotType = currentType,
            scheduleStatus = schedule.today.status,
            currentSlotStartMinute = currentSlot.startMinute,
            currentSlotEndMinute = currentSlot.endMinute,
            nextChangeMinute = nextChangeMinute,
            nextChangeIsTomorrow = nextChangeTomorrow,
            secondsUntilNextChange = secondsUntilNextChange,
            currentIntervalProgress = progress,
            nextOutageSlot = nextOutage,
            nextOutageIsTomorrow = nextOutageTomorrow,
            nextAlertTimeText = nextAlertTimeText,
            totalOutageMinutesToday = totalOutageMin,
            totalPowerMinutesToday = totalPowerMin,
            nextChangeSlotType = nextChangeSlotType,
            totalPossibleMinutesToday = totalPossibleMin
        )
    }

    data class UpcomingAlertEvent(
        val alertTriggerMillis: Long,
        val outageStartMillis: Long,
        val outageEndMillis: Long,
        val startMinute: Int,
        val endMinute: Int,
        val dateIso: String,
        val isPossible: Boolean
    )

    fun computeUpcomingAlerts(
        schedule: RegionSchedule,
        leadMinutes: Int,
        notifyPossible: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<UpcomingAlertEvent> {
        val events = mutableListOf<UpcomingAlertEvent>()
        val days = listOfNotNull(
            schedule.today,
            schedule.tomorrow?.takeIf { it.status != ScheduleStatus.WAITING_FOR_SCHEDULE }
        )
        for (day in days) {
            if (day.status == ScheduleStatus.EMERGENCY_SHUTDOWNS) continue
            val normalized = normalizeSlots(day.slots)
            for (slot in normalized) {
                val relevant = slot.type == SlotType.DEFINITE_OUTAGE ||
                    (notifyPossible && slot.type == SlotType.POSSIBLE_OUTAGE)
                if (!relevant) continue
                val startMillis = dateMinuteToEpochMillis(day.dateIso, slot.startMinute)
                val endMillis = dateMinuteToEpochMillis(day.dateIso, slot.endMinute)
                val alertMillis = startMillis - leadMinutes * 60_000L
                if (alertMillis > nowMillis + 5_000L) {
                    events.add(
                        UpcomingAlertEvent(
                            alertTriggerMillis = alertMillis,
                            outageStartMillis = startMillis,
                            outageEndMillis = endMillis,
                            startMinute = slot.startMinute,
                            endMinute = slot.endMinute,
                            dateIso = day.dateIso,
                            isPossible = slot.type == SlotType.POSSIBLE_OUTAGE
                        )
                    )
                }
            }
        }
        return events.sortedBy { it.alertTriggerMillis }
    }

    fun extractCompletedOutages(
        day: DaySchedule,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Pair<TimeSlot, Long>> {
        if (day.status == ScheduleStatus.NO_OUTAGES) return emptyList()
        val normalized = normalizeSlots(day.slots)
        return normalized
            .filter { it.type == SlotType.DEFINITE_OUTAGE && it.durationMinutes > 0 }
            .mapNotNull { slot ->
                val startMillis = dateMinuteToEpochMillis(day.dateIso, slot.startMinute)
                val endMillis = dateMinuteToEpochMillis(day.dateIso, slot.endMinute)
                // Record outages that have already started/finished in the past
                if (endMillis <= nowMillis) {
                    slot to startMillis
                } else {
                    null
                }
            }
    }
}
