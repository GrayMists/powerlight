package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "cached_schedules")
data class CachedScheduleEntity(
    @PrimaryKey val cacheKey: String, // "${regionId}_${queueId}"
    val regionId: String,
    val queueId: String,
    val todayDateIso: String,
    val todayStatus: String,
    val todaySlotsJson: String,
    val tomorrowDateIso: String?,
    val tomorrowStatus: String?,
    val tomorrowSlotsJson: String?,
    val fetchedAtMillis: Long,
    val providerUpdatedText: String?,
    val sourceLabel: String,
    val sourceUrl: String
)

@Entity(
    tableName = "outage_history",
    indices = [
        Index(value = ["regionId", "queueId", "dateIso", "startMinute", "endMinute"], unique = true),
        Index(value = ["regionId", "startTimestampMillis"])
    ]
)
data class OutageHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
